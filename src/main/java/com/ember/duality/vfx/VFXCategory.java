package com.ember.duality.vfx;

/**
 * Categories for visual effects.
 *
 * Each category maps to a different visual channel. The category
 * determines what render pipeline handles the effect and how it
 * interacts with other visual systems.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 12_VFX_GUIDELINES.md §1-4 — Visual Philosophy, Threat Visuals, Screen Effects
 */
public enum VFXCategory {

    /** Particle-based effects — motes, sparks, swirls, bursts. */
    PARTICLE,

    /** Full-screen overlay effects — bloom, vignette, flash. */
    SCREEN,

    /** Camera movement effects — shake, tilt, zoom. */
    CAMERA,

    /** Entity aura effects — glow, outline, ambient particles. */
    AURA,

    /** Dynamic lighting changes — color shifts, intensity pulses. */
    LIGHT,

    /** Motion trails — afterimages, weapon trails, dash streaks. */
    TRAIL,

    /** Area-of-effect indicators — circles, zones, boundaries. */
    AREA,

    /** Entity-attached effects — size pulsing, material swaps. */
    ENTITY,

    /** World-environment effects — sky, fog, weather particles. */
    WORLD,

    /** User interface effects — HUD pulses, icon glows. */
    UI
}
