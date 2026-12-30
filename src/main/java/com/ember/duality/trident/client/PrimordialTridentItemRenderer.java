package com.ember.duality.trident.client;

import com.ember.duality.trident.PrimordialTridentItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Custom GeckoLib item renderer for all nine Primordial Tridents.
 * Adds smooth first-person charge pull-back, full-charge micro-tension shimmer,
 * and subtle Awakened Tier 2 floating sway while keeping the shared model transforms authoritative.
 */
public final class PrimordialTridentItemRenderer extends GeoItemRenderer<PrimordialTridentItem> {

    private float chargeBlendRight;
    private float chargeBlendLeft;
    private long lastFrameNanos;

    public PrimordialTridentItemRenderer() {
        super(new PrimordialTridentItemModel());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext transformType, PoseStack poseStack,
                             MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = this.lastFrameNanos == 0L ? 0.016F
                : Mth.clamp((now - this.lastFrameNanos) / 1.0e9F, 0.001F, 0.1F);
        this.lastFrameNanos = now;

        boolean charging = mc.player != null
                && mc.player.isUsingItem()
                && mc.player.getUseItem() == stack;
        float chargeTicks = charging && mc.player != null ? mc.player.getTicksUsingItem() : 0.0F;
        float chargeProgress = Mth.clamp(chargeTicks / 10.0F, 0.0F, 1.0F);
        boolean awakened = PrimordialTridentItem.isAwakened(stack);

        poseStack.pushPose();
        if (transformType == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) {
            this.chargeBlendRight = Mth.lerp(Math.min(1.0F, dt * 14.0F),
                    this.chargeBlendRight, charging ? chargeProgress : 0.0F);
            applyFirstPersonMotion(poseStack, this.chargeBlendRight, 1.0F, awakened, charging && chargeProgress >= 1.0F, now);
        } else if (transformType == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
            this.chargeBlendLeft = Mth.lerp(Math.min(1.0F, dt * 14.0F),
                    this.chargeBlendLeft, charging ? chargeProgress : 0.0F);
            applyFirstPersonMotion(poseStack, this.chargeBlendLeft, -1.0F, awakened, charging && chargeProgress >= 1.0F, now);
        } else if (awakened && (transformType == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || transformType == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)) {
            float hum = Mth.sin((float) (now * 1.0e-9 * 5.0)) * 0.008F;
            poseStack.translate(0.0F, hum, 0.0F);
        }

        super.renderByItem(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
        poseStack.popPose();
    }

    private static void applyFirstPersonMotion(PoseStack poseStack, float b, float handSign,
                                               boolean awakened, boolean fullyCharged, long nowNanos) {
        if (b > 0.005F) {
            float tremor = fullyCharged ? Mth.sin((float) (nowNanos * 1.0e-9 * 36.0)) * 0.008F : 0.0F;
            poseStack.translate(0.04F * handSign * b + tremor, -0.10F * b, 0.16F * b);
            poseStack.mulPose(Axis.XP.rotationDegrees(-26.0F * b));
            poseStack.mulPose(Axis.YP.rotationDegrees(6.0F * handSign * b));
        } else if (awakened) {
            float hover = Mth.sin((float) (nowNanos * 1.0e-9 * 3.8)) * 0.009F;
            poseStack.translate(0.0F, hover, 0.0F);
        }
    }
}
