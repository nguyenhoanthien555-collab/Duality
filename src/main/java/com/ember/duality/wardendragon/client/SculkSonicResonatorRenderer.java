package com.ember.duality.wardendragon.client;

import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.wardendragon.SculkSonicResonatorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Pure depth-tested 3D sculpted renderer for {@link SculkSonicResonatorEntity}:
 * floating faceted Obsidian-Sculk bipyramid monolith cradled by twin counter-rotating runic rings
 * and a pulsing teal-white core that brightens as it charges its non-homing sonic shot.
 */
public final class SculkSonicResonatorRenderer extends EntityRenderer<SculkSonicResonatorEntity> {

    private static final ResourceLocation DUMMY_TEX = new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final float[] SHADE = {1.00F, 0.88F, 0.72F, 0.65F, 0.78F, 0.92F};

    public SculkSonicResonatorRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.42F;
    }

    @Override
    public void render(SculkSonicResonatorEntity entity, float yaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        float time = entity.tickCount + partialTicks;
        float charge = entity.getChargeProgress();
        float pulse = 1.0F + 0.14F * Mth.sin(time * (0.25F + charge * 0.55F)) + 0.20F * charge;
        float bob = 0.10F * Mth.sin(time * 0.11F + entity.getId());

        poseStack.pushPose();
        try {
            poseStack.translate(0.0D, 0.95D + bob, 0.0D);

            // PASS 1: Solid sculpted 6-sided obsidian-sculk crystal shell
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(time * (0.045F + charge * 0.10F)));
            Matrix4f solidMat = poseStack.last().pose();
            VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
            emitBipyramid(solidMat, solid, 0.36F * pulse, 0.78F * pulse, 6,
                    0.06F + 0.05F * charge, 0.10F + 0.22F * charge, 0.18F + 0.25F * charge, 1.0F);
            // Twin floating obsidian cheek fins
            for (int side = -1; side <= 1; side += 2) {
                poseStack.pushPose();
                poseStack.translate(side * (0.50F + 0.06F * charge), 0.0D, 0.0D);
                poseStack.mulPose(Axis.ZP.rotation(side * (0.22F - 0.12F * charge)));
                emitBipyramid(poseStack.last().pose(), solid, 0.12F, 0.42F, 4,
                        0.08F, 0.14F, 0.24F, 1.0F);
                poseStack.popPose();
            }
            poseStack.popPose();

            // PASS 2: Dark contrast equatorial ring
            VertexConsumer dark = buffer.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotation(0.45F));
            poseStack.mulPose(Axis.YP.rotation(-time * 0.07F));
            emitRing(poseStack.last().pose(), dark, 0.56F, 0.70F, 16, 0.03F, 0.05F, 0.12F, 0.65F);
            poseStack.popPose();

            // PASS 3: Additive glowing sculk-cyan core & counter-rotating resonance halo
            VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(-time * 0.09F));
            emitBipyramid(poseStack.last().pose(), add,
                    0.42F * pulse, 0.86F * pulse, 6,
                    0.12F + 0.70F * charge, 0.92F + 0.08F * charge, 0.86F + 0.12F * charge,
                    0.34F + 0.48F * charge);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotation(0.45F));
            poseStack.mulPose(Axis.YP.rotation(time * (0.08F + charge * 0.16F)));
            emitRing(poseStack.last().pose(), add, 0.58F, 0.68F, 20,
                    0.12F + 0.72F * charge, 0.95F, 0.88F, 0.45F + 0.45F * charge);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotation(-0.55F));
            poseStack.mulPose(Axis.YP.rotation(-time * (0.06F + charge * 0.14F)));
            emitRing(poseStack.last().pose(), add, 0.68F, 0.75F, 18,
                    0.36F, 0.22F + 0.55F * charge, 0.94F, 0.35F + 0.42F * charge);
            poseStack.popPose();
        } finally {
            poseStack.popPose();
        }
        super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);
    }

    private static void emitBipyramid(Matrix4f mat, VertexConsumer vc, float radius, float halfH,
                                      int sides, float r, float g, float b, float a) {
        for (int i = 0; i < sides; i++) {
            float a0 = i * (Mth.TWO_PI / sides);
            float a1 = (i + 1) * (Mth.TWO_PI / sides);
            float x0 = Mth.cos(a0) * radius, z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius, z1 = Mth.sin(a1) * radius;
            float sh = SHADE[i % SHADE.length];
            quad(mat, vc, x0, 0.0F, z0, x1, 0.0F, z1, 0.0F, halfH, 0.0F, 0.0F, halfH, 0.0F,
                    r * sh, g * sh, b * sh, a);
            quad(mat, vc, x1, 0.0F, z1, x0, 0.0F, z0, 0.0F, -halfH, 0.0F, 0.0F, -halfH, 0.0F,
                    r * sh * 0.80F, g * sh * 0.80F, b * sh * 0.80F, a);
        }
    }

    private static void emitRing(Matrix4f mat, VertexConsumer vc, float innerR, float outerR,
                                 int segs, float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            float a0 = i * (Mth.TWO_PI / segs);
            float a1 = (i + 1) * (Mth.TWO_PI / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(mat, vc,
                    c0 * innerR, 0.0F, s0 * innerR,
                    c0 * outerR, 0.0F, s0 * outerR,
                    c1 * outerR, 0.0F, s1 * outerR,
                    c1 * innerR, 0.0F, s1 * innerR,
                    r, g, b, a);
        }
    }

    private static void quad(Matrix4f mat, VertexConsumer vc,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float x4, float y4, float z4,
                             float r, float g, float b, float a) {
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, a).endVertex();
        vc.vertex(mat, x4, y4, z4).color(r, g, b, a).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(SculkSonicResonatorEntity entity) {
        return DUMMY_TEX;
    }
}
