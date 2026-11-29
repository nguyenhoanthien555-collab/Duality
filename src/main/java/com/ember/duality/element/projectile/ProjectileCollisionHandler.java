package com.ember.duality.element.projectile;

import com.ember.duality.Duality;
import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillRegistry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Server-authoritative collision detector handling distance-sorted entity hits,
 * block collisions, pierce, ricochet, and pipeline invocation.
 */
public final class ProjectileCollisionHandler {

    private ProjectileCollisionHandler() {}

    public static void checkCollisionsAndMove(@Nonnull SkillProjectile projectile) {
        if (projectile == null || projectile.level().isClientSide() || !projectile.isAlive()) return;

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.PROJECTILE_COLLISION)) {

            Vec3 currentStart = projectile.position();
            Vec3 velocity = projectile.getDeltaMovement();
            Vec3 originalEnd = currentStart.add(velocity);

            int maxIterations = 8;
            while (projectile.isAlive() && maxIterations-- > 0) {
                if (currentStart.distanceToSqr(originalEnd) < 1.0e-6) {
                    break;
                }

                // Phase 1: Block Ray Trace from currentStart to originalEnd
                BlockHitResult blockHit = projectile.level().clip(new ClipContext(
                        currentStart, originalEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, projectile
                ));

                double maxDistSq = (blockHit.getType() != HitResult.Type.MISS)
                        ? currentStart.distanceToSqr(blockHit.getLocation())
                        : currentStart.distanceToSqr(originalEnd);

                // Phase 2: Entity Ray Trace along [currentStart, originalEnd]
                float size = projectile.getDefinition() != null ? projectile.getDefinition().getHitboxSize() : 0.35f;
                Vec3 segmentVector = originalEnd.subtract(currentStart);
                AABB sweepBox = projectile.getBoundingBox().expandTowards(segmentVector).inflate(size + 0.5);
                LivingEntity caster = projectile.getCaster();

                List<LivingEntity> candidates = projectile.level().getEntitiesOfClass(
                        LivingEntity.class, sweepBox,
                        e -> e.isAlive() && !e.isSpectator() && e != caster && !projectile.hasHitEntity(e.getId()) && (caster == null || !e.isAlliedTo(caster))
                );

                LivingEntity closestEntity = null;
                Vec3 closestHitPos = null;
                double closestEntityDistSq = maxDistSq;

                for (LivingEntity candidate : candidates) {
                    AABB targetBox = candidate.getBoundingBox().inflate(0.35);
                    Optional<Vec3> clip = targetBox.clip(currentStart, originalEnd);
                    if (clip.isPresent()) {
                        double dSq = currentStart.distanceToSqr(clip.get());
                        if (dSq <= closestEntityDistSq) {
                            closestEntityDistSq = dSq;
                            closestEntity = candidate;
                            closestHitPos = clip.get();
                        }
                    } else if (targetBox.contains(currentStart)) {
                        closestEntityDistSq = 0.0;
                        closestEntity = candidate;
                        closestHitPos = currentStart;
                        break;
                    }
                }

                // Phase 3: Collision Resolution (Entity takes priority if closer than block)
                if (closestEntity != null) {
                    Vec3 hitPos = closestHitPos != null ? closestHitPos : closestEntity.position();
                    if (onEntityHit(projectile, closestEntity)) {
                        return; // Terminal entity hit; projectile destroyed
                    }
                    // Non-terminal pierce hit: advance currentStart to hitPos + small epsilon toward originalEnd
                    if (currentStart.distanceToSqr(hitPos) < 1.0e-4) {
                        Vec3 dir = originalEnd.subtract(currentStart);
                        if (dir.lengthSqr() < 1.0e-6) break;
                        currentStart = currentStart.add(dir.normalize().scale(0.05));
                    } else {
                        currentStart = hitPos;
                    }
                } else if (blockHit.getType() != HitResult.Type.MISS) {
                    if (onBlockHit(projectile, blockHit)) {
                        return; // Terminal block hit; projectile destroyed
                    }
                    // If ricocheted, motion changed, break this tick's straight sweep
                    break;
                } else {
                    // No collisions on remaining segment
                    currentStart = originalEnd;
                    break;
                }
            }

            // Phase 4: Advance position if projectile is still alive
            if (projectile.isAlive()) {
                projectile.setPos(originalEnd.x, originalEnd.y, originalEnd.z);
            }
        }
    }

    private static boolean onBlockHit(SkillProjectile projectile, BlockHitResult hitResult) {
        ProjectileEvents.ProjectileHitBlockEvent event = new ProjectileEvents.ProjectileHitBlockEvent(projectile, hitResult);
        if (MinecraftForge.EVENT_BUS.post(event)) return false;

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=PROJECTILE_BLOCK_HIT projectile={} block={}",
                projectile.getId(), hitResult.getBlockPos());

        if (projectile.getRicochetCount() > 0) {
            projectile.decrementRicochet();
            Vec3 motion = projectile.getDeltaMovement();
            Vec3 normal = Vec3.atLowerCornerOf(hitResult.getDirection().getNormal());
            Vec3 reflected = motion.subtract(normal.scale(2.0 * motion.dot(normal)));
            projectile.setDeltaMovement(reflected);
            return false;
        }

        projectile.destroy("Hit block: " + hitResult.getBlockPos());
        return true;
    }

    private static boolean onEntityHit(SkillProjectile projectile, LivingEntity target) {
        projectile.addHitEntity(target.getId());
        ProjectileEvents.ProjectileHitEntityEvent event = new ProjectileEvents.ProjectileHitEntityEvent(
                projectile, new net.minecraft.world.phys.EntityHitResult(target), target
        );
        if (MinecraftForge.EVENT_BUS.post(event)) return false;

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=IMPACT_BEGIN skill={} projectile={} caster={} target={} targetUuid={} targetType={} targetHpBefore={} targetInvulnerableTime={}",
                projectile.getSkillId(), projectile.getId(),
                projectile.getCaster() != null ? projectile.getCaster().getName().getString() : "null",
                target.getName().getString(), target.getUUID(), target.getType().getDescriptionId(),
                target.getHealth(), target.invulnerableTime);

        // Trigger Effect Pipeline Execution
        ElementSkill skill = ElementSkillRegistry.lookup(projectile.getSkillId());
        LivingEntity caster = projectile.getCaster();

        if (skill != null) {
            LivingEntity effectiveCaster = caster != null ? caster : target;
            ElementSkillContext context = ElementSkillContext.of(effectiveCaster, target)
                    .withElementalApplication(
                            projectile.getApplicationIntensityBonus(),
                            projectile.getApplicationDurationMultiplier()
                    )
                    // Re-stamped from the projectile because this context is built fresh at impact: the
                    // cast's own context is long gone by the time the bolt lands.
                    .withCharmPower(projectile.getPowerMultiplier());

            try (var pipelineScope = ElementProfiler.profile(ElementProfiler.Operation.PROJECTILE_PIPELINE)) {
                projectile.getPipeline().execute(context, skill, List.of(target));
            }

            if (caster != null) {
                ElementDebugManager.recordTraceStage(
                        caster.getUUID(),
                        "Projectile Collision",
                        "Projectile hit " + target.getName().getString(),
                        1_000L
                );
            }
        }

        if (projectile.getPierceCount() > 0) {
            projectile.decrementPierce();
            return false;
        }

        projectile.destroy("Hit entity: " + target.getUUID());
        return true;
    }
}
