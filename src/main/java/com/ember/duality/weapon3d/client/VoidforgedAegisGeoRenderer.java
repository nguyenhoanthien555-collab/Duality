package com.ember.duality.weapon3d.client;

import com.ember.duality.item.VoidforgedAegisItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Dedicated GeckoLib 4 renderer for {@link VoidforgedAegisItem} with real, smooth 1P and 3P raised
 * blocking guard stances when actively holding right-click.
 */
public final class VoidforgedAegisGeoRenderer extends GeoItemRenderer<VoidforgedAegisItem> {

    private float rightBlockBlend;
    private float leftBlockBlend;
    private long lastFrameNanos;

    public VoidforgedAegisGeoRenderer() {
        super(new FactionWeaponGeoModel<>("voidforged_aegis"));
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
        float dt = this.lastFrameNanos == 0L ? 0.016f
                : Mth.clamp((nowNanos - this.lastFrameNanos) / 1.0e9f, 0.001f, 0.1f);
        this.lastFrameNanos = nowNanos;

        boolean blocking = mc.player != null
                && mc.player.isUsingItem()
                && mc.player.getUseItem() == stack;

        poseStack.pushPose();
        if (transformType == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) {
            this.rightBlockBlend = Mth.lerp(Math.min(1.0f, dt * 14.0f), this.rightBlockBlend, blocking ? 1.0f : 0.0f);
            if (this.rightBlockBlend > 0.005f) {
                float b = this.rightBlockBlend;
                poseStack.translate(-0.28f * b, 0.18f * b, 0.12f * b);
                poseStack.mulPose(Axis.YP.rotationDegrees(-28.0f * b));
                poseStack.mulPose(Axis.XP.rotationDegrees(-8.0f * b));
                poseStack.mulPose(Axis.ZP.rotationDegrees(10.0f * b));
            }
        } else if (transformType == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            this.leftBlockBlend = Mth.lerp(Math.min(1.0f, dt * 14.0f), this.leftBlockBlend, blocking ? 1.0f : 0.0f);
            if (this.leftBlockBlend > 0.005f) {
                float b = this.leftBlockBlend;
                poseStack.translate(0.28f * b, 0.18f * b, 0.12f * b);
                poseStack.mulPose(Axis.YP.rotationDegrees(28.0f * b));
                poseStack.mulPose(Axis.XP.rotationDegrees(-8.0f * b));
                poseStack.mulPose(Axis.ZP.rotationDegrees(-10.0f * b));
            }
        } else if (blocking && transformType == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
            poseStack.translate(-0.18f, 0.22f, -0.06f);
            poseStack.mulPose(Axis.YP.rotationDegrees(-42.0f));
            poseStack.mulPose(Axis.XP.rotationDegrees(-10.0f));
        } else if (blocking && transformType == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            poseStack.translate(0.18f, 0.22f, -0.06f);
            poseStack.mulPose(Axis.YP.rotationDegrees(42.0f));
            poseStack.mulPose(Axis.XP.rotationDegrees(-10.0f));
        }

        super.renderByItem(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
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
