package com.ember.duality.presence;

import com.ember.duality.Duality;
import com.ember.duality.encounter.EncounterAPI;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for presence lifecycle management.
 *
 * Presence is created when:
 * - A ThreatEvents.Assigned fires for an Epic+ entity
 * - An EncounterEvents.Started fires
 *
 * Presence is ended when:
 * - The source entity dies
 * - The encounter ends
 * - The server stops
 *
 * Does NOT handle: fog, music, particles, or any visual/sensory output.
 * Those systems subscribe to PresenceEvents.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 04_THREAT_FRAMEWORK.md §7 — Presence Framework
 * 08_WORLD_EVENTS.md §3 — World Reactivity
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class PresenceManager {

    /** All active presences keyed by presence ID. */
    static final Map<UUID, PresenceContext> active = new ConcurrentHashMap<>();

    /** Entity UUID → its presence ID. */
    static final Map<UUID, UUID> entityPresence = new ConcurrentHashMap<>();

    /** Encounter ID → its presence ID. */
    static final Map<UUID, UUID> encounterPresence = new ConcurrentHashMap<>();

    private PresenceManager() {}

    // ===== LIFECYCLE =====

    /** Register a presence. Fires PresenceEvents.Created. Returns presence ID. */
    public static UUID create(PresenceContext context) {
        UUID id = context.getPresenceId();
        active.put(id, context);

        if (context.getSourceEntityId() != null) {
            entityPresence.put(context.getSourceEntityId(), id);
        }
        if (context.getEncounterId() != null) {
            encounterPresence.put(context.getEncounterId(), id);
        }

        MinecraftForge.EVENT_BUS.post(new PresenceEvents.Created(context));
        Duality.LOGGER.debug("Presence created: {} level={} threat={}",
                id, context.getLevel(), context.getThreatTier());
        return id;
    }

    /** End a presence. Fires PresenceEvents.Ended. */
    public static void end(UUID presenceId) {
        PresenceContext ctx = active.remove(presenceId);
        if (ctx == null) return;

        if (ctx.getSourceEntityId() != null) {
            entityPresence.remove(ctx.getSourceEntityId());
        }
        if (ctx.getEncounterId() != null) {
            encounterPresence.remove(ctx.getEncounterId());
        }

        MinecraftForge.EVENT_BUS.post(new PresenceEvents.Ended(ctx));
        Duality.LOGGER.debug("Presence ended: {}", presenceId);
    }

    // ===== AUTO-CREATION FROM THREAT EVENTS =====

    /** When a high-Threat entity spawns, automatically create presence. */
    @SubscribeEvent
    public static void onThreatAssigned(ThreatEvents.Assigned event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity.level() instanceof net.minecraft.server.level.ServerLevel)) return;
        if (entityPresence.containsKey(entity.getUUID())) return;

        PresenceLevel level = PresenceLevel.fromThreatTier(event.getThreatTier());
        if (level == PresenceLevel.CALM) return; // Common/Uncommon don't create presence

        PresenceContext ctx = PresenceContext.builder()
                .level(level)
                .threatTier(event.getThreatTier())
                .sourceEntity(entity)
                .origin(entity.blockPosition())
                .dimension(entity.level().dimension().location())
                .radius(radiusForLevel(level))
                .createdAt(entity.level().getGameTime())
                .build();
        create(ctx);
    }

    // ===== AUTO-CREATION FROM ENCOUNTER EVENTS =====

    /** When an encounter starts, create presence from encounter context. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        PresenceLevel level = PresenceLevel.fromThreatTier(event.getContext().getThreatTier());
        if (level == PresenceLevel.CALM) return;

        PresenceContext ctx = PresenceContext.builder()
                .level(level)
                .threatTier(event.getContext().getThreatTier())
                .encounterId(event.getContext().getEncounterId())
                .origin(event.getContext().getOrigin())
                .dimension(event.getContext().getDimension())
                .radius(radiusForLevel(level))
                .createdAt(event.getContext().getStartTime())
                .build();
        create(ctx);
    }

    /** When an encounter ends, end its presence. */
    @SubscribeEvent
    public static void onEncounterEnded(EncounterEvents.Ended event) {
        UUID presenceId = encounterPresence.get(event.getContext().getEncounterId());
        if (presenceId != null) {
            end(presenceId);
        }
    }

    // ===== AUTO-CLEANUP =====

    /** When the source entity dies, end its presence. */
    @SubscribeEvent
    public static void onEntityDeath(LivingDeathEvent event) {
        UUID presenceId = entityPresence.get(event.getEntity().getUUID());
        if (presenceId != null) {
            end(presenceId);
        }
    }

    /**
     * End an entity-sourced presence when its source leaves the level without dying.
     *
     * <p>Sprint 36: {@link #onEntityDeath} was the only entity-driven teardown, so a presence
     * created by {@link #onThreatAssigned} survived every non-death exit — despawn on distance,
     * {@code /kill}, or chunk unload. The context stayed in {@link #active} and
     * {@link #entityPresence} for the rest of the server's uptime, and because presence drives
     * ambience and Combat Intelligence weighting, the world kept reacting to a mob that was no
     * longer there.
     *
     * <p>Same defect class as the elite runtime-state leak fixed in {@code EliteManager}, and
     * resolved the same way. Routing through {@link #end} rather than removing directly keeps the
     * {@code PresenceEvents.Ended} contract intact for subscribers.
     */
    @SubscribeEvent
    public static void onEntityLeaveLevel(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        UUID presenceId = entityPresence.get(event.getEntity().getUUID());
        if (presenceId != null) {
            end(presenceId);
        }
    }

    /** Clean up all presences on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        for (UUID id : new ArrayList<>(active.keySet())) {
            end(id);
        }
    }

    // ===== HELPERS =====

    private static double radiusForLevel(PresenceLevel level) {
        return switch (level) {
            case UNEASY -> 12.0;
            case DANGER -> 20.0;
            case OVERWHELMING -> 48.0;
            default -> 0.0;
        };
    }
}
