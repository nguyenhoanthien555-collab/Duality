package com.ember.duality.vfx;

/**
 * Priority levels for visual effects.
 *
 * Higher priority effects can interrupt, replace, or visually
 * dominate lower priority effects. CRITICAL effects (Balance Break,
 * boss ultimate tells) are never suppressed.
 *
 * Mirrors SoundPriority philosophy: priority resolves conflicts
 * between competing visual demands on the same channel.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 12_VFX_GUIDELINES.md §5 — Readability Principles
 */
public enum VFXPriority {

    /** Ambient atmosphere — background particles, subtle glow. */
    LOW(0),

    /** Standard gameplay effects — attack trails, auras, indicators. */
    NORMAL(1),

    /** Important feedback — phase transitions, Presence shift. */
    HIGH(2),

    /** Never suppressed — Balance Break, boss ultimate tells. */
    CRITICAL(3);

    private final int level;

    VFXPriority(int level) {
        this.level = level;
    }

    public int getLevel() { return level; }

    public boolean isAtLeast(VFXPriority other) {
        return this.level >= other.level;
    }

    public boolean isHigherThan(VFXPriority other) {
        return this.level > other.level;
    }

    /** Returns true if this priority should visually dominate the given priority. */
    public boolean ducks(VFXPriority other) {
        return this.level > other.level;
    }
}
