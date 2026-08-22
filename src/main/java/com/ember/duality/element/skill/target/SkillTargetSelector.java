package com.ember.duality.element.skill.target;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Dedicated target selection subsystem resolving valid target entities based on {@link TargetMode}.
 */
public final class SkillTargetSelector {

    private SkillTargetSelector() {}

    @Nonnull
    public static List<LivingEntity> selectTargets(@Nonnull TargetMode mode, @Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        Objects.requireNonNull(mode, "TargetMode cannot be null");
        Objects.requireNonNull(skill, "ElementSkill cannot be null");
        Objects.requireNonNull(context, "ElementSkillContext cannot be null");

        long startNanos = System.nanoTime();
        List<LivingEntity> targets = new ArrayList<>();
        LivingEntity caster = context.caster();

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.TARGET_SELECTION)) {

            switch (mode) {
                case SELF -> {
                    if (caster != null && caster.isAlive()) {
                        targets.add(caster);
                    }
                }
                case SINGLE, PROJECTILE -> {
                    if (context.target() != null && context.target().isAlive()) {
                        targets.add(context.target());
                    } else if (mode == TargetMode.SINGLE && caster != null) {
                        double range = skill.getRange() > 0.0 ? skill.getRange() : 16.0;
                        Vec3 eye = caster.getEyePosition();
                        Vec3 look = caster.getLookAngle();
                        Vec3 end = eye.add(look.scale(range));
                        AABB box = caster.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);

                        LivingEntity bestTarget = null;
                        double minDistanceSq = range * range;

                        List<LivingEntity> candidates = caster.level().getEntitiesOfClass(
                                LivingEntity.class, box,
                                e -> e.isAlive() && !e.isSpectator() && e != caster && (skill.isFriendlyFire() || !e.isAlliedTo(caster))
                        );

                        for (LivingEntity entity : candidates) {
                            AABB targetBox = entity.getBoundingBox().inflate(0.5);
                            Optional<Vec3> hit = targetBox.clip(eye, end);
                            if (hit.isPresent()) {
                                double distSq = eye.distanceToSqr(hit.get());
                                if (distSq < minDistanceSq) {
                                    minDistanceSq = distSq;
                                    bestTarget = entity;
                                }
                            } else {
                                Vec3 toTarget = entity.position().add(0, entity.getEyeHeight() * 0.5, 0).subtract(eye);
                                double distSq = toTarget.lengthSqr();
                                if (distSq <= range * range) {
                                    Vec3 dir = toTarget.normalize();
                                    if (look.dot(dir) > 0.95 && distSq < minDistanceSq) {
                                        minDistanceSq = distSq;
                                        bestTarget = entity;
                                    }
                                }
                            }
                        }
                        if (bestTarget != null) {
                            targets.add(bestTarget);
                        }
                    }
                }
                case AREA -> {
                    if (caster != null) {
                        targets.addAll(selectInRadius(caster, skill,
                                resolveAreaOrigin(skill, context), resolveAreaRadius(skill, context)));
                    }
                }
                case NEAREST -> {
                    double r = skill.getRange() > 0.0 ? skill.getRange() : 16.0;
                    AABB box = new AABB(caster.position(), caster.position()).inflate(r);
                    double rSq = r * r;

                    List<LivingEntity> list = caster.level().getEntitiesOfClass(
                            LivingEntity.class, box,
                            e -> e.isAlive() && !e.isSpectator() && e != caster
                                    && (skill.isFriendlyFire() || !e.isAlliedTo(caster))
                                    && e.distanceToSqr(caster) <= rSq
                    );
                    list.stream()
                            .min(Comparator.comparingDouble(e -> e.distanceToSqr(caster)))
                            .ifPresent(targets::add);
                }
                case CONE, LINE -> {
                    double r = skill.getRange() > 0.0 ? skill.getRange() : 12.0;
                    AABB box = new AABB(caster.position(), caster.position()).inflate(r);
                    double rSq = r * r;

                    List<LivingEntity> candidates = caster.level().getEntitiesOfClass(
                            LivingEntity.class, box,
                            e -> e.isAlive() && !e.isSpectator() && e != caster
                                    && (skill.isFriendlyFire() || !e.isAlliedTo(caster))
                    );

                    Vec3 look = caster.getLookAngle().normalize();
                    for (LivingEntity e : candidates) {
                        Vec3 toTarget = e.position().subtract(caster.position());
                        // The inflated box is a cube, so its corners reach past the authored range by
                        // about three quarters. Without this a cone Sigil hit whatever stood in the
                        // corner of a cube it never drew, at a distance the skill does not claim.
                        double distSq = toTarget.lengthSqr();
                        if (distSq > rSq) continue;
                        if (distSq < 1.0e-4) {
                            // Standing inside the caster: no direction to test, and every cone contains it.
                            targets.add(e);
                            continue;
                        }
                        double dot = look.dot(toTarget.normalize());
                        // Cone angle = 60 degrees (dot > 0.5), Line angle = 30 degrees (dot > 0.86)
                        double threshold = mode == TargetMode.CONE ? 0.5 : 0.86;
                        if (dot >= threshold) {
                            targets.add(e);
                        }
                    }
                }
            }
        }

        long durationNanos = System.nanoTime() - startNanos;

        if (caster != null) {
            ElementDebugManager.recordTraceStage(
                    caster.getUUID(),
                    "Target Selection",
                    "Resolved " + targets.size() + " targets using mode " + mode,
                    durationNanos
            );
        }

        return Collections.unmodifiableList(targets);
    }

    /**
     * Every valid target of a skill within a radius of a point, with the AREA validity rules.
     *
     * <p>Lifted out of the AREA branch above rather than copied for the caller that needed it: a
     * lingering field pulsing on its own schedule has to pick targets by exactly the rules the release
     * pulse used, or a spell would spare on one pulse what it hit on another. This is the only entity
     * filter for point-and-radius selection in the mod, and AREA itself now goes through it.
     *
     * <p>The shape is a cylinder, not the box used to gather candidates. A spell circle is drawn as a
     * disc and promises that disc: an inflated AABB reaches about 1.73 times the radius into its corners,
     * so a caster who saw a 7-block ritual footprint was hitting things standing 12 blocks away, off the
     * edge of the telegraph. Horizontal distance is measured to the entity's collision box rather than to
     * its feet, so something wide that straddles the rim still counts as inside it.
     */
    @Nonnull
    public static List<LivingEntity> selectInRadius(@Nonnull LivingEntity caster, @Nonnull ElementSkill skill,
                                                   @Nonnull Vec3 origin, double radius) {
        if (caster == null || origin == null) return List.of();
        double r = radius > 0.0 ? radius : 5.0;
        AABB box = new AABB(origin, origin).inflate(r);
        double rSq = r * r;
        return caster.level().getEntitiesOfClass(
                LivingEntity.class, box,
                e -> e.isAlive() && !e.isSpectator()
                        && (skill.isFriendlyFire() || (e != caster && !e.isAlliedTo(caster)))
                        && horizontalDistanceSqr(e.getBoundingBox(), origin) <= rSq
        );
    }

    /**
     * The radius an AREA cast actually covers.
     *
     * <p>The circle's own radius, not the authored one. The anchor clamps what a datapack asked for into
     * what can be drawn, so reading the authored value here made the drawn footprint and the hit area two
     * different sizes for every skill outside the clamp — a 1.0-radius skill drew 1.4 and hit 1.0, and
     * anything over 16 drew 16 and hit more.
     *
     * <p>Exposed alongside {@link #resolveAreaOrigin} because a blast's footprint is now read twice per
     * cast: here to decide who is inside it, and by {@code ElementSkillExecutor} to stamp it on the context
     * so {@code DamageEffect} can fall off across it. Two derivations of the same disc is exactly how the
     * drawn footprint and the hit area drifted apart before.
     */
    public static double resolveAreaRadius(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        com.ember.duality.element.skill.circle.SpellCircleAnchor anchor = context.getCircleAnchor();
        double r = anchor != null ? anchor.radius() : skill.getRadius();
        return r > 0.0 ? r : 5.0;
    }

    /**
     * Where an AREA cast lands.
     *
     * <p>A cast that was anchored when it began hits the ground its spell circle was drawn on. Without
     * this, a channeled AREA skill re-aimed at completion and landed wherever the caster had drifted to
     * looking — the telegraph lied. The remaining fallbacks are for casts that were never anchored, a
     * monster's spell among them: a resolved victim, else the surface the caster is looking at inside the
     * skill's range, else the context's own position.
     */
    @Nonnull
    public static Vec3 resolveAreaOrigin(@Nonnull ElementSkill skill, @Nonnull ElementSkillContext context) {
        com.ember.duality.element.skill.circle.SpellCircleAnchor anchor = context.getCircleAnchor();
        if (anchor != null) {
            return anchor.position();
        }
        if (context.target() != null) {
            return context.target().position();
        }

        LivingEntity caster = context.caster();
        if (caster != null) {
            double range = skill.getRange() > 0.0 ? skill.getRange() : 16.0;
            Vec3 eye = caster.getEyePosition();
            Vec3 look = caster.getLookAngle();
            Vec3 end = eye.add(look.scale(range));
            net.minecraft.world.phys.BlockHitResult hit = caster.level().clip(new net.minecraft.world.level.ClipContext(
                    eye, end, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, caster
            ));
            return hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS ? hit.getLocation() : end;
        }
        return context.position();
    }

    /**
     * Squared horizontal distance from a point to the nearest part of a collision box, ignoring height.
     *
     * <p>Zero when the point is inside the box's footprint. Height is deliberately left to the candidate
     * box: a ground circle covers the column above and below itself, which is what makes a field catch a
     * jumping target instead of losing it for the pulse it is airborne on.
     *
     * <p>Public rather than private so the disc shape itself can be asserted headlessly, and so
     * {@code RadialFalloff} can measure a victim's distance from the epicentre with the same ruler that
     * decided the victim was inside the blast at all. A second implementation of this arithmetic could put
     * a target past the rim of the disc it was selected by, and a falloff computed off the end of its own
     * curve is worse than no falloff.
     */
    public static double horizontalDistanceSqr(@Nonnull AABB box, @Nonnull Vec3 origin) {
        double dx = Math.max(box.minX - origin.x, Math.max(0.0, origin.x - box.maxX));
        double dz = Math.max(box.minZ - origin.z, Math.max(0.0, origin.z - box.maxZ));
        return dx * dx + dz * dz;
    }
}
