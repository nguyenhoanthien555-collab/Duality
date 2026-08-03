package com.ember.duality.codex;

/**
 * Discovery progression states for Codex entries.
 *
 * Represents how deeply the player has learned about a subject —
 * from complete ignorance to legendary mastery.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 06_LIVING_CODEX.md §6 — Progressive Unlocking (The Depth Model)
 */
public enum CodexDiscoveryState {

    /** Not yet encountered or learned. */
    UNKNOWN(0),

    /** Surface-level knowledge. First encounter. */
    DISCOVERED(1),

    /** Deeper knowledge gained through repeated engagement. */
    UNDERSTOOD(2),

    /** Near-complete knowledge. Exceptional achievement. */
    MASTERED(3),

    /** Complete mastery. Reserved for the most significant accomplishments. */
    LEGENDARY(4);

    private final int depth;

    CodexDiscoveryState(int depth) {
        this.depth = depth;
    }

    public int getDepth() {
        return depth;
    }

    /** Returns true if this state is at least as deep as the given state. */
    public boolean isAtLeast(CodexDiscoveryState other) {
        return this.depth >= other.depth;
    }

    /** Returns the next progression state, or this if already at max. */
    public CodexDiscoveryState next() {
        return switch (this) {
            case UNKNOWN -> DISCOVERED;
            case DISCOVERED -> UNDERSTOOD;
            case UNDERSTOOD -> MASTERED;
            case MASTERED -> LEGENDARY;
            case LEGENDARY -> LEGENDARY;
        };
    }

    /** Returns true if the entry has been discovered at all. */
    public boolean isDiscovered() {
        return this != UNKNOWN;
    }

    /** Returns true if the entry has reached mastery or beyond. */
    public boolean isMastered() {
        return depth >= MASTERED.depth;
    }
}
