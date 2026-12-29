package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.reaction.entity.BloomCore;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import javax.annotation.Nonnull;

/**
 * Renderer for {@link BloomCore}: a dainty budding seed crystal with tiny opening petal tips.
 * Strictly honors the owner's mandate: no outer radius ring — just a small gentle sprouting pip
 * whose subtle bloom tells the countdown cleanly without cluttering the screen.
 */
public class BloomCoreRenderer extends EntityRenderer<BloomCore> {

    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/item/wheat_seeds.png");

    private static final float SEED_MIN = 0.045f;
    private static final float SEED_MAX = 0.11f;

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

        VertexConsumer consumer = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        PoseStack.Pose pose = poseStack.last();
        float time = entity.tickCount + partialTicks;

        int remaining = entity.getRemainingTicks();
        float charge = 1.0f - Mth.clamp((float) remaining / BloomCore.LIFETIME_TICKS, 0.0f, 1.0f);
        boolean priming = remaining <= BloomCore.PRIME_TICKS;
        float primeT = priming
                ? 1.0f - Mth.clamp((float) remaining / BloomCore.PRIME_TICKS, 0.0f, 1.0f)
                : 0.0f;

        float breathe = 0.5f + 0.5f * Mth.sin(time * 0.25f);
        float radius = priming
                ? SEED_MAX + 0.025f * primeT
                : SEED_MIN + (SEED_MAX - SEED_MIN) * charge + 0.01f * breathe;
        float alpha = priming
                ? 0.28f + 0.10f * primeT
                : 0.16f + 0.12f * charge;

        double cy = 0.28 + 0.04 * Mth.sin(time * 0.16f);
        double spin = time * 0.08;

        // Faceted seed crystal bud.
        ReactionShapes.bipyramid(pose, consumer, 0.0, cy, 0.0,
                radius * 0.72, radius * 1.15, 5, spin,
                0.38f, 0.96f, 0.44f, alpha);

        // Four delicate petal tips opening subtly as the seed nears burst.
        float petalLen = 0.06f + 0.08f * charge + 0.04f * primeT;
        float spread = 0.35f + 0.48f * charge + 0.30f * primeT;
        for (int i = 0; i < 4; i++) {
            double a = spin + Math.PI * 0.5 * i;
            ReactionShapes.crystalSpike(pose, consumer,
                    Math.cos(a) * radius * 0.45, cy - 0.01, Math.sin(a) * radius * 0.45,
                    Math.cos(a) * spread, 0.78, Math.sin(a) * spread,
                    petalLen, 0.022, 3,
                    0.62f, 1.00f, 0.58f, alpha * 0.80f);
        }
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull BloomCore entity) {
        return DEFAULT_TEXTURE;
    }
}
