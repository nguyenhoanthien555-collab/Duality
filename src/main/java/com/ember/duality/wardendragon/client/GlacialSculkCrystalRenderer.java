package com.ember.duality.wardendragon.client;

import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.wardendragon.GlacialSculkCrystalEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Pure depth-tested 3D glacial sculk crystal cluster renderer for {@link GlacialSculkCrystalEntity}.
 * Visualizes the 3-stage lifecycle clearly:
 * <ol>
 *   <li><b>Forming (1.8s):</b> Crisp frost ground ring + budding icy shards signaling the dodge radius.</li>
 *   <li><b>Locked (2.0s):</b> Towering faceted translucent glacial-crystal cage enclosing the trapped area.</li>
 *   <li><b>Melting (1.5s):</b> Smooth vertical thaw &amp; translucency dissolve down to ground puddles.</li>
 * </ol>
 */
public final class GlacialSculkCrystalRenderer extends EntityRenderer<GlacialSculkCrystalEntity> {

    private static final ResourceLocation DUMMY_TEX = new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final float[] SHADE = {1.00F, 0.90F, 0.78F, 0.70F, 0.80F, 0.94F};

    public GlacialSculkCrystalRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(GlacialSculkCrystalEntity entity, float yaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        int state = entity.getCrystalState();
        float stateTicks = entity.getStateTicks() + partialTicks;
        float scaleY = GlacialSculkCrystalEntity.visualScaleFor(state, stateTicks);
        float alpha = GlacialSculkCrystalEntity.visualAlphaFor(state, stateTicks);
        if (scaleY <= 0.01F || alpha <= 0.01F) return;

        Matrix4f mat = poseStack.last().pose();

        // PASS 1: Translucent dark frost-crystal core (lets trapped players still see around them cleanly)
        VertexConsumer dark = buffer.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        if (state == GlacialSculkCrystalEntity.STATE_FORMING) {
            float p = Mth.clamp(stateTicks / GlacialSculkCrystalEntity.FORM_TICKS, 0.0F, 1.0F);
            emitFlatRing(mat, dark, 0.04F, 1.65F, (float) GlacialSculkCrystalEntity.TRAP_RADIUS, 24,
                    0.06F, 0.16F, 0.28F, 0.45F * (0.4F + 0.6F * p));
        }

        // Ring of 6 angled glacial crystal fangs forming the breakable cage
        int spires = 6;
        float ringR = state == GlacialSculkCrystalEntity.STATE_FORMING ? 1.55F : 1.12F;
        for (int i = 0; i < spires; i++) {
            float ang = i * (Mth.TWO_PI / spires) + (entity.getId() * 0.37F);
            float c = Mth.cos(ang), s = Mth.sin(ang);
            float bx = c * ringR, bz = s * ringR;
            float lean = state == GlacialSculkCrystalEntity.STATE_FORMING ? 0.15F : -0.22F;
            float h = (2.65F + (i % 2) * 0.55F) * scaleY;
            float rad = (0.46F + (i % 2) * 0.08F) * (0.65F + 0.35F * scaleY);
            emitFacetedSpire(mat, dark, bx, 0.0F, bz, c * lean, 1.0F, s * lean, h, rad, 5,
                    0.18F, 0.58F, 0.78F, 0.62F * alpha);
        }

        // PASS 2: Luminous glacial frost-white rim & forming countdown ring
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        if (state == GlacialSculkCrystalEntity.STATE_FORMING) {
            float p = Mth.clamp(stateTicks / GlacialSculkCrystalEntity.FORM_TICKS, 0.0F, 1.0F);
            float r = (float) GlacialSculkCrystalEntity.TRAP_RADIUS;
            emitFlatRing(mat, add, 0.07F, r - 0.16F, r, 28, 0.58F, 0.94F, 1.00F, 0.78F);
            float fillR = Math.max(0.15F, r * p);
            emitFlatRing(mat, add, 0.09F, Math.max(0.05F, fillR - 0.22F), fillR, 28,
                    0.85F, 0.98F, 1.00F, 0.85F);
        } else {
            // Melting / locked base ice sheen
            emitFlatRing(mat, add, 0.06F, 0.2F, 1.85F * (0.65F + 0.35F * scaleY), 24,
                    0.46F, 0.88F, 1.00F, 0.34F * alpha);
        }

        for (int i = 0; i < spires; i++) {
            float ang = i * (Mth.TWO_PI / spires) + (entity.getId() * 0.37F);
            float c = Mth.cos(ang), s = Mth.sin(ang);
            float bx = c * ringR, bz = s * ringR;
            float lean = state == GlacialSculkCrystalEntity.STATE_FORMING ? 0.15F : -0.22F;
            float h = (2.75F + (i % 2) * 0.55F) * scaleY;
            float rad = (0.50F + (i % 2) * 0.08F) * (0.65F + 0.35F * scaleY);
            emitFacetedSpire(mat, add, bx, 0.0F, bz, c * lean, 1.0F, s * lean, h, rad, 5,
                    0.66F, 0.96F, 1.00F, 0.38F * alpha);
        }

        super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);
    }

    private static void emitFacetedSpire(Matrix4f mat, VertexConsumer vc,
                                         float bx, float by, float bz,
                                         float dx, float dy, float dz,
                                         float len, float rad, int sides,
                                         float r, float g, float b, float a) {
        if (len < 0.06F || rad < 0.03F) return;
        float dLen = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = dx / dLen, ny = dy / dLen, nz = dz / dLen;
        float rx = Math.abs(ny) > 0.9F ? 1.0F : 0.0F;
        float ry = Math.abs(ny) > 0.9F ? 0.0F : 1.0F;
        float bxAxisX = -nz * ry, bxAxisY = nz * rx, bxAxisZ = nx * ry - ny * rx;
        float bl = Mth.sqrt(bxAxisX * bxAxisX + bxAxisY * bxAxisY + bxAxisZ * bxAxisZ);
        bxAxisX /= bl; bxAxisY /= bl; bxAxisZ /= bl;
        float ux = ny * bxAxisZ - nz * bxAxisY;
        float uy = nz * bxAxisX - nx * bxAxisZ;
        float uz = nx * bxAxisY - ny * bxAxisX;

        float midX = bx + nx * (len * 0.62F), midY = by + ny * (len * 0.62F), midZ = bz + nz * (len * 0.62F);
        float tipX = bx + nx * len, tipY = by + ny * len, tipZ = bz + nz * len;
        float midR = rad * 0.68F;

        for (int i = 0; i < sides; i++) {
            float a0 = i * (Mth.TWO_PI / sides);
            float a1 = (i + 1) * (Mth.TWO_PI / sides);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float p0x = bx + (bxAxisX * c0 + ux * s0) * rad;
            float p0y = by + (bxAxisY * c0 + uy * s0) * rad;
            float p0z = bz + (bxAxisZ * c0 + uz * s0) * rad;
            float p1x = bx + (bxAxisX * c1 + ux * s1) * rad;
            float p1y = by + (bxAxisY * c1 + uy * s1) * rad;
            float p1z = bz + (bxAxisZ * c1 + uz * s1) * rad;

            float m0x = midX + (bxAxisX * c0 + ux * s0) * midR;
            float m0y = midY + (bxAxisY * c0 + uy * s0) * midR;
            float m0z = midZ + (bxAxisZ * c0 + uz * s0) * midR;
            float m1x = midX + (bxAxisX * c1 + ux * s1) * midR;
            float m1y = midY + (bxAxisY * c1 + uy * s1) * midR;
            float m1z = midZ + (bxAxisZ * c1 + uz * s1) * midR;

            float sh = SHADE[i % SHADE.length];
            quad(mat, vc, p0x, p0y, p0z, p1x, p1y, p1z, m1x, m1y, m1z, m0x, m0y, m0z,
                    r * sh, g * sh, b * sh, a);
            quad(mat, vc, m0x, m0y, m0z, m1x, m1y, m1z, tipX, tipY, tipZ, tipX, tipY, tipZ,
                    Math.min(1.0F, r * sh * 1.15F), Math.min(1.0F, g * sh * 1.15F),
                    Math.min(1.0F, b * sh * 1.15F), a);
        }
    }

    private static void emitFlatRing(Matrix4f mat, VertexConsumer vc, float y, float innerR, float outerR,
                                     int segs, float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            float a0 = i * (Mth.TWO_PI / segs);
            float a1 = (i + 1) * (Mth.TWO_PI / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(mat, vc,
                    c0 * innerR, y, s0 * innerR,
                    c0 * outerR, y, s0 * outerR,
                    c1 * outerR, y, s1 * outerR,
                    c1 * innerR, y, s1 * innerR,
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
    public ResourceLocation getTextureLocation(GlacialSculkCrystalEntity entity) {
        return DUMMY_TEX;
    }
}
