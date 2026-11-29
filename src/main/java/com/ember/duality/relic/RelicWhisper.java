package com.ember.duality.relic;

import com.ember.duality.balance.BalanceStateEvents;
import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.relic.voice.VoiceManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

import static com.ember.duality.relic.DialogueDB.Trigger.*;

/**
 * Event-driven dialogue trigger layer for the Duality Relic.
 *
 * Responsibilities:
 * - Detect gameplay events (death, kill, boss, explore, etc.)
 * - Delegate voice requests to VoiceManager
 *
 * Does NOT handle: priority, cooldown, queue, playback, subtitles.
 * All of that is managed by the voice framework (VoiceManager + VoiceRegistry).
 *
 * === TO ADD NEW DIALOGUE TRIGGERS ===
 * 1. Add a Trigger value in DialogueDB.Trigger
 * 2. Add dialogue lines in DialogueDB
 * 3. Register VoiceEvent in VoiceRegistry
 * 4. Call VoiceManager.request() from the appropriate event handler below
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class RelicWhisper {

    private static final long AFK_THRESHOLD = 3600;
    private static final long SESSION_THRESHOLD = 72000;
    private static final int KILL_STREAK_THRESHOLD = 10;
    private static final long KILL_STREAK_WINDOW = 200;

    private static final Map<UUID, Long> lastAfkCheck = new HashMap<>();
    private static final Map<UUID, Long> lastExplorationWhisper = new HashMap<>();
    private static final Map<UUID, Long> sessionStart = new HashMap<>();
    private static final Map<UUID, Integer> killStreakCount = new HashMap<>();
    private static final Map<UUID, Long> lastKillTime = new HashMap<>();
    private static final Set<UUID> seenSunrise = new HashSet<>();
    private static final Set<UUID> seenThunderstorm = new HashSet<>();
    private static final Set<UUID> seenNether = new HashSet<>();
    private static final Set<UUID> seenEnd = new HashSet<>();
    private static final Set<UUID> seenPerfectBalance = new HashSet<>();
    private static final Map<UUID, Integer> affinityMilestone = new HashMap<>();
    private static final Set<UUID> seenBossEncounter = new HashSet<>();
    private static final Map<UUID, Long> equipTime = new HashMap<>();
    private static final Map<UUID, DialogueDB.Trigger> pendingDeath = new HashMap<>();
    private static final Map<UUID, Long> lastExtremeWhisperTick = new HashMap<>();
    private static final Map<UUID, Integer> extremeWhisperCount = new HashMap<>();
    private static final Map<UUID, Integer> lastBalanceValue = new HashMap<>();

    // ===== TICK =====
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            long now = player.level().getGameTime();
            UUID pid = player.getUUID();
            sessionStart.putIfAbsent(pid, now);

            // Let VoiceManager process queue
            VoiceManager.tick(player);

            // Delayed equip follow-up (100 ticks = 5 seconds after equip)
            Long eqTime = equipTime.get(pid);
            if (eqTime != null && now - eqTime >= 100) {
                equipTime.remove(pid);
                VoiceManager.request(player, FIRST_EQUIP_DELAYED);
            }

            // AFK
            lastAfkCheck.putIfAbsent(pid, now);
            boolean moving = Math.abs(player.getX() - player.xOld) > 0.05
                    || Math.abs(player.getZ() - player.zOld) > 0.05;
            if (moving) lastAfkCheck.put(pid, now);
            if (now - lastAfkCheck.get(pid) == AFK_THRESHOLD) req(player, PLAYER_AFK);

            // Long session
            long sessionLen = now - sessionStart.getOrDefault(pid, now);
            if (sessionLen > 0 && sessionLen % SESSION_THRESHOLD < 20) req(player, LONG_SESSION);

            // Exploration
            long lastExpl = lastExplorationWhisper.getOrDefault(pid, now - 12000);
            if (now - lastExpl > 9000 && player.getRandom().nextFloat() < 0.003f) {
                lastExplorationWhisper.put(pid, now);
                req(player, EXPLORATION);
            }

            // Environment
            if (!seenSunrise.contains(pid) && player.level().isDay()
                    && player.level().getDayTime() % 24000 < 100 && player.level().getDayTime() > 100) {
                seenSunrise.add(pid); req(player, SUNRISE_FIRST);
            }
            if (!seenThunderstorm.contains(pid) && player.level().isThundering()) {
                seenThunderstorm.add(pid); req(player, THUNDERSTORM_FIRST);
            }

            // Kill streak decay
            Long lkt = lastKillTime.get(pid);
            if (lkt != null && now - lkt > KILL_STREAK_WINDOW) killStreakCount.put(pid, 0);

            // Affinity
            int aff = calcAffinity(data);
            int old = affinityMilestone.getOrDefault(pid, 0);
            if (aff >= 100 && old < 100) { affinityMilestone.put(pid, 100); req(player, AFFINITY_100); }
            else if (aff >= 75 && old < 75) { affinityMilestone.put(pid, 75); req(player, AFFINITY_75); }
            else if (aff >= 50 && old < 50) { affinityMilestone.put(pid, 50); req(player, AFFINITY_50); }
            else if (aff >= 25 && old < 25) { affinityMilestone.put(pid, 25); req(player, AFFINITY_25); }

            // Balance State-Aware Transition & Progressive Sustained Extreme Silence
            int currentBal = data.getBalance();
            Integer prevBal = lastBalanceValue.get(pid);

            if (prevBal != null) {
                boolean wasExtreme = Math.abs(prevBal) >= 90;
                boolean isExtremeNow = Math.abs(currentBal) >= 90;

                // Recovery check: player moving back toward center from extreme
                if (wasExtreme && !isExtremeNow && Math.abs(currentBal) < 70) {
                    req(player, BALANCE_RECOVERY);
                    extremeWhisperCount.put(pid, 0);
                }

                // Equilibrium check: balance returned to 0 neutral
                if (prevBal != 0 && currentBal == 0) {
                    req(player, BALANCE_EQUILIBRIUM);
                }

                // Progressive silence for sustained extreme state
                if (isExtremeNow) {
                    long lastWhisper = lastExtremeWhisperTick.getOrDefault(pid, now);
                    int count = extremeWhisperCount.getOrDefault(pid, 0);

                    // Required silence duration increases with each repeated reminder (60s -> 120s)
                    long requiredSilenceTicks = count <= 1 ? 1200L : 2400L;

                    if (now - lastWhisper >= requiredSilenceTicks) {
                        lastExtremeWhisperTick.put(pid, now);
                        extremeWhisperCount.put(pid, count + 1);
                        req(player, BALANCE_EXTREME_SUSTAINED);
                    }
                } else {
                    extremeWhisperCount.put(pid, 0);
                }
            }

            lastBalanceValue.put(pid, currentBal);
        });
    }

    // ===== RESPAWN =====
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            DialogueDB.Trigger t = pendingDeath.remove(player.getUUID());
            if (t != null) VoiceManager.request(player, t);
        });
    }

    // ===== DIMENSION =====
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            UUID pid = player.getUUID();
            String dim = player.level().dimension().location().toString();
            if (dim.contains("nether") && !seenNether.contains(pid)) { seenNether.add(pid); req(player, ENTER_NETHER); }
            else if (dim.contains("end") && !seenEnd.contains(pid)) { seenEnd.add(pid); req(player, ENTER_END); }
            else if (dim.contains("overworld") && (seenNether.contains(pid) || seenEnd.contains(pid))) req(player, DIMENSION_RETURN);
        });
    }

    // ===== DEATH =====
    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            int deaths = data.getRelicDeathCount() + 1;
            data.setRelicDeathCount(deaths);
            DialogueDB.Trigger t = null;
            if (deaths == 1) t = PLAYER_DEATH_FIRST;
            else if (deaths == 2) t = PLAYER_DEATH_SECOND;
            else if (deaths == 3) t = PLAYER_DEATH_THIRD;
            else if (deaths % 10 == 0) t = PLAYER_DEATH_MANY;
            if (t != null) pendingDeath.put(player.getUUID(), t);
        });
    }

    // ===== KILL =====
    @SubscribeEvent
    public static void onPlayerKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity target = event.getEntity();
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            UUID pid = player.getUUID();
            long now = player.level().getGameTime();
            int kills = data.getRelicTotalKills() + 1;
            data.setRelicTotalKills(kills);

            if (kills == 1) req(player, FIRST_KILL);

            Long lkt = lastKillTime.get(pid);
            if (lkt != null && now - lkt < KILL_STREAK_WINDOW) {
                int streak = killStreakCount.merge(pid, 1, Integer::sum);
                if (streak == KILL_STREAK_THRESHOLD) req(player, KILL_STREAK);
            } else { killStreakCount.put(pid, 1); }
            lastKillTime.put(pid, now);

            if (kills > 0 && kills % 100 == 0) req(player, COMBO_LARGE);

            if (isBoss(target)) {
                seenBossEncounter.remove(pid);
                int bk = data.getRelicBossKills() + 1;
                data.setRelicBossKills(bk);
                float hpPct = player.getHealth() / player.getMaxHealth();
                if (bk == 1) req(player, hpPct > 0.7f ? FIRST_BOSS_KILL_EASY : FIRST_BOSS_KILL_HARD);
                else if (hpPct > 0.7f) req(player, BOSS_KILL_EASY);
                else if (hpPct > 0.3f) req(player, BOSS_KILL_HARD);
                else req(player, BOSS_KILL_EXTREME);
            }
            if (kills % 500 == 0) req(player, IMPROVEMENT);
        });
    }

    // ===== ATTACK =====
    @SubscribeEvent
    public static void onPlayerAttack(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity target = event.getEntity();
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped() || !isBoss(target)) return;
            UUID pid = player.getUUID();
            if (seenBossEncounter.contains(pid)) return;
            seenBossEncounter.add(pid);
            req(player, isDangerousBoss(target) ? BOSS_ENCOUNTER_DANGEROUS : BOSS_ENCOUNTER);
        });
    }

    // ===== HURT =====
    @SubscribeEvent
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            if (player.getHealth() / player.getMaxHealth() < 0.25f && player.getRandom().nextFloat() < 0.1f)
                req(player, LOW_HEALTH);
        });
    }

    // ===== PUBLIC HOOKS (called from other systems) =====

    public static void onFirstEquip(ServerPlayer player) {
        VoiceManager.request(player, FIRST_EQUIP);
        equipTime.put(player.getUUID(), player.level().getGameTime());
    }

    public static void onPerfectBalanceFirst(ServerPlayer player) {
        UUID pid = player.getUUID();
        if (!seenPerfectBalance.contains(pid)) { seenPerfectBalance.add(pid); req(player, PERFECT_BALANCE_FIRST); }
        else req(player, PERFECT_BALANCE_REPEAT);
    }

    public static void onBalanceBreak(ServerPlayer player) { req(player, BALANCE_BREAK); }
    public static void onOverload(ServerPlayer player, boolean isLight) {
        lastExtremeWhisperTick.put(player.getUUID(), player.level().getGameTime());
        req(player, isLight ? OVERLOAD_LIGHT : OVERLOAD_DARK);
    }
    /** Equinox Slash trigger — event-driven. */
    @SubscribeEvent
    public static void onEquinoxSlashEvent(BalanceStateEvents.EquinoxSlash event) { req(event.getPlayer(), EQUINOX_SLASH); }
    /** Balance Break trigger — event-driven. */
    @SubscribeEvent
    public static void onBalanceBreakEvent(BalanceStateEvents.BalanceBreak event) { req(event.getPlayer(), BALANCE_BREAK); }
    /** Overload trigger — event-driven. */
    @SubscribeEvent
    public static void onOverloadEvent(BalanceStateEvents.Overload event) {
        boolean isLight = "LIGHT_OVERLOAD".equals(event.getZone());
        onOverload(event.getPlayer(), isLight);
    }
    /** Perfect Balance first time — event-driven. */
    @SubscribeEvent
    public static void onPerfectBalanceFirstEvent(BalanceStateEvents.PerfectBalanceFirst event) {
        onPerfectBalanceFirst(event.getPlayer());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID pid = event.getEntity().getUUID();
        lastAfkCheck.remove(pid);
        lastExplorationWhisper.remove(pid);
        sessionStart.remove(pid);
        killStreakCount.remove(pid);
        lastKillTime.remove(pid);
        seenSunrise.remove(pid);
        seenThunderstorm.remove(pid);
        seenNether.remove(pid);
        seenEnd.remove(pid);
        seenPerfectBalance.remove(pid);
        affinityMilestone.remove(pid);
        seenBossEncounter.remove(pid);
        equipTime.remove(pid);
        pendingDeath.remove(pid);
        lastExtremeWhisperTick.remove(pid);
        extremeWhisperCount.remove(pid);
        lastBalanceValue.remove(pid);
    }

    // ===== INTERNAL =====
    private static void req(ServerPlayer player, DialogueDB.Trigger t) { VoiceManager.request(player, t); }

    /**
     * The boss definition the voice lane speaks of — shared with the memory layer (C2,
     * {@code RelicMemoryWhisper}) so the revelations land on exactly the kills the victory
     * commentary already names. One authority, no drift.
     */
    public static boolean isBoss(LivingEntity e) { return e instanceof EnderDragon || e instanceof WitherBoss || e instanceof Warden; }
    private static boolean isDangerousBoss(LivingEntity e) { return e instanceof EnderDragon || e instanceof Warden; }

    /**
     * The bond formula — shared with the memory layer (C2, {@code RelicMemoryWhisper}): the
     * memory thresholds 40/60/80 must read the same bond the 25/50/75/100 milestones do. One
     * authority, no drift.
     */
    public static int calcAffinity(com.ember.duality.capability.PlayerDualityData data) {
        int s = 0;
        s += Math.min(data.getRelicTotalKills() * 2, 30);
        s += Math.min(data.getRelicBossKills() * 15, 30);
        s += Math.min(data.getRelicPerfectCount() * 5, 20);
        s += Math.min(data.getRelicBreakCount() * 10, 20);
        return Math.min(100, s);
    }
}
