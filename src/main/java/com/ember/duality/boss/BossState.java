package com.ember.duality.boss;

/**
 * Boss lifecycle states.
 *
 * Represents where a boss is in its existence — from spawning into
 * the world through engagement, potential enragement, defeat, and
 * eventual despawn.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 05_ENCOUNTER_FRAMEWORK.md §3 — Encounter Lifecycle
 * 09_THE_ARBITER.md §5 — Encounter Structure
 */
public enum BossState {

    /** Boss is spawning into the world. Visuals loading, arena forming. */
    SPAWNING,

    /** Boss exists but is not in combat. Roaming or stationary. */
    IDLE,

    /** Boss is in active combat with at least one player. */
    ENGAGED,

    /** Boss is transitioning between phases. Cannot be damaged. Brief. */
    TRANSITION,

    /** Boss has entered its most aggressive state. */
    ENRAGED,

    /** Boss has been defeated. Death animation playing. Loot pending. */
    DEFEATED,

    /** Boss is despawning from the world. Cleanup in progress. */
    DESPAWNING;

    /** Returns true if the boss is currently alive and potentially dangerous. */
    public boolean isActive() {
        return this == SPAWNING || this == IDLE || this == ENGAGED
                || this == TRANSITION || this == ENRAGED;
    }

    /** Returns true if the boss is engaged in combat. */
    public boolean isInCombat() {
        return this == ENGAGED || this == ENRAGED;
    }

    /** Returns true if the boss is in a terminal state. */
    public boolean isTerminal() {
        return this == DEFEATED || this == DESPAWNING;
    }

    /** Returns true if the boss can be damaged. */
    public boolean isDamageable() {
        return this == ENGAGED || this == ENRAGED;
    }
}
