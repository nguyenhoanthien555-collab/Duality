package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.element.reaction.entity.BloomCore;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Renderer for {@link BloomCore}. Draws no geometry at all - the entire visual is the particle
 * activity emitted from the core's own client tick, exactly as {@code ProjectileRenderer} does
 * for {@code SkillProjectile}. Registering it is still mandatory: spawning an entity type with
 * no renderer crashes the client.
 */
public class BloomCoreRenderer extends EntityRenderer<BloomCore> {

    /** Never sampled - there is no model to texture. Present only to satisfy the contract. */
    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/item/wheat_seeds.png");

    public BloomCoreRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull BloomCore entity,
            float yaw,
            float partialTicks,
            @Nonnull PoseStack poseStack,
            @Nonnull MultiBufferSource buffer,
            int packedLight
    ) {
        super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull BloomCore entity) {
        return DEFAULT_TEXTURE;
    }
}
