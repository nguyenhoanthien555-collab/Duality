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
                    }
                }
                case AREA -> {
                    double r = skill.getRadius() > 0.0 ? skill.getRadius() : skill.getRange();
                    if (r <= 0.0) r = 5.0;

                    Vec3 origin = context.target() != null ? context.target().position() : context.position();
                    AABB box = new AABB(origin, origin).inflate(r);

                    List<LivingEntity> list = caster.level().getEntitiesOfClass(
                            LivingEntity.class, box,
                            e -> e.isAlive() && (skill.isFriendlyFire() || e != caster && !e.isAlliedTo(caster))
                    );
                    targets.addAll(list);
                }
                case NEAREST -> {
                    double r = skill.getRange() > 0.0 ? skill.getRange() : 16.0;
                    AABB box = new AABB(caster.position(), caster.position()).inflate(r);

                    List<LivingEntity> list = caster.level().getEntitiesOfClass(
                            LivingEntity.class, box,
                            e -> e.isAlive() && e != caster && (skill.isFriendlyFire() || !e.isAlliedTo(caster))
                    );
                    list.stream()
                            .min(Comparator.comparingDouble(e -> e.distanceToSqr(caster)))
                            .ifPresent(targets::add);
                }
                case CONE, LINE -> {
                    double r = skill.getRange() > 0.0 ? skill.getRange() : 12.0;
                    AABB box = new AABB(caster.position(), caster.position()).inflate(r);

                    List<LivingEntity> candidates = caster.level().getEntitiesOfClass(
                            LivingEntity.class, box,
                            e -> e.isAlive() && e != caster && (skill.isFriendlyFire() || !e.isAlliedTo(caster))
                    );

                    Vec3 look = caster.getLookAngle().normalize();
                    for (LivingEntity e : candidates) {
                        Vec3 toTarget = e.position().subtract(caster.position()).normalize();
                        double dot = look.dot(toTarget);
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

        ElementDebugManager.recordTraceStage(
                caster.getUUID(),
                "Target Selection",
                "Resolved " + targets.size() + " targets using mode " + mode,
                durationNanos
        );

        return Collections.unmodifiableList(targets);
    }
}
