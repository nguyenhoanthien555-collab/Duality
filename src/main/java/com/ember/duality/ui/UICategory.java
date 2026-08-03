package com.ember.duality.ui;

/**
 * Categories for UI elements.
 *
 * Each category maps to a distinct visual channel in the HUD.
 * Categories determine render layer ordering, container type,
 * and interaction model.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 13_UI_UX.md — UI Categories and Organization
 */
public enum UICategory {

    /** Heads-up display — persistent on-screen elements. */
    HUD,

    /** Full-screen overlay — boss intros, Balance Break, warnings. */
    OVERLAY,

    /** Transient notification — discovery, loot, milestone. */
    TOAST,

    /** Modal popup — dialogue confirmations, codex detail. */
    POPUP,

    /** Boss-specific UI — health bar, phase indicator, enrage meter. */
    BOSS,

    /** Combat-specific UI — decision overlay, cooldown icons. */
    COMBAT,

    /** Balance-specific UI — gauge, zone indicator, Break timer. */
    BALANCE,

    /** Codex UI — book screen, entry pages, category tabs. */
    CODEX,

    /** Loot UI — reward feed, item tooltips, drop notifications. */
    LOOT,

    /** Debug / development UI — framework state visualization. */
    DEBUG
}
