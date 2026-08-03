package com.ember.duality.encounter;

/**
 * Technical lifecycle states for encounters.
 *
 * These are IMPLEMENTATION states, distinct from the 7-phase
 * player-experience lifecycle defined in 05_ENCOUNTER_FRAMEWORK.md.
 *
 * The player-experience phases (Presence, Preparation, Engagement,
 * Escalation, Climax, Resolution, Aftermath) are mapped onto these
 * technical states by the EncounterManager.
 */
public enum EncounterState {

    /** No encounter active. Default state. */
    INACTIVE,

    /** Encounter is being set up. Entities spawning, arena preparing. */
    PREPARING,

    /** Encounter is actively running. Combat may or may not have begun. */
    ACTIVE,

    /** Player(s) won. Cleanup in progress. */
    VICTORY,

    /** Player(s) lost. Cleanup in progress. */
    FAILURE,

    /** Encounter was cancelled externally (admin command, server shutdown). */
    ABORTED,

    /** Encounter completed; cooldown before the same encounter can trigger again. */
    COOLDOWN;

    public boolean isTerminal() {
        return this == VICTORY || this == FAILURE || this == ABORTED;
    }

    public boolean isActive() {
        return this == PREPARING || this == ACTIVE;
    }
}
