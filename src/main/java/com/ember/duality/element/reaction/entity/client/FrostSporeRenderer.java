package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.reaction.entity.FrostSpore;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import javax.annotation.Nonnull;

/**
 * Renderer for {@link FrostSpore}: a delicate faceted ice-flower crystal cluster inside a soft,
 * low-alpha frost halo rim echoing {@link FrostSpore#SPORE_RADIUS}. Gentle, airy, and fades out
 * cleanly before despawn.
 */
public class FrostSporeRenderer extends EntityRenderer<FrostSpore> {

    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/block/powder_snow.png");

    public FrostSporeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull FrostSpore entity,
            float yaw,
            float partialTicks,
            @Nonnull PoseStack poseStack,
            @Nonnull MultiBufferSource buffer,
            int packedLight
    ) {
        super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);

        VertexConsumer consumer = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        PoseStack.Pose pose = poseStack.last();
        float time = entity.tickCount + partialTicks;

        int remaining = entity.getRemainingTicks();
        float fadeOut = Mth.clamp(remaining / 20.0f, 0.0f, 1.0f);
        float fadeIn = Mth.clamp(time / 6.0f, 0.0f, 1.0f);
        float fade = fadeIn * fadeOut;
        float cadence = 0.5f + 0.5f * Mth.sin(time * 0.14f);

        double radius = FrostSpore.SPORE_RADIUS * FrostSpore.VISUAL_RADIUS_SCALE;

        // Soft feathered frost ground wash.
        ReactionShapes.softHaloDisc(pose, consumer, 0.04, radius * 0.94, 20,
                0.56f, 0.92f, 0.92f, (0.16f + 0.06f * cadence) * fade);

        // Crisp thin outer frost halo ring.
        ReactionShapes.softHaloRing(pose, consumer, 0.05, radius - 0.18, radius + 0.08, 22,
                0.68f, 0.98f, 0.96f, (0.28f + 0.10f * cadence) * fade);

        // Delicate ice-flower crystal cluster at center.
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * 2 * i / 3.0 + time * 0.015;
            double dist = 0.14;
            ReactionShapes.crystalSpike(pose, consumer,
                    Math.cos(a) * dist, 0.04, Math.sin(a) * dist,
                    Math.cos(a) * 0.42, 0.90, Math.sin(a) * 0.42,
                    0.42 + 0.06 * cadence, 0.068, 4,
                    0.66f, 0.96f, 0.98f, (0.36f + 0.08f * cadence) * fade);
        }
        ReactionShapes.bipyramid(pose, consumer, 0.0, 0.28 + 0.03 * cadence, 0.0,
                0.105, 0.18, 6, time * 0.04,
                0.76f, 1.00f, 0.98f, (0.34f + 0.08f * cadence) * fade);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull FrostSpore entity) {
        return DEFAULT_TEXTURE;
    }
}
