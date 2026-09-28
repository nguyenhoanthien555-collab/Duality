package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.reaction.entity.SporeBattery;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import javax.annotation.Nonnull;

/**
 * Renderer for {@link SporeBattery}: the coded charging seed - a small chartreuse shell that
 * jitters and brightens as the charge builds, then pops. Per the 2026-09-15 owner order the wire
 * ring at the zap radius is gone ("xóa vòng bên ngoài của spore_battery"): a field of charging
 * batteries draws nothing but their seeds now, and the electric character lives in the motion -
 * the shell jitters fast where {@code BloomCoreRenderer}'s seed breathes slow, and a flickering
 * bright core sits inside where the bloom's pip stays calm. All drawn as additive geometry
 * through {@link ReactionRenderTypes#REACTION_GLOW} - depth-tested against the real world, so it
 * no longer reads through blocks - rather than particles so the charge reads at every particle
 * setting. The battery's entity position sits at the victim's mid-body.
 */
public class SporeBatteryRenderer extends EntityRenderer<SporeBattery> {

    /** Never sampled - there is no model to texture. Present only to satisfy the contract. */
    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/block/moss_block.png");

    /** Where the seed shell's growth starts: a pip, not a ball. */
    private static final float SEED_RADIUS_MIN = 0.08f;
    /** Where the growth ends at full charge. */
    private static final float SEED_RADIUS_MAX = 0.18f;

    public SporeBatteryRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull SporeBattery entity,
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
        float charge = 1.0f - Mth.clamp((float) remaining / SporeBattery.LIFETIME_TICKS, 0.0f, 1.0f);
        boolean priming = remaining <= SporeBattery.PRIME_TICKS;

        // The seed: small, growing with the charge, then jittering fast and bright through the
        // last twelve ticks - visibly about to pop.
        float jitter = priming
                ? Mth.sin(time * 1.2f) * 0.03f
                : Mth.sin(time * 0.5f) * 0.015f;
        float coreRadius;
        float coreAlpha;
        if (priming) {
            float primeT = 1.0f - Mth.clamp((float) remaining / SporeBattery.PRIME_TICKS, 0.0f, 1.0f);
            coreRadius = SEED_RADIUS_MAX + 0.04f * primeT + jitter;
            coreAlpha = 0.38f + 0.18f * primeT;
        } else {
            coreRadius = SEED_RADIUS_MIN + (SEED_RADIUS_MAX - SEED_RADIUS_MIN) * charge + jitter;
            coreAlpha = 0.16f + 0.12f * charge;
        }
        ReactionShapes.sphereShell(pose, consumer, 0.0, coreRadius, 6, 10,
                0.93f, 1.00f, 0.40f, coreAlpha);

        // The electric tell: a small bright core flickering fast inside the shell - the charge
        // buzzing, where the bloom's pip just breathes.
        float flicker = 0.5f + 0.5f * Mth.sin(time * 2.5f);
        ReactionShapes.billboard(pose, consumer, 0.0, 0.05f + 0.03f * flicker,
                1.00f, 1.00f, 0.55f, (priming ? 0.30f : 0.18f) * (0.4f + 0.6f * flicker));
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull SporeBattery entity) {
        return DEFAULT_TEXTURE;
    }
}
