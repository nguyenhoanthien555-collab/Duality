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
 *   <li><b>Tier 1:</b> 3.3-block sweeping razor crescent that narrows and fades with distance.</li>
 *   <li><b>Tier 2:</b> 5.3-block crescent-moon katana blade with ink-black inner core and 2 fine horn streaks.</li>
 *   <li><b>Tier 3:</b> monumental 8.8-block razor crescent-moon blade with deep lune curvature, needle-sharp
 *       horn tips, dark Eclipse core, crisp white cutting edge, 3 thin speed streaks, and a whisper-thin
 *       outer wind-cut arc staying at 100% intensity until its final 2 ticks.</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class EclipseSwordQiRenderer extends EntityRenderer<EclipseSwordQiEntity> {

    private static final int ARC_SEGMENTS = 32;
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
        // Monumental Tier 3 waves span 8.8+ blocks wide; expand culling bounds generously so horn tips never pop.
        return super.shouldRender(entity, frustum, camX, camY, camZ)
                || frustum.isVisible(entity.getBoundingBox().inflate(entity.getHalfWidth() + 3.0, 2.5, entity.getHalfWidth() + 3.0));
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
        // Smooth near-plane fade-in over first 2.0 blocks so Tier 3 horns never clip the camera.
        alpha *= Mth.clamp(traveled / 2.0f, 0.0f, 1.0f);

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
        float depth = (tier >= 3 ? 3.85f : (tier == 2 ? 2.25f : 1.25f)) * distScale;
        float thickness = (tier >= 3 ? 1.25f : (tier == 2 ? 0.72f : 0.38f)) * distScale;
        float bladeHeight = (tier >= 3 ? 0.26f : (tier == 2 ? 0.16f : 0.09f)) * distScale;

        float[][] pal = palette(stage, branch, isEcho);
        float[] primary = pal[0];
        float[] secondary = pal[1];
        float[] hotCore = pal[2];

        Matrix4f pose = poseStack.last().pose();

        // Pass 1: crisp ink-black inner crescent on ALL Tier 2 & Tier 3 waves for razor metallic contrast
        if (tier >= 2) {
            float darkAlpha = tier >= 3 ? 0.90f : (branch == 2 || stage >= 3 ? 0.70f : 0.48f);
            VertexConsumer darkVc = buffers.getBuffer(EclipseBladeRenderTypes.VFX_DARK_CORE);
            emitRazorCrescent(pose, darkVc, forward, right, up,
                    halfWidth * 0.99f, depth * 0.96f, -depth * 0.05f,
                    thickness * 0.72f, bladeHeight * 0.65f,
                    0.04f, 0.01f, 0.09f, alpha * darkAlpha);
            if (buffers instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(EclipseBladeRenderTypes.VFX_DARK_CORE);
            }
        }

        // Pass 2: additive razor katana layers, white-hot cutting edge, and fine horn speed streaks
        VertexConsumer addVc = buffers.getBuffer(EclipseBladeRenderTypes.VFX_ADDITIVE);

        // Layer A — main colored razor blade
        emitRazorCrescent(pose, addVc, forward, right, up,
                halfWidth, depth, 0.0f,
                thickness * 1.00f, bladeHeight * 0.70f,
                primary[0], primary[1], primary[2], alpha * (tier >= 3 ? 0.74f : (tier == 2 ? 0.64f : 0.68f)));

        // Layer B — secondary counter-hue accent blade (Tier 2+)
        if (tier >= 2) {
            emitRazorCrescent(pose, addVc, forward, right, up,
                    halfWidth * 0.96f, depth * 0.93f, -depth * 0.08f,
                    thickness * 0.58f, bladeHeight * 0.60f,
                    secondary[0], secondary[1], secondary[2], alpha * (tier >= 3 ? 0.64f : 0.52f));
        }

        // Layer C — razor-thin white-hot leading cutting edge ONLY
        emitRazorCrescent(pose, addVc, forward, right, up,
                halfWidth * 1.00f, depth * 1.00f, depth * 0.04f,
                thickness * 0.16f, bladeHeight * 0.24f,
                hotCore[0], hotCore[1], hotCore[2], alpha * 0.96f);

        // Layer D — razor-fine speed streaks trailing off the crescent horn tips (3 on T3, 2 on T2)
        if (tier >= 3) {
            float trailLen = 3.20f * distScale;
            float[] offsets = {-0.88f, 0.0f, 0.88f};
            for (int i = 0; i < offsets.length; i++) {
                float off = halfWidth * offsets[i];
                float startBack = (1.0f - offsets[i] * offsets[i]) * depth - depth * 0.06f;
                float w = thickness * 0.10f;
                float[] c = (i == 1) ? hotCore : (i == 0 ? primary : secondary);
                emitTrailingWing(pose, addVc, forward, right, up,
                        off, startBack, trailLen, w, 0.0f,
                        c[0], c[1], c[2], alpha * 0.58f);
            }
        } else if (tier == 2) {
            float trailLen = 1.80f * distScale;
            float[] offsets = {-0.85f, 0.85f};
            for (int i = 0; i < offsets.length; i++) {
                float off = halfWidth * offsets[i];
                float startBack = (1.0f - offsets[i] * offsets[i]) * depth - depth * 0.05f;
                float w = thickness * 0.10f;
                float[] c = i == 0 ? primary : secondary;
                emitTrailingWing(pose, addVc, forward, right, up,
                        off, startBack, trailLen, w, 0.0f,
                        c[0], c[1], c[2], alpha * 0.50f);
            }
        }

        // Layer E — Tier 3 whisper-thin outer wind-cut arc (never a fat halo balloon!)
        if (tier >= 3) {
            emitRazorCrescent(pose, addVc, forward, right, up,
                    halfWidth * 1.05f, depth * 1.05f, depth * 0.02f,
                    thickness * 0.20f, bladeHeight * 0.14f,
                    primary[0], primary[1], primary[2], alpha * 0.34f);
        }

        if (buffers instanceof MultiBufferSource.BufferSource immediate) {
            immediate.endBatch(EclipseBladeRenderTypes.VFX_ADDITIVE);
        }
    }

    /**
     * Emits a true 4-bevel diamond katana cross-section along a sharp crescent-moon arc:
     * wide sweeping blade belly at the center ({@code u = 0}) tapering steeply via
     * {@code (1 - u²)^1.75} down to needle-sharp horn tips ({@code u = ±1}).
     */
    private static void emitRazorCrescent(Matrix4f pose, VertexConsumer vc,
                                          Vector3f forward, Vector3f right, Vector3f up,
                                          float halfWidth, float depth, float forwardShift,
                                          float bandDepth, float halfHeight,
                                          float r, float g, float b, float a) {
        Vector3f pLead0 = new Vector3f(), pLead1 = new Vector3f();
        Vector3f pSpineTop0 = new Vector3f(), pSpineTop1 = new Vector3f();
        Vector3f pSpineBot0 = new Vector3f(), pSpineBot1 = new Vector3f();
        Vector3f pTrail0 = new Vector3f(), pTrail1 = new Vector3f();

        for (int i = 0; i < ARC_SEGMENTS; i++) {
            float u0 = (i / (float) ARC_SEGMENTS) * 2.0f - 1.0f;
            float u1 = ((i + 1) / (float) ARC_SEGMENTS) * 2.0f - 1.0f;
            float t0 = Math.max(0.0f, 1.0f - u0 * u0);
            float t1 = Math.max(0.0f, 1.0f - u1 * u1);
            float sharp0 = (float) Math.pow(t0, 1.75);
            float sharp1 = (float) Math.pow(t1, 1.75);

            float x0 = u0 * halfWidth, x1 = u1 * halfWidth;
            float fLead0 = forwardShift + t0 * depth;
            float fLead1 = forwardShift + t1 * depth;
            float fSpine0 = fLead0 - bandDepth * 0.22f * sharp0;
            float fSpine1 = fLead1 - bandDepth * 0.22f * sharp1;
            float fTrail0 = fLead0 - bandDepth * sharp0;
            float fTrail1 = fLead1 - bandDepth * sharp1;

            float h0 = halfHeight * sharp0;
            float h1 = halfHeight * sharp1;

            float aLead0 = a * sharp0;
            float aLead1 = a * sharp1;
            float aSpine0 = aLead0 * 0.72f;
            float aSpine1 = aLead1 * 0.72f;

            setPos(pLead0, forward, right, up, fLead0, x0, 0.0f);
            setPos(pLead1, forward, right, up, fLead1, x1, 0.0f);
            setPos(pSpineTop0, forward, right, up, fSpine0, x0, h0);
            setPos(pSpineTop1, forward, right, up, fSpine1, x1, h1);
            setPos(pSpineBot0, forward, right, up, fSpine0, x0, -h0);
            setPos(pSpineBot1, forward, right, up, fSpine1, x1, -h1);
            setPos(pTrail0, forward, right, up, fTrail0, x0, 0.0f);
            setPos(pTrail1, forward, right, up, fTrail1, x1, 0.0f);

            // Front razor top & bottom bevels (0-thickness cutting edge -> slim spine ridge)
            emitQuadDoubleSided(pose, vc, pLead0, pSpineTop0, pSpineTop1, pLead1,
                    r, g, b, aLead0, aSpine0, aSpine1, aLead1);
            emitQuadDoubleSided(pose, vc, pSpineBot0, pLead0, pLead1, pSpineBot1,
                    r, g, b, aSpine0, aLead0, aLead1, aSpine1);

            // Rear top & bottom taper faces (slim spine ridge -> clean razor trailing arc)
            emitQuadDoubleSided(pose, vc, pTrail0, pSpineTop0, pSpineTop1, pTrail1,
                    r, g, b, 0.0f, aSpine0, aSpine1, 0.0f);
            emitQuadDoubleSided(pose, vc, pSpineBot0, pTrail0, pTrail1, pSpineBot1,
                    r, g, b, aSpine0, 0.0f, 0.0f, aSpine1);
        }
    }

    private static void emitTrailingWing(Matrix4f pose, VertexConsumer vc,
                                         Vector3f forward, Vector3f right, Vector3f up,
                                         float sideOffset, float startBack, float length, float halfW,
                                         float archH, float r, float g, float b, float a) {
        Vector3f s0 = new Vector3f(), s1 = new Vector3f(), tip = new Vector3f();
        setPos(s0, forward, right, up, startBack, sideOffset - halfW, 0.0f);
        setPos(s1, forward, right, up, startBack, sideOffset + halfW, 0.0f);
        setPos(tip, forward, right, up, startBack - length, sideOffset * 1.05f, 0.0f);
        emitQuadDoubleSided(pose, vc, s0, s1, tip, tip, r, g, b, a, a, 0.0f, 0.0f);

        if (archH > 0.02f) {
            Vector3f sb = new Vector3f(), st = new Vector3f();
            setPos(sb, forward, right, up, startBack, sideOffset, -archH);
            setPos(st, forward, right, up, startBack, sideOffset, archH);
            emitQuadDoubleSided(pose, vc, sb, st, tip, tip, r, g, b, a * 0.65f, a * 0.65f, 0.0f, 0.0f);
        }
    }

    private static void emitQuadDoubleSided(Matrix4f pose, VertexConsumer vc,
                                            Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3,
                                            float r, float g, float b,
                                            float a0, float a1, float a2, float a3) {
        // Both VFX_DARK_CORE and VFX_ADDITIVE set NO_CULL; one quad avoids double-blending dark cores.
        emitQuad(pose, vc, p0, p1, p2, p3, r, g, b, a0, a1, a2, a3);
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
