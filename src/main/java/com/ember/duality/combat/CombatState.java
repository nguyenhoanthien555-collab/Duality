package com.ember.duality.combat;

/**
 * Lifecycle states for the Combat Intelligence pipeline.
 *
 * The AI cycles through these states each tick during an encounter:
 * OBSERVE → EVALUATE → DECIDE → EXECUTE → (repeat or RECOVER).
 *
 * IDLE: No encounter active.
 * RECOVERING: Post-execution cooldown before next evaluation cycle.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 07_ADAPTIVE_BOSS_AI.md §3 — The Observing Boss
 */
public enum CombatState {

    /** No combat AI active. Default state. */
    IDLE,

    /** Gathering observations about the current situation. */
    OBSERVING,

    /** Evaluating observations against the combat profile. */
    EVALUATING,

    /** Generating and scoring possible decisions. */
    DECIDING,

    /** The chosen decision has been published. Awaiting execution. */
    EXECUTING,

    /** Post-decision cooldown. Cooling down before next cycle. */
    RECOVERING;

    public boolean isActive() {
        return this != IDLE;
    }

    public boolean isProcessing() {
        return this == OBSERVING || this == EVALUATING || this == DECIDING;
    }

    public boolean canTransitionTo(CombatState next) {
        return switch (this) {
            case IDLE -> next == OBSERVING || next == IDLE;
            case OBSERVING -> next == EVALUATING || next == IDLE;
            case EVALUATING -> next == DECIDING || next == IDLE;
            case DECIDING -> next == EXECUTING || next == IDLE;
            case EXECUTING -> next == RECOVERING || next == IDLE;
            case RECOVERING -> next == OBSERVING || next == IDLE;
        };
    }
}
