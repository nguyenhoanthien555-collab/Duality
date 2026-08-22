package com.ember.duality.item;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * Aim resolution for the Eclipse Blade's detonation trigger.
 *
 * <p>The blade used to resolve its own aim by stepping a 1.5-block sample cube along the look vector
 * in half-block increments and returning {@code hits.get(0)} — the first hostile the world happened to
 * hand back. Two things were wrong with that. The candidate set was every hostile rather than the
 * marked ones, so any unmarked mob standing near the ray shadowed the marked target behind it and the
 * right-click reported "not ready" instead of detonating; and the sample cube spanned −0.25 to 1.25
 * blocks on the first step, so it could return a mob standing behind the wielder. That is the reported
 * failure: five marks, a clear line to the target, and no burst.
 *
 * <p>The selection now mirrors {@link com.ember.duality.element.skill.target.SkillTargetSelector}'s
 * single-target branch, which is how the rest of Duality decides what a player is aiming at: clip the
 * look segment against each candidate's box and take the nearest entry point, then fall back to the
 * nearest candidate inside a look cone for the case the spec calls out — a target held near the
 * crosshair rather than perfectly on it.
 *
 * <p>Boxes are passed in and indices come back rather than entities going in and out, so the geometry
 * can be asserted headlessly. That is the same reason {@code SkillTargetSelector.horizontalDistanceSqr}
 * is public: the item classes cannot be loaded outside the ModLauncher runtime, but {@link Vec3} and
 * {@link AABB} are pure maths and load anywhere.
 */
public final class EclipseBladeTargeting {

    /** No candidate matched. Distinct from index 0. */
    public static final int NONE = -1;

    /**
     * How far each candidate box grows before the ray is clipped against it, in blocks.
     *
     * <p>Matches the inflation {@code SkillTargetSelector} already applies to a single target, so the
     * blade is exactly as forgiving as a single-target skill and no more.
     */
    public static final double AIM_ASSIST = 0.5;

    /**
     * Cosine of the fallback cone's half angle — about 26 degrees.
     *
     * <p>Tighter than the 0.5 (60 degrees) the old proximity fallback used, which was loose enough to
     * detonate something standing beside the wielder, and looser than
     * {@code WeaponTargeting.isInLookCone}'s usual 0.94 because this cone only ever sees targets that
     * already carry a full set of marks. There is nothing else it could pick by mistake.
     */
    public static final double FALLBACK_COS = 0.90;

    private EclipseBladeTargeting() {
    }

    /**
     * Index of the candidate whose box the look segment enters first, or {@link #NONE}.
     *
     * <p>Nearest by entry point rather than first in the list: the world returns entities in chunk
     * section order, which has nothing to do with what the wielder is looking at.
     */
    public static int pickAlongRay(Vec3 eye, Vec3 look, double reach, List<AABB> boxes) {
        if (reach <= 0.0) return NONE;
        Vec3 end = eye.add(look.scale(reach));

        int best = NONE;
        double bestDistSq = Double.MAX_VALUE;
        for (int i = 0; i < boxes.size(); i++) {
            AABB box = boxes.get(i);
            if (box == null) continue;
            Optional<Vec3> hit = box.inflate(AIM_ASSIST).clip(eye, end);
            if (hit.isEmpty()) continue;
            double distSq = eye.distanceToSqr(hit.get());
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = i;
            }
        }
        return best;
    }

    /**
     * Index of the nearest candidate within {@code range} whose bearing sits inside the look cone, or
     * {@link #NONE}.
     *
     * <p>A candidate close enough that the wielder's eye is already inside its assisted box has no
     * meaningful bearing — the direction to something standing on top of you is mostly straight down —
     * so it is accepted outright and ranked ahead of everything else, the same allowance
     * {@code WeaponTargeting.isInLookCone} makes for a candidate occupying the same point.
     */
    public static int pickInCone(Vec3 eye, Vec3 look, double range, List<AABB> boxes) {
        int best = NONE;
        double bestRank = Double.MAX_VALUE;
        double rangeSq = range * range;
        for (int i = 0; i < boxes.size(); i++) {
            AABB box = boxes.get(i);
            if (box == null) continue;

            Vec3 center = box.getCenter();
            double distSq = eye.distanceToSqr(center);
            if (distSq > rangeSq) continue;

            boolean contact = box.inflate(AIM_ASSIST).contains(eye);
            if (!contact && look.dot(center.subtract(eye).normalize()) < FALLBACK_COS) continue;

            double rank = contact ? 0.0 : distSq;
            if (rank < bestRank) {
                bestRank = rank;
                best = i;
            }
        }
        return best;
    }

    /**
     * The ray first, then the cone. {@code rayReach} is clipped at terrain by the caller; the cone gets
     * the blade's full range because occlusion is checked per candidate rather than along one vector —
     * a wall two blocks ahead should not hide a target off to the side that is in plain view.
     */
    public static int pick(Vec3 eye, Vec3 look, double rayReach, double coneRange, List<AABB> boxes) {
        int onRay = pickAlongRay(eye, look, rayReach, boxes);
        return onRay != NONE ? onRay : pickInCone(eye, look, coneRange, boxes);
    }
}
