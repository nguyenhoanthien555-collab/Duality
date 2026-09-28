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
 * Renderer for {@link BloomCore}: the coded half of the bloom seed. Since the 2026-09-14 seed
 * redesign the seed <em>is</em> the show - a small shell that starts tiny and swells gently with
 * the charge, brightens through the prime, then pops.
 *
 * <p>The 2026-09-15 owner order took it further ("cho bloom nhỏ lại hơn nữa, nhỏ gấp nhiều lần,
 * nó chỉ nên là dạng hạt nhỏ thôi"): the hairline wire ring at the burst radius is gone entirely,
 * and the shell shrank to a pip - a quarter of its old size. A bloom now reads as small falling
 * particles around a swelling seed and nothing else; the geometry's only job left is the
 * countdown, which the pip's growth still carries. All of it is additive geometry through
 * {@link ReactionRenderTypes#REACTION_GLOW} - depth-tested against the real world, so it no longer
 * reads through blocks - rather than particles, so the charge reads at every particle setting.
 * The particle palette in the core's client tick survives as forced accents.
 */
public class BloomCoreRenderer extends EntityRenderer<BloomCore> {

    /** Never sampled - there is no model to texture. Present only to satisfy the contract. */
    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/item/wheat_seeds.png");

    /** Where the seed shell's growth starts: a pip, not a ball. */
    private static final float SEED_RADIUS_MIN = 0.05f;
    /** Where the growth ends at full charge - a marble, roughly a quarter of the 09-14 seed. */
    private static final float SEED_RADIUS_MAX = 0.14f;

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

        // The seed itself: small, growing gently with the charge - one glance reads how long it
        // has left - then swelling a touch and brightening through the last twelve ticks toward
        // the pop. No ring, no pool, no telegraph: the particles are the bloom.
        float breathe = Mth.sin(time * 0.35f);
        float shellRadius;
        float shellAlpha;
        if (priming) {
            float primeT = 1.0f - Mth.clamp((float) remaining / BloomCore.PRIME_TICKS, 0.0f, 1.0f);
            shellRadius = SEED_RADIUS_MAX + 0.03f * primeT;
            shellAlpha = 0.32f + 0.18f * primeT;
        } else {
            shellRadius = SEED_RADIUS_MIN + (SEED_RADIUS_MAX - SEED_RADIUS_MIN) * charge + 0.015f * breathe;
            shellAlpha = 0.16f + 0.12f * charge + 0.03f * breathe;
        }
        ReactionShapes.sphereShell(pose, consumer, 0.35, shellRadius, 6, 10,
                0.35f, 1.00f, 0.40f, shellAlpha);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull BloomCore entity) {
        return DEFAULT_TEXTURE;
    }
}
