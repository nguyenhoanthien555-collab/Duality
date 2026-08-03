package com.ember.duality.sound;

/**
 * Categories for sound events.
 *
 * Each category maps to a different audio channel and serves
 * a distinct purpose. The category determines ducking behavior
 * and mix bus routing.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 11_SOUND_DESIGN.md §1 — Audio Philosophy
 */
public enum SoundCategory {

    /** Background music — boss themes, exploration music. */
    MUSIC,

    /** Environmental ambience — wind, animals, cave echoes. */
    AMBIENT,

    /** Relic voice lines — the highest priority audio channel. */
    VOICE,

    /** Combat sounds — attacks, impacts, tells, ability sounds. */
    COMBAT,

    /** User interface — button clicks, HUD sounds, notifications. */
    UI,

    /** World event sounds — storms, rumbles, dimensional shifts. */
    WORLD,

    /** Relic-specific sounds — equip, state switch, Balance feedback. */
    RELIC,

    /** Boss-specific sounds — roars, phase transitions, unique tells. */
    BOSS
}
