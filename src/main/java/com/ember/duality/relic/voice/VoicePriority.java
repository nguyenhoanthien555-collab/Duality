package com.ember.duality.relic.voice;

/**
 * Priority levels for voice events.
 * Higher priority events interrupt lower priority ones.
 * Only one voice plays at a time.
 */
public enum VoicePriority {
    /** Boss encounters, Balance Break, player death, Equinox Slash */
    CRITICAL(4),
    /** Perfect Balance, boss victory, Overload */
    HIGH(3),
    /** Exploration, discovery, affinity milestones */
    MEDIUM(2),
    /** Idle, ambient, flavor dialogue */
    LOW(1);

    private final int level;

    VoicePriority(int level) { this.level = level; }

    public int getLevel() { return level; }

    /** Returns true if this priority can interrupt another */
    public boolean canInterrupt(VoicePriority other) {
        return this.level > other.level;
    }
}
