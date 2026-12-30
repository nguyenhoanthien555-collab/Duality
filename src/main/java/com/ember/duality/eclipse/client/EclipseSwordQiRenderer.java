package com.ember.duality.eclipse.client;

import com.ember.duality.Duality;
import com.ember.duality.eclipse.EclipseMartialState;
import com.ember.duality.eclipse.EclipseSwordQiEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 3D coded-geometry renderer for {@link EclipseSwordQiEntity}: renders razor-sharp horizontal
 * crescent Sword-Qi waves across Tiers 1, 2, and 3 (plus Stage III Song Ảnh echo) using
 * {@link EclipseBladeRenderTypes#VFX_ADDITIVE} and {@link EclipseBladeRenderTypes#VFX_DARK_CORE}
 * with zero {@code Sampler2} warnings.
 *
 * <ul>
 *   <li><b>Tier 1:</b> slim platinum/stage crescent that narrows and fades with distance.</li>
 *   <li><b>Tier 2:</b> broad thick crescent with twin trailing wind ribbons.</li>
 *   <li><b>Tier 3:</b> monumental 3-layer 6.8-block crescent with dark Eclipse core silhouette,
 *       white-hot leading razor edge, and swirling Solar/Lunar aura staying at 100% intensity
 *       until its final 2 ticks.</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class EclipseSwordQiRenderer extends EntityRenderer<EclipseSwordQiEntity> {

    private static final int ARC_SEGMENTS = 24;
    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation(Duality.MOD_ID, "textures/eclipse/blade_aura_balanced.png");

    public EclipseSwordQiRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0f;
        this.shadowStrength = 0.0f;
    }

    @Override
    public ResourceLocation getTextureLocation(EclipseSwordQiEntity entity) {
        return WHITE_TEX;
    }

    @Override
    public boolean shouldRender(EclipseSwordQiEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        // Monumental Tier 3 waves span 6.8+ blocks wide; expand culling bounds generously so wings never pop.
        return super.shouldRender(entity, frustum, camX, camY, camZ)
                || frustum.isVisible(entity.getBoundingBox().inflate(entity.getHalfWidth() + 1.5, 2.0, entity.getHalfWidth() + 1.5));
    }

    @Override
    public void render(EclipseSwordQiEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        int tier = entity.getTier();
        int stage = entity.getStage();
        int branch = entity.getBranch();
        boolean isEcho = entity.isEcho();
        float maxRange = Math.max(1.0f, entity.getMaxRange());
        float traveled = entity.getTraveledDist() + (float) (entity.getDeltaMovement().length() * partialTick);
        float progress = Mth.clamp(traveled / maxRange, 0.0f, 1.0f);

        // Tier 1 & 2 visibly shrink & fade as their damage falls off with distance.
        // Tier 3 stays 100% full-width and blazing bright until the final 6% (~2 ticks) vanish cleanly.
        float distScale;
        float alpha;
        if (tier >= EclipseMartialState.TIER_3) {
            distScale = 1.0f;
            alpha = progress > 0.92f ? Mth.lerp((progress - 0.92f) / 0.08f, 1.0f, 0.0f) : 1.0f;
        } else if (tier == EclipseMartialState.TIER_2) {
            distScale = Mth.lerp(progress, 1.0f, 0.68f);
            alpha = Mth.lerp(progress, 0.94f, 0.55f);
        } else {
            distScale = Mth.lerp(progress, 1.0f, 0.55f);
            alpha = Mth.lerp(progress, 0.88f, 0.40f);
        }

        if (alpha <= 0.02f) return;

        Vec3 dirV = EclipseSwordQiEntity.directionFromYawPitch(entity.getDirYaw(), entity.getDirPitch());
        Vector3f forward = new Vector3f((float) dirV.x, (float) dirV.y, (float) dirV.z).normalize();
        Vector3f rawRight = new Vector3f(-forward.z, 0.0f, forward.x);
        if (rawRight.lengthSquared() < 1.0e-5f) rawRight.set(1.0f, 0.0f, 0.0f);
        else rawRight.normalize();
        Vector3f rawUp = new Vector3f(rawRight).cross(forward).normalize();

        // Slight roll (±6°) for dynamic horizontal slash feel
        float rollRad = entity.getRollDeg() * Mth.DEG_TO_RAD;
        float cr = Mth.cos(rollRad), sr = Mth.sin(rollRad);
        Vector3f right = new Vector3f(rawRight).mul(cr).add(new Vector3f(rawUp).mul(sr)).normalize();
        Vector3f up = new Vector3f(rawUp).mul(cr).sub(new Vector3f(rawRight).mul(sr)).normalize();

        float halfWidth = entity.getHalfWidth() * distScale;
        float depth = (tier >= 3 ? 2.35f : (tier == 2 ? 1.45f : 0.85f)) * distScale;
        float thickness = (tier >= 3 ? 0.62f : (tier == 2 ? 0.36f : 0.15f)) * distScale;
        float bladeHeight = (tier >= 3 ? 0.68f : (tier == 2 ? 0.34f : 0.13f)) * distScale;

        float[][] pal = palette(stage, branch, isEcho);
        float[] primary = pal[0];
        float[] secondary = pal[1];
        float[] hotCore = pal[2];

        Matrix4f pose = poseStack.last().pose();

        // Pass 1: dark silhouette core for Lunar & Stage III Tier 3 razor contrast
        if (branch == 2 || (stage >= 3 && tier >= 2)) {
            VertexConsumer darkVc = buffers.getBuffer(EclipseBladeRenderTypes.VFX_DARK_CORE);
            emitHorizontalCrescent(pose, darkVc, forward, right, up,
                    halfWidth * 1.03f, depth * 0.96f, -depth * 0.22f,
                    thickness * 0.90f, bladeHeight * 0.72f,
                    0.05f, 0.01f, 0.11f, alpha * (tier >= 3 ? 0.80f : 0.55f));
            if (buffers instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(EclipseBladeRenderTypes.VFX_DARK_CORE);
            }
        }

        // Pass 2: additive luminous blades, leading hot edge, and trailing wind ribbons
        VertexConsumer addVc = buffers.getBuffer(EclipseBladeRenderTypes.VFX_ADDITIVE);

        // Layer A — outer sweeping main aura crescent
        emitHorizontalCrescent(pose, addVc, forward, right, up,
                halfWidth, depth, 0.0f,
                thickness * 1.65f, bladeHeight * 0.55f,
                primary[0], primary[1], primary[2], alpha * (tier >= 3 ? 0.90f : 0.78f));

        // Layer B — secondary counter-hue blade (creates iconic gold+violet swirl on Stage III!)
        if (tier >= 2) {
            emitHorizontalCrescent(pose, addVc, forward, right, up,
                    halfWidth * 0.97f, depth * 0.90f, -depth * 0.16f,
                    thickness * 1.25f, bladeHeight * 0.85f,
                    secondary[0], secondary[1], secondary[2], alpha * (tier >= 3 ? 0.84f : 0.62f));
        }

        // Layer C — razor-sharp white-hot leading edge
        emitHorizontalCrescent(pose, addVc, forward, right, up,
                halfWidth * 0.99f, depth * 0.95f, depth * 0.06f,
                thickness * 0.50f, bladeHeight * 0.28f,
                hotCore[0], hotCore[1], hotCore[2], alpha * 0.96f);

        // Layer D — trailing wind-rend ribbons on Tier 2 & Tier 3
        if (tier >= 2) {
            float trailLen = tier >= 3 ? 2.65f : 1.45f;
            emitTrailingWing(pose, addVc, forward, right, up,
                    -halfWidth * 0.78f, -depth * 0.52f, trailLen, thickness * 0.52f,
                    primary[0], primary[1], primary[2], alpha * 0.60f);
            emitTrailingWing(pose, addVc, forward, right, up,
                    halfWidth * 0.78f, -depth * 0.52f, trailLen, thickness * 0.52f,
                    secondary[0], secondary[1], secondary[2], alpha * 0.60f);
        }

        // Layer E — Tier 3 monumental upper/lower vertical aura crest & outer sweeping halo
        if (tier >= 3) {
            emitHorizontalCrescent(pose, addVc, forward, right, up,
                    halfWidth * 1.06f, depth * 1.04f, -depth * 0.12f,
                    thickness * 2.15f, bladeHeight * 1.25f,
                    primary[0], primary[1], primary[2], alpha * 0.44f);
            emitHorizontalCrescent(pose, addVc, forward, right, up,
                    halfWidth * 0.92f, depth * 0.82f, -depth * 0.34f,
                    thickness * 2.40f, bladeHeight * 1.60f,
                    secondary[0], secondary[1], secondary[2], alpha * 0.34f);
        }

        if (buffers instanceof MultiBufferSource.BufferSource immediate) {
            immediate.endBatch(EclipseBladeRenderTypes.VFX_ADDITIVE);
        }
    }

    /**
     * Emits a double-sided horizontal crescent ribbon curved forward at the center and swept back
     * sharply at the tips, plus a subtle vertical thickness band so it reads solidly from ANY angle.
     */
    private static void emitHorizontalCrescent(Matrix4f pose, VertexConsumer vc,
                                               Vector3f forward, Vector3f right, Vector3f up,
                                               float halfWidth, float depth, float forwardShift,
                                               float bandDepth, float halfHeight,
                                               float r, float g, float b, float a) {
        Vector3f pLead0 = new Vector3f(), pTrail0 = new Vector3f();
        Vector3f pLead1 = new Vector3f(), pTrail1 = new Vector3f();

        for (int i = 0; i < ARC_SEGMENTS; i++) {
            float u0 = (i / (float) ARC_SEGMENTS) * 2.0f - 1.0f;
            float u1 = ((i + 1) / (float) ARC_SEGMENTS) * 2.0f - 1.0f;
            float t0 = 1.0f - u0 * u0;
            float t1 = 1.0f - u1 * u1;
            float taper0 = Math.max(0.0f, Mth.sqrt(Math.max(0.0f, t0)));
            float taper1 = Math.max(0.0f, Mth.sqrt(Math.max(0.0f, t1)));

            float x0 = u0 * halfWidth, x1 = u1 * halfWidth;
            float fLead0 = forwardShift + t0 * depth;
            float fLead1 = forwardShift + t1 * depth;
            float fTrail0 = fLead0 - bandDepth * (0.20f + 0.80f * taper0);
            float fTrail1 = fLead1 - bandDepth * (0.20f + 0.80f * taper1);

            float a0 = a * taper0;
            float a1 = a * taper1;

            // Top flat razor sheet
            setPos(pLead0, forward, right, up, fLead0, x0, halfHeight * 0.15f * taper0);
            setPos(pTrail0, forward, right, up, fTrail0, x0, -halfHeight * 0.05f * taper0);
            setPos(pLead1, forward, right, up, fLead1, x1, halfHeight * 0.15f * taper1);
            setPos(pTrail1, forward, right, up, fTrail1, x1, -halfHeight * 0.05f * taper1);

            emitQuad(pose, vc, pTrail0, pLead0, pLead1, pTrail1, r, g, b, 0.0f, a0, a1, 0.0f);
            // Reverse winding for crisp visibility from below as well
            emitQuad(pose, vc, pTrail1, pLead1, pLead0, pTrail0, r, g, b, 0.0f, a1, a0, 0.0f);

            // Vertical bevel ridge so side-on views stay thick & razor-sharp
            if (halfHeight > 0.02f) {
                float h0 = halfHeight * taper0;
                float h1 = halfHeight * taper1;
                Vector3f mid0 = new Vector3f(), mid1 = new Vector3f();
                Vector3f top0 = new Vector3f(), top1 = new Vector3f();
                Vector3f bot0 = new Vector3f(), bot1 = new Vector3f();
                float fMid0 = (fLead0 + fTrail0) * 0.5f;
                float fMid1 = (fLead1 + fTrail1) * 0.5f;
                setPos(mid0, forward, right, up, fMid0, x0, 0.0f);
                setPos(mid1, forward, right, up, fMid1, x1, 0.0f);
                setPos(top0, forward, right, up, fMid0 - bandDepth * 0.12f, x0, h0);
                setPos(top1, forward, right, up, fMid1 - bandDepth * 0.12f, x1, h1);
                setPos(bot0, forward, right, up, fMid0 - bandDepth * 0.12f, x0, -h0);
                setPos(bot1, forward, right, up, fMid1 - bandDepth * 0.12f, x1, -h1);
                emitQuad(pose, vc, bot0, mid0, mid1, bot1, r, g, b, 0.0f, a0 * 0.72f, a1 * 0.72f, 0.0f);
                emitQuad(pose, vc, mid0, top0, top1, mid1, r, g, b, a0 * 0.72f, 0.0f, 0.0f, a1 * 0.72f);
            }
        }
    }

    private static void emitTrailingWing(Matrix4f pose, VertexConsumer vc,
                                         Vector3f forward, Vector3f right, Vector3f up,
                                         float sideOffset, float startBack, float length, float halfW,
                                         float r, float g, float b, float a) {
        Vector3f s0 = new Vector3f(), s1 = new Vector3f(), tip = new Vector3f();
        setPos(s0, forward, right, up, startBack, sideOffset - halfW, 0.0f);
        setPos(s1, forward, right, up, startBack, sideOffset + halfW, 0.0f);
        setPos(tip, forward, right, up, startBack - length, sideOffset * 1.06f, 0.0f);
        vc.vertex(pose, s0.x, s0.y, s0.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, s1.x, s1.y, s1.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, tip.x, tip.y, tip.z).color(r, g, b, 0.0f).endVertex();
        vc.vertex(pose, tip.x, tip.y, tip.z).color(r, g, b, 0.0f).endVertex();
    }

    private static void setPos(Vector3f out, Vector3f fwd, Vector3f right, Vector3f up,
                               float f, float r, float u) {
        out.set(
                fwd.x * f + right.x * r + up.x * u,
                fwd.y * f + right.y * r + up.y * u,
                fwd.z * f + right.z * r + up.z * u);
    }

    private static void emitQuad(Matrix4f pose, VertexConsumer vc,
                                 Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3,
                                 float r, float g, float b,
                                 float a0, float a1, float a2, float a3) {
        vc.vertex(pose, p0.x, p0.y, p0.z).color(r, g, b, a0).endVertex();
        vc.vertex(pose, p1.x, p1.y, p1.z).color(r, g, b, a1).endVertex();
        vc.vertex(pose, p2.x, p2.y, p2.z).color(r, g, b, a2).endVertex();
        vc.vertex(pose, p3.x, p3.y, p3.z).color(r, g, b, a3).endVertex();
    }

    private static float[][] palette(int stage, int branch, boolean isEcho) {
        if (stage >= 3) {
            // Stage III Absolute: swirling Dual-Tone Solar Gold + Lunar Violet (echo inverts phase!)
            return isEcho
                    ? new float[][]{
                            {0.72f, 0.25f, 1.00f},
                            {1.00f, 0.72f, 0.18f},
                            {0.97f, 0.94f, 1.00f}}
                    : new float[][]{
                            {1.00f, 0.74f, 0.20f},
                            {0.68f, 0.22f, 1.00f},
                            {1.00f, 0.98f, 0.92f}};
        }
        if (stage == 2 && branch == 1) {
            // Stage II Solar Ascendant: burning golden sun
            return new float[][]{
                    {1.00f, 0.68f, 0.14f},
                    {1.00f, 0.90f, 0.45f},
                    {1.00f, 0.98f, 0.88f}};
        }
        if (stage == 2 && branch == 2) {
            // Stage II Lunar Descendant: cosmic void violet
            return new float[][]{
                    {0.62f, 0.18f, 1.00f},
                    {0.88f, 0.50f, 1.00f},
                    {0.96f, 0.90f, 1.00f}};
        }
        // Stage I: sleek platinum-eclipse
        return new float[][]{
                {0.88f, 0.82f, 1.00f},
                {1.00f, 0.88f, 0.62f},
                {1.00f, 0.99f, 1.00f}};
    }
}
