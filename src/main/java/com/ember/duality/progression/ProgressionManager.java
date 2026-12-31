package com.ember.duality.progression;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossEvents;
import com.ember.duality.elite.EliteEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for player progression tracking.
 *
 * Subscribes to BossDefeated events — never directly coupled to
 * specific boss handlers. Tracks per-player boss kill counts and
 * milestone completion via player persistent NBT.
 *
 * Follows the exact persistence pattern of CodexManager:
 * in-memory ConcurrentHashMap + player.getPersistentData() on logout/login/clone.
 *
 * Milestone definitions are data-driven — checkMilestones() evaluates
 * predefined conditions. New milestones are added by extending that method
 * without changing the boss kill tracking pipeline.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ProgressionManager {

    /** Player UUID → progression data. */
    private static final Map<UUID, PlayerProgressionData> playerData = new ConcurrentHashMap<>();

    /** Predefined milestone conditions. */
    private static final Map<String, MilestoneChecker> MILESTONES = new LinkedHashMap<>();

    static {
        MILESTONES.put("first_boss_defeat", data -> data.getTotalKills() >= 1);
        MILESTONES.put("first_warden_kill", data -> data.getBossKills("duality:warden") >= 1);
        MILESTONES.put("first_wither_kill", data -> data.getBossKills("duality:wither") >= 1);
        MILESTONES.put("first_dragon_kill", data -> data.getBossKills("duality:ender_dragon") >= 1);
        MILESTONES.put("first_solariel_kill", data -> data.getBossKills("duality:dawn_seraph") >= 1);
        MILESTONES.put("first_warden_dragon_kill", data -> data.getBossKills("duality:warden_dragon") >= 1);
        // The hidden hunters' ambush gate (C1) reads this milestone: no ambush before the player's
        // first Legendary-band kill. Credit comes from onLivingDeath below — rarity kills are not
        // boss kills, so the boss-defeat pipeline never touches this counter.
        MILESTONES.put("first_legendary_kill", data -> data.getLegendaryKills() >= 1);
        MILESTONES.put("first_artifact", data -> data.getArtifactsCreated() >= 1);
        MILESTONES.put("first_relic", data -> data.getRelicsCreated() >= 1);
        MILESTONES.put("first_artifact_found", data -> data.getArtifactsDiscovered() >= 1);
        MILESTONES.put("artifact_collector", data -> data.getArtifactsDiscovered() >= 10);
        MILESTONES.put("first_relic_found", data -> data.getRelicsDiscovered() >= 1);
        MILESTONES.put("relic_collector", data -> data.getRelicsDiscovered() >= 5);
        MILESTONES.put("first_resonance", data -> data.getResonancesUnlocked() >= 1);
        MILESTONES.put("resonance_master", data -> data.getResonancesUnlocked() >= 5);
    }

    private ProgressionManager() {}

    // ===== BOSS DEFEAT INTEGRATION =====

    @SubscribeEvent
    public static void onBossDefeated(BossEvents.BossDefeated event) {
        String bossId = event.getContext().getProfile().getBossId().toString();
        Set<UUID> participants = event.getContext().getParticipants();
        creditKills(bossId, participants);
    }

    // ===== ELITE DEFEAT INTEGRATION =====

    @SubscribeEvent
    public static void onEliteDefeated(EliteEvents.EliteDefeated event) {
        String eliteId = event.getProfile().getEliteId().toString();
        // Elite kills are tracked without per-player attribution (no participant system)
        Duality.LOGGER.debug("Progression: elite {} defeated — tracked globally", eliteId);
        // Future: per-player credit when Elite encounters gain participant tracking
    }

    /**
     * Credits a boss kill directly for standalone bosses that do not route through {@link BossManager}
     * (e.g., {@code duality:dawn_seraph}). Deduplicates participant IDs cleanly.
     */
    public static void creditBossKill(String bossId, Collection<UUID> participants) {
        if (bossId == null || bossId.isBlank() || participants == null || participants.isEmpty()) {
            return;
        }
        creditKills(bossId, new LinkedHashSet<>(participants));
    }

    private static void creditKills(String id, Set<UUID> participants) {
        if (participants.isEmpty()) {
            Duality.LOGGER.debug("Progression: {} defeated — no participants to credit", id);
            return;
        }

        for (UUID pid : participants) {
            PlayerProgressionData data = playerData.computeIfAbsent(pid, k -> new PlayerProgressionData());
            data.incrementBossKill(id);
            int newCount = data.getBossKills(id);
            MinecraftForge.EVENT_BUS.post(
                    new ProgressionEvents.ProgressionUpdated(pid, data, id, newCount));
            checkMilestones(pid, data);
        }
    }

    /**
     * Credits Legendary-band rarity kills to the killer. This is the progression read the hidden
     * hunters' gate consumes (C1): a Legendary kill is the spawn ladder's own "this player is past
     * the early game" signal, independent of the designed-boss ledger. Godlike counts too — it
     * sits above Legendary, and a player with a Godlike kill has unambiguously passed the bar the
     * gate is asking about.
     *
     * <p>Eligibility mirrors {@code MobRarityEvents.onMobDeath} (Enemy + rarity-tagged + player
     * killer) rather than duplicating its soul credit — the two ledgers are separate concerns that
     * happen to read the same death. Vanilla bosses carry no rarity roll, so they cannot arrive
     * here and double-credit against {@code onBossDefeated}.
     */
    @SubscribeEvent
    public static void onLivingDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        net.minecraft.world.entity.LivingEntity living = event.getEntity();
        if (!(living instanceof net.minecraft.world.entity.monster.Enemy)) return;
        if (!(event.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        if (!com.ember.duality.mob.rarity.MobRarityManager.hasRarity(living)) return;

        com.ember.duality.mob.rarity.MobRarity rarity = com.ember.duality.mob.rarity.MobRarityManager.getRarity(living);
        if (!rarity.isAtLeast(com.ember.duality.mob.rarity.MobRarity.LEGENDARY)) return;

        PlayerProgressionData data = playerData.computeIfAbsent(player.getUUID(), k -> new PlayerProgressionData());
        data.incrementLegendaryKill();
        MinecraftForge.EVENT_BUS.post(
                new ProgressionEvents.ProgressionUpdated(player.getUUID(), data, "legendary_kill",
                        data.getLegendaryKills()));
        checkMilestones(player.getUUID(), data);
    }

    private static void checkMilestones(UUID playerId, PlayerProgressionData data) {
        for (Map.Entry<String, MilestoneChecker> entry : MILESTONES.entrySet()) {
            String milestoneId = entry.getKey();
            if (data.hasMilestone(milestoneId)) continue;
            if (entry.getValue().isMet(data)) {
                data.addMilestone(milestoneId);
                MinecraftForge.EVENT_BUS.post(
                        new ProgressionEvents.MilestoneUnlocked(playerId, data, milestoneId));
                Duality.LOGGER.info("Progression: player {} unlocked milestone '{}'",
                        playerId.toString().substring(0, 8), milestoneId);
            }
        }
    }

    // ===== QUERIES =====

    /** Get progression data for a player. Returns a default (empty) if not tracked. */
    public static PlayerProgressionData get(Player player) {
        return playerData.computeIfAbsent(player.getUUID(), k -> new PlayerProgressionData());
    }

    /** Returns true if the player has the given milestone. */
    public static boolean hasMilestone(Player player, String milestoneId) {
        PlayerProgressionData data = playerData.get(player.getUUID());
        return data != null && data.hasMilestone(milestoneId);
    }

    /** Returns the kill count for a specific boss. */
    public static int getBossKills(Player player, String bossId) {
        PlayerProgressionData data = playerData.get(player.getUUID());
        return data != null ? data.getBossKills(bossId) : 0;
    }

    // ===== PERSISTENCE =====

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        PlayerProgressionData data = playerData.get(player.getUUID());
        if (data != null) {
            player.getPersistentData().put(PlayerProgressionData.NBT_KEY, data.serialize());
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        CompoundTag persisted = player.getPersistentData().getCompound(PlayerProgressionData.NBT_KEY);
        if (!persisted.isEmpty()) {
            playerData.put(player.getUUID(), PlayerProgressionData.deserialize(persisted));
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        Player oldPlayer = event.getOriginal();
        Player newPlayer = event.getEntity();
        PlayerProgressionData oldData = playerData.get(oldPlayer.getUUID());
        if (oldData != null) {
            playerData.put(newPlayer.getUUID(), oldData);
            newPlayer.getPersistentData().put(PlayerProgressionData.NBT_KEY, oldData.serialize());
        } else {
            CompoundTag persisted = oldPlayer.getPersistentData().getCompound(PlayerProgressionData.NBT_KEY);
            if (!persisted.isEmpty()) {
                newPlayer.getPersistentData().put(PlayerProgressionData.NBT_KEY, persisted.copy());
                playerData.put(newPlayer.getUUID(), PlayerProgressionData.deserialize(persisted));
            }
        }
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        playerData.clear();
        Duality.LOGGER.debug("Progression: cleared all in-memory data on server stop");
    }

    // ===== MILESTONE CHECKER INTERFACE =====

    @FunctionalInterface
    private interface MilestoneChecker {
        boolean isMet(PlayerProgressionData data);
    }
}
