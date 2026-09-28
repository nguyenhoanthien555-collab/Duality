package com.ember.duality.relic.memory;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.relic.DialogueDB;
import com.ember.duality.relic.RelicWhisper;
import com.ember.duality.relic.voice.VoiceManager;
import com.ember.duality.worldmemory.WorldMemoryData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * C2's firing layer for the Relic's memory revelations — what {@code HiddenHunterTracker} is to
 * {@code HiddenHunterRules}: every decision lives in {@link RelicMemoryRules} (headless-tested);
 * this class only detects the authored moments and feeds the rules.
 *
 * <p>The moments, per doc 03 §7/§8/§10.2: the affinity thresholds 40/60/80 (the wielder's bond —
 * per-session, exactly like the framework's own milestone brackets) and the world's firsts (the
 * RELIC's memory, world-persistent via {@code WorldMemoryData}: the first Nether visit by a
 * wielder, the first boss victory of each caliber). A beat becomes <em>pending</em> the moment it
 * is earned and is spoken only when the rules allow — never mid-combat, never before the login
 * grace, never within the memory spacing. The mark advances only when a beat actually fires, so
 * a revelation deferred by a fight is a revelation delayed, never lost.
 *
 * <p>The worldmemory events record only when their line is actually spoken, so a beat that never
 * finds a quiet moment is still owed — by the next visit, or the next kill of that band.
 *
 * <p>Nothing here is gameplay: no stat, no reward, no chronicle entry — a voice line and the
 * bookkeeping that keeps it rare.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class RelicMemoryWhisper {

    /**
     * A revelation waiting for a quiet moment. {@code momentEventId} is set for the
     * world-persistent beats (recorded on fire); {@code affinityThreshold} for the bond beats
     * (the mark advances on fire).
     */
    private record PendingBeat(DialogueDB.Trigger trigger, String momentEventId, int affinityThreshold) {}

    private static final Map<UUID, Long> sessionStart = new HashMap<>();
    private static final Map<UUID, Integer> memoryMark = new HashMap<>();
    private static final Map<UUID, Long> lastMemoryBeatAt = new HashMap<>();
    private static final Map<UUID, PendingBeat> pending = new HashMap<>();

    // ===== TICK: the bond thresholds and the Nether moment =====
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            long now = player.level().getGameTime();
            UUID pid = player.getUUID();
            sessionStart.putIfAbsent(pid, now);
            boolean inNether = player.level().dimension().location().toString().contains("the_nether");

            // A place-memory only speaks in its place: leaving the Nether with the beat still
            // pending returns it to the world's memory (the event stays unrecorded, so the next
            // visit re-earns it) rather than speaking of fire and ash under an Overworld sky.
            PendingBeat held = pending.get(pid);
            if (held != null && RelicMemoryRules.NETHER_EVENT_ID.equals(held.momentEventId()) && !inNether) {
                pending.remove(pid);
                held = null;
            }

            // The bond: the highest threshold crossed but not yet spoken. The mark advances only
            // on fire, so while a beat waits, deeper crossings stay owed rather than skipped.
            int crossed = RelicMemoryRules.crossedThreshold(
                    RelicWhisper.calcAffinity(data), memoryMark.getOrDefault(pid, 0));
            if (crossed > 0 && held == null) {
                pending.put(pid, new PendingBeat(RelicMemoryRules.triggerForThreshold(crossed), null, crossed));
            }

            // The world's first Nether visit by a wielder — checked every tick in the Nether, so
            // a visit that begins mid-fight still earns its beat on the quiet after.
            if (held == null && inNether
                    && !WorldMemoryData.get(player.serverLevel()).hasEventOccurred(RelicMemoryRules.NETHER_EVENT_ID)) {
                pending.put(pid, new PendingBeat(
                        DialogueDB.Trigger.RELIC_MEMORY_NETHER, RelicMemoryRules.NETHER_EVENT_ID, 0));
            }

            fireIfTheMomentIsQuiet(player, pid, now);
        });
    }

    // ===== BOSS VICTORY: the world's first of each caliber =====
    @SubscribeEvent
    public static void onBossVictory(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity victim = event.getEntity();
        if (!RelicWhisper.isBoss(victim)) return;
        player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            UUID pid = player.getUUID();
            if (pending.containsKey(pid)) return;
            // The band mirrors RelicWhisper's own kill lane: the same health floors that decide
            // EASY/HARD/EXTREME victory commentary decide which memory this kill can owe.
            float hpPct = player.getHealth() / player.getMaxHealth();
            String eventId = RelicMemoryRules.bossMomentEventId(hpPct);
            if (WorldMemoryData.get(player.serverLevel()).hasEventOccurred(eventId)) return;
            pending.put(pid, new PendingBeat(RelicMemoryRules.bossMomentTrigger(hpPct), eventId, 0));
        });
    }

    // ===== LOGOUT =====
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID pid = event.getEntity().getUUID();
        sessionStart.remove(pid);
        memoryMark.remove(pid);
        pending.remove(pid);
        // lastMemoryBeatAt is deliberately kept: it is keyed on game time, so it survives
        // relogin coherently, and clearing it would let a player reset the memory spacing by
        // relogging — the same reasoning as VoiceManager's logout contract.
    }

    // ===== SERVER STOP =====
    /**
     * Wipe everything, including the spacing stamp kept across logout. The stamp is absolute game time and
     * this static map outlives the world in single-player's shared JVM; a stamp carried into a different
     * world loaded after quit-to-title reads as "spacing not elapsed" until the new world's clock passes it,
     * suppressing the first revelation for up to the full stale interval. Server stop is not a relog (you
     * cannot rejoin the same world without it), so this fixes the cross-world silence without touching the
     * relogin contract {@code RelicMemoryWiringTest} pins — mirrors {@code VoiceManager.onServerStop}.
     */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        sessionStart.clear();
        memoryMark.clear();
        lastMemoryBeatAt.clear();
        pending.clear();
    }

    // ===== INTERNAL =====
    private static void fireIfTheMomentIsQuiet(ServerPlayer player, UUID pid, long now) {
        PendingBeat beat = pending.get(pid);
        if (beat == null) return;

        // In combat while either side of the last exchange is still recent — the boss the player
        // just felled counts; walking away for five seconds does not.
        boolean inCombat = RelicMemoryRules.isInCombat(
                player.getLastHurtByMob() != null ? player.getLastHurtByMobTimestamp() : RelicMemoryRules.NEVER_HURT,
                player.getLastHurtMob() != null ? player.getLastHurtMobTimestamp() : RelicMemoryRules.NEVER_HURT,
                now);
        boolean cooldownElapsed = RelicMemoryRules.isCooldownElapsed(
                lastMemoryBeatAt.getOrDefault(pid, RelicMemoryRules.NEVER_BEAT), now,
                DualityConfig.relicMemoryCooldownTicks.get());
        if (!RelicMemoryRules.shouldFireMemoryBeat(true, inCombat, cooldownElapsed,
                RelicMemoryRules.isSessionSettled(sessionStart.get(pid), now))) return;

        // Ask the voice layer before consuming anything: a refusal — most realistically the
        // affinity milestone lane, which shares the AFFINITY category with the memory beats and
        // can fire within its cooldown window of the same crossing — used to silently eat the
        // beat here, and a revelation that dies in the cooldown is lost forever. A refused beat
        // stays pending and retries on the next quiet tick.
        if (!VoiceManager.request(player, beat.trigger())) {
            return;
        }
        pending.remove(pid);
        lastMemoryBeatAt.put(pid, now);
        if (beat.affinityThreshold() > 0) memoryMark.put(pid, beat.affinityThreshold());
        if (beat.momentEventId() != null) {
            WorldMemoryData.get(player.serverLevel()).recordEvent(beat.momentEventId());
        }
    }

    private RelicMemoryWhisper() {}
}
