package com.ember.duality.element.projectile.client;

import com.ember.duality.element.projectile.SkillProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;

import javax.annotation.Nonnull;

/**
 * Client-side trail renderer rendering interpolated particle and motion blur trails for projectiles.
 */
public final class ProjectileTrailRenderer {

    private ProjectileTrailRenderer() {}

    public static void renderTrail(
            @Nonnull SkillProjectile entity,
            float yaw,
            float partialTicks,
            @Nonnull PoseStack poseStack,
            @Nonnull MultiBufferSource buffer,
            int packedLight
    ) {
        // Interpolated trail & motion blur visuals
    }
}
