package com.ember.duality.codex;

import com.ember.duality.Duality;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionEvents;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.enemymemory.EnemyMemoryData;
import com.ember.duality.mastery.MasteryTracker;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.S2CSyncWorldMemoryPacket;
import com.ember.duality.presence.PresenceEvents;
import com.ember.duality.resonance.ResonanceBonuses;
import com.ember.duality.threat.ThreatEvents;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.worldevent.WorldEventEvents;
import com.ember.duality.worldmemory.WorldMemoryData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for Codex knowledge state.
 *
 * Responsibilities:
 * - Unlocking new entries (UNKNOWN → DISCOVERED)
 * - Progressing existing entries (DISCOVERED → UNDERSTOOD → MASTERED → LEGENDARY)
 * - NBT persistence (save on logout, load on login)
 * - Duplicate prevention (no double-unlocks)
 * - Firing CodexEvents on every discovery transition
 * - Auto-unlocking entries from Threat/Encounter/Presence/WorldEvent activity
 *
 * Owns: all per-player discovery state.
 * Does NOT own: entry definitions (CodexRegistry), UI rendering, rewards.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 06_LIVING_CODEX.md §4-6 — Discovery, Categories, Progressive Unlocking
 * 01_CORE_FRAMEWORK.md §6 — Data Ownership
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CodexManager {

    /** Player UUID → (entry ID → CodexEntry). */
    static final Map<UUID, Map<String, CodexEntry>> playerProgress = new ConcurrentHashMap<>();

    /** Correlates ReactionPreEvent's context author UUID to ReactionTriggeredEvent without editing reaction/*. */
    private static final Map<String, UUID> PENDING_REACTION_AUTHORS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_REACTION_TOAST = new ConcurrentHashMap<>();
    private static final long REACTION_TOAST_COOLDOWN_MS = 1200L;

    private static final String NBT_KEY = "DualityCodex";
    private static final String NBT_ENTRIES = "entries";
    private static final String NBT_ID = "id";
    private static final String NBT_STATE = "state";
    private static final String NBT_TIMESTAMP = "timestamp";
    private static final String NBT_SOURCE = "sourceEvent";
    private static final String NBT_THREAT = "threatTier";
    private static final String NBT_ENCOUNTER = "encounterId";

    private CodexManager() {}

    // ===== LIFECYCLE =====

    /** Ensure a player has a progress map. */
    private static Map<String, CodexEntry> getOrCreateMap(Player player) {
        return playerProgress.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>());
    }

    /**
     * Unlock a new entry or progress an existing one.
     * UNKNOWN → DISCOVERED fires DiscoveryUnlocked.
     * DISCOVERED+ → next fires DiscoveryProgressed.
     * MASTERED/LEGENDARY also fires DiscoveryCompleted.
     *
     * Returns the updated CodexEntry, or null if already at LEGENDARY.
     */
    public static CodexEntry unlock(Player player, String entryId, CodexDiscoveryState targetState,
                                     String sourceEvent, ThreatTier threatTier, UUID encounterId) {
        Map<String, CodexEntry> entries = getOrCreateMap(player);
        CodexEntry existing = entries.get(entryId);
        CodexDiscoveryState oldState = existing != null ? existing.getState() : CodexDiscoveryState.UNKNOWN;

        // Don't downgrade
        if (existing != null && existing.getState().isAtLeast(targetState)) return null;

        CodexRegistry.Definition regDef = existing == null ? CodexRegistry.get(entryId) : null;
        ResourceLocation category = existing != null
                ? existing.getCategory()
                : (regDef != null ? regDef.getCategory() : CodexCategory.CHRONICLE);

        CodexEntry updated = CodexEntry.builder()
                .entryId(entryId)
                .category(category)
                .state(targetState)
                .unlockTimestamp(System.currentTimeMillis())
                .sourceEvent(sourceEvent)
                .relatedThreatTier(threatTier)
                .relatedEncounterId(encounterId)
                .build();
        entries.put(entryId, updated);

        // Fire appropriate events
        if (oldState == CodexDiscoveryState.UNKNOWN) {
            MinecraftForge.EVENT_BUS.post(new CodexEvents.DiscoveryUnlocked(updated));
            Duality.LOGGER.debug("Codex unlocked: {} for player {} state={}",
                    entryId, player.getName().getString(), targetState);
        } else {
            MinecraftForge.EVENT_BUS.post(
                    new CodexEvents.DiscoveryProgressed(updated, oldState, targetState));
            Duality.LOGGER.debug("Codex progressed: {} for player {} {}→{}",
                    entryId, player.getName().getString(), oldState, targetState);
        }

        if (targetState.isMastered()) {
            MinecraftForge.EVENT_BUS.post(new CodexEvents.DiscoveryCompleted(updated));
        }

        return updated;
    }

    /** Progress an entry by one step. Convenience overload. */
    public static CodexEntry progress(Player player, String entryId, String sourceEvent) {
        Map<String, CodexEntry> entries = getOrCreateMap(player);
        CodexEntry existing = entries.get(entryId);
        CodexDiscoveryState current = existing != null ? existing.getState() : CodexDiscoveryState.UNKNOWN;
        CodexDiscoveryState next = current.next();
        if (next == current) return null; // Already at max
        return unlock(player, entryId, next, sourceEvent,
                existing != null ? existing.getRelatedThreatTier() : null,
                existing != null ? existing.getRelatedEncounterId() : null);
    }

    // ===== QUERIES =====

    public static boolean hasDiscovered(Player player, String entryId) {
        Map<String, CodexEntry> entries = playerProgress.get(player.getUUID());
        if (entries == null) return false;
        CodexEntry e = entries.get(entryId);
        return e != null && e.getState().isDiscovered();
    }

    public static CodexDiscoveryState getState(Player player, String entryId) {
        Map<String, CodexEntry> entries = playerProgress.get(player.getUUID());
        if (entries == null) return CodexDiscoveryState.UNKNOWN;
        CodexEntry e = entries.get(entryId);
        return e != null ? e.getState() : CodexDiscoveryState.UNKNOWN;
    }

    public static CodexEntry getEntry(Player player, String entryId) {
        Map<String, CodexEntry> entries = playerProgress.get(player.getUUID());
        return entries != null ? entries.get(entryId) : null;
    }

    public static Collection<CodexEntry> getAllEntries(Player player) {
        Map<String, CodexEntry> entries = playerProgress.get(player.getUUID());
        if (entries == null) return Collections.emptyList();
        return Collections.unmodifiableCollection(entries.values());
    }

    // ===== PERSISTENCE =====

    /** Save a player's Codex progress to NBT. */
    public static CompoundTag save(Player player) {
        CompoundTag root = new CompoundTag();
        Map<String, CodexEntry> entries = playerProgress.get(player.getUUID());
        if (entries == null || entries.isEmpty()) return root;

        ListTag list = new ListTag();
        for (CodexEntry e : entries.values()) {
            CompoundTag tag = new CompoundTag();
            tag.putString(NBT_ID, e.getEntryId());
            tag.putString(NBT_STATE, e.getState().name());
            tag.putLong(NBT_TIMESTAMP, e.getUnlockTimestamp());
            if (e.getSourceEvent() != null) tag.putString(NBT_SOURCE, e.getSourceEvent());
            if (e.getRelatedThreatTier() != null) tag.putString(NBT_THREAT, e.getRelatedThreatTier().name());
            if (e.getRelatedEncounterId() != null) tag.putString(NBT_ENCOUNTER, e.getRelatedEncounterId().toString());
            list.add(tag);
        }
        root.put(NBT_ENTRIES, list);
        return root;
    }

    /** Load a player's Codex progress from NBT. */
    public static void load(Player player, CompoundTag root) {
        if (root == null || !root.contains(NBT_ENTRIES)) return;

        Map<String, CodexEntry> entries = getOrCreateMap(player);
        entries.clear();

        ListTag list = root.getList(NBT_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            String id = tag.getString(NBT_ID);
            CodexDiscoveryState state;
            try {
                state = CodexDiscoveryState.valueOf(tag.getString(NBT_STATE));
            } catch (IllegalArgumentException e) {
                state = CodexDiscoveryState.DISCOVERED;
            }

            ThreatTier tier = null;
            if (tag.contains(NBT_THREAT)) {
                try {
                    tier = ThreatTier.valueOf(tag.getString(NBT_THREAT));
                } catch (IllegalArgumentException ignored) {}
            }

            UUID encounterId = null;
            if (tag.contains(NBT_ENCOUNTER)) {
                try {
                    encounterId = UUID.fromString(tag.getString(NBT_ENCOUNTER));
                } catch (IllegalArgumentException ignored) {}
            }

            CodexEntry entry = CodexEntry.builder()
                    .entryId(id)
                    .state(state)
                    .unlockTimestamp(tag.getLong(NBT_TIMESTAMP))
                    .sourceEvent(tag.contains(NBT_SOURCE) ? tag.getString(NBT_SOURCE) : null)
                    .relatedThreatTier(tier)
                    .relatedEncounterId(encounterId)
                    .build();
            entries.put(id, entry);
        }
        Duality.LOGGER.debug("Codex loaded for {}: {} entries",
                player.getName().getString(), entries.size());
    }

    // ===== FORGE EVENT: PERSISTENCE HOOKS =====

    /** Save codex to player persistent data on logout. */
    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        CompoundTag data = save(player);
        if (!data.isEmpty()) {
            player.getPersistentData().put(NBT_KEY, data);
        }
        LAST_REACTION_TOAST.remove(player.getUUID());
    }

    /** Load codex from player persistent data on login. */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        CompoundTag persisted = player.getPersistentData().getCompound(NBT_KEY);
        load(player, persisted);
    }

    /** Persist on player clone (death/respawn). */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        Player oldPlayer = event.getOriginal();
        Player newPlayer = event.getEntity();
        Map<String, CodexEntry> oldEntries = playerProgress.get(oldPlayer.getUUID());
        if (oldEntries != null && !oldEntries.isEmpty()) {
            Map<String, CodexEntry> newEntries = getOrCreateMap(newPlayer);
            newEntries.putAll(oldEntries);
        }
    }

    // ===== AUTO-UNLOCK FROM GAMEPLAY EVENTS =====

    /** First encounter with a high-Threat entity → Bestiary entry. */
    @SubscribeEvent
    public static void onThreatAssigned(ThreatEvents.Assigned event) {
        if (!(event.getEntity() instanceof Player)) {
            // This fires for entities being assigned Threat. We'd need player context.
            // Reserved for when a player detects the threat — see ThreatEvents.Detected.
        }
    }

    /** Encounter started → record in Bestiary and Chronicle. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        // Unlock for all participants
        for (UUID pid : event.getContext().getParticipantIds()) {
            // We need the actual Player object. The manager stores by UUID.
            // Entries are unlocked via CodexAPI which requires a Player reference.
            // This is a framework-level hook — actual unlocking is done by
            // gameplay systems calling CodexAPI.unlock().
        }
    }

    /** Encounter victory → progress Bestiary/Boss/Chronicle entries. */
    @SubscribeEvent
    public static void onEncounterEnded(EncounterEvents.Ended event) {
        if (!event.isVictory()) return;
        String entityType = event.getContext().getEncounterType().toString();
        ThreatTier tier = event.getContext().getThreatTier();

        // Generate auto-entry IDs based on the encounter
        String bestiaryId = "bestiary." + entityType.replace(':', '.');
        String chronicleId = "chronicle.encounter_victory." + entityType.replace(':', '.');

        Duality.LOGGER.debug("Codex auto-unlock candidates: {} tier={}", bestiaryId, tier);
        // Actual unlocking requires a Player reference and is done through CodexAPI.
        // This hook exists so future gameplay systems can call:
        //   CodexAPI.progress(player, bestiaryId, "encounter_victory");
    }

    /** Overwhelming presence first experienced → World entry. */
    @SubscribeEvent
    public static void onPresenceCreated(PresenceEvents.Created event) {
        if (event.getContext().getLevel().ordinal() < 3) return; // OVERWHELMING only
        Duality.LOGGER.debug("Codex: overwhelming presence detected — world entry candidate");
    }

    /** World event started → Chronicle entry. */
    @SubscribeEvent
    public static void onWorldEventStarted(WorldEventEvents.Started event) {
        Duality.LOGGER.debug("Codex: world event started type={} — chronicle entry candidate",
                event.getContext().getEventType());
    }

    /** World event ended → progress Chronicle entry. */
    @SubscribeEvent
    public static void onWorldEventEnded(WorldEventEvents.Ended event) {
        Duality.LOGGER.debug("Codex: world event ended type={} finalState={}",
                event.getContext().getEventType(), event.getFinalState());
    }

    /** Track kill counts for Bestiary progression. */
    @SubscribeEvent
    public static void onEntityKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        String entityKey = event.getEntity().getType().getDescriptionId();
        String bestiaryId = "bestiary." + entityKey.replace(':', '.');

        CodexDiscoveryState current = getState(player, bestiaryId);
        if (current == CodexDiscoveryState.LEGENDARY) return;

        // Progress based on current state — actual kill count thresholds
        // are game-design decisions made by content, not the framework.
        Duality.LOGGER.debug("Codex: kill tracked entity={} currentState={}", entityKey, current);
    }

    // ===== REACTION AUTO-DISCOVERY & PAIR RESONANCE BRIDGE =====

    private static String reactionCorrelationKey(UUID targetUuid, ResourceLocation reactionId) {
        return targetUuid + "|" + reactionId;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onReactionPre(ReactionEvents.ReactionPreEvent event) {
        if (event.getEntity() == null || event.getReaction() == null || event.getContext() == null) return;
        ReactionContext ctx = event.getContext();
        UUID authorId = null;
        if (ctx.source() != null && ctx.source().entityId() != null) {
            authorId = ctx.source().entityId();
        } else if (ctx.existingAffliction().getSource() != null && ctx.existingAffliction().getSource().entityId() != null) {
            authorId = ctx.existingAffliction().getSource().entityId();
        }
        String key = reactionCorrelationKey(event.getEntity().getUUID(), event.getReaction().getId());
        if (authorId != null) {
            PENDING_REACTION_AUTHORS.put(key, authorId);
        } else {
            PENDING_REACTION_AUTHORS.remove(key);
        }
    }

    @SubscribeEvent
    public static void onReactionTriggered(ReactionEvents.ReactionTriggeredEvent event) {
        if (event.getEntity() == null || event.getReaction() == null) return;
        if (!(event.getEntity().level() instanceof ServerLevel serverLevel)) return;

        ResourceLocation reactionId = event.getReaction().getId();
        String key = reactionCorrelationKey(event.getEntity().getUUID(), reactionId);
        UUID authorId = PENDING_REACTION_AUTHORS.remove(key);
        if (authorId == null) return;

        ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(authorId);
        if (player == null) return;

        String entryId = "duality:reaction_" + reactionId.getPath();
        CodexEntry newlyUnlocked = unlock(player, entryId, CodexDiscoveryState.DISCOVERED,
                "reaction:" + reactionId.getPath(), null, null);

        if (newlyUnlocked != null) {
            CodexMemoryData codexMemory = CodexMemoryData.get(serverLevel);
            if (!codexMemory.getEntryState(entryId).isDiscovered()) {
                codexMemory.discoverEntry(entryId, CodexCategory.REACTIONS, serverLevel.getGameTime());
            }
            CompoundTag syncTag = new CompoundTag();
            syncTag.put("WorldMemory", WorldMemoryData.get(serverLevel).save(new CompoundTag()));
            syncTag.put("EnemyMemory", EnemyMemoryData.get(serverLevel).save(new CompoundTag()));
            syncTag.put("CodexMemory", codexMemory.save(new CompoundTag()));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CSyncWorldMemoryPacket(syncTag));

            long now = System.currentTimeMillis();
            Long last = LAST_REACTION_TOAST.get(player.getUUID());
            if (last == null || now - last >= REACTION_TOAST_COOLDOWN_MS) {
                LAST_REACTION_TOAST.put(player.getUUID(), now);
                CodexRegistry.Definition def = CodexRegistry.get(entryId);
                String title = def != null && def.getTitleKey() != null ? def.getTitleKey() : reactionId.getPath();
                ModNetwork.sendNotification(player, "REACTION DISCOVERED", title, 0x66EEFF);
            }
            MasteryTracker.evaluateReactionAlchemist(player);
        }

        ResonanceBonuses.onPlayerReactionTriggered(player, reactionId);
    }

    @SubscribeEvent
    public static void onReactionFinished(ReactionEvents.ReactionFinishedEvent event) {
        if (event.getEntity() == null || event.getReaction() == null) return;
        PENDING_REACTION_AUTHORS.remove(
                reactionCorrelationKey(event.getEntity().getUUID(), event.getReaction().getId()));
    }

    // ===== CLEANUP =====

    /** Clear all in-memory state on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        playerProgress.clear();
        PENDING_REACTION_AUTHORS.clear();
        LAST_REACTION_TOAST.clear();
        Duality.LOGGER.debug("Codex: all player progress cleared on server stop");
    }
}
