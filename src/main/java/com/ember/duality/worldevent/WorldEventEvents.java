package com.ember.duality.worldevent;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the World Event Framework.
 *
 * Other systems subscribe to these events to react to world event
 * lifecycle transitions without polling. Fired on the Forge EVENT_BUS.
 *
 * Every state transition fires an event — nothing happens silently.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 08_WORLD_EVENTS.md §4 — Global Events
 */
public final class WorldEventEvents {

    private WorldEventEvents() {}

    /** Fired when a world event is created and registered with the manager. */
    public static class Created extends Event {
        private final WorldEventContext context;
        public Created(WorldEventContext ctx) { this.context = ctx; }
        public WorldEventContext getContext() { return context; }
    }

    /** Fired when a world event transitions to ACTIVE (begins affecting the world). */
    public static class Started extends Event {
        private final WorldEventContext context;
        public Started(WorldEventContext ctx) { this.context = ctx; }
        public WorldEventContext getContext() { return context; }
    }

    /** Fired when a world event reaches a terminal state (FINISHED or FAILED). */
    public static class Ended extends Event {
        private final WorldEventContext context;
        private final WorldEventState finalState;
        public Ended(WorldEventContext ctx, WorldEventState state) {
            this.context = ctx;
            this.finalState = state;
        }
        public WorldEventContext getContext() { return context; }
        public WorldEventState getFinalState() { return finalState; }
        public boolean isFinished() { return finalState == WorldEventState.FINISHED; }
    }

    /** Fired on every state transition so listeners can react granularly. */
    public static class StateChanged extends Event {
        private final WorldEventContext context;
        private final WorldEventState oldState;
        private final WorldEventState newState;
        public StateChanged(WorldEventContext ctx, WorldEventState oldState, WorldEventState newState) {
            this.context = ctx;
            this.oldState = oldState;
            this.newState = newState;
        }
        public WorldEventContext getContext() { return context; }
        public WorldEventState getOldState() { return oldState; }
        public WorldEventState getNewState() { return newState; }
    }
}
