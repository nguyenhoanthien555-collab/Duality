package com.ember.duality.ui;

/**
 * Priority levels for UI elements.
 *
 * Higher priority elements visually dominate lower priority ones.
 * Priority controls Z-ordering, interrupt behavior, and which
 * element wins when two compete for the same screen space.
 *
 * Toasts are the lowest — they queue politely.
 * Critical warnings are the highest — they demand immediate attention.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 13_UI_UX.md — Priority System
 */
public enum UIPriority {

    /** Background HUD elements, persistent indicators. */
    LOW(0),

    /** Standard UI — boss bar, loot feed, notifications. */
    NORMAL(1),

    /** Important UI — phase banners, enrage indicators. */
    HIGH(2),

    /** Critical UI — Balance Break warning, death screen. */
    CRITICAL(3);

    private final int level;

    UIPriority(int level) {
        this.level = level;
    }

    public int getLevel() { return level; }

    public boolean isAtLeast(UIPriority other) {
        return this.level >= other.level;
    }

    public boolean isHigherThan(UIPriority other) {
        return this.level > other.level;
    }

    /** Returns true if this priority should override the given priority. */
    public boolean overrides(UIPriority other) {
        return this.level > other.level;
    }
}
