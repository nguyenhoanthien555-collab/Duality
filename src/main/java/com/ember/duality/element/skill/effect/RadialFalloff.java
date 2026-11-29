package com.ember.duality.element.skill.effect;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.target.SkillTargetSelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;

/**
 * How much of a blast's damage reaches a target standing away from its centre.
 *
 * <p>Before this, every entity inside a ritual's radius took the same damage — thirty points at the
 * epicentre and thirty points at the rim nine blocks out. That made the radius a binary: there was no
 * reason to aim a ritual at anything but the largest cluster, and no reason for a player caught by one to
 * run outward rather than sideways. A falloff turns the radius back into a shape you can play against from
 * both ends.
 *
 * <p>The curve is deliberately floored rather than run to zero at the rim. A blast that does nothing at its
 * own edge is indistinguishable from one that missed, and the edge is exactly where the drawn circle says
 * something should happen; the floor keeps the telegraph honest. The floor, the shape of the curve, and
 * whether any of this applies at all are configured under {@code elemental_framework.area_falloff}.
 *
 * <p>The arithmetic is separated from the lookups on purpose: {@link #multiplier} is pure and is what the
 * tests assert, while {@link #forTarget} is the glue that reads a cast's stamp and the live config. Nothing
 * here decides <em>which</em> casts fall off — that is the executor's stamp, and an unstamped cast leaves
 * damage exactly as it was.
 */
public final class RadialFalloff {

    /** Damage retained at the rim when no config is loaded. Matches the config default. */
    public static final double DEFAULT_EDGE_MULTIPLIER = 0.45;

    /** Curve shape when no config is loaded. Matches the config default: linear between centre and rim. */
    public static final double DEFAULT_CURVE = 1.0;

    private RadialFalloff() {}

    /**
     * The share of full damage a target at {@code distance} from the epicentre keeps.
     *
     * <p>One at the centre, {@code edgeMultiplier} at the rim and beyond, monotonically decreasing in
     * between. {@code curve} bends it: above 1 the damage concentrates toward the centre, below 1 it stays
     * strong further out and then drops off sharply near the rim.
     *
     * <p>Returns 1 for a radius of zero or less, and for any non-finite input. A blast whose footprint was
     * never resolved must land as it did before this class existed, not as a NaN multiplied into a health
     * value.
     */
    public static double multiplier(double distance, double radius, double edgeMultiplier, double curve) {
        if (!Double.isFinite(distance) || !Double.isFinite(radius) || radius <= 0.0) {
            return 1.0;
        }
        double edge = Double.isFinite(edgeMultiplier) ? Math.max(0.0, Math.min(1.0, edgeMultiplier)) : DEFAULT_EDGE_MULTIPLIER;
        double shape = Double.isFinite(curve) && curve > 0.0 ? curve : DEFAULT_CURVE;

        double t = Math.max(0.0, Math.min(1.0, distance / radius));
        double falloff = Math.pow(1.0 - t, shape);
        return edge + (1.0 - edge) * falloff;
    }

    /**
     * The multiplier for one victim of one cast, or 1 for a cast that is not a blast.
     *
     * <p>Distance is measured with {@link SkillTargetSelector#horizontalDistanceSqr}, the same ruler that
     * decided this target was inside the blast: horizontal, and to the nearest part of the collision box
     * rather than to the entity's feet. Anything else could hand a target selected at the rim a distance
     * past the rim.
     */
    public static double forTarget(@Nonnull ElementSkillContext context, @Nonnull LivingEntity target) {
        if (context == null || target == null || !isEnabled()) {
            return 1.0;
        }

        Vec3 epicentre = context.getFalloffEpicentre();
        double radius = context.getFalloffRadius();
        if (epicentre == null || radius <= 0.0) {
            return 1.0;
        }

        double distance = Math.sqrt(SkillTargetSelector.horizontalDistanceSqr(target.getBoundingBox(), epicentre));
        return multiplier(distance, radius, edgeMultiplier(), curve());
    }

    /**
     * Whether radial falloff applies at all.
     *
     * <p>Null-guarded like every other config read in the elemental framework, so that a headless caller —
     * a test, a datagen run — sees the shipped default instead of throwing on an unloaded spec.
     */
    public static boolean isEnabled() {
        return ElementConfig.enableAreaFalloff == null || ElementConfig.enableAreaFalloff.get();
    }

    /** Configured share of damage kept at the rim. */
    public static double edgeMultiplier() {
        return ElementConfig.areaFalloffEdgeMultiplier == null
                ? DEFAULT_EDGE_MULTIPLIER : ElementConfig.areaFalloffEdgeMultiplier.get();
    }

    /** Configured curve exponent. */
    public static double curve() {
        return ElementConfig.areaFalloffCurve == null
                ? DEFAULT_CURVE : ElementConfig.areaFalloffCurve.get();
    }
}
