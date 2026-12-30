package com.ember.duality.weapon3d.client;

import com.ember.duality.item.AegisClientAnimBridge;
import com.ember.duality.item.VoidforgedAegisItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Dedicated GeckoLib 4 renderer for {@link VoidforgedAegisItem} with exact center-pivoted 1P and
 * 3P raised blocking guard stances solving vanilla {@code item/shield_blocking.json} relative to
 * the pinned {@code voidforged_aegis.json} idle pose, plus live {@link AegisClientAnimBridge}
 * wiring so the GeckoLib {@code block} animation clip plays reliably while holding right-click.
 */
public final class VoidforgedAegisGeoRenderer extends GeoItemRenderer<VoidforgedAegisItem> {

    // Exact Ry * Rx * Rz delta quaternions solved against voidforged_aegis.json (never modifying
    // the pinned model file) and rotated around the shield center (0.5, 0.5, 0.5) rather than the
    // ItemRenderer (-0.5, -0.5, -0.5) block corner.
    private static final Quaternionf Q_1P_RH = yxzQuat(14.97F, 1.03F, -8.86F);
    private static final Quaternionf Q_1P_LH = yxzQuat(14.97F, 1.03F, 1.14F);
    private static final Quaternionf Q_3P_RH = yxzQuat(35.26F, -30.00F, 35.26F);
    private static final Quaternionf Q_3P_LH = yxzQuat(144.74F, -30.00F, -35.26F);

    private float firstRightBlend;
    private float firstLeftBlend;
    private float thirdRightBlend;
    private float thirdLeftBlend;
    private long lastFrameNanos;

    public VoidforgedAegisGeoRenderer() {
        super(new FactionWeaponGeoModel<>("voidforged_aegis"));
    }

    private static Quaternionf yxzQuat(float yawYDeg, float pitchXDeg, float rollZDeg) {
        return new Quaternionf()
                .rotateY((float) Math.toRadians(yawYDeg))
                .rotateX((float) Math.toRadians(pitchXDeg))
                .rotateZ((float) Math.toRadians(rollZDeg));
    }

    @Override
    public RenderType getRenderType(VoidforgedAegisItem animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext transformType, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        long nowNanos = System.nanoTime();
        float dt = this.lastFrameNanos == 0L ? 0.016F
                : Mth.clamp((nowNanos - this.lastFrameNanos) / 1.0e9F, 0.001F, 0.1F);
        this.lastFrameNanos = nowNanos;
        float lerpFactor = Math.min(1.0F, dt * 15.0F);

        boolean handContext = transformType == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || transformType == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || transformType == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || transformType == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        boolean blocking = handContext && mc.player != null
                && mc.player.isUsingItem()
                && mc.player.getUseItem() == stack;

        poseStack.pushPose();
        if (transformType == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) {
            this.firstRightBlend = Mth.lerp(lerpFactor, this.firstRightBlend, blocking ? 1.0F : 0.0F);
            applyCenteredGuardPose(poseStack, this.firstRightBlend, 0.615F, 0.333F, -0.050F, Q_1P_RH);
        } else if (transformType == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            this.firstLeftBlend = Mth.lerp(lerpFactor, this.firstLeftBlend, blocking ? 1.0F : 0.0F);
            applyCenteredGuardPose(poseStack, this.firstLeftBlend, -0.509F, 0.412F, 0.252F, Q_1P_LH);
        } else if (transformType == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
            this.thirdRightBlend = Mth.lerp(lerpFactor, this.thirdRightBlend, blocking ? 1.0F : 0.0F);
            applyCenteredGuardPose(poseStack, this.thirdRightBlend, 0.175F, 0.009F, 0.374F, Q_3P_RH);
        } else if (transformType == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            this.thirdLeftBlend = Mth.lerp(lerpFactor, this.thirdLeftBlend, blocking ? 1.0F : 0.0F);
            applyCenteredGuardPose(poseStack, this.thirdLeftBlend, 0.175F, 0.009F, -0.374F, Q_3P_LH);
        }

        AegisClientAnimBridge.setBlocking(blocking);
        try {
            super.renderByItem(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
        } finally {
            AegisClientAnimBridge.clear();
        }
        poseStack.popPose();
    }

    private static void applyCenteredGuardPose(PoseStack poseStack, float b,
                                               float tx, float ty, float tz, Quaternionf targetQuat) {
        if (b <= 0.005F) {
            return;
        }
        // ItemRenderer.render applied (-0.5, -0.5, -0.5) before renderByItem; re-center to (0, 0, 0)
        // so the guard rotates around the shield itself instead of orbiting the block corner.
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.translate(tx * b, ty * b, tz * b);
        poseStack.mulPose(new Quaternionf().slerp(targetQuat, b));
        poseStack.translate(-0.5F, -0.5F, -0.5F);
    }

    @Override
    public void actuallyRender(PoseStack poseStack, VoidforgedAegisItem animatable, BakedGeoModel model,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
