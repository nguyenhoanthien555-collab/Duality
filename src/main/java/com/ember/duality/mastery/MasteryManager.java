package com.ember.duality.mastery;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexRegistry;
import com.ember.duality.network.ModNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for Mastery state: which curated challenges a player has earned.
 *
 * <p>This follows the {@code CodexManager} pattern exactly, because the audit found the Codex
 * already runs two parallel state systems — level-scoped {@code CodexMemoryData} (drives the
 * screen) and player-scoped {@code CodexManager} (the API surface) — and the brief's §0 forbids
 * adding a third. Mastery is player-scoped and server-authoritative:
 *
 * <ul>
 *   <li>state lives in player persistent NBT ({@code DualityMastery}), saved on logout, loaded on
 *       login, copied on clone — the same lifecycle CodexManager uses;</li>
 *   <li>every unlock goes through one transition ({@link #earn}), which fires one
 *       {@link MasteryEvents.Earned} event, unlocks the entry's Codex discoveries, and sends one
 *       throttled toast — no per-tick scanning anywhere;</li>
 *   <li>progress is evaluated by the systems that already run (pickup, kill, craft events calling
 *       the {@code MasteryTracker} checks), never by a poller.</li>
 * </ul>
 *
 * <p>Owns: earned-state per player. Does not own: the catalog ({@link MasteryCatalog}), the UI
 * (the Codex MASTERY tab), or any reward granting beyond Codex discovery unlocks.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class MasteryManager {

    /** Player UUID → set of earned Mastery entry ids (as "duality:path"). */
    static final Map<UUID, Set<String>> earned = new ConcurrentHashMap<>();

    private static final String NBT_KEY = "DualityMastery";
    private static final String NBT_ENTRIES = "entries";

    /** One toast per two seconds per player — the LivingWorldGameplayHandler convention. */
    private static final long NOTIFICATION_COOLDOWN_MS = 2000;
    private static final Map<UUID, Long> LAST_TOAST = new ConcurrentHashMap<>();

    private MasteryManager() {}

    // ===== THE ONE TRANSITION =====

    /**
     * Earn a Mastery entry for a player. Idempotent: a second call is a no-op, so callers never
     * need to check state first.
     *
     * @return the entry, or null if it was already earned or does not exist
     */
    public static MasteryCatalog.MasteryEntry earn(Player player, String entryPath) {
        MasteryCatalog.MasteryEntry entry = MasteryCatalog.byPath(entryPath);
        if (entry == null) {
            Duality.LOGGER.warn("Mastery: unknown entry '{}' ignored", entryPath);
            return null;
        }
        Set<String> playerEarned =
                earned.computeIfAbsent(player.getUUID(), k -> ConcurrentHashMap.newKeySet());
        if (!playerEarned.add(entry.id().toString())) {
            return null; // already earned — the idempotence that makes event-driven callers safe
        }

        // Register the Codex MASTERY definition so the tab can render it. register() overwrites
        // by design; the catalog's declaration is the authority for what the entry says.
        CodexRegistry.register(CodexRegistry.Definition.builder()
                .entryId(entry.id().toString())
                .category(CodexCategory.MASTERY)
                .titleKey(entry.title())
                .descriptionKey(entry.description())
                .build());

        // Reward: Codex discoveries the entry grants (never power).
        for (String discoveryId : entry.rewardDiscoveryIds()) {
            if (CodexRegistry.isRegistered(discoveryId)) {
                CodexAPI.unlock(player, discoveryId,
                        com.ember.duality.codex.CodexDiscoveryState.DISCOVERED,
                        "mastery:" + entry.id().getPath(), null);
            }
        }

        MinecraftForge.EVENT_BUS.post(new MasteryEvents.Earned(player, entry));
        Duality.LOGGER.debug("Mastery earned: {} for player {}",
                entryPath, player.getName().getString());

        // Throttled toast, server-side rate limit — same convention as
        // LivingWorldGameplayHandler.sendRateLimitedNotification.
        if (player instanceof ServerPlayer serverPlayer) {
            long now = System.currentTimeMillis();
            Long last = LAST_TOAST.get(serverPlayer.getUUID());
            if (last == null || now - last >= NOTIFICATION_COOLDOWN_MS) {
                LAST_TOAST.put(serverPlayer.getUUID(), now);
                ModNetwork.sendNotification(serverPlayer, "MASTERY ACHIEVED",
                        entry.rewardTitle(), 0xAA66FF);
            }
        }
        return entry;
    }

    // ===== QUERIES =====

    public static boolean hasEarned(Player player, String entryPath) {
        Set<String> playerEarned = earned.get(player.getUUID());
        MasteryCatalog.MasteryEntry entry = MasteryCatalog.byPath(entryPath);
        return entry != null && playerEarned != null
                && playerEarned.contains(entry.id().toString());
    }

    public static int earnedCount(Player player) {
        Set<String> playerEarned = earned.get(player.getUUID());
        return playerEarned == null ? 0 : playerEarned.size();
    }

    /** The earned subset of the catalog, in catalog declaration order. */
    public static java.util.List<MasteryCatalog.MasteryEntry> earnedEntries(Player player) {
        Set<String> playerEarned = earned.get(player.getUUID());
        if (playerEarned == null) return java.util.List.of();
        return MasteryCatalog.all().stream()
                .filter(e -> playerEarned.contains(e.id().toString()))
                .toList();
    }

    // ===== PERSISTENCE (the CodexManager lifecycle, verbatim in shape) =====

    public static CompoundTag save(Player player) {
        CompoundTag root = new CompoundTag();
        Set<String> playerEarned = earned.get(player.getUUID());
        if (playerEarned == null || playerEarned.isEmpty()) return root;

        ListTag list = new ListTag();
        for (String id : playerEarned.stream().sorted().toList()) {
            list.add(StringTag.valueOf(id));
        }
        root.put(NBT_ENTRIES, list);
        return root;
    }

    public static void load(Player player, CompoundTag root) {
        if (root == null || !root.contains(NBT_ENTRIES)) return;
        Set<String> playerEarned =
                earned.computeIfAbsent(player.getUUID(), k -> ConcurrentHashMap.newKeySet());
        playerEarned.clear();
        ListTag list = root.getList(NBT_ENTRIES, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            String id = list.getString(i);
            // Only ids the catalog still knows are kept: an entry removed from the curated
            // catalog is retired, not a ghost the tab renders forever.
            if (MasteryCatalog.all().stream().anyMatch(e -> e.id().toString().equals(id))) {
                playerEarned.add(id);
            }
        }
        Duality.LOGGER.debug("Mastery loaded for {}: {} entries",
                player.getName().getString(), playerEarned.size());
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        CompoundTag data = save(player);
        if (!data.isEmpty()) {
            player.getPersistentData().put(NBT_KEY, data);
        }
        LAST_TOAST.remove(player.getUUID()); // the rate-limit leak fix, same as Sprint 36
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        load(player, player.getPersistentData().getCompound(NBT_KEY));
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        Player oldPlayer = event.getOriginal();
        Player newPlayer = event.getEntity();
        Set<String> oldEarned = earned.get(oldPlayer.getUUID());
        if (oldEarned != null && !oldEarned.isEmpty()) {
            earned.computeIfAbsent(newPlayer.getUUID(), k -> ConcurrentHashMap.newKeySet())
                    .addAll(oldEarned);
        }
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        earned.clear();
        LAST_TOAST.clear();
        Duality.LOGGER.debug("Mastery: all player state cleared on server stop");
    }

    /** Test hook: reset in-memory state. Not called by any runtime path. */
    static void resetForTests() {
        earned.clear();
        LAST_TOAST.clear();
    }
}
