package com.ember.duality.combat;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Combat Intelligence Framework.
 *
 * Other systems subscribe to these events to react to AI decisions
 * without polling. Fired on the Forge EVENT_BUS.
 *
 * The framework generates and publishes decisions. Bosses and other
 * consumers execute them — the framework never executes gameplay.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 07_ADAPTIVE_BOSS_AI.md §5 — Counterplay
 */
public final class CombatEvents {

    private CombatEvents() {}

    /** Fired when a new observation snapshot is created. */
    public static class ObservationCreated extends Event {
        private final CombatObservation observation;
        private final CombatMemory memory;
        public ObservationCreated(CombatObservation obs, CombatMemory mem) {
            this.observation = obs;
            this.memory = mem;
        }
        public CombatObservation getObservation() { return observation; }
        public CombatMemory getMemory() { return memory; }
    }

    /** Fired when a set of candidate decisions has been generated and scored. */
    public static class DecisionGenerated extends Event {
        private final CombatObservation observation;
        private final CombatProfile profile;
        private final CombatDecision decision;
        private final int totalCandidates;
        public DecisionGenerated(CombatObservation obs, CombatProfile profile,
                                  CombatDecision decision, int totalCandidates) {
            this.observation = obs;
            this.profile = profile;
            this.decision = decision;
            this.totalCandidates = totalCandidates;
        }
        public CombatObservation getObservation() { return observation; }
        public CombatProfile getProfile() { return profile; }
        public CombatDecision getDecision() { return decision; }
        public int getTotalCandidates() { return totalCandidates; }
    }

    /** Fired when the chosen decision is published for execution. */
    public static class DecisionChosen extends Event {
        private final CombatDecision decision;
        private final CombatProfile profile;
        public DecisionChosen(CombatDecision decision, CombatProfile profile) {
            this.decision = decision;
            this.profile = profile;
        }
        public CombatDecision getDecision() { return decision; }
        public CombatProfile getProfile() { return profile; }
    }

    /** Fired on every AI state transition. */
    public static class StateChanged extends Event {
        private final CombatState oldState;
        private final CombatState newState;
        private final CombatProfile profile;
        public StateChanged(CombatState oldS, CombatState newS, CombatProfile profile) {
            this.oldState = oldS;
            this.newState = newS;
            this.profile = profile;
        }
        public CombatState getOldState() { return oldState; }
        public CombatState getNewState() { return newState; }
        public CombatProfile getProfile() { return profile; }
    }
}
