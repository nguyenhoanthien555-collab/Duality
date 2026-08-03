package com.ember.duality.combatfeel;

/**
 * Priority levels for combat feel effects.
 *
 * Higher priority effects override lower priority ones on the same
 * sensory channel. For example, a KILL_IMPACT hit-stop (CRITICAL)
 * will interrupt a standard HIT_STOP (NORMAL).
 *
 * EXECUTION priority is reserved for cinematic moments — it
 * suppresses all other combat feel effects for its duration.
 */
public enum CombatFeelPriority {

    /** Ambient — background weapon trails, light hit sparks. Suppressed by all above. */
    LOW(0),

    /** Standard — hit-stop on normal attacks, spark on hits. */
    NORMAL(1),

    /** Strong — combo finishers, perfect dodges, heavy impacts. */
    HIGH(2),

    /** Maximum — kill impacts, boss finishers. Overrides NORMAL and below. */
    CRITICAL(3),

    /** Cinematic — execution sequences. Suppresses all other combat feel. */
    EXECUTION(4);

    private final int level;

    CombatFeelPriority(int level) {
        this.level = level;
    }

    public int getLevel() { return level; }

    public boolean isAtLeast(CombatFeelPriority other) {
        return this.level >= other.level;
    }

    public boolean isHigherThan(CombatFeelPriority other) {
        return this.level > other.level;
    }

    /** Returns true if this priority should override the given priority. */
    public boolean overrides(CombatFeelPriority other) {
        return this.level > other.level;
    }
}
