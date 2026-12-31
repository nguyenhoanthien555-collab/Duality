package com.ember.duality.trident.client;

import com.ember.duality.trident.PrimordialTridentItem;
import com.ember.duality.trident.TridentClientAnimBridge;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Custom GeckoLib item renderer for all nine Primordial Tridents.
 *
 * <p>Fixes GeckoLib 4.8's null {@code DataTickets.ENTITY} on {@code GeoItem} by bridging active
 * charge/swing state through {@link TridentClientAnimBridge} so {@code COMMAND} and
 * {@code ATTACK_SLASH} play reliably in-hand, and renders a true additive emissive glow pass
 * ({@link TridentRenderTypes}) over the live animated bone hierarchy with zero {@code Sampler2}
 * warnings.
 */
public final class PrimordialTridentItemRenderer extends GeoItemRenderer<PrimordialTridentItem> {

    private float chargeBlendRight;
    private float chargeBlendLeft;
    private long lastRightNanos;
    private long lastLeftNanos;

    public PrimordialTridentItemRenderer() {
        super(new PrimordialTridentItemModel());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext transformType, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();

        boolean held = transformType == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || transformType == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || transformType == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || transformType == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        boolean charging = held && mc.player != null
                && mc.player.isUsingItem()
                && mc.player.getUseItem() == stack;
        boolean swinging = held && mc.player != null
                && mc.player.swinging
                && mc.player.getMainHandItem() == stack;
        float chargeTicks = charging && mc.player != null ? mc.player.getTicksUsingItem() : 0.0F;
        float chargeProgress = Mth.clamp(chargeTicks / 10.0F, 0.0F, 1.0F);
        boolean awakened = PrimordialTridentItem.isAwakened(stack);

        poseStack.pushPose();
        if (transformType == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) {
            float dt = this.lastRightNanos == 0L ? 0.016F
                    : Mth.clamp((now - this.lastRightNanos) / 1.0e9F, 0.001F, 0.1F);
            this.lastRightNanos = now;
            this.chargeBlendRight = Mth.lerp(Math.min(1.0F, dt * 16.0F),
                    this.chargeBlendRight, charging ? chargeProgress : 0.0F);
            applyFirstPersonMotion(poseStack, this.chargeBlendRight, 1.0F, awakened,
                    charging && chargeProgress >= 1.0F, now);
        } else if (transformType == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            float dt = this.lastLeftNanos == 0L ? 0.016F
                    : Mth.clamp((now - this.lastLeftNanos) / 1.0e9F, 0.001F, 0.1F);
            this.lastLeftNanos = now;
            this.chargeBlendLeft = Mth.lerp(Math.min(1.0F, dt * 16.0F),
                    this.chargeBlendLeft, charging ? chargeProgress : 0.0F);
            applyFirstPersonMotion(poseStack, this.chargeBlendLeft, -1.0F, awakened,
                    charging && chargeProgress >= 1.0F, now);
        } else if (awakened && (transformType == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || transformType == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)) {
            float hum = Mth.sin((float) (now * 1.0e-9 * 5.0)) * 0.012F;
            poseStack.translate(0.0F, hum, 0.0F);
        }

        TridentClientAnimBridge.set(charging, swinging, chargeProgress, awakened);
        try {
            super.renderByItem(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
        } finally {
            TridentClientAnimBridge.clear();
        }
        poseStack.popPose();
    }

    @Override
    public void actuallyRender(PoseStack poseStack, PrimordialTridentItem animatable, BakedGeoModel model,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
        if (isReRender) {
            return;
        }
        if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
            immediate.endBatch(renderType);
        }
        boolean charging = TridentClientAnimBridge.isCharging();
        boolean awakened = TridentClientAnimBridge.isAwakened();
        float time = TridentRenderTypes.animationTime(partialTick);
        float pulse = charging
                ? 0.30F + 0.08F * Mth.sin(time * 0.72F)
                : awakened
                ? 0.26F + 0.07F * Mth.sin(time * 0.34F)
                : 0.20F + 0.06F * Mth.sin(time * 0.22F);
        float gr = awakened ? 1.0F : 0.96F;
        float gg = awakened ? 0.96F : 0.96F;
        float gb = awakened ? 0.86F : 1.0F;
        TridentRenderTypes.emitModelGlow(poseStack, model, bufferSource,
                animatable.getAspect(), gr, gg, gb, Mth.clamp(pulse, 0.0F, 0.42F));
    }

    @Override
    public void renderCube(PoseStack poseStack, software.bernie.geckolib.cache.object.GeoCube cube,
                           VertexConsumer buffer, int packedLight, int packedOverlay,
                           float red, float green, float blue, float alpha) {
        com.ember.duality.client.v4.V4FastCubeRenderer.renderCube(
                poseStack, cube, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    private static void applyFirstPersonMotion(PoseStack poseStack, float b, float handSign,
                                               boolean awakened, boolean fullyCharged, long nowNanos) {
        if (b > 0.005F) {
            float tremor = fullyCharged ? Mth.sin((float) (nowNanos * 1.0e-9 * 36.0)) * 0.007F : 0.0F;
            // Pull outward and lower/away from the near plane so the trident braces cleanly beside
            // the screen edge while charging instead of blocking the top-center crosshair.
            poseStack.translate(0.16F * handSign * b + tremor, -0.22F * b, -0.14F * b);
            poseStack.mulPose(Axis.XP.rotationDegrees(-12.0F * b));
            poseStack.mulPose(Axis.YP.rotationDegrees(-6.0F * handSign * b));
        } else if (awakened) {
            float hover = Mth.sin((float) (nowNanos * 1.0e-9 * 3.8)) * 0.011F;
            poseStack.translate(0.0F, hover, 0.0F);
        }
    }
}
