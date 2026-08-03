package com.ember.duality.combatfeel;

/**
 * Categories of combat feel effects.
 *
 * Each category represents a distinct type of sensory feedback
 * that enhances the perceived impact of combat actions. The
 * category determines which client renderer handles the effect.
 *
 * === DESIGN PHILOSOPHY ===
 * Gameplay publishes events. Combat Feel orchestrates categories.
 * Client renderers produce the actual sensory output.
 */
public enum CombatFeelCategory {

    /** Brief time dilation on heavy hits — freezes attacker and target for a few ticks. */
    HIT_STOP,

    /** Camera impulse — directional nudge on hit, heavier for crits/finishers. */
    CAMERA_IMPULSE,

    /** Hit sparks at the point of impact — weapon clash, armor strike. */
    HIT_SPARK,

    /** Weapon trail rendering during swing arcs. */
    WEAPON_TRAIL,

    /** Ground impact decals and dust — heavy slams, landing strikes. */
    GROUND_IMPACT,

    /** Enemy stagger, flinch, knockback feel — visual reaction to being hit. */
    ENEMY_REACTION,

    /** Slow-motion or particle burst on frame-perfect dodge. */
    PERFECT_DODGE,

    /** Shield ripple, spark ring, screen flash on perfect parry. */
    PERFECT_PARRY,

    /** Escalating impact on combo finishers — bigger sparks, longer hit-stop. */
    COMBO_FINISH,

    /** Finishing blow — dramatic hit-stop, camera pull, spark burst. */
    KILL_IMPACT,

    /** Heavy landing from jumps or falls — ground dust ring, camera jolt. */
    LANDING_IMPACT,

    /** Execution cinematic trigger — brief camera lock, dramatic framing. */
    EXECUTION
}
