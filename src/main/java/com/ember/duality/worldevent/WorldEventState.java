package com.ember.duality.worldevent;

/**
 * Technical lifecycle states for world events.
 *
 * A world event is a significant, coordinated occurrence that affects
 * an entire dimension or region — driven by Presence, Encounter, or
 * Threat triggers rather than hardcoded boss scripts.
 */
public enum WorldEventState {

    /** Not active. Default state. */
    INACTIVE,

    /** Event conditions are being validated. */
    PREPARING,

    /** Event is running. Systems are responding. */
    ACTIVE,

    /** Event is concluding. Cleanup in progress. */
    ENDING,

    /** Event completed normally. */
    FINISHED,

    /** Event was cancelled externally (server stop, admin command). */
    FAILED;

    public boolean isTerminal() {
        return this == FINISHED || this == FAILED;
    }

    public boolean isActive() {
        return this == PREPARING || this == ACTIVE || this == ENDING;
    }
}
