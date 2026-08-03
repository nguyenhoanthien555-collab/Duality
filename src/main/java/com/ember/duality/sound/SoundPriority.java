package com.ember.duality.sound;

/**
 * Priority levels for sound events.
 *
 * Higher priority sounds duck (reduce volume of) lower priority
 * sounds. CRITICAL sounds (Relic voice, boss ultimate tells) are
 * never ducked.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 11_SOUND_DESIGN.md §2 — Dynamic Mixing (Priority Hierarchy)
 */
public enum SoundPriority {

    /** Background atmosphere. Duckable by everything. */
    LOW(0),

    /** Standard gameplay sounds. Duckable by HIGH and CRITICAL. */
    NORMAL(1),

    /** Important feedback — Balance Break, phase transitions. */
    HIGH(2),

    /** Never ducked — Relic voice, boss ultimate tells. */
    CRITICAL(3);

    private final int level;

    SoundPriority(int level) {
        this.level = level;
    }

    public int getLevel() { return level; }

    public boolean isAtLeast(SoundPriority other) {
        return this.level >= other.level;
    }

    /** Returns true if this priority should duck the given priority. */
    public boolean ducks(SoundPriority other) {
        return this.level > other.level;
    }
}
