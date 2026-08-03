package com.ember.duality.encounter;

import com.ember.duality.Duality;
import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for encounter lifecycle management.
 *
 * Responsibilities:
 * - Starting encounters (PREPARING → ACTIVE)
 * - Ending encounters (→ VICTORY / FAILURE / ABORTED)
 * - Cleaning up terminated encounters
 * - Firing EncounterEvents on state transitions
 *
 * Does NOT handle: combat logic, AI, loot, dialogue, music, particles.
 * Those subscribe to EncounterEvents.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 05_ENCOUNTER_FRAMEWORK.md §3 — Encounter Lifecycle
 * 01_CORE_FRAMEWORK.md §6 — Data Ownership
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EncounterManager {

    /** All active encounters keyed by encounter ID. */
    static final Map<UUID, ActiveEncounter> active = new ConcurrentHashMap<>();

    /** Player UUID → encounter they're currently in. */
    static final Map<UUID, UUID> playerEncounter = new ConcurrentHashMap<>();

    private EncounterManager() {}

    // ===== LIFECYCLE =====

    /**
     * Start a new encounter. Fires EncounterEvents.Started.
     * Returns the encounter ID for future reference.
     */
    public static UUID start(EncounterContext context) {
        UUID id = context.getEncounterId();
        ActiveEncounter ae = new ActiveEncounter(context, EncounterState.PREPARING);
        active.put(id, ae);

        for (UUID pid : context.getParticipantIds()) {
            playerEncounter.put(pid, id);
        }

        MinecraftForge.EVENT_BUS.post(new EncounterEvents.Started(context));
        Duality.LOGGER.debug("Encounter started: {} type={} threat={}",
                id, context.getEncounterType(), context.getThreatTier());
        return id;
    }

    /** Transition an encounter to ACTIVE state. Fires StateChanged. */
    public static void activate(UUID encounterId) {
        ActiveEncounter ae = active.get(encounterId);
        if (ae == null) return;
        EncounterState old = ae.state;
        ae.state = EncounterState.ACTIVE;
        MinecraftForge.EVENT_BUS.post(
                new EncounterEvents.StateChanged(ae.context, old, EncounterState.ACTIVE));
    }

    /** End an encounter in VICTORY. Fires StateChanged + Ended. */
    public static void victory(UUID encounterId) {
        terminate(encounterId, EncounterState.VICTORY);
    }

    /** End an encounter in FAILURE. Fires StateChanged + Ended. */
    public static void failure(UUID encounterId) {
        terminate(encounterId, EncounterState.FAILURE);
    }

    /** Abort an encounter externally. Fires Aborted + Ended. */
    public static void abort(UUID encounterId, String reason) {
        ActiveEncounter ae = active.get(encounterId);
        if (ae == null) return;
        MinecraftForge.EVENT_BUS.post(new EncounterEvents.Aborted(ae.context, reason));
        terminate(encounterId, EncounterState.ABORTED);
    }

    private static void terminate(UUID encounterId, EncounterState terminalState) {
        ActiveEncounter ae = active.remove(encounterId);
        if (ae == null) return;

        EncounterState old = ae.state;
        ae.state = terminalState;

        for (UUID pid : ae.context.getParticipantIds()) {
            playerEncounter.remove(pid);
        }

        MinecraftForge.EVENT_BUS.post(
                new EncounterEvents.StateChanged(ae.context, old, terminalState));
        MinecraftForge.EVENT_BUS.post(
                new EncounterEvents.Ended(ae.context, terminalState));

        Duality.LOGGER.debug("Encounter ended: {} state={}", encounterId, terminalState);
    }

    // ===== AUTO-CLEANUP EVENT HANDLERS =====

    /** Detect boss deaths and auto-complete encounters. */
    @SubscribeEvent
    public static void onEntityDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!ThreatAPI.isPredefined(entity)) return;

        // Find encounter containing this entity
        UUID entityId = entity.getUUID();
        for (Map.Entry<UUID, ActiveEncounter> entry : active.entrySet()) {
            if (entry.getValue().context.getEntityIds().contains(entityId)
                    && entry.getValue().state == EncounterState.ACTIVE) {
                victory(entry.getKey());
                return;
            }
        }
    }

    /** Detect player dimension change and abort their encounters. */
    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        UUID pid = event.getEntity().getUUID();
        UUID encounterId = playerEncounter.get(pid);
        if (encounterId != null) {
            abort(encounterId, "Player changed dimension");
        }
    }

    /** Clean up all encounters on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        for (UUID id : new ArrayList<>(active.keySet())) {
            abort(id, "Server stopping");
        }
        active.clear();
        playerEncounter.clear();
    }

    /** Tick handler for encounter cleanup and timeout detection. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        // Future: timeout detection for stalled encounters
    }

    // ===== INNER TYPE =====

    static class ActiveEncounter {
        final EncounterContext context;
        EncounterState state;

        ActiveEncounter(EncounterContext context, EncounterState state) {
            this.context = context;
            this.state = state;
        }
    }
}
