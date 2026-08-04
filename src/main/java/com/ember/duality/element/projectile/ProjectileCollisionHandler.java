package com.ember.duality.element.projectile;

import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillContext;
import com.ember.duality.element.skill.ElementSkillRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Server-authoritative collision detector handling entity hits, block collisions, pierce, ricochet, and pipeline invocation.
 */
public final class ProjectileCollisionHandler {

    private ProjectileCollisionHandler() {}

    public static void checkCollisions(@Nonnull SkillProjectile projectile) {
        if (projectile == null || projectile.level().isClientSide() || !projectile.isAlive()) return;

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.PROJECTILE_COLLISION)) {

            Vec3 start = projectile.position();
            Vec3 end = start.add(projectile.getDeltaMovement());

            // Block Ray Trace
            BlockHitResult blockHit = projectile.level().clip(new ClipContext(
                    start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, projectile
            ));

            if (blockHit.getType() != HitResult.Type.MISS) {
                end = blockHit.getLocation();
                if (onBlockHit(projectile, blockHit)) {
                    return;
                }
            }

            // Entity Ray Trace
            float size = projectile.getDefinition() != null ? projectile.getDefinition().getHitboxSize() : 0.35f;
            AABB box = projectile.getBoundingBox().expandTowards(projectile.getDeltaMovement()).inflate(size);
            LivingEntity caster = projectile.getCaster();

            List<LivingEntity> hits = projectile.level().getEntitiesOfClass(
                    LivingEntity.class, box,
                    e -> e.isAlive() && e != caster && (caster == null || !e.isAlliedTo(caster))
            );

            for (LivingEntity target : hits) {
                if (onEntityHit(projectile, target)) {
                    break;
                }
            }
        }
    }

    private static boolean onBlockHit(SkillProjectile projectile, BlockHitResult hitResult) {
        ProjectileEvents.ProjectileHitBlockEvent event = new ProjectileEvents.ProjectileHitBlockEvent(projectile, hitResult);
        if (MinecraftForge.EVENT_BUS.post(event)) return false;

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
        ProjectileEvents.ProjectileHitEntityEvent event = new ProjectileEvents.ProjectileHitEntityEvent(
                projectile, new net.minecraft.world.phys.EntityHitResult(target), target
        );
        if (MinecraftForge.EVENT_BUS.post(event)) return false;

        // Trigger Effect Pipeline Execution
        ElementSkill skill = ElementSkillRegistry.lookup(projectile.getSkillId());
        LivingEntity caster = projectile.getCaster();

        if (skill != null && caster != null) {
            ElementSkillContext context = ElementSkillContext.of(caster, target);

            try (var pipelineScope = ElementProfiler.profile(ElementProfiler.Operation.PROJECTILE_PIPELINE)) {
                projectile.getPipeline().execute(context, skill, List.of(target));
            }

            ElementDebugManager.recordTraceStage(
                    caster.getUUID(),
                    "Projectile Collision",
                    "Projectile hit " + target.getName().getString(),
                    1_000L
            );
        }

        if (projectile.getPierceCount() > 0) {
            projectile.decrementPierce();
            return false;
        }

        projectile.destroy("Hit entity: " + target.getUUID());
        return true;
    }
}
