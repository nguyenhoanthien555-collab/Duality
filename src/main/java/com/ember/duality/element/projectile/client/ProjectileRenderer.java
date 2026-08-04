package com.ember.duality.element.projectile.client;

import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.projectile.SkillProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Universal entity renderer rendering projectiles dynamically based on {@link ProjectileRenderType}.
 */
public class ProjectileRenderer extends EntityRenderer<SkillProjectile> {

    private static final ResourceLocation DEFAULT_TEXTURE = new ResourceLocation("minecraft", "textures/item/fire_charge.png");

    public ProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(
            @Nonnull SkillProjectile entity,
            float yaw,
            float partialTicks,
            @Nonnull PoseStack poseStack,
            @Nonnull MultiBufferSource buffer,
            int packedLight
    ) {
        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.PROJECTILE_RENDER)) {
            super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);
            ProjectileTrailRenderer.renderTrail(entity, yaw, partialTicks, poseStack, buffer, packedLight);
        }
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull SkillProjectile entity) {
        return DEFAULT_TEXTURE;
    }
}
