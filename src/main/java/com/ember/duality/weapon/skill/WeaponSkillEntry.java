package com.ember.duality.weapon.skill;

/**
 * Metadata describing a single selectable skill on a weapon's radial Skill Wheel ({@code R} hold + hover,
 * {@code V} tap/hold cast). Pure data — safe on both client and dedicated server.
 */
public record WeaponSkillEntry(
        String id,
        String displayName,
        String shortDesc,
        String manaLabel,
        boolean holdable,
        int accentRgb
) {}
