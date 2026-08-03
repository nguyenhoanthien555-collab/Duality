package com.ember.duality.worldevent;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Public API for the World Event Framework.
 *
 * All other systems interact with world events through this interface.
 * Never access WorldEventManager directly.
 *
 * === USAGE ===
 * WorldEventContext ctx = WorldEventContext.builder()
 *     .eventType(new ResourceLocation("duality", "blood_moon"))
 *     .threatTier(ThreatTier.LEGENDARY)
 *     .dimension(player.level().dimension().location())
 *     .center(player.blockPosition())
 *     .radius(80.0)
 *     .startTime(System.currentTimeMillis())
 *     .build();
 * UUID eventId = WorldEventAPI.createEvent(ctx);
 * WorldEventAPI.startEvent(eventId);
 *
 * if (WorldEventAPI.isEventActive(eventId)) { ... }
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 08_WORLD_EVENTS.md §4 — Global Events
 */
public final class WorldEventAPI {

    private WorldEventAPI() {}

    // ===== CREATE =====

    /**
     * Register a new world event. Returns the event ID.
     * The event starts in PREPARING state.
     * Fires WorldEventEvents.Created.
     */
    public static UUID createEvent(WorldEventContext context) {
        return WorldEventManager.create(context);
    }

    // ===== LIFECYCLE =====

    /** Transition a PREPARING event to ACTIVE. Fires Started + StateChanged. */
    public static void startEvent(UUID eventId) {
        WorldEventManager.start(eventId);
    }

    /** Begin the ending sequence for an ACTIVE event. Fires StateChanged. */
    public static void beginEndingEvent(UUID eventId) {
        WorldEventManager.beginEnding(eventId);
    }

    /** Complete an event normally (FINISHED). Fires StateChanged + Ended. */
    public static void finishEvent(UUID eventId) {
        WorldEventManager.finish(eventId);
    }

    /** Abort an event externally (FAILED). Fires StateChanged + Ended. */
    public static void abortEvent(UUID eventId, String reason) {
        WorldEventManager.abort(eventId, reason);
    }

    // ===== QUERIES =====

    /** Returns true if the event is in a non-terminal active state. */
    public static boolean isEventActive(UUID eventId) {
        WorldEventManager.ActiveWorldEvent awe = WorldEventManager.events.get(eventId);
        return awe != null && !awe.state.isTerminal();
    }

    /** Returns all currently active (non-terminal) events. */
    public static List<WorldEventContext> getActiveEvents() {
        return WorldEventManager.events.values().stream()
                .filter(awe -> !awe.state.isTerminal())
                .map(awe -> awe.context)
                .toList();
    }

    /** Returns all active events in a specific dimension. */
    public static List<WorldEventContext> getActiveEventsIn(ResourceLocation dimension) {
        return WorldEventManager.events.values().stream()
                .filter(awe -> !awe.state.isTerminal())
                .map(awe -> awe.context)
                .filter(ctx -> ctx.getDimension().equals(dimension))
                .toList();
    }

    /** Returns all events (including terminal, until cleanup). */
    public static List<WorldEventContext> getAllEvents() {
        return WorldEventManager.events.values().stream()
                .map(awe -> awe.context)
                .toList();
    }

    /** Get the context for a specific event, or null. */
    public static WorldEventContext getEventContext(UUID eventId) {
        WorldEventManager.ActiveWorldEvent awe = WorldEventManager.events.get(eventId);
        return awe != null ? awe.context : null;
    }

    /** Get the current state of an event, or INACTIVE if not found. */
    public static WorldEventState getEventState(UUID eventId) {
        WorldEventManager.ActiveWorldEvent awe = WorldEventManager.events.get(eventId);
        return awe != null ? awe.state : WorldEventState.INACTIVE;
    }

    /** Returns true if any event of the given type is currently active. */
    public static boolean isEventTypeActive(ResourceLocation eventType) {
        return WorldEventManager.events.values().stream()
                .filter(awe -> !awe.state.isTerminal())
                .anyMatch(awe -> awe.context.getEventType().equals(eventType));
    }
}
