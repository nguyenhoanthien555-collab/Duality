package com.ember.duality.encounter;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Encounter Framework.
 *
 * Other systems subscribe to these events instead of polling encounter state.
 * Fired on the Forge EVENT_BUS.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 05_ENCOUNTER_FRAMEWORK.md §15 — Interaction with Other Systems
 */
public final class EncounterEvents {

    private EncounterEvents() {}

    /** Fired when an encounter enters PREPARING state. */
    public static class Started extends Event {
        private final EncounterContext context;
        public Started(EncounterContext ctx) { this.context = ctx; }
        public EncounterContext getContext() { return context; }
    }

    /** Fired when an encounter reaches a terminal state (VICTORY, FAILURE, or ABORTED). */
    public static class Ended extends Event {
        private final EncounterContext context;
        private final EncounterState finalState;
        public Ended(EncounterContext ctx, EncounterState state) {
            this.context = ctx;
            this.finalState = state;
        }
        public EncounterContext getContext() { return context; }
        public EncounterState getFinalState() { return finalState; }
        public boolean isVictory() { return finalState == EncounterState.VICTORY; }
    }

    /** Fired when encounter state transitions (PREPARING → ACTIVE, ACTIVE → VICTORY, etc.). */
    public static class StateChanged extends Event {
        private final EncounterContext context;
        private final EncounterState oldState;
        private final EncounterState newState;
        public StateChanged(EncounterContext ctx, EncounterState oldState, EncounterState newState) {
            this.context = ctx;
            this.oldState = oldState;
            this.newState = newState;
        }
        public EncounterContext getContext() { return context; }
        public EncounterState getOldState() { return oldState; }
        public EncounterState getNewState() { return newState; }
    }

    /** Fired when an encounter is aborted externally. */
    public static class Aborted extends Event {
        private final EncounterContext context;
        private final String reason;
        public Aborted(EncounterContext ctx, String reason) {
            this.context = ctx;
            this.reason = reason;
        }
        public EncounterContext getContext() { return context; }
        public String getReason() { return reason; }
    }
}
