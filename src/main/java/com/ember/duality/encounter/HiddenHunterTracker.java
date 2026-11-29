package com.ember.duality.encounter;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.elite.EliteEvents;
import com.ember.duality.elite.EliteManager;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.elite.EliteRegistry;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityApplier;
import com.ember.duality.mob.rarity.MobRarityManager;
import com.ember.duality.presence.PresenceAPI;
import com.ember.duality.progression.ProgressionManager;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The hidden hunters' ambush driver — the only code that manifests Lucen the Dawnblade and Vesper
 * the Duskbow (tasks/plan.md C1).
 *
 * <p><strong>What this class is allowed to touch.</strong> The card's rule is that the encounter,
 * elite, presence and codex frameworks are consumed, never modified. Everything here therefore
 * goes through their public surfaces: {@link EncounterAPI} for the lifecycle, {@code EliteManager}
 * attach (the WardenDepths champion-promotion pattern), {@link PresenceAPI#createEntityPresence}
 * for the Pillar-4 announce, {@link CodexAPI} for the first-sight/first-kill unlocks. The one
 * direct call is {@code EncounterManager.activate} — the activation step has no API-surface
 * wrapper (startBossEncounter hides it behind the boss type, which is not this encounter's type),
 * and this class lives in the encounter package precisely so that reach is within the framework's
 * own lane rather than across it.
 *
 * <p><strong>State.</strong> One ambush is live at a time, server-wide (the never-both invariant,
 * {@link HiddenHunterRules#neverBoth}): {@link #activeAmbush} holds at most one entry, and the
 * manifest path refuses to run while it is non-empty. The record is cleared when the framework
 * ends the encounter (victory here on the hunter's death, abort on the quarry's death or a
 * dimension change), when the quarry escapes far enough that the hunter's chunk unloads, or when
 * the hunter is removed without dying. An escaped or abandoned hunter is <em>not</em> recalled —
 * persistenceRequired means it stays in the world as a rare wandering elite, findable but never
 * spawn-table-fresh.
 *
 * <p><strong>Identifying a dead hunter.</strong> {@code EliteManager.onEntityDeath} fires
 * {@code EliteDefeated} and then <em>detaches</em> — on {@code LivingDeathEvent}, which runs
 * before {@code LivingDropsEvent}. By drop time the elite tags are gone, so the drop handler
 * cannot ask {@code EliteManager}. The manifest therefore stamps
 * {@link #TAG_HUNTER} (the elite id) into the entity's persistent data, which survives death
 * until the entity is discarded — the same lifetime the drop list needs.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class HiddenHunterTracker {

    /**
     * Player persistent-data stamp of the game time of their last ambush (0 = never). Public for
     * the in-server verification suites, which read the stamp the same way the tracker does.
     */
    public static final String TAG_LAST_AMBUSH = "duality_hunter_ambush_tick";

    /**
     * Entity persistent-data marker written at manifest: the hunter's elite id. Public for the
     * in-server verification suites, which identify the manifested hunter by this stamp.
     */
    public static final String TAG_HUNTER = "duality_hidden_hunter";

    /** One live ambush, server-wide. Keyed by the quarry's player UUID. */
    private record Manifest(UUID playerId, UUID hunterEntityId, UUID encounterId,
                            ResourceLocation eliteId, ServerLevel level) {}

    private static final Map<UUID, Manifest> activeAmbush = new ConcurrentHashMap<>();

    /** Resolved entity types, lazily, from the profiles' target-mob strings. */
    private static final Map<String, EntityType<?>> typeCache = new ConcurrentHashMap<>();

    private HiddenHunterTracker() {}

    // ===== AMBUSH CHECK =====

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;
        if (level.getGameTime() % HiddenHunterRules.CHECK_INTERVAL_TICKS != 0) return;

        validateActiveAmbush(level);
        if (!activeAmbush.isEmpty()) return; // never-both: one hunter stalks at a time

        int minSpacing = DualityConfig.hunterMinSpacingTicks.get();
        double chance = DualityConfig.hunterAmbushChance.get();
        double depthY = DualityConfig.hunterAmbushDepthY.get();
        long now = level.getGameTime();

        for (Player p : level.players()) {
            if (!(p instanceof ServerPlayer player)) continue;
            // The gate (C1): no ambush before the player's first Legendary-band kill. Everything
            // else is pacing; this one is the card's promise about hour-2 players never meeting
            // the hunters.
            if (!HiddenHunterRules.isGateOpen(
                    ProgressionManager.hasMilestone(player, HiddenHunterRules.GATE_MILESTONE))) continue;
            if (!HiddenHunterRules.isExplorationConditionMet(level.isNight(), player.getY(), depthY)) continue;
            if (!HiddenHunterRules.isSpacingRespected(
                    player.getPersistentData().getLong(TAG_LAST_AMBUSH), now, minSpacing)) continue;
            if (EncounterAPI.isInEncounter(player)) continue; // free, not mid-boss, mid-room, mid-ambush
            if (!HiddenHunterRules.passesAmbushRoll(player.getRandom().nextDouble(), chance)) continue;

            manifest(player, level);
            return; // one ambush per window, server-wide
        }
    }

    /**
     * Retire ambush records whose encounter is over. The framework itself ends encounters on
     * dimension change and server stop; this adds the two ends it cannot see — the quarry dying
     * (a dead player is not "in" a fight the hunters won) and the hunter being removed without a
     * death (a command, or the quarry escaping far enough that its chunk unloads). Offline
     * quarries keep their record: the encounter and the hunter are both still out there, and the
     * relog lands back inside them.
     */
    private static void validateActiveAmbush(ServerLevel level) {
        for (Manifest m : List.copyOf(activeAmbush.values())) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(m.playerId());
            if (player == null) continue; // offline — the ambush resumes when they return
            if (player.isDeadOrDying()) {
                EncounterAPI.abort(m.encounterId(), "The quarry fell");
                activeAmbush.remove(m.playerId());
                continue;
            }
            // The record is live only while the quarry's current encounter IS the ambush. Any other
            // answer — no encounter (it ended: victory here on the hunter's death, or a framework
            // abort), or a different one (a boss fight begun after the ambush ended) — means the
            // ambush is over and the record is residue.
            EncounterContext ctx = EncounterAPI.getEncounterContext(player);
            if (ctx == null || !ctx.getEncounterId().equals(m.encounterId())) {
                activeAmbush.remove(m.playerId());
                continue;
            }
            if (m.level().getEntity(m.hunterEntityId()) == null) {
                EncounterAPI.abort(m.encounterId(), "The hunter is gone");
                activeAmbush.remove(m.playerId());
            }
        }
    }

    // ===== MANIFEST =====

    private static void manifest(ServerPlayer player, ServerLevel level) {
        RandomSource random = player.getRandom();
        boolean lucenActive = isStalking(new ResourceLocation(HiddenHunterRules.LUCEN_ID));
        boolean vesperActive = isStalking(new ResourceLocation(HiddenHunterRules.VESPER_ID));
        String hunterId = HiddenHunterRules.pickHunter(random.nextDouble(), lucenActive, vesperActive);
        EliteProfile profile = EliteRegistry.get(new ResourceLocation(hunterId));
        if (profile == null) {
            Duality.LOGGER.warn("Hidden hunters: profile '{}' is not registered — ambush skipped", hunterId);
            return;
        }

        EntityType<?> type = resolveType(profile.getTargetMobType());
        if (type == null) {
            Duality.LOGGER.warn("Hidden hunters: entity type '{}' is not registered — ambush skipped",
                    profile.getTargetMobType());
            return;
        }

        BlockPos spot = spawnSpot(level, player, random);
        if (!(type.create(level) instanceof Mob mob)) return;

        float yaw = (float) Math.toDegrees(Math.atan2(player.getX() - spot.getX(), player.getZ() - spot.getZ()));
        mob.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, yaw, 0.0F);
        mob.setPersistenceRequired();
        // Deliberate spawn, deliberately bare of spawn events: the WardenDepthsSpawner pattern.
        // finalizeSpawn would route through MobSpawnEvent.FinalizeSpawn, whose subscribers are for
        // naturally-spawned mobs — the rarity roll (already decided here), the elemental affix
        // roll (a random element would dilute an authored hunter's read), the threat assignment
        // (the join event below does that for pre-tagged mobs). The weapon is the identity, so it
        // is placed by hand: Lucen's axe, Vesper's crossbow.
        boolean lucen = hunterId.equals(HiddenHunterRules.LUCEN_ID);
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(lucen ? Items.IRON_AXE : Items.CROSSBOW));

        // Rarity before the join event: onEntityJoin re-applies visuals, fires the Threat
        // Framework's Assigned event, and — for Lucen's LEGENDARY band — plays the Pillar-4
        // "elite mobs announce their presence" line to everyone in notify range.
        MobRarity rarity = profile.getThreatTier().getBackingRarity();
        if (rarity != null) {
            MobRarityManager.setRarity(mob, rarity);
            MobRarityApplier.apply(mob, rarity);
        }

        // The hunter marker — read at drop time, after EliteManager.onEntityDeath has detached.
        mob.getPersistentData().putString(TAG_HUNTER, hunterId);

        if (!level.addFreshEntity(mob)) return;

        // Elite after the join event, the WardenDepths champion-promotion order: attach applies
        // the profile's stat modifiers on top of the rarity multipliers and announces the spawn
        // on the framework's own event.
        EliteManager.attach(mob, profile);
        MinecraftForge.EVENT_BUS.post(new EliteEvents.EliteSpawned(mob, profile));
        if (player.isAlive()) {
            mob.setTarget(player);
        }

        UUID encounterId = EncounterAPI.startEncounter(EncounterContext.builder()
                .encounterType(new ResourceLocation(HiddenHunterRules.ENCOUNTER_TYPE))
                .threatTier(profile.getThreatTier())
                .origin(mob.blockPosition())
                .dimension(level.dimension().location())
                .startTime(level.getGameTime())
                .addParticipant(player.getUUID())
                .addEntity(mob.getUUID())
                .build());
        EncounterManager.activate(encounterId);

        // Pillar 4: the presence system announces the hunter's manifestation.
        PresenceAPI.createEntityPresence(mob);

        // The quarry's own line — themed, not the generic band announce (which Lucen already
        // receives from the rarity join above).
        player.displayClientMessage(Component.translatable(lucen
                        ? "duality.hunter.lucen.manifest" : "duality.hunter.vesper.manifest")
                .withStyle(lucen ? ChatFormatting.GOLD : ChatFormatting.DARK_PURPLE), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                lucen ? SoundEvents.BELL_RESONATE : SoundEvents.CROSSBOW_LOADING_MIDDLE,
                SoundSource.HOSTILE, 0.8f, lucen ? 0.9f : 0.6f);

        // First sight: the bestiary entry exists the moment the hunter does.
        CodexAPI.unlock(player, profile.getCodexEntryId(), CodexDiscoveryState.DISCOVERED,
                "hidden_hunter_manifest", profile.getThreatTier(), encounterId);

        // Spacing starts at the ambush, not the kill — a lost duel must not chain into a second
        // ambush while the player is still recovering.
        player.getPersistentData().putLong(TAG_LAST_AMBUSH, level.getGameTime());

        activeAmbush.put(player.getUUID(),
                new Manifest(player.getUUID(), mob.getUUID(), encounterId, profile.getEliteId(), level));
        Duality.LOGGER.info("Hidden hunters: {} manifested near {} ({})",
                profile.getDisplayName(), player.getName().getString(), hunterId);
    }

    /**
     * The manifest spot: on the spawn ring around the quarry, on open ground if the ambush caught
     * them on the surface, on the quarry's own layer if it caught them underground. A blocked
     * column (the ring can land inside rock) is walked upward before giving up, so a cave ambush
     * never buries the hunter.
     */
    private static BlockPos spawnSpot(ServerLevel level, ServerPlayer player, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2;
        int radius = HiddenHunterRules.ringRadius(random.nextDouble(),
                HiddenHunterRules.SPAWN_RING_MIN_BLOCKS, HiddenHunterRules.SPAWN_RING_MAX_BLOCKS);
        HiddenHunterRules.RingOffset off = HiddenHunterRules.ringOffset(angle, radius);
        int bx = Mth.floor(player.getX() + off.x());
        int bz = Mth.floor(player.getZ() + off.z());

        boolean underground = player.getY() < DualityConfig.hunterAmbushDepthY.get();
        BlockPos base = underground
                ? new BlockPos(bx, player.blockPosition().getY(), bz)
                : level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(bx, 0, bz));

        for (int up = 0; up < 6; up++) {
            BlockPos at = base.above(up);
            if (canStand(level, at)) return at;
        }
        // Nowhere open in the column — take the ground above the ring column rather than the
        // quarry's own position, so a failed cave spot never becomes a teleport-adjacent ambush.
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(bx, 0, bz));
    }

    /** The house "somewhere something can stand" check (WardenDepthsPlacement.isOpen, compact). */
    private static boolean canStand(ServerLevel level, BlockPos pos) {
        BlockState floor = level.getBlockState(pos.below());
        if (!floor.isFaceSturdy(level, pos.below(), Direction.UP)) return false;
        return level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir();
    }

    private static boolean isStalking(ResourceLocation eliteId) {
        for (Manifest m : activeAmbush.values()) {
            if (m.eliteId().equals(eliteId)) return true;
        }
        return false;
    }

    private static EntityType<?> resolveType(String targetMobType) {
        return typeCache.computeIfAbsent(targetMobType, id ->
                ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(id)));
    }

    // ===== THE HUNT'S END =====

    /** The hunter died — the ambush ends in victory for the framework's ledger. */
    @SubscribeEvent
    public static void onEliteDefeated(EliteEvents.EliteDefeated event) {
        String hunterId = event.getEntity().getPersistentData().getString(TAG_HUNTER);
        if (!hunterId.equals(HiddenHunterRules.LUCEN_ID) && !hunterId.equals(HiddenHunterRules.VESPER_ID)) return;

        for (Manifest m : List.copyOf(activeAmbush.values())) {
            if (!m.eliteId().toString().equals(hunterId)) continue;
            EncounterAPI.endVictory(m.encounterId());
            activeAmbush.remove(m.playerId());
            Duality.LOGGER.info("Hidden hunters: {} defeated by the quarry — encounter won",
                    event.getProfile().getDisplayName());
        }
    }

    /**
     * The signature material, appended the MobRarityLoot way — onto the drop list the game is
     * about to spawn, so keepInventory and pickup handling all still apply. Player-kill gated for
     * the same reason MobRarityLoot is: the material is the reward for winning the duel, not a
     * by-product of the hunter walking into lava. The kill also takes the bestiary entry to
     * MASTERED — first sight unlocked it at the manifest, the kill completes it.
     */
    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        String hunterId = event.getEntity().getPersistentData().getString(TAG_HUNTER);
        if (hunterId.isEmpty()) return;

        boolean lucen = hunterId.equals(HiddenHunterRules.LUCEN_ID);
        boolean vesper = hunterId.equals(HiddenHunterRules.VESPER_ID);
        if (!lucen && !vesper) return;

        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        RegistryObject<Item> material = lucen ? ModItems.DAWNBLADE_SIGIL : ModItems.DUSK_FLETCHING;
        int count = 1 + (event.getLootingLevel() >= 3 ? 1 : 0); // Looting III earns the second
        addDrop(event, event.getEntity(), new ItemStack(material.get(), count));

        EliteProfile profile = EliteRegistry.get(new ResourceLocation(hunterId));
        if (profile != null) {
            CodexAPI.unlock(player, profile.getCodexEntryId(), CodexDiscoveryState.MASTERED,
                    "hidden_hunter_defeated", profile.getThreatTier(), null);
        }
    }

    /**
     * Append a stack to the drop list rather than spawning it directly. This is
     * {@code MobRarityLoot.addDrop} verbatim — re-implemented rather than shared because that
     * method is private and MobRarityLoot is a framework class this card may not modify.
     */
    private static void addDrop(LivingDropsEvent event, net.minecraft.world.entity.LivingEntity entity,
                                ItemStack stack) {
        ItemEntity drop = new ItemEntity(entity.level(),
                entity.getX(), entity.getY() + 0.5, entity.getZ(), stack);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }
}
