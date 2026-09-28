package com.ember.duality.saber;

/**
 * The Secret Saber's blade trajectory — pure geometry, no Minecraft classes, so the renderer, the
 * tests and any future tool all read the one curve the slash follows.
 *
 * <p>This is the "blade transform samples" half of the trail: the swing's arc is defined here as a
 * pair of angles (yaw and pitch offsets from the wielder's facing) that travel from a start pose to
 * an end pose across the active window. The renderer samples the curve, and every consecutive pair
 * of samples becomes one ribbon segment — the swept surface the blade actually covered, not a
 * particle approximation of it.
 *
 * <p><b>Why the curve lives here and not in the animation JSON.</b> The held weapon's asset ships
 * one clip — IDLE — because the slash itself is not carried by the item mesh: the wielder's arm
 * swings through vanilla's attack animation, and the slash's visible identity is the ribbon this
 * curve drives. The hit arc in {@code SaberCombat.inArc} and the ribbon below read the same
 * constants, so what can be hit and what is seen being cut cannot drift apart silently.
 */
public final class SaberArc {

    private SaberArc() {}

    /**
     * The projected blade's length, in blocks — the arc's radius from the hilt anchor.
     *
     * <p>Substantially longer than a vanilla sword blade, short of absurd: the saber reads as a
     * long, clean edge without the trail swallowing the screen.
     */
    public static final double BLADE_LENGTH = 2.4;

    /**
     * Ribbon sample count across the active window.
     *
     * <p>Bounded on purpose: this is the per-slash vertex budget (samples × 8 vertices × 2 passes),
     * and it is high enough that consecutive samples never read as polygonal stepping at the
     * speeds a slash moves.
     */
    public static final int SAMPLES = 14;

    /**
     * How far the arc's yaw travels across the sweep, in degrees, per direction.
     *
     * <p>Horizontal is the widest read — a lateral cut that crosses the body — while the diagonals
     * trade some yaw for their pitch travel, and vertical carries none at all.
     */
    public static double yawSweep(SaberAttackState.SlashDirection direction) {
        return switch (direction) {
            case HORIZONTAL -> 150.0;
            case VERTICAL -> 20.0;
            case DIAGONAL -> 110.0;
            case REVERSE_DIAGONAL -> 110.0;
        };
    }

    /**
     * How far the arc's pitch travels across the sweep, in degrees, per direction.
     */
    public static double pitchSweep(SaberAttackState.SlashDirection direction) {
        return switch (direction) {
            case HORIZONTAL -> 15.0;
            case VERTICAL -> 120.0;
            case DIAGONAL -> 85.0;
            case REVERSE_DIAGONAL -> 85.0;
        };
    }

    /**
     * The sweep's easing: how far through the arc the blade is at progress {@code t} (0..1 across
     * the active window).
     *
     * <p>Fast acceleration, then settle — the same shape the animation's keyframes follow: a slash
     * spends its first instants accelerating and most of its travel at speed, with the tail of the
     * window already decelerating into follow-through. Smoothstep twice (cubic in/out) gives that
     * S-curve without any allocation or lookup.
     */
    public static double ease(double t) {
        double clamped = Math.max(0.0, Math.min(1.0, t));
        return clamped * clamped * (3.0 - 2.0 * clamped);
    }

    /**
     * The blade's yaw offset from the wielder's facing at progress {@code t} of the active window,
     * in degrees.
     *
     * <p>Every direction opens on its wound-up side and closes on the follow-through side — the
     * sign of the travel is what separates a diagonal from its reverse.
     */
    public static double yawAt(SaberAttackState.SlashDirection direction, double t) {
        double sweep = yawSweep(direction);
        double e = ease(t);
        return switch (direction) {
            // Right to left: opens at +half, closes at -half.
            case HORIZONTAL, DIAGONAL -> sweep * (0.5 - e);
            // Left to right: the mirror of the other two.
            case VERTICAL, REVERSE_DIAGONAL -> sweep * (e - 0.5);
        };
    }

    /**
     * The blade's pitch offset from the wielder's facing at progress {@code t} of the active
     * window, in degrees.
     *
     * <p>All four directions rise before they fall or fall before they rise along their own
     * vertical travel; VERTICAL owns the extremes (overhead to below the belt), the others tilt.
     */
    public static double pitchAt(SaberAttackState.SlashDirection direction, double t) {
        double sweep = pitchSweep(direction);
        double e = ease(t);
        return switch (direction) {
            // High to low: the overhead cut and the shoulder-to-hip diagonal.
            case VERTICAL, DIAGONAL -> sweep * (0.5 - e);
            // Low to high, or near-level with a dip: the rising counter and the lateral cut.
            case REVERSE_DIAGONAL -> sweep * (e - 0.5);
            case HORIZONTAL -> sweep * (0.25 - 0.5 * e);
        };
    }
}
