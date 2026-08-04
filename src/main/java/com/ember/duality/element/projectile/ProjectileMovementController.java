package com.ember.duality.element.projectile;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;

/**
 * Dedicated movement processor handling velocity vector adjustments, gravity, drag, and homing targeting every tick.
 */
public final class ProjectileMovementController {

    private ProjectileMovementController() {}

    public static void tickMovement(@Nonnull SkillProjectile projectile) {
        if (projectile == null || projectile.level().isClientSide()) return;

        ProjectileDefinition def = projectile.getDefinition();
        if (def == null) return;

        Vec3 velocity = projectile.getDeltaMovement();
        MovementType mode = def.getMovementType();

        switch (mode) {
            case NO_GRAVITY, LINEAR -> {
                // Maintain constant directional vector without gravity acceleration
                if (velocity.lengthSqr() > 0.0) {
                    velocity = velocity.normalize().scale(def.getSpeed());
                }
            }
            case NORMAL, BALLISTIC -> {
                // Apply drag & gravity acceleration
                double drag = 1.0 - def.getDrag();
                velocity = velocity.scale(drag).add(0.0, -def.getGravity(), 0.0);
            }
            case HOMING -> {
                if (def.getHomingStrength() > 0.0) {
                    LivingEntity target = findHomingTarget(projectile, def);
                    if (target != null && target.isAlive()) {
                        Vec3 toTarget = target.position().add(0, target.getEyeHeight() * 0.5, 0).subtract(projectile.position()).normalize();
                        Vec3 currentDir = velocity.normalize();
                        double strength = Math.min(1.0, def.getHomingStrength() * 0.1);
                        Vec3 newDir = currentDir.lerp(toTarget, strength).normalize();
                        velocity = newDir.scale(def.getSpeed());
                    }
                }
            }
        }

        projectile.setDeltaMovement(velocity);
        projectile.setPos(projectile.getX() + velocity.x, projectile.getY() + velocity.y, projectile.getZ() + velocity.z);
    }

    private static LivingEntity findHomingTarget(SkillProjectile projectile, ProjectileDefinition def) {
        double r = 16.0;
        AABB box = projectile.getBoundingBox().inflate(r);
        LivingEntity caster = projectile.getCaster();

        return projectile.level().getEntitiesOfClass(
                LivingEntity.class, box,
                e -> e.isAlive() && e != caster && (caster == null || !e.isAlliedTo(caster))
        ).stream().findFirst().orElse(null);
    }
}
