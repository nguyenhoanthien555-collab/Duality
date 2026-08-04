package com.ember.duality.element.projectile;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;

/**
 * Event hierarchy for universal projectile lifecycle events.
 */
public abstract class ProjectileEvents extends Event {

    private final SkillProjectile projectile;

    public ProjectileEvents(@Nonnull SkillProjectile projectile) {
        this.projectile = projectile;
    }

    public SkillProjectile getProjectile() {
        return projectile;
    }

    @Cancelable
    public static class ProjectileSpawnEvent extends ProjectileEvents {
        public ProjectileSpawnEvent(@Nonnull SkillProjectile projectile) {
            super(projectile);
        }
    }

    public static class ProjectileTickEvent extends ProjectileEvents {
        public ProjectileTickEvent(@Nonnull SkillProjectile projectile) {
            super(projectile);
        }
    }

    @Cancelable
    public static class ProjectileHitEntityEvent extends ProjectileEvents {
        private final EntityHitResult hitResult;
        private final LivingEntity target;

        public ProjectileHitEntityEvent(@Nonnull SkillProjectile projectile, @Nonnull EntityHitResult hitResult, @Nonnull LivingEntity target) {
            super(projectile);
            this.hitResult = hitResult;
            this.target = target;
        }

        public EntityHitResult getHitResult() { return hitResult; }
        public LivingEntity getTarget() { return target; }
    }

    @Cancelable
    public static class ProjectileHitBlockEvent extends ProjectileEvents {
        private final BlockHitResult hitResult;

        public ProjectileHitBlockEvent(@Nonnull SkillProjectile projectile, @Nonnull BlockHitResult hitResult) {
            super(projectile);
            this.hitResult = hitResult;
        }

        public BlockHitResult getHitResult() { return hitResult; }
    }

    public static class ProjectileDestroyEvent extends ProjectileEvents {
        private final String reason;

        public ProjectileDestroyEvent(@Nonnull SkillProjectile projectile, @Nonnull String reason) {
            super(projectile);
            this.reason = reason;
        }

        public String getReason() { return reason; }
    }
}
