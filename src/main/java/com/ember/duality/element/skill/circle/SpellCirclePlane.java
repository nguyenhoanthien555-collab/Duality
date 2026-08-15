package com.ember.duality.element.skill.circle;

import com.ember.duality.element.skill.target.TargetMode;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Orientation of a spell circle in the world.
 *
 * <p>Derived from the skill's authored {@link TargetMode} rather than stored per circle, so a
 * circle's visual grammar (colours, glyphs, symbol) stays independent of where it is placed. A
 * ground-targeted area skill must telegraph the ground it will hit; a projectile must telegraph the
 * plane it launches through.
 */
public enum SpellCirclePlane {

    /** Lies flat on the surface under the caster's aim point. Used for ground-targeted area skills. */
    GROUND_AIM,

    /** Lies flat on the surface under the caster. Used for self-centred skills. */
    GROUND_CASTER,

    /** Stands upright in front of the caster, facing back toward them. Used for aimed and projectile skills. */
    VERTICAL_AIM;

    /**
     * Maps a skill's target mode onto the plane that honestly telegraphs it.
     *
     * <p>Unknown or null modes fall back to the upright plane: it is always visible to the caster,
     * whereas a ground circle can be hidden by terrain if the aim point was never resolved.
     */
    @Nonnull
    public static SpellCirclePlane forTargetMode(@Nullable TargetMode mode) {
        if (mode == null) return VERTICAL_AIM;
        return switch (mode) {
            case AREA -> GROUND_AIM;
            case SELF -> GROUND_CASTER;
            default -> VERTICAL_AIM;
        };
    }

    /** Network-safe ordinal decode; out-of-range values fall back to the upright plane. */
    @Nonnull
    public static SpellCirclePlane byIndex(int index) {
        SpellCirclePlane[] values = values();
        return index >= 0 && index < values.length ? values[index] : VERTICAL_AIM;
    }

    /**
     * True when the circle is painted on the ground at a place in the world rather than held in front
     * of the caster's face.
     *
     * <p>The distinction decides where a cast's release presentation belongs. A ground circle promises
     * a place: its particles, its chord and its impact flash all have to happen there, because that is
     * where the damage happens. An upright circle promises a gesture, and a gesture belongs on the
     * caster who made it and travels with them.
     */
    public boolean isGround() {
        return this == GROUND_AIM || this == GROUND_CASTER;
    }
}
