package com.ember.duality.skilltree.client.anim;

import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * Shared procedural 3D attached-geometry VFX renderer for all 12 anime skill choreographies.
 *
 * <p>Renders directly inside hand/bone {@link PoseStack} space in both first-person and
 * third-person views using exclusively {@link DualityVfxRenderTypes#SOLID_STREAK},
 * {@link DualityVfxRenderTypes#ADD_STREAK}, and {@link DualityVfxRenderTypes#DARK_STREAK}
 * (depth-tested, cloud-safe, zero opaque flat billboards, zero per-frame heap allocations).</p>
 *
 * <p>Dynamically scales flame reach, orb radius, bolt density, petal count, and wind-blade span
 * with Hold-V {@code powerScale} ({@code 1.0f..2.4f}).</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AnimeHandVfxHelper {

    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private AnimeHandVfxHelper() {}

    /** Backward-compatible overload defaulting {@code powerScale} to {@code 1.0f}. */
    public static void renderHandVfx(PoseStack poseStack, MultiBufferSource buffer,
                                     String branchId, boolean isMainHand,
                                     float vfxPhase, float vfxIntensity,
                                     float ageTicks, float scale) {
        renderHandVfx(poseStack, buffer, branchId, isMainHand, vfxPhase, vfxIntensity, ageTicks, scale, 1.0f);
    }

    /**
     * Renders bespoke 3D attached VFX directly around a player's main or off-hand fist/palm/weapon.
     *
     * @param poseStack    Transform already anchored at the hand/fist center.
     * @param buffer       Active {@link MultiBufferSource}.
     * @param branchId     Exact anime branch identifier from {@link AnimeAnimationCatalog}.
     * @param isMainHand   True for primary hand, false for off-hand.
     * @param vfxPhase     Normalized progression in {@code [0.0, 1.0]}.
     * @param vfxIntensity Intensity multiplier (skip if {@code <= 0.01f}).
     * @param ageTicks     Continuous animation age in ticks for smooth procedural spin/flicker.
     * @param scale        Uniform spatial scale (typically ~0.46 in 1P, ~0.72 in 3P).
     * @param powerScale   Dynamic Hold-V charge multiplier in {@code [1.0f, 2.4f]}.
     */
    public static void renderHandVfx(PoseStack poseStack, MultiBufferSource buffer,
                                     String branchId, boolean isMainHand,
                                     float vfxPhase, float vfxIntensity,
                                     float ageTicks, float scale, float powerScale) {
        if (branchId == null || vfxIntensity <= 0.01f || scale <= 0.001f) {
            return;
        }
        float pScale = Mth.clamp(powerScale, 0.8f, 2.5f);
        poseStack.pushPose();
        try {
            poseStack.scale(scale, scale, scale);
            switch (branchId) {
                case AnimeAnimationCatalog.BLACK_FLASH ->
                        renderBlackFlashHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.HEAVENLY_FLASH ->
                        renderHeavenlyFlashHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.HOLLOW_COLLAPSE ->
                        renderHollowCollapseHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.GETSUGA_ECLIPSE ->
                        renderGetsugaEclipseHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.SENBONZAKURA_BLOOM ->
                        renderSenbonzakuraHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.RASENSHURIKEN_SPIRAL ->
                        renderRasenshurikenHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.CHIDORI_RAIKIRI ->
                        renderChidoriHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.SOLAR_JUDGMENT ->
                        renderSolarJudgmentHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.CONQUEROR_WRATH ->
                        renderConquerorWrathHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.AZURE_LOTUS_DOMAIN ->
                        renderAzureLotusHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.EQUINOX_FURY_LOTUS ->
                        renderEquinoxLotusHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                case AnimeAnimationCatalog.SOVEREIGN_ASTRAL_AVATAR ->
                        renderSovereignAvatarHand(poseStack, buffer, isMainHand, vfxPhase, vfxIntensity, ageTicks, pScale);
                default -> { }
            }
        } finally {
            poseStack.popPose();
        }
    }

    /** Backward-compatible overload defaulting {@code powerScale} to {@code 1.0f}. */
    public static void renderCenterVfx(PoseStack poseStack, MultiBufferSource buffer,
                                       String branchId, float vfxPhase, float vfxIntensity,
                                       float ageTicks, float scale) {
        renderCenterVfx(poseStack, buffer, branchId, vfxPhase, vfxIntensity, ageTicks, scale, 1.0f);
    }

    /**
     * Renders shared center/between-hands phenomena (orbiting Azure/Red fusion -> Hollow Purple
     * singularity, spinning Emerald-Gold + Violet-Crimson Fire Lotus, Sovereign Astral meridian
     * crown, Conqueror impact ring).
     */
    public static void renderCenterVfx(PoseStack poseStack, MultiBufferSource buffer,
                                       String branchId, float vfxPhase, float vfxIntensity,
                                       float ageTicks, float scale, float powerScale) {
        if (branchId == null || vfxIntensity <= 0.01f || scale <= 0.001f) {
            return;
        }
        float pScale = Mth.clamp(powerScale, 0.8f, 2.5f);
        poseStack.pushPose();
        try {
            poseStack.scale(scale, scale, scale);
            switch (branchId) {
                case AnimeAnimationCatalog.HOLLOW_COLLAPSE -> {
                    if (vfxPhase >= 0.30f && vfxPhase < 0.56f) {
                        // Literally spin Azure Blue & Reversal Red spheres orbiting closer until fusion!
                        float converge = Mth.clamp((vfxPhase - 0.30f) / 0.26f, 0.0f, 1.0f);
                        renderHollowOrbitFusion(poseStack, buffer, converge, vfxIntensity, ageTicks, pScale);
                    }
                    if (vfxPhase >= 0.48f) {
                        float fuse = Mth.clamp((vfxPhase - 0.48f) / 0.18f, 0.0f, 1.0f);
                        renderHollowSingularity(poseStack, buffer, fuse, vfxIntensity, ageTicks, pScale);
                    }
                }
                case AnimeAnimationCatalog.EQUINOX_FURY_LOTUS -> {
                    if (vfxPhase >= 0.30f) {
                        float bloom = Mth.clamp((vfxPhase - 0.30f) / 0.28f, 0.0f, 1.0f);
                        renderSpinningFireLotus(poseStack, buffer, bloom, vfxIntensity, ageTicks, pScale);
                    }
                }
                case AnimeAnimationCatalog.SOVEREIGN_ASTRAL_AVATAR -> {
                    if (vfxPhase >= 0.44f) {
                        float burst = Mth.clamp((vfxPhase - 0.44f) / 0.56f, 0.0f, 1.0f);
                        renderSovereignShockwaveCrown(poseStack, buffer, burst, vfxIntensity, ageTicks, pScale);
                    }
                }
                case AnimeAnimationCatalog.CONQUEROR_WRATH -> {
                    if (vfxPhase >= 0.76f) {
                        float slam = Mth.clamp((vfxPhase - 0.76f) / 0.24f, 0.0f, 1.0f);
                        renderConquerorImpactRing(poseStack, buffer, slam, vfxIntensity, ageTicks, pScale);
                    }
                }
                default -> { }
            }
        } finally {
            poseStack.popPose();
        }
    }

    // -------------------------------------------------------------------------
    // 1. BLACK FLASH (Yuji Itadori) — Electric cyan-blue cursed flames swirling
    // tightly around right fist -> as powerScale >= 1.35f or vfxPhase >= 0.45f,
    // violently ignites into pitch-black ink core + blazing blood-crimson lightning!
    // -------------------------------------------------------------------------
    private static void renderBlackFlashHand(PoseStack poseStack, MultiBufferSource buffer,
                                             boolean isMainHand, float phase, float intensity,
                                             float age, float pScale) {
        if (!isMainHand) {
            if (phase < 0.65f) {
                float a = Mth.clamp((1.0f - phase / 0.65f) * 0.48f * intensity, 0.0f, 0.70f);
                VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
                drawTorusRing(add, poseStack.last().pose(), 0.24f * (0.9f + 0.1f * pScale), 0.032f, 12,
                        0.12f, 0.78f, 1.0f, a);
            }
            return;
        }

        float chargeNorm = Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f);
        boolean ignited = pScale >= 1.35f || phase >= 0.45f;

        // Smooth violent flicker into pitch-black + blood-crimson ignition
        float redBlend;
        if (pScale >= 1.45f || phase >= 0.54f) {
            redBlend = 1.0f;
        } else if (pScale >= 1.28f || phase >= 0.40f) {
            float localPhase = Mth.clamp((phase - 0.40f) / 0.14f, 0.0f, 1.0f);
            float localPower = Mth.clamp((pScale - 1.28f) / 0.17f, 0.0f, 1.0f);
            float base = Math.max(localPhase, localPower);
            float flicker = ((int) (age * 3.5f) & 1) == 0 ? 0.26f : -0.20f;
            redBlend = Mth.clamp(base + flicker, 0.0f, 1.0f);
        } else {
            redBlend = 0.0f;
        }

        // Electric cyan-blue (#16D8FF) -> Blood crimson (#E01438)
        float outerR = Mth.lerp(redBlend, 0.08f, 0.96f);
        float outerG = Mth.lerp(redBlend, 0.76f, 0.07f);
        float outerB = Mth.lerp(redBlend, 1.00f, 0.22f);

        float brightR = Mth.lerp(redBlend, 0.48f, 1.00f);
        float brightG = Mth.lerp(redBlend, 0.95f, 0.30f);
        float brightB = Mth.lerp(redBlend, 1.00f, 0.40f);

        Matrix4f mat = poseStack.last().pose();
        VertexConsumer dark = buffer.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);

        float growth = 1.0f + chargeNorm * 0.48f;
        float coreRadius = (0.16f + 0.10f * Mth.clamp(intensity, 0.0f, 1.6f)) * growth
                * (1.0f + 0.12f * Mth.sin(age * 1.6f));
        if (redBlend > 0.25f) {
            float darkAlpha = Mth.clamp(0.68f + 0.28f * redBlend, 0.0f, 0.98f);
            drawFacetedOrb(dark, mat, coreRadius * 0.96f, 0.02f, 0.01f, 0.03f, darkAlpha, age * 0.40f);
        } else {
            drawFacetedOrb(add, mat, coreRadius * 0.74f, 0.14f, 0.84f, 1.0f,
                    Mth.clamp(0.58f * intensity, 0.0f, 0.88f), age * 0.32f);
        }

        // 6 -> 9 spiraling 3D cursed flame tongues wrapping fist and forearm
        int tongues = 6 + (int) (chargeNorm * 3.0f);
        float flameReach = (0.44f + 0.26f * Mth.clamp(intensity, 0.0f, 1.5f)) * growth;
        float alphaOuter = Mth.clamp(0.70f * intensity, 0.0f, 0.98f);
        for (int i = 0; i < tongues; i++) {
            float baseAngle = (i / (float) tongues) * TWO_PI + age * (0.28f + 0.12f * chargeNorm);
            float r0 = 0.15f * growth;
            float x0 = Mth.cos(baseAngle) * r0;
            float y0 = Mth.sin(baseAngle) * r0;
            float z0 = -0.04f;

            float midAngle = baseAngle + 0.68f + 0.22f * Mth.sin(age * 0.95f + i);
            float r1 = (0.25f + 0.06f * Mth.sin(age * 1.35f + i * 1.7f)) * growth;
            float x1 = Mth.cos(midAngle) * r1;
            float y1 = Mth.sin(midAngle) * r1 + 0.12f * growth;
            float z1 = 0.18f * growth;

            float tipAngle = midAngle + 0.58f;
            float x2 = Mth.cos(tipAngle) * 0.14f * growth;
            float y2 = Mth.sin(tipAngle) * 0.14f * growth + flameReach * 0.56f;
            float z2 = flameReach * 0.68f;

            if (redBlend > 0.50f && (i & 1) == 0) {
                drawCrossedRibbon(dark, mat, x0, y0, z0, x1, y1, z1, 0.055f * growth, 0.032f * growth,
                        0.03f, 0.01f, 0.04f, 0.92f, 0.03f, 0.01f, 0.04f, 0.65f);
            }
            drawCrossedRibbon(add, mat, x0, y0, z0, x1, y1, z1, 0.078f * growth, 0.054f * growth,
                    brightR, brightG, brightB, alphaOuter,
                    outerR, outerG, outerB, alphaOuter * 0.74f);
            drawCrossedRibbon(add, mat, x1, y1, z1, x2, y2, z2, 0.052f * growth, 0.008f,
                    outerR, outerG, outerB, alphaOuter * 0.72f,
                    outerR, outerG, outerB, 0.05f);
        }

        // Violent pitch-black core + blazing blood-crimson jagged spatial lightning on ignition!
        if (ignited) {
            float boltPower = Mth.clamp(Math.max((phase - 0.44f) / 0.24f, (pScale - 1.32f) / 0.60f), 0.35f, 1.0f);
            int tickSeed = (int) (age * 2.1f);
            int boltCount = 5 + (int) (boltPower * 4.0f) + (int) (chargeNorm * 3.0f);
            for (int i = 0; i < boltCount; i++) {
                float theta = (i / (float) boltCount) * TWO_PI + hashSigned(tickSeed + i * 19) * 0.48f;
                float elev = hashSigned(tickSeed * 3 + i * 31) * 0.78f;
                float dx = Mth.cos(theta) * Mth.cos(elev);
                float dy = Mth.sin(elev);
                float dz = Mth.sin(theta) * Mth.cos(elev) - 0.35f;
                float len = (0.60f + 0.50f * boltPower) * growth * (0.78f + 0.35f * hash01(tickSeed + i * 47));

                drawJaggedLightning(dark, mat, 0.0f, 0.0f, -0.05f, dx, dy, dz,
                        len * 0.94f, 5, 0.15f * growth, tickSeed + i * 101, 0.048f * growth,
                        0.02f, 0.01f, 0.04f, 0.95f);
                drawJaggedLightning(add, mat, 0.0f, 0.0f, -0.05f, dx, dy, dz,
                        len, 5, 0.16f * growth, tickSeed + i * 101, 0.072f * growth,
                        1.0f, 0.08f, 0.22f, Mth.clamp(0.92f * boltPower * intensity, 0.0f, 1.0f));
            }

            if (phase >= 0.60f) {
                float ringProg = Mth.clamp((phase - 0.60f) / 0.40f, 0.0f, 1.0f);
                float ringRad = (0.30f + 1.02f * ringProg) * growth;
                float ringAlpha = Mth.clamp((1.0f - ringProg * 0.52f) * 0.88f * intensity, 0.0f, 0.98f);
                poseStack.pushPose();
                poseStack.translate(0.0f, 0.0f, -0.14f);
                poseStack.mulPose(Axis.ZP.rotationDegrees(age * 18.0f));
                Matrix4f ringMat = poseStack.last().pose();
                drawTorusRing(dark, ringMat, ringRad * 0.94f, 0.070f * growth, 18, 0.03f, 0.01f, 0.04f, ringAlpha * 0.92f);
                drawTorusRing(add, ringMat, ringRad, 0.090f * growth, 18, 1.0f, 0.09f, 0.26f, ringAlpha);
                poseStack.popPose();
            }
        }
    }

    // -------------------------------------------------------------------------
    // 2. HEAVENLY FLASH (Toji) — Inverted dark-violet spatial X-cut edge & twilight ribbons
    // -------------------------------------------------------------------------
    private static void renderHeavenlyFlashHand(PoseStack poseStack, MultiBufferSource buffer,
                                                boolean isMainHand, float phase, float intensity,
                                                float age, float pScale) {
        if (!isMainHand) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer dark = buffer.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);

        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.42f;
        float reach = (0.98f + 0.48f * phase) * growth;
        float alpha = Mth.clamp(0.86f * intensity, 0.0f, 0.98f);

        drawCrossedRibbon(dark, mat, 0.0f, 0.0f, 0.05f, 0.0f, -0.18f, -reach,
                0.062f * growth, 0.014f, 0.07f, 0.01f, 0.12f, 0.94f, 0.05f, 0.01f, 0.10f, 0.50f);
        drawCrossedRibbon(add, mat, 0.0f, 0.03f, 0.02f, 0.0f, -0.16f, -reach * 1.08f,
                0.092f * growth, 0.018f, 0.72f, 0.22f, 1.00f, alpha, 0.40f, 0.08f, 0.72f, 0.12f);

        // Inverted X-cut glint at tip during slash climax
        if (phase >= 0.45f) {
            float xLen = 0.26f * growth;
            drawCrossedRibbon(solid, mat, -xLen, -xLen, -reach * 0.55f, xLen, xLen, -reach * 0.55f,
                    0.022f, 0.008f, 0.96f, 0.92f, 1.0f, alpha, 0.78f, 0.32f, 1.0f, alpha * 0.65f);
            drawCrossedRibbon(solid, mat, -xLen, xLen, -reach * 0.55f, xLen, -xLen, -reach * 0.55f,
                    0.022f, 0.008f, 0.96f, 0.92f, 1.0f, alpha, 0.78f, 0.32f, 1.0f, alpha * 0.65f);
        }

        for (int i = 0; i < 5; i++) {
            float angle = (i / 5.0f) * TWO_PI + age * 0.52f;
            float ox = Mth.cos(angle) * 0.16f * growth;
            float oy = Mth.sin(angle) * 0.16f * growth;
            drawCrossedRibbon(add, mat, ox, oy, -0.10f, ox * 1.65f, oy * 1.65f, (0.68f + 0.34f * phase) * growth,
                    0.034f * growth, 0.005f, 0.86f, 0.26f, 1.0f, alpha * 0.74f, 0.38f, 0.08f, 0.66f, 0.0f);
        }
    }

    // -------------------------------------------------------------------------
    // 3. HOLLOW COLLAPSE (Gojo) — Azure Blue + Reversal Red orbs orbiting closer
    // until fusing into a blinding violet-white Hollow Purple singularity!
    // -------------------------------------------------------------------------
    private static void renderHollowCollapseHand(PoseStack poseStack, MultiBufferSource buffer,
                                                 boolean isMainHand, float phase, float intensity,
                                                 float age, float pScale) {
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.50f;
        if (phase < 0.54f) {
            float fade = phase < 0.42f ? 1.0f : Mth.clamp(1.0f - (phase - 0.42f) / 0.12f, 0.0f, 1.0f);
            // Off-hand = Azure Blue (#0CE2FF), Main-hand = Reversal Red (#FF2244)
            float r = isMainHand ? 1.00f : 0.06f;
            float g = isMainHand ? 0.14f : 0.86f;
            float b = isMainHand ? 0.28f : 1.00f;
            float a = Mth.clamp(0.88f * intensity * fade, 0.0f, 0.98f);
            if (a <= 0.02f) {
                return;
            }
            VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
            VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
            poseStack.pushPose();
            poseStack.translate(0.0f, 0.08f, -0.18f);
            Matrix4f mat = poseStack.last().pose();
            float rad = (0.20f + 0.07f * Mth.sin(age * 0.95f)) * growth;
            drawFacetedOrb(solid, mat, rad * 0.62f, 0.96f, 0.98f, 1.0f, a, age * 0.45f);
            drawFacetedOrb(add, mat, rad * 1.05f, r, g, b, a * 0.86f, -age * 0.38f);

            for (int ring = 0; ring < 2; ring++) {
                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotationDegrees(ring * 75.0f + age * (15.0f + ring * 9.0f)));
                poseStack.mulPose(Axis.YP.rotationDegrees(age * (20.0f - ring * 28.0f)));
                drawTorusRing(add, poseStack.last().pose(), rad * 1.52f, 0.030f * growth, 16, r, g, b, a * 0.92f);
                poseStack.popPose();
            }
            poseStack.popPose();
        } else if (isMainHand) {
            float release = Mth.clamp((phase - 0.54f) / 0.46f, 0.0f, 1.0f);
            poseStack.pushPose();
            poseStack.translate(0.0f, 0.02f, -0.26f - 0.18f * release);
            renderHollowSingularity(poseStack, buffer, 1.0f, intensity, age, pScale);
            poseStack.popPose();
        }
    }

    private static void renderHollowOrbitFusion(PoseStack poseStack, MultiBufferSource buffer,
                                                float converge, float intensity, float age, float pScale) {
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.45f;
        float orbitR = (1.0f - converge * 0.92f) * 0.42f * growth;
        float spin = age * (0.45f + converge * 0.85f);
        float orbR = (0.14f + 0.08f * converge) * growth;
        float a = Mth.clamp(0.90f * intensity * (1.0f - converge * 0.25f), 0.0f, 0.98f);

        // Azure Blue orb orbiting
        poseStack.pushPose();
        poseStack.translate(Mth.cos(spin) * orbitR, Mth.sin(spin) * orbitR * 0.55f, 0.0f);
        drawFacetedOrb(solid, poseStack.last().pose(), orbR * 0.60f, 0.92f, 0.98f, 1.0f, a, age * 0.5f);
        drawFacetedOrb(add, poseStack.last().pose(), orbR, 0.08f, 0.84f, 1.0f, a * 0.88f, -age * 0.5f);
        poseStack.popPose();

        // Reversal Red orb orbiting opposite
        poseStack.pushPose();
        poseStack.translate(-Mth.cos(spin) * orbitR, -Mth.sin(spin) * orbitR * 0.55f, 0.0f);
        drawFacetedOrb(solid, poseStack.last().pose(), orbR * 0.60f, 1.0f, 0.94f, 0.96f, a, -age * 0.5f);
        drawFacetedOrb(add, poseStack.last().pose(), orbR, 1.0f, 0.14f, 0.28f, a * 0.88f, age * 0.5f);
        poseStack.popPose();
    }

    private static void renderHollowSingularity(PoseStack poseStack, MultiBufferSource buffer,
                                                float fuse, float intensity, float age, float pScale) {
        VertexConsumer dark = buffer.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.55f;
        float rad = (0.18f + 0.26f * fuse) * growth * (1.0f + 0.09f * Mth.sin(age * 1.7f));
        float a = Mth.clamp(0.92f * intensity * fuse, 0.0f, 1.0f);
        Matrix4f mat = poseStack.last().pose();

        // Pitch-black void core + blinding violet-white singularity shell
        drawFacetedOrb(dark, mat, rad * 0.72f, 0.06f, 0.01f, 0.12f, 0.94f, age * 0.52f);
        drawFacetedOrb(solid, mat, rad * 0.44f, 0.96f, 0.92f, 1.0f, a * 0.90f, -age * 0.65f);
        drawFacetedOrb(add, mat, rad * 1.18f, 0.78f, 0.16f, 1.00f, a * 0.86f, -age * 0.42f);

        for (int i = 0; i < 3; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(i * 58.0f + age * (17.0f + i * 8.0f)));
            poseStack.mulPose(Axis.YP.rotationDegrees(i * 42.0f - age * 24.0f));
            boolean whiteCore = (i == 2);
            drawTorusRing(add, poseStack.last().pose(), rad * (1.44f + i * 0.22f), 0.038f * growth, 18,
                    whiteCore ? 0.96f : 0.82f, whiteCore ? 0.86f : 0.18f, 1.00f, a * 0.94f);
            poseStack.popPose();
        }
    }

    // -------------------------------------------------------------------------
    // 4. GETSUGA ECLIPSE (Ichigo) — Obsidian inner razor core + blazing blood-crimson
    // outer flame edge + spiraling dark reiatsu wake ribbons
    // -------------------------------------------------------------------------
    private static void renderGetsugaEclipseHand(PoseStack poseStack, MultiBufferSource buffer,
                                                 boolean isMainHand, float phase, float intensity,
                                                 float age, float pScale) {
        if (!isMainHand) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer dark = buffer.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);

        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.55f;
        float alpha = Mth.clamp(0.86f * intensity, 0.0f, 0.98f);
        int segs = 12;
        float length = (1.28f + 0.38f * phase) * growth;
        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = f0 * TWO_PI * 1.9f + age * 0.46f;
            float a1 = f1 * TWO_PI * 1.9f + age * 0.46f;
            float r0 = (0.14f + 0.09f * Mth.sin(f0 * Mth.PI)) * growth;
            float r1 = (0.14f + 0.09f * Mth.sin(f1 * Mth.PI)) * growth;

            drawCrossedRibbon(dark, mat,
                    Mth.cos(a0) * r0, f0 * length * 0.55f, -f0 * length,
                    Mth.cos(a1) * r1, f1 * length * 0.55f, -f1 * length,
                    0.070f * growth, 0.056f * growth, 0.05f, 0.01f, 0.03f, 0.92f, 0.05f, 0.01f, 0.03f, 0.80f);
            drawCrossedRibbon(add, mat,
                    Mth.cos(a0) * (r0 + 0.035f), f0 * length * 0.55f, -f0 * length,
                    Mth.cos(a1) * (r1 + 0.035f), f1 * length * 0.55f, -f1 * length,
                    0.092f * growth, 0.068f * growth, 0.98f, 0.08f, 0.14f, alpha, 0.86f, 0.04f, 0.10f, alpha * 0.74f);
        }

        if (phase >= 0.52f) {
            float arcPower = Mth.clamp((phase - 0.52f) / 0.48f, 0.0f, 1.0f);
            poseStack.pushPose();
            poseStack.translate(0.0f, 0.25f, -0.55f);
            poseStack.mulPose(Axis.ZP.rotationDegrees(-35.0f));
            drawArcRibbon(dark, poseStack.last().pose(), (0.68f + 0.36f * arcPower) * growth, 0.18f * growth,
                    12, -1.25f, 1.25f, 0.04f, 0.01f, 0.03f, alpha * 0.85f);
            drawArcRibbon(add, poseStack.last().pose(), (0.76f + 0.38f * arcPower) * growth, 0.15f * growth,
                    12, -1.25f, 1.25f, 1.0f, 0.10f, 0.18f, alpha * (1.0f - arcPower * 0.30f));
            poseStack.popPose();
        }
    }

    // -------------------------------------------------------------------------
    // 5. SENBONZAKURA BLOOM (Byakuya) — Silver-white & rose-pink 3D metallic blade-petals
    // -------------------------------------------------------------------------
    private static void renderSenbonzakuraHand(PoseStack poseStack, MultiBufferSource buffer,
                                               boolean isMainHand, float phase, float intensity,
                                               float age, float pScale) {
        if (!isMainHand) {
            return;
        }
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);

        float chargeNorm = Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f);
        int petals = 16 + (int) (chargeNorm * 8.0f);
        float spread = (0.24f + 0.85f * phase) * (1.0f + chargeNorm * 0.35f);
        float alpha = Mth.clamp(0.88f * intensity, 0.0f, 0.98f);

        for (int i = 0; i < petals; i++) {
            float t = i / (float) petals;
            float orbit = t * TWO_PI + age * (0.28f + 0.18f * phase);
            float rad = spread * (0.62f + 0.56f * ((i * 37) % 10) / 10.0f);
            float px = Mth.cos(orbit) * rad;
            float py = Mth.sin(orbit * 1.6f + i) * (0.26f + 0.28f * phase);
            float pz = -0.15f - phase * 0.55f + Mth.sin(orbit) * rad * 0.65f;

            poseStack.pushPose();
            poseStack.translate(px, py, pz);
            poseStack.mulPose(Axis.YP.rotationDegrees(orbit * Mth.RAD_TO_DEG + age * 16.0f));
            poseStack.mulPose(Axis.XP.rotationDegrees(35.0f + i * 24.0f));
            Matrix4f pm = poseStack.last().pose();
            boolean silver = (i % 3 == 0);
            drawPetalFacet(silver ? solid : add, pm, 0.090f, 0.044f,
                    silver ? 0.96f : 1.00f,
                    silver ? 0.95f : 0.60f,
                    silver ? 0.99f : 0.80f, alpha);
            poseStack.popPose();
        }
    }

    // -------------------------------------------------------------------------
    // 6. RASENSHURIKEN SPIRAL (Naruto) — Cyan-white dense core + 4 huge curved
    // razor pinwheel wind-blades scaling dynamically with Hold-V charge!
    // -------------------------------------------------------------------------
    private static void renderRasenshurikenHand(PoseStack poseStack, MultiBufferSource buffer,
                                                boolean isMainHand, float phase, float intensity,
                                                float age, float pScale) {
        float chargeNorm = Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f);
        float scaleBoost = 1.0f + chargeNorm * 0.62f;
        if (!isMainHand) {
            if (phase < 0.55f) {
                VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
                drawTorusRing(add, poseStack.last().pose(), 0.22f * scaleBoost, 0.030f, 14,
                        0.45f, 0.95f, 1.0f, Mth.clamp(0.58f * intensity, 0.0f, 0.88f));
            }
            return;
        }
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);

        float growth = Mth.clamp(0.38f + phase * 1.15f, 0.38f, 1.38f) * scaleBoost;
        float alpha = Mth.clamp(0.88f * intensity, 0.0f, 0.98f);

        poseStack.pushPose();
        poseStack.translate(0.0f, 0.20f, -0.14f);
        Matrix4f coreMat = poseStack.last().pose();

        drawFacetedOrb(solid, coreMat, 0.15f * growth, 0.90f, 0.99f, 1.0f, alpha, age * (0.85f + 0.4f * chargeNorm));
        drawFacetedOrb(add, coreMat, 0.24f * growth, 0.36f, 0.95f, 1.0f, alpha * 0.84f, -age * 0.72f);

        poseStack.mulPose(Axis.XP.rotationDegrees(18.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(age * (44.0f + 24.0f * chargeNorm)));
        Matrix4f spinMat = poseStack.last().pose();
        float bladeLen = 0.68f * growth;
        for (int b = 0; b < 4; b++) {
            float a = b * Mth.HALF_PI;
            float c0 = Mth.cos(a), s0 = Mth.sin(a);
            float aMid = a + 0.40f;
            float aTip = a + 0.86f;

            float x1 = Mth.cos(aMid) * (bladeLen * 0.56f);
            float z1 = Mth.sin(aMid) * (bladeLen * 0.56f);
            float x2 = Mth.cos(aTip) * bladeLen;
            float z2 = Mth.sin(aTip) * bladeLen;

            drawCrossedRibbon(add, spinMat, c0 * 0.14f * scaleBoost, 0.0f, s0 * 0.14f * scaleBoost, x1, 0.02f, z1,
                    0.13f * growth, 0.095f * growth,
                    0.88f, 0.99f, 1.0f, alpha, 0.40f, 0.94f, 1.0f, alpha * 0.88f);
            drawCrossedRibbon(add, spinMat, x1, 0.02f, z1, x2, 0.0f, z2,
                    0.095f * growth, 0.012f,
                    0.40f, 0.94f, 1.0f, alpha * 0.88f, 0.68f, 0.98f, 1.0f, 0.10f);
        }

        drawTorusRing(add, spinMat, bladeLen * 0.88f, 0.036f * scaleBoost, 20, 0.55f, 0.96f, 1.0f, alpha * 0.72f);
        poseStack.popPose();
    }

    // -------------------------------------------------------------------------
    // 7. CHIDORI / RAIKIRI (Sasuke/Kakashi) — Blinding white-hot electric palm core
    // + chaotic spiderweb of branching cyan-white 3D bolts scaling with Hold-V!
    // -------------------------------------------------------------------------
    private static void renderChidoriHand(PoseStack poseStack, MultiBufferSource buffer,
                                          boolean isMainHand, float phase, float intensity,
                                          float age, float pScale) {
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
        Matrix4f mat = poseStack.last().pose();
        float chargeNorm = Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f);
        float growth = 1.0f + chargeNorm * 0.48f;
        int tickSeed = (int) (age * 2.8f);

        if (!isMainHand) {
            if (phase < 0.68f) {
                int sparks = 3 + (int) (chargeNorm * 2.0f);
                for (int i = 0; i < sparks; i++) {
                    float a = (i / (float) sparks) * TWO_PI + age;
                    drawJaggedLightning(add, mat, 0.0f, 0.0f, 0.0f,
                            Mth.cos(a), Mth.sin(a) * 0.5f, -0.4f,
                            0.38f * growth, 4, 0.09f * growth, tickSeed + i * 53, 0.028f,
                            0.45f, 0.90f, 1.0f, Mth.clamp(0.68f * intensity, 0.0f, 0.92f));
                }
            }
            return;
        }

        float alpha = Mth.clamp(0.94f * intensity, 0.0f, 1.0f);
        float coreRad = (0.18f + 0.08f * Mth.sin(age * 2.6f)) * growth;
        drawFacetedOrb(solid, mat, coreRad * 0.74f, 0.96f, 0.99f, 1.0f, alpha, age * 0.95f);
        drawFacetedOrb(add, mat, coreRad * 1.24f, 0.24f, 0.80f, 1.0f, alpha * 0.88f, -age * 0.85f);

        int bolts = 9 + (int) (chargeNorm * 6.0f);
        for (int i = 0; i < bolts; i++) {
            float az = (i / (float) bolts) * TWO_PI + hashSigned(tickSeed + i * 17) * 0.6f;
            float el = hashSigned(tickSeed * 5 + i * 29) * 0.95f;
            float dx = Mth.cos(az) * Mth.cos(el);
            float dy = Mth.sin(el);
            float dz = Mth.sin(az) * Mth.cos(el) - 0.22f;
            float len = (0.56f + 0.44f * phase + 0.26f * hash01(tickSeed + i * 41)) * growth;

            drawJaggedLightning(solid, mat, 0.0f, 0.0f, -0.04f, dx, dy, dz,
                    len * 0.84f, 5, 0.14f * growth, tickSeed + i * 73, 0.028f * growth,
                    0.96f, 0.99f, 1.0f, alpha);
            drawJaggedLightning(add, mat, 0.0f, 0.0f, -0.04f, dx, dy, dz,
                    len, 5, 0.16f * growth, tickSeed + i * 73, 0.058f * growth,
                    0.18f, 0.76f, 1.0f, alpha * 0.90f);
        }
    }

    // -------------------------------------------------------------------------
    // 8. SOLAR JUDGMENT (Yoriichi/Vergil) — Orange-gold-crimson fire-dragon coils
    // interlaced with translucent cyan-white dimensional glass-shatter slash shards
    // -------------------------------------------------------------------------
    private static void renderSolarJudgmentHand(PoseStack poseStack, MultiBufferSource buffer,
                                                boolean isMainHand, float phase, float intensity,
                                                float age, float pScale) {
        if (!isMainHand) {
            return;
        }
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        Matrix4f mat = poseStack.last().pose();
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.45f;
        float alpha = Mth.clamp(0.90f * intensity, 0.0f, 0.98f);

        float bladeLen = (1.24f + 0.34f * phase) * growth;
        for (int i = 0; i < 10; i++) {
            float f0 = i / 10.0f;
            float f1 = (i + 1) / 10.0f;
            float a0 = f0 * TWO_PI * 1.8f + age * 0.48f;
            float a1 = f1 * TWO_PI * 1.8f + age * 0.48f;
            float rad = (0.12f + 0.07f * Mth.sin(f0 * Mth.PI)) * growth;
            drawCrossedRibbon(add, mat,
                    Mth.cos(a0) * rad, Mth.sin(a0) * rad, -f0 * bladeLen,
                    Mth.cos(a1) * rad, Mth.sin(a1) * rad, -f1 * bladeLen,
                    0.082f * growth, 0.050f * growth,
                    1.00f, 0.84f, 0.28f, alpha,
                    1.00f, 0.22f, 0.06f, alpha * 0.78f);
        }

        if (phase >= 0.30f) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(age * 30.0f));
            drawArcRibbon(add, poseStack.last().pose(), (0.80f + 0.30f * phase) * growth, 0.13f * growth,
                    12, -1.5f, 1.5f, 1.0f, 0.62f, 0.08f, alpha * 0.88f);
            // Interlaced crisp cyan-white Vergil dimensional glass-shatter arc
            drawArcRibbon(add, poseStack.last().pose(), (0.68f + 0.24f * phase) * growth, 0.055f * growth,
                    12, -1.3f, 1.3f, 0.76f, 0.96f, 1.0f, alpha * 0.92f);
            poseStack.popPose();
        }
    }

    // -------------------------------------------------------------------------
    // 9. CONQUEROR WRATH (Luffy/Shanks) — Obsidian Haki coat + crimson lightning
    // -------------------------------------------------------------------------
    private static void renderConquerorWrathHand(PoseStack poseStack, MultiBufferSource buffer,
                                                 boolean isMainHand, float phase, float intensity,
                                                 float age, float pScale) {
        VertexConsumer dark = buffer.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        Matrix4f mat = poseStack.last().pose();
        float chargeNorm = Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f);
        float growth = 1.0f + chargeNorm * 0.48f;
        float alpha = Mth.clamp(0.90f * intensity, 0.0f, 0.98f);
        int tickSeed = (int) (age * 2.2f) + (isMainHand ? 11 : 79);

        float r = (0.22f + 0.07f * phase) * growth;
        drawFacetedOrb(dark, mat, r, 0.04f, 0.01f, 0.04f, 0.95f, age * 0.32f);
        drawTorusRing(dark, mat, r * 1.44f, 0.056f * growth, 16, 0.05f, 0.01f, 0.04f, 0.90f);
        drawTorusRing(add, mat, r * 1.54f, 0.050f * growth, 16, 1.0f, 0.08f, 0.24f, alpha * 0.92f);

        int bolts = (isMainHand ? 5 : 4) + (int) (chargeNorm * 4.0f);
        for (int i = 0; i < bolts; i++) {
            float a = (i / (float) bolts) * TWO_PI + hashSigned(tickSeed + i * 23) * 0.5f;
            float el = hashSigned(tickSeed + i * 41) * 0.8f;
            float dx = Mth.cos(a) * Mth.cos(el);
            float dy = Mth.sin(el);
            float dz = Mth.sin(a) * Mth.cos(el);
            float len = (0.50f + 0.44f * phase) * growth;

            drawJaggedLightning(dark, mat, 0.0f, 0.0f, 0.0f, dx, dy, dz,
                    len * 0.92f, 4, 0.13f * growth, tickSeed + i * 67, 0.044f * growth,
                    0.03f, 0.01f, 0.04f, 0.94f);
            drawJaggedLightning(add, mat, 0.0f, 0.0f, 0.0f, dx, dy, dz,
                    len, 4, 0.14f * growth, tickSeed + i * 67, 0.066f * growth,
                    1.0f, 0.09f, 0.24f, alpha);
        }
    }

    private static void renderConquerorImpactRing(PoseStack poseStack, MultiBufferSource buffer,
                                                  float slam, float intensity, float age, float pScale) {
        VertexConsumer dark = buffer.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.50f;
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(78.0f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 10.0f));
        Matrix4f mat = poseStack.last().pose();
        float rad = (0.36f + 1.02f * slam) * growth;
        float a = Mth.clamp((1.0f - slam * 0.45f) * 0.92f * intensity, 0.0f, 0.98f);
        drawTorusRing(dark, mat, rad * 0.94f, 0.075f * growth, 20, 0.04f, 0.01f, 0.04f, a * 0.94f);
        drawTorusRing(add, mat, rad, 0.095f * growth, 20, 1.0f, 0.09f, 0.24f, a);
        poseStack.popPose();
    }

    // -------------------------------------------------------------------------
    // 10. AZURE LOTUS DOMAIN (Han Li/Wang Lin) — Jade-gold mandala seal + 6 flying sword needles
    // -------------------------------------------------------------------------
    private static void renderAzureLotusHand(PoseStack poseStack, MultiBufferSource buffer,
                                             boolean isMainHand, float phase, float intensity,
                                             float age, float pScale) {
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.38f;
        float alpha = Mth.clamp(0.88f * intensity, 0.0f, 0.98f);

        if (!isMainHand) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 10.0f));
            drawTorusRing(add, poseStack.last().pose(), 0.24f * growth, 0.028f, 14, 0.08f, 0.92f, 0.68f, alpha * 0.68f);
            poseStack.popPose();
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.0f, 0.12f, -0.18f);
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 14.0f));
        drawTorusRing(add, poseStack.last().pose(), (0.34f + 0.12f * phase) * growth, 0.036f, 18,
                0.08f, 0.94f, 0.68f, alpha);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 30.0f));
        drawTorusRing(add, poseStack.last().pose(), (0.22f + 0.08f * phase) * growth, 0.026f, 14,
                1.00f, 0.86f, 0.38f, alpha * 0.92f);

        Matrix4f mat = poseStack.last().pose();
        for (int i = 0; i < 6; i++) {
            float a = (i / 6.0f) * TWO_PI;
            float rad = (0.32f + 0.14f * phase) * growth;
            float cx = Mth.cos(a) * rad;
            float cy = Mth.sin(a) * rad;
            drawCrossedRibbon(add, mat, cx, cy, 0.10f, cx, cy, -(0.36f + 0.18f * phase) * growth,
                    0.034f, 0.005f,
                    1.00f, 0.92f, 0.56f, alpha,
                    0.08f, 0.94f, 0.68f, alpha * 0.72f);
        }
        poseStack.popPose();
    }

    // -------------------------------------------------------------------------
    // 11. EQUINOX FURY LOTUS (Xiao Yan — BTTH) — Left Emerald-Gold flame +
    // Right Violet-Crimson flame -> Center multi-layered 3D spinning Fire Lotus
    // framed by fractured spatial rings!
    // -------------------------------------------------------------------------
    private static void renderEquinoxLotusHand(PoseStack poseStack, MultiBufferSource buffer,
                                               boolean isMainHand, float phase, float intensity,
                                               float age, float pScale) {
        if (phase > 0.72f) {
            return;
        }
        float fade = phase < 0.56f ? 1.0f : Mth.clamp(1.0f - (phase - 0.56f) / 0.16f, 0.0f, 1.0f);
        float alpha = Mth.clamp(0.86f * intensity * fade, 0.0f, 0.96f);
        if (alpha <= 0.02f) {
            return;
        }
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.45f;

        // Off-hand = Emerald-Gold (#26E694 / #FFD24C), Main-hand = Violet-Crimson (#C42498)
        float r = isMainHand ? 0.88f : 0.18f;
        float g = isMainHand ? 0.16f : 0.92f;
        float b = isMainHand ? 0.68f : 0.56f;

        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        poseStack.pushPose();
        poseStack.translate(0.0f, 0.08f, -0.14f);
        Matrix4f mat = poseStack.last().pose();
        drawFacetedOrb(add, mat, 0.18f * growth, r, g, b, alpha, age * 0.45f);
        for (int i = 0; i < 4; i++) {
            float a = (i * Mth.HALF_PI) + age * 0.38f;
            drawCrossedRibbon(add, mat,
                    Mth.cos(a) * 0.12f * growth, 0.0f, Mth.sin(a) * 0.12f * growth,
                    Mth.cos(a + 0.7f) * 0.22f * growth, 0.30f * growth, Mth.sin(a + 0.7f) * 0.22f * growth,
                    0.058f * growth, 0.008f, 1.0f, 0.90f, 0.54f, alpha, r, g, b, 0.08f);
        }
        poseStack.popPose();
    }

    private static void renderSpinningFireLotus(PoseStack poseStack, MultiBufferSource buffer,
                                                float bloom, float intensity, float age, float pScale) {
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);

        float chargeNorm = Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f);
        float alpha = Mth.clamp(0.92f * intensity * bloom, 0.0f, 0.98f);
        float lotusScale = (0.46f + 0.68f * bloom) * (1.0f + chargeNorm * 0.52f);

        poseStack.pushPose();
        poseStack.scale(lotusScale, lotusScale, lotusScale);
        poseStack.mulPose(Axis.XP.rotationDegrees(22.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(age * (26.0f + 14.0f * chargeNorm)));

        // Blinding white-gold heart
        drawFacetedOrb(solid, poseStack.last().pose(), 0.15f, 1.0f, 0.96f, 0.76f, alpha, age * 0.65f);
        drawFacetedOrb(add, poseStack.last().pose(), 0.24f, 0.32f, 0.96f, 0.62f, alpha * 0.72f, -age * 0.52f);

        // Outer tier: 8 alternating Emerald-Gold & Violet-Crimson 3D lotus petals
        for (int i = 0; i < 8; i++) {
            boolean emerald = (i % 2 == 0);
            float r = emerald ? 0.20f : 0.92f;
            float g = emerald ? 0.94f : 0.16f;
            float b = emerald ? 0.56f : 0.62f;

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(i * 45.0f));
            poseStack.mulPose(Axis.XP.rotationDegrees(-32.0f - 18.0f * bloom));
            poseStack.translate(0.0f, 0.06f, -0.26f);
            drawPetalFacet(add, poseStack.last().pose(), 0.28f, 0.13f, r, g, b, alpha);
            drawPetalFacet(solid, poseStack.last().pose(), 0.15f, 0.065f, 1.0f, 0.88f, 0.42f, alpha * 0.78f);
            poseStack.popPose();
        }

        // Inner upright crown tier: 6 golden-crimson inner petals
        for (int i = 0; i < 6; i++) {
            boolean gold = (i % 2 == 0);
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(i * 60.0f + 22.0f));
            poseStack.mulPose(Axis.XP.rotationDegrees(-54.0f - 10.0f * bloom));
            poseStack.translate(0.0f, 0.08f, -0.16f);
            drawPetalFacet(add, poseStack.last().pose(), 0.18f, 0.085f,
                    gold ? 1.00f : 0.86f, gold ? 0.84f : 0.18f, gold ? 0.28f : 0.92f, alpha * 0.92f);
            poseStack.popPose();
        }

        // Fractured spatial containment rings framing the Fire Lotus
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(72.0f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 18.0f));
        drawTorusRing(add, poseStack.last().pose(), 0.56f, 0.026f, 18, 1.0f, 0.86f, 0.36f, alpha * 0.78f);
        poseStack.popPose();

        poseStack.popPose();
    }

    // -------------------------------------------------------------------------
    // 12. SOVEREIGN ASTRAL AVATAR (Shi Hao/Wukong) — Golden meridian bands & crown
    // -------------------------------------------------------------------------
    private static void renderSovereignAvatarHand(PoseStack poseStack, MultiBufferSource buffer,
                                                  boolean isMainHand, float phase, float intensity,
                                                  float age, float pScale) {
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        Matrix4f mat = poseStack.last().pose();
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.40f;
        float alpha = Mth.clamp(0.88f * intensity, 0.0f, 0.98f);

        float rad = (0.20f + 0.14f * phase) * growth;
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees((isMainHand ? 1.0f : -1.0f) * age * 20.0f));
        drawTorusRing(add, poseStack.last().pose(), rad, 0.038f, 16, 1.0f, 0.84f, 0.24f, alpha);
        poseStack.popPose();

        if (phase >= 0.48f) {
            drawCrossedRibbon(add, mat, 0.0f, 0.0f, 0.0f, 0.0f, 0.46f * growth, -0.46f * growth,
                    0.078f * growth, 0.012f, 1.0f, 0.96f, 0.78f, alpha, 1.0f, 0.82f, 0.22f, 0.12f);
        }
    }

    private static void renderSovereignShockwaveCrown(PoseStack poseStack, MultiBufferSource buffer,
                                                      float burst, float intensity, float age, float pScale) {
        VertexConsumer add = buffer.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        VertexConsumer solid = buffer.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
        float growth = 1.0f + Mth.clamp((pScale - 1.0f) / 1.4f, 0.0f, 1.0f) * 0.45f;
        float alpha = Mth.clamp((1.0f - burst * 0.42f) * 0.92f * intensity, 0.0f, 1.0f);
        float rad = (0.34f + 0.98f * burst) * growth;

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 12.0f));
        drawTorusRing(add, poseStack.last().pose(), rad, 0.078f * growth, 22, 1.0f, 0.84f, 0.24f, alpha);
        poseStack.mulPose(Axis.XP.rotationDegrees(62.0f));
        drawTorusRing(add, poseStack.last().pose(), rad * 0.82f, 0.056f * growth, 20, 1.0f, 0.96f, 0.78f, alpha * 0.90f);

        Matrix4f mat = poseStack.last().pose();
        for (int i = 0; i < 8; i++) {
            float a = (i / 8.0f) * TWO_PI + age * 0.15f;
            float dx = Mth.cos(a);
            float dy = Mth.sin(a);
            float len = (0.46f + 0.84f * burst) * growth;
            drawCrossedRibbon(i % 2 == 0 ? solid : add, mat,
                    dx * 0.14f, dy * 0.14f, 0.0f,
                    dx * len, dy * len, -0.18f * burst,
                    0.068f * growth, 0.008f,
                    1.0f, 0.97f, 0.84f, alpha,
                    1.0f, 0.82f, 0.22f, 0.05f);
        }
        poseStack.popPose();
    }

    // =========================================================================
    // Procedural 3D Geometry Primitives (ZERO billboards, ZERO heap churn)
    // =========================================================================

    private static void drawCrossedRibbon(VertexConsumer vc, Matrix4f mat,
                                          float x0, float y0, float z0,
                                          float x1, float y1, float z1,
                                          float halfW0, float halfW1,
                                          float r0, float g0, float b0, float a0,
                                          float r1, float g1, float b1, float a1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-5f) {
            return;
        }
        dx /= len;
        dy /= len;
        dz /= len;

        float ux = Math.abs(dy) > 0.92f ? 1.0f : 0.0f;
        float uy = Math.abs(dy) > 0.92f ? 0.0f : 1.0f;
        float uz = 0.0f;

        float sx = dy * uz - dz * uy;
        float sy = dz * ux - dx * uz;
        float sz = dx * uy - dy * ux;
        float sLen = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (sLen < 1.0e-5f) {
            return;
        }
        sx /= sLen;
        sy /= sLen;
        sz /= sLen;

        float tx = dy * sz - dz * sy;
        float ty = dz * sx - dx * sz;
        float tz = dx * sy - dy * sx;

        emitQuad(vc, mat,
                x0 - sx * halfW0, y0 - sy * halfW0, z0 - sz * halfW0, r0, g0, b0, a0,
                x0 + sx * halfW0, y0 + sy * halfW0, z0 + sz * halfW0, r0, g0, b0, a0,
                x1 + sx * halfW1, y1 + sy * halfW1, z1 + sz * halfW1, r1, g1, b1, a1,
                x1 - sx * halfW1, y1 - sy * halfW1, z1 - sz * halfW1, r1, g1, b1, a1);

        emitQuad(vc, mat,
                x0 - tx * halfW0, y0 - ty * halfW0, z0 - tz * halfW0, r0, g0, b0, a0,
                x0 + tx * halfW0, y0 + ty * halfW0, z0 + tz * halfW0, r0, g0, b0, a0,
                x1 + tx * halfW1, y1 + ty * halfW1, z1 + tz * halfW1, r1, g1, b1, a1,
                x1 - tx * halfW1, y1 - ty * halfW1, z1 - tz * halfW1, r1, g1, b1, a1);
    }

    private static void drawFacetedOrb(VertexConsumer vc, Matrix4f mat, float radius,
                                       float r, float g, float b, float a, float spinRad) {
        int segs = 8;
        float yMid = radius * 0.55f;
        float rMid = radius * 0.84f;
        for (int i = 0; i < segs; i++) {
            float a0 = spinRad + (i / (float) segs) * TWO_PI;
            float a1 = spinRad + ((i + 1) / (float) segs) * TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            emitQuad(vc, mat,
                    c0 * rMid, -yMid, s0 * rMid, r, g, b, a * 0.90f,
                    c1 * rMid, -yMid, s1 * rMid, r, g, b, a * 0.90f,
                    c1 * rMid, yMid, s1 * rMid, r, g, b, a * 0.90f,
                    c0 * rMid, yMid, s0 * rMid, r, g, b, a * 0.90f);

            emitQuad(vc, mat,
                    c0 * rMid, yMid, s0 * rMid, r, g, b, a * 0.85f,
                    c1 * rMid, yMid, s1 * rMid, r, g, b, a * 0.85f,
                    0.0f, radius, 0.0f, r, g, b, a,
                    0.0f, radius, 0.0f, r, g, b, a);

            emitQuad(vc, mat,
                    0.0f, -radius, 0.0f, r, g, b, a,
                    0.0f, -radius, 0.0f, r, g, b, a,
                    c1 * rMid, -yMid, s1 * rMid, r, g, b, a * 0.85f,
                    c0 * rMid, -yMid, s0 * rMid, r, g, b, a * 0.85f);
        }
    }

    private static void drawTorusRing(VertexConsumer vc, Matrix4f mat, float radius, float thickness,
                                      int segments, float r, float g, float b, float a) {
        float inner = Math.max(0.01f, radius - thickness * 0.5f);
        float outer = radius + thickness * 0.5f;
        float halfZ = thickness * 0.35f;

        for (int i = 0; i < segments; i++) {
            float a0 = (i / (float) segments) * TWO_PI;
            float a1 = ((i + 1) / (float) segments) * TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            emitQuad(vc, mat,
                    c0 * inner, s0 * inner, 0.0f, r, g, b, a,
                    c0 * outer, s0 * outer, 0.0f, r, g, b, a * 0.65f,
                    c1 * outer, s1 * outer, 0.0f, r, g, b, a * 0.65f,
                    c1 * inner, s1 * inner, 0.0f, r, g, b, a);

            emitQuad(vc, mat,
                    c0 * radius, s0 * radius, -halfZ, r, g, b, a * 0.78f,
                    c0 * radius, s0 * radius, halfZ, r, g, b, a * 0.78f,
                    c1 * radius, s1 * radius, halfZ, r, g, b, a * 0.78f,
                    c1 * radius, s1 * radius, -halfZ, r, g, b, a * 0.78f);
        }
    }

    private static void drawArcRibbon(VertexConsumer vc, Matrix4f mat, float radius, float width,
                                      int segments, float startRad, float endRad,
                                      float r, float g, float b, float a) {
        for (int i = 0; i < segments; i++) {
            float f0 = i / (float) segments;
            float f1 = (i + 1) / (float) segments;
            float a0 = Mth.lerp(f0, startRad, endRad);
            float a1 = Mth.lerp(f1, startRad, endRad);
            float taper0 = Mth.sin(f0 * Mth.PI);
            float taper1 = Mth.sin(f1 * Mth.PI);

            float in0 = radius - width * 0.5f * taper0;
            float out0 = radius + width * 0.5f * taper0;
            float in1 = radius - width * 0.5f * taper1;
            float out1 = radius + width * 0.5f * taper1;

            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            emitQuad(vc, mat,
                    s0 * in0, 0.0f, -c0 * in0, r, g, b, a * taper0,
                    s0 * out0, 0.0f, -c0 * out0, r, g, b, a * 0.45f * taper0,
                    s1 * out1, 0.0f, -c1 * out1, r, g, b, a * 0.45f * taper1,
                    s1 * in1, 0.0f, -c1 * in1, r, g, b, a * taper1);
        }
    }

    private static void drawPetalFacet(VertexConsumer vc, Matrix4f mat, float length, float halfWidth,
                                       float r, float g, float b, float a) {
        float midZ = -length * 0.45f;
        float lift = halfWidth * 0.25f;
        emitQuad(vc, mat,
                0.0f, 0.0f, 0.0f, r, g, b, a,
                -halfWidth, lift, midZ, r, g, b, a * 0.90f,
                0.0f, 0.0f, -length, r, g, b, a * 0.55f,
                halfWidth, lift, midZ, r, g, b, a * 0.90f);
    }

    private static void drawJaggedLightning(VertexConsumer vc, Matrix4f mat,
                                            float sx, float sy, float sz,
                                            float dx, float dy, float dz,
                                            float length, int segments, float jitter,
                                            int seed, float width,
                                            float r, float g, float b, float a) {
        float dLen = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (dLen < 1.0e-5f) {
            return;
        }
        dx /= dLen;
        dy /= dLen;
        dz /= dLen;

        float px = sx, py = sy, pz = sz;
        for (int i = 1; i <= segments; i++) {
            float f = i / (float) segments;
            float env = Mth.sin(f * Mth.PI);
            float jx = hashSigned(seed + i * 31) * jitter * env;
            float jy = hashSigned(seed + i * 59 + 7) * jitter * env;
            float jz = hashSigned(seed + i * 97 + 13) * jitter * env;

            float nx = sx + dx * (length * f) + jx;
            float ny = sy + dy * (length * f) + jy;
            float nz = sz + dz * (length * f) + jz;

            float w0 = width * (1.0f - (i - 1) / (float) segments * 0.72f);
            float w1 = width * (1.0f - f * 0.80f);
            float a0 = a * (1.0f - (i - 1) / (float) segments * 0.45f);
            float a1 = a * (1.0f - f * 0.65f);

            drawCrossedRibbon(vc, mat, px, py, pz, nx, ny, nz, w0, w1, r, g, b, a0, r, g, b, a1);
            px = nx;
            py = ny;
            pz = nz;
        }
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f mat,
                                 float x0, float y0, float z0, float r0, float g0, float b0, float a0,
                                 float x1, float y1, float z1, float r1, float g1, float b1, float a1,
                                 float x2, float y2, float z2, float r2, float g2, float b2, float a2,
                                 float x3, float y3, float z3, float r3, float g3, float b3, float a3) {
        vc.vertex(mat, x0, y0, z0).color(r0, g0, b0, a0).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r1, g1, b1, a1).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r2, g2, b2, a2).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r3, g3, b3, a3).endVertex();
    }

    private static float hash01(int seed) {
        int h = seed * 0x27d4eb2d;
        h = (h ^ (h >>> 15)) * 0x85ebca6b;
        h ^= (h >>> 13);
        return (h & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
    }

    private static float hashSigned(int seed) {
        return hash01(seed) * 2.0f - 1.0f;
    }
}
