package com.ember.duality.skilltree.skill.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * Dedicated, zero-allocation 3D VFX renderer for Milestones 5, 10, and 15
 * ({@code STAGE_MILESTONE}) across all 12 Anime Skill Tree branches.
 *
 * <p>Deliberately separate from {@link AnimeCapstoneVfxRenderer}'s Capstone Ultimates:
 * crisp, compact, low-clutter 3D silhouettes with NO blinding flashes and NO impact frames.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class SkillTreeMilestoneVfxRenderer {

    // Palette constants (crisp high-contrast anime tones matching branch identities)
    private static final float OBS_R = 0.03f, OBS_G = 0.01f, OBS_B = 0.05f;
    private static final float CRIM_R = 0.94f, CRIM_G = 0.10f, CRIM_B = 0.24f;
    private static final float SCARLET_R = 1.00f, SCARLET_G = 0.26f, SCARLET_B = 0.18f;
    private static final float VIO_R = 0.66f, VIO_G = 0.26f, VIO_B = 1.00f;
    private static final float INDIGO_R = 0.34f, INDIGO_G = 0.22f, INDIGO_B = 0.96f;
    private static final float GOLD_R = 1.00f, GOLD_G = 0.84f, GOLD_B = 0.32f;
    private static final float AMBER_R = 1.00f, AMBER_G = 0.50f, AMBER_B = 0.12f;
    private static final float PINK_R = 1.00f, PINK_G = 0.58f, PINK_B = 0.80f;
    private static final float CYAN_R = 0.26f, CYAN_G = 0.92f, CYAN_B = 1.00f;
    private static final float ELEC_R = 0.28f, ELEC_G = 0.78f, ELEC_B = 1.00f;
    private static final float JADE_R = 0.16f, JADE_G = 0.94f, JADE_B = 0.70f;
    private static final float WHITE_R = 1.00f, WHITE_G = 0.99f, WHITE_B = 0.98f;

    private SkillTreeMilestoneVfxRenderer() {}

    private static int tierOf(ClientCapstoneVfxState.ActiveVfx fx) {
        return fx.intensity() >= 2.5f ? 3 : (fx.intensity() >= 1.5f ? 2 : 1);
    }

    /**
     * Dark ink backing pass (obsidian cracks, grounded Haki shadow ring, crescent core).
     */
    public static void renderDarkPass(Matrix4f mat, VertexConsumer vc,
                                      ClientCapstoneVfxState.ActiveVfx fx,
                                      float ox, float oy, float oz,
                                      float age, float t, float fade) {
        int tier = tierOf(fx);
        float expand = easeOut(t);

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (tier >= 3) {
                    // M15: razor obsidian dark spatial crack X behind crimson-black sparks
                    float xLen = 0.70f + expand * 1.18f;
                    float w = 0.044f * (1.0f - t * 0.62f);
                    emitRibbonSegment(mat, vc,
                            ox - xLen * 0.68f, oy - xLen * 0.52f, oz - 0.14f,
                            ox + xLen * 0.68f, oy + xLen * 0.52f, oz + 0.14f,
                            w, w * 0.22f, OBS_R, OBS_G, OBS_B, fade * 0.92f, fade * 0.20f);
                    emitRibbonSegment(mat, vc,
                            ox - xLen * 0.68f, oy + xLen * 0.52f, oz + 0.14f,
                            ox + xLen * 0.68f, oy - xLen * 0.52f, oz - 0.14f,
                            w, w * 0.22f, OBS_R, OBS_G, OBS_B, fade * 0.92f, fade * 0.20f);
                }
            }
            case "heavenly_flash" -> {
                // Thin obsidian backing edge so the razor violet-white X-cut pops against bright sky
                float len = 0.58f + expand * 0.55f;
                float w = 0.036f * (1.0f - t * 0.55f);
                emitRibbonSegment(mat, vc, ox - len, oy - len * 0.75f, oz, ox + len, oy + len * 0.75f, oz,
                        w, w * 0.25f, OBS_R, OBS_G, OBS_B, fade * 0.72f, fade * 0.18f);
                emitRibbonSegment(mat, vc, ox - len, oy + len * 0.75f, oz, ox + len, oy - len * 0.75f, oz,
                        w, w * 0.25f, OBS_R, OBS_G, OBS_B, fade * 0.72f, fade * 0.18f);
            }
            case "getsuga_eclipse" -> {
                float dx = (float) (fx.tx() - fx.x());
                float dz = (float) (fx.tz() - fx.z());
                float aimYaw = (float) Math.atan2(dz, dx);
                emitMiniCrescent(mat, vc, ox, oy, oz, aimYaw,
                        0.78f + expand * 0.34f, 0.24f, 0.045f, 0.22f, -0.04f,
                        OBS_R, OBS_G, OBS_B, fade * 0.88f);
            }
            case "conqueror_wrath" -> {
                // Twin grounded dark Haki pressure rings (outer + inner lagging ring)
                float rOuter = 0.38f + expand * (1.35f + tier * 0.20f);
                float rInner = 0.22f + expand * (0.88f + tier * 0.14f);
                emitThinFlatRing(mat, vc, ox, oy + 0.05f, oz, rOuter, 0.090f * (1.0f - t * 0.45f),
                        24, OBS_R, OBS_G, OBS_B, fade * 0.82f);
                emitThinFlatRing(mat, vc, ox, oy + 0.07f, oz, rInner, 0.060f * (1.0f - t * 0.45f),
                        20, OBS_R, OBS_G, OBS_B, fade * 0.74f);
            }
            default -> {}
        }
    }

    /**
     * Additive energy pass rendering bespoke sharp 3D milestone silhouettes for all 12 branches.
     */
    public static void renderAdditivePass(Matrix4f mat, VertexConsumer vc,
                                          ClientCapstoneVfxState.ActiveVfx fx,
                                          float ox, float oy, float oz,
                                          float ex, float ey, float ez,
                                          float age, float t, float fade) {
        int tier = tierOf(fx);
        float expand = easeOut(t);
        float rScale = Mth.clamp(fx.radius(), 0.6f, 2.0f);
        int seedBase = (int) (age * 0.9f) + fx.casterEntityId() * 13;

        switch (fx.branchId()) {
            case "black_flash" -> {
                // Rotating crisp blue cursed mark (diamond sigil) at the strike epicenter
                float markR = 0.26f + expand * 0.34f;
                float markSpin = age * 0.45f;
                float mr = tier == 3 ? CRIM_R : ELEC_R;
                float mg = tier == 3 ? CRIM_G : ELEC_G;
                float mb = tier == 3 ? CRIM_B : ELEC_B;
                emitDiamondSigil(mat, vc, ox, oy, oz, markR, markSpin, 0.022f * (1.0f - t * 0.45f),
                        mr, mg, mb, fade * 0.90f);

                // Delayed forked lightning web (M5 blue; M10 blue+crimson; M15 crimson-black)
                int bolts = tier == 3 ? 9 : (tier == 2 ? 8 : 6);
                for (int i = 0; i < bolts; i++) {
                    float az = i * (Mth.TWO_PI / bolts) + 0.24f;
                    float el = ((i % 3) - 1.0f) * 0.46f;
                    float len = (0.68f + expand * (1.15f + tier * 0.24f)) * (rScale * 0.72f);
                    float bx = ox + Mth.cos(az) * Mth.cos(el) * len;
                    float by = oy + Mth.sin(el) * len;
                    float bz = oz + Mth.sin(az) * Mth.cos(el) * len;
                    boolean crimsonBolt = (tier == 3) || (tier == 2 && (i & 1) == 1);
                    float br = crimsonBolt ? CRIM_R : ELEC_R;
                    float bg = crimsonBolt ? CRIM_G : ELEC_G;
                    float bb = crimsonBolt ? CRIM_B : ELEC_B;
                    emitJaggedBolt(mat, vc, ox, oy, oz, bx, by, bz,
                            5, 0.026f * (1.0f - t * 0.50f), 0.22f, i * 17 + seedBase,
                            br, bg, bb, fade * 0.94f);
                    if ((i & 1) == 0) {
                        float mx = Mth.lerp(0.54f, ox, bx);
                        float my = Mth.lerp(0.54f, oy, by);
                        float mz = Mth.lerp(0.54f, oz, bz);
                        emitJaggedBolt(mat, vc, mx, my, mz,
                                mx + Mth.cos(az + 0.62f) * len * 0.40f,
                                my + hashSigned(i * 31) * 0.30f,
                                mz + Mth.sin(az + 0.62f) * len * 0.40f,
                                3, 0.016f * (1.0f - t * 0.55f), 0.14f, i * 43 + seedBase,
                                WHITE_R, crimsonBolt ? 0.55f : 0.94f, 1.0f, fade * 0.84f);
                    }
                }

                // Tilted orientation ring
                emitThinOrientedRing(mat, vc, ox, oy, oz,
                        (float) (fx.tx() - fx.x()), (float) (fx.ty() - fx.y()) + 0.35f, (float) (fx.tz() - fx.z()),
                        0.28f + expand * (1.02f + tier * 0.18f), 0.044f * (1.0f - t * 0.48f), 24, age * 0.32f,
                        tier == 3 ? SCARLET_R : CYAN_R,
                        tier == 3 ? SCARLET_G : CYAN_G,
                        tier == 3 ? SCARLET_B : CYAN_B, fade * 0.90f);
            }
            case "heavenly_flash" -> {
                // Razor violet-white X-cut ribbon + slipstream ring
                float len = 0.62f + expand * 0.58f;
                float w = 0.050f * (1.0f - t * 0.52f);
                emitRibbonSegment(mat, vc, ox - len, oy - len * 0.75f, oz, ox + len, oy + len * 0.75f, oz,
                        w, 0.008f, WHITE_R, 0.88f, 1.0f, fade * 0.96f, fade * 0.30f);
                emitRibbonSegment(mat, vc, ox - len, oy + len * 0.75f, oz, ox + len, oy - len * 0.75f, oz,
                        w, 0.008f, VIO_R, VIO_G, VIO_B, fade * 0.92f, fade * 0.25f);
                emitThinOrientedRing(mat, vc, ox, oy, oz, ex - ox, ey - oy, ez - oz,
                        0.26f + expand * 1.08f, 0.036f * (1.0f - t * 0.48f), 22, age * 0.38f,
                        VIO_R, VIO_G, VIO_B, fade * 0.86f);
            }
            case "hollow_collapse" -> {
                // Compact inward-contracting cyan/indigo gravity ring + crisp 6-ray crystal star
                float contractR = Math.max(0.20f, (1.42f - expand * 1.12f) * (rScale * 0.78f));
                emitThinFlatRing(mat, vc, ox, oy, oz, contractR, 0.048f * (1.0f - t * 0.35f),
                        24, CYAN_R, CYAN_G, CYAN_B, fade * 0.88f);
                emitThinOrientedRing(mat, vc, ox, oy, oz, 0.35f, 0.85f, -0.35f,
                        contractR * 0.82f, 0.032f * (1.0f - t * 0.40f),
                        20, -age * 0.35f, INDIGO_R, INDIGO_G, INDIGO_B, fade * 0.82f);
                emitStarBurst(mat, vc, ox, oy, oz, 6, 0.32f + (1.0f - t) * 0.56f, 0.020f, -age * 0.28f,
                        tier >= 3 ? WHITE_R : CYAN_R, tier >= 3 ? 0.94f : CYAN_G, 1.0f, fade * 0.86f);
            }
            case "getsuga_eclipse" -> {
                // Sleek mini waning-moon scarlet-black crescent blade arc aligned to swing direction
                float dx = (float) (fx.tx() - fx.x());
                float dz = (float) (fx.tz() - fx.z());
                float aimYaw = (float) Math.atan2(dz, dx);
                emitMiniCrescent(mat, vc, ox, oy, oz, aimYaw,
                        0.84f + expand * 0.40f, 0.28f, 0.032f, 0.22f, 0.02f,
                        CRIM_R, CRIM_G, CRIM_B, fade * 0.94f);
                emitMiniCrescent(mat, vc, ox, oy, oz, aimYaw,
                        0.88f + expand * 0.40f, 0.07f, 0.016f, 0.22f, 0.05f,
                        SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.92f);
            }
            case "senbonzakura_bloom" -> {
                // Swirling 3D razor sakura petals climbing along a sleek helical path
                int petals = 9 + tier * 2;
                for (int i = 0; i < petals; i++) {
                    float frac = i / (float) petals;
                    float a = frac * Mth.TWO_PI * 1.5f + age * 0.24f;
                    float rad = 0.28f + expand * 0.95f * (0.65f + 0.35f * frac);
                    float yOff = -0.35f + frac * 1.35f + expand * 0.35f;
                    float px = ox + Mth.cos(a) * rad;
                    float py = oy + yOff;
                    float pz = oz + Mth.sin(a) * rad;
                    emitSakuraPetal(mat, vc, px, py, pz, -Mth.sin(a), 0.28f, Mth.cos(a),
                            0.20f, 0.075f, PINK_R, PINK_G, PINK_B, fade * 0.92f);
                }
                emitHelixRibbon(mat, vc, ox, oy - 0.30f, oz, 0.0f, 1.0f, 0.0f,
                        1.15f + expand * 0.45f, 16, 0.35f + expand * 0.72f, 1.5f,
                        age * 0.24f, 0.026f * (1.0f - t * 0.45f), PINK_R, PINK_G, PINK_B, fade * 0.62f);
            }
            case "rasenshuriken_spiral" -> {
                // Compact 3D cyan helix wind coil + clean compression ring
                emitHelixRibbon(mat, vc, ox, oy - 0.32f, oz, 0.0f, 1.0f, 0.0f,
                        0.92f + expand * 0.50f, 18, 0.30f + expand * 0.88f, 2.5f,
                        age * 0.38f, 0.036f * (1.0f - t * 0.42f), CYAN_R, CYAN_G, CYAN_B, fade * 0.90f);
                emitThinFlatRing(mat, vc, ox, oy, oz, 0.28f + expand * 1.24f, 0.038f * (1.0f - t * 0.48f),
                        24, WHITE_R, 0.97f, 1.0f, fade * 0.84f);
            }
            case "chidori_raikiri" -> {
                // Two-layer jagged lightning bolt (white core + cyan shell) jumping target-to-target
                emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez,
                        7, 0.042f * (1.0f - t * 0.45f), 0.24f, seedBase,
                        CYAN_R, CYAN_G, CYAN_B, fade * 0.96f);
                emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez,
                        6, 0.020f * (1.0f - t * 0.50f), 0.16f, seedBase + 71,
                        WHITE_R, WHITE_G, WHITE_B, fade * 0.94f);
                emitStarBurst(mat, vc, ex, ey, ez, 6, 0.36f + expand * 0.62f, 0.020f, age * 0.32f,
                        ELEC_R, ELEC_G, ELEC_B, fade * 0.88f);
            }
            case "solar_judgment" -> {
                // Crisp golden cross-cut slash ribbons + warm amber ring
                float len = 0.72f + expand * 0.42f;
                float w = 0.048f * (1.0f - t * 0.50f);
                emitRibbonSegment(mat, vc, ox - len, oy - len * 0.60f, oz, ox + len, oy + len * 0.60f, oz,
                        w, 0.008f, GOLD_R, GOLD_G, GOLD_B, fade * 0.96f, fade * 0.32f);
                emitRibbonSegment(mat, vc, ox - len, oy + len * 0.60f, oz, ox + len, oy - len * 0.60f, oz,
                        w * (tier >= 3 ? 1.0f : 0.72f), 0.008f, AMBER_R, AMBER_G, AMBER_B,
                        fade * 0.90f, fade * 0.28f);
                emitThinOrientedRing(mat, vc, ox, oy, oz, ex - ox, ey - oy, ez - oz,
                        0.30f + expand * 1.05f, 0.036f * (1.0f - t * 0.48f), 22, age * 0.26f,
                        AMBER_R, AMBER_G, AMBER_B, fade * 0.86f);
            }
            case "conqueror_wrath" -> {
                // Twin grounded dark-crimson Haki pressure rings + sharp lightning spikes
                float rOuter = 0.38f + expand * (1.42f + tier * 0.22f);
                float rInner = 0.22f + expand * (0.94f + tier * 0.16f);
                emitThinFlatRing(mat, vc, ox, oy + 0.08f, oz, rOuter, 0.056f * (1.0f - t * 0.45f),
                        26, CRIM_R, CRIM_G, CRIM_B, fade * 0.94f);
                emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, rInner, 0.042f * (1.0f - t * 0.45f),
                        22, SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.84f);
                int spikes = 6;
                for (int i = 0; i < spikes; i++) {
                    float a = i * (Mth.TWO_PI / spikes) + 0.25f;
                    float len = 0.62f + expand * 1.18f;
                    emitJaggedBolt(mat, vc, ox, oy + 0.08f, oz,
                            ox + Mth.cos(a) * len, oy + 0.48f + (i % 2) * 0.26f, oz + Mth.sin(a) * len,
                            4, 0.024f * (1.0f - t * 0.55f), 0.16f, i * 29 + seedBase,
                            CRIM_R, CRIM_G, CRIM_B, fade * 0.90f);
                }
            }
            case "azure_lotus_domain" -> {
                // Gleaming 3D jade flying spirit sword darting to target + flat lotus ring
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float dist = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (dist > 0.25f) {
                    float dartT = Math.min(1.0f, t * 1.45f);
                    float sx = Mth.lerp(easeOut(dartT), ox, ex);
                    float sy = Mth.lerp(easeOut(dartT), oy, ey);
                    float sz = Mth.lerp(easeOut(dartT), oz, ez);
                    emitFlyingSpiritSword(mat, vc, sx, sy, sz, dx / dist, dy / dist, dz / dist,
                            1.18f, 0.13f, 0.042f, JADE_R, JADE_G, JADE_B, GOLD_R, GOLD_G, GOLD_B, fade * 0.96f);
                    emitRibbonSegment(mat, vc, ox, oy, oz, sx, sy, sz,
                            0.010f, 0.046f, CYAN_R, CYAN_G, CYAN_B, 0.0f, fade * 0.65f);
                }
                emitThinFlatRing(mat, vc, ex, ey + 0.06f, ez, 0.30f + expand * 0.95f,
                        0.036f * (1.0f - t * 0.45f), 24, JADE_R, JADE_G, JADE_B, fade * 0.86f);
            }
            case "equinox_fury_lotus" -> {
                // Compact 3D blooming violet-amber flame lotus + snap ring
                emitMiniFlameLotus(mat, vc, ox, oy - 0.08f, oz, 0.34f + expand * 0.72f, age, fade * 0.90f);
                emitThinFlatRing(mat, vc, ox, oy + 0.02f, oz, 0.30f + expand * 1.24f,
                        0.044f * (1.0f - t * 0.48f), 24, VIO_R, VIO_G, VIO_B, fade * 0.84f);
            }
            case "sovereign_astral_avatar" -> {
                // Sleek translucent hexagonal golden dome ripple + ground ring
                emitHexDomeRipple(mat, vc, ox, oy + 0.06f, oz, 0.72f + expand * 0.56f, 1.38f, age * 0.12f,
                        GOLD_R, GOLD_G, GOLD_B, fade * 0.76f);
                emitThinFlatRing(mat, vc, ox, oy + 0.04f, oz, 0.38f + expand * 1.18f,
                        0.044f * (1.0f - t * 0.50f), 24, GOLD_R, GOLD_G, GOLD_B, fade * 0.88f);
            }
            default -> {}
        }
    }

    // ===== Zero-Allocation 3D Primitive Helpers =====

    private static void emitDiamondSigil(Matrix4f mat, VertexConsumer vc,
                                         float cx, float cy, float cz,
                                         float radius, float spin, float halfW,
                                         float r, float g, float b, float a) {
        if (a <= 0.015f || radius <= 0.02f) return;
        float px = cx + Mth.cos(spin) * radius;
        float py = cy + Mth.sin(spin) * radius;
        for (int i = 1; i <= 4; i++) {
            float ang = spin + i * Mth.HALF_PI;
            float nx = cx + Mth.cos(ang) * radius;
            float ny = cy + Mth.sin(ang) * radius;
            emitRibbonSegment(mat, vc, px, py, cz, nx, ny, cz, halfW, halfW, r, g, b, a, a);
            px = nx;
            py = ny;
        }
    }

    private static void emitMiniCrescent(Matrix4f mat, VertexConsumer vc,
                                         float cx, float cy, float cz,
                                         float aimYaw, float outerR, float bellyWidth,
                                         float halfThick, float bankRad, float fwdOffset,
                                         float r, float g, float b, float a) {
        if (a <= 0.015f || outerR <= 0.08f) return;
        float fx = Mth.cos(aimYaw), fz = Mth.sin(aimYaw);
        float rx = -fz, rz = fx;
        float cosB = Mth.cos(bankRad), sinB = Mth.sin(bankRad);
        float ox = cx + fx * (fwdOffset - outerR * 0.38f);
        float oz = cz + fz * (fwdOffset - outerR * 0.38f);

        int segs = 16;
        float maxAng = 1.38f;
        for (int i = 0; i < segs; i++) {
            float u0 = (i / (float) segs) * 2.0f - 1.0f;
            float u1 = ((i + 1) / (float) segs) * 2.0f - 1.0f;
            float a0 = u0 * maxAng, a1 = u1 * maxAng;
            float pinch0 = (float) Math.pow(Math.max(0.0f, 1.0f - u0 * u0), 0.78);
            float pinch1 = (float) Math.pow(Math.max(0.0f, 1.0f - u1 * u1), 0.78);

            float oF0 = Mth.cos(a0) * outerR, oU0 = Mth.sin(a0) * outerR;
            float oF1 = Mth.cos(a1) * outerR, oU1 = Mth.sin(a1) * outerR;
            float iF0 = oF0 - bellyWidth * pinch0 * (0.68f + 0.32f * Mth.cos(a0));
            float iU0 = oU0 * (1.0f - 0.14f * pinch0);
            float iF1 = oF1 - bellyWidth * pinch1 * (0.68f + 0.32f * Mth.cos(a1));
            float iU1 = oU1 * (1.0f - 0.14f * pinch1);

            float o0x = ox + fx * oF0 + rx * (oU0 * sinB), o0y = cy + oU0 * cosB, o0z = oz + fz * oF0 + rz * (oU0 * sinB);
            float o1x = ox + fx * oF1 + rx * (oU1 * sinB), o1y = cy + oU1 * cosB, o1z = oz + fz * oF1 + rz * (oU1 * sinB);
            float i0x = ox + fx * iF0 + rx * (iU0 * sinB), i0y = cy + iU0 * cosB, i0z = oz + fz * iF0 + rz * (iU0 * sinB);
            float i1x = ox + fx * iF1 + rx * (iU1 * sinB), i1y = cy + iU1 * cosB, i1z = oz + fz * iF1 + rz * (iU1 * sinB);
            float nx = rx * cosB, ny = -sinB, nz = rz * cosB;
            float t0 = halfThick * (0.20f + 0.80f * pinch0);
            float t1 = halfThick * (0.20f + 0.80f * pinch1);
            float ea0 = a * (0.35f + 0.65f * (1.0f - Math.abs(u0) * 0.60f));
            float ea1 = a * (0.35f + 0.65f * (1.0f - Math.abs(u1) * 0.60f));

            vc.vertex(mat, i0x, i0y, i0z).color(r, g, b, ea0 * 0.80f).endVertex();
            vc.vertex(mat, o0x, o0y, o0z).color(r, g, b, ea0).endVertex();
            vc.vertex(mat, o1x, o1y, o1z).color(r, g, b, ea1).endVertex();
            vc.vertex(mat, i1x, i1y, i1z).color(r, g, b, ea1 * 0.80f).endVertex();

            vc.vertex(mat, o0x - nx * t0, o0y - ny * t0, o0z - nz * t0).color(r, g, b, ea0 * 0.68f).endVertex();
            vc.vertex(mat, o0x + nx * t0, o0y + ny * t0, o0z + nz * t0).color(r, g, b, ea0 * 0.68f).endVertex();
            vc.vertex(mat, o1x + nx * t1, o1y + ny * t1, o1z + nz * t1).color(r, g, b, ea1 * 0.68f).endVertex();
            vc.vertex(mat, o1x - nx * t1, o1y - ny * t1, o1z - nz * t1).color(r, g, b, ea1 * 0.68f).endVertex();
        }
    }

    private static void emitMiniFlameLotus(Matrix4f mat, VertexConsumer vc,
                                           float cx, float cy, float cz,
                                           float radius, float age, float alpha) {
        if (alpha <= 0.02f || radius <= 0.08f) return;
        float spin = age * 0.14f;
        for (int i = 0; i < 6; i++) {
            float a = spin + i * (Mth.TWO_PI / 6.0f);
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float baseR = radius * 0.16f;
            float midR = radius * 0.68f;
            float endR = radius * 1.08f;
            float halfW = radius * 0.22f;
            float midY = cy + 0.16f;
            float tipY = cy + 0.42f;
            boolean amber = (i & 1) == 0;
            float pr = amber ? AMBER_R : VIO_R;
            float pg = amber ? AMBER_G : VIO_G;
            float pb = amber ? AMBER_B : VIO_B;

            float bx = cx + c * baseR, bz = cz + s * baseR;
            float mLx = cx + c * midR - px * halfW, mLz = cz + s * midR - pz * halfW;
            float mRx = cx + c * midR + px * halfW, mRz = cz + s * midR + pz * halfW;
            float tx = cx + c * endR, tz = cz + s * endR;

            vc.vertex(mat, bx, cy, bz).color(pr, pg, pb, alpha * 0.36f).endVertex();
            vc.vertex(mat, mLx, midY, mLz).color(pr, pg, pb, alpha * 0.62f).endVertex();
            vc.vertex(mat, tx, tipY, tz).color(GOLD_R, GOLD_G, 0.72f, alpha * 0.78f).endVertex();
            vc.vertex(mat, mRx, midY, mRz).color(pr, pg, pb, alpha * 0.62f).endVertex();
        }
    }

    private static void emitHexDomeRipple(Matrix4f mat, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          float radius, float height, float spin,
                                          float r, float g, float b, float a) {
        if (a <= 0.015f || radius <= 0.08f) return;
        int sides = 6;
        float midR = radius * 0.78f;
        float midY = cy + height * 0.56f;
        float topR = radius * 0.30f;
        float topY = cy + height;

        for (int i = 0; i < sides; i++) {
            float a0 = spin + i * (Mth.TWO_PI / sides);
            float a1 = spin + (i + 1) * (Mth.TWO_PI / sides);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            // Base rib + mid rib + translucent hex face
            emitRibbonSegment(mat, vc, cx + c0 * radius, cy, cz + s0 * radius,
                    cx + c0 * midR, midY, cz + s0 * midR, 0.022f, 0.018f, r, g, b, a * 0.78f, a * 0.62f);
            emitRibbonSegment(mat, vc, cx + c0 * midR, midY, cz + s0 * midR,
                    cx + c0 * topR, topY, cz + s0 * topR, 0.018f, 0.012f, r, g, b, a * 0.62f, a * 0.44f);
            emitRibbonSegment(mat, vc, cx + c0 * midR, midY, cz + s0 * midR,
                    cx + c1 * midR, midY, cz + s1 * midR, 0.018f, 0.018f, r, g, b, a * 0.56f, a * 0.56f);

            vc.vertex(mat, cx + c0 * radius, cy, cz + s0 * radius).color(r, g, b, a * 0.14f).endVertex();
            vc.vertex(mat, cx + c1 * radius, cy, cz + s1 * radius).color(r, g, b, a * 0.14f).endVertex();
            vc.vertex(mat, cx + c1 * midR, midY, cz + s1 * midR).color(r, g, b, a * 0.08f).endVertex();
            vc.vertex(mat, cx + c0 * midR, midY, cz + s0 * midR).color(r, g, b, a * 0.08f).endVertex();
        }
    }

    private static void emitFlyingSpiritSword(Matrix4f mat, VertexConsumer vc,
                                              float tipX, float tipY, float tipZ,
                                              float fx, float fy, float fz,
                                              float length, float halfW, float halfThick,
                                              float bR, float bG, float bB,
                                              float gR, float gG, float gB, float a) {
        if (a <= 0.015f || length < 0.08f) return;
        float ux = Math.abs(fy) < 0.92f ? -fz : 1.0f, uy = 0.0f, uz = Math.abs(fy) < 0.92f ? fx : 0.0f;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        float guardDist = length * 0.72f;
        float gx = tipX - fx * guardDist, gy = tipY - fy * guardDist, gz = tipZ - fz * guardDist;
        float px = tipX - fx * length, py = tipY - fy * length, pz = tipZ - fz * length;

        float ax = gx + ux * halfW, ay = gy + uy * halfW, az = gz + uz * halfW;
        float bx = gx - ux * halfW, by = gy - uy * halfW, bz = gz - uz * halfW;
        float cx = gx + vx * halfThick, cy = gy + vy * halfThick, cz = gz + vz * halfThick;
        float dx = gx - vx * halfThick, dy = gy - vy * halfThick, dz = gz - vz * halfThick;

        quad(mat, vc, ax, ay, az, cx, cy, cz, tipX, tipY, tipZ, tipX, tipY, tipZ, bR, bG, bB, a);
        quad(mat, vc, cx, cy, cz, bx, by, bz, tipX, tipY, tipZ, tipX, tipY, tipZ, bR, bG, bB, a * 0.85f);
        quad(mat, vc, bx, by, bz, dx, dy, dz, tipX, tipY, tipZ, tipX, tipY, tipZ, bR, bG, bB, a * 0.78f);
        quad(mat, vc, dx, dy, dz, ax, ay, az, tipX, tipY, tipZ, tipX, tipY, tipZ, bR, bG, bB, a * 0.92f);

        float gw = halfW * 2.1f, gt = halfThick * 0.8f;
        quad(mat, vc, gx - ux * gw - fx * gt, gy - uy * gw - fy * gt, gz - uz * gw - fz * gt,
                gx + ux * gw - fx * gt, gy + uy * gw - fy * gt, gz + uz * gw - fz * gt,
                gx + ux * gw + fx * gt, gy + uy * gw + fy * gt, gz + uz * gw + fz * gt,
                gx - ux * gw + fx * gt, gy - uy * gw + fy * gt, gz - uz * gw + fz * gt, gR, gG, gB, a);
        emitRibbonSegment(mat, vc, px, py, pz, gx, gy, gz, halfW * 0.25f, halfW * 0.36f, gR, gG, gB, a * 0.65f, a);
    }

    private static void emitSakuraPetal(Matrix4f mat, VertexConsumer vc,
                                        float cx, float cy, float cz,
                                        float fx, float fy, float fz,
                                        float halfLen, float halfW,
                                        float r, float g, float b, float a) {
        float len = Mth.sqrt(fx * fx + fy * fy + fz * fz);
        if (len < 1.0e-4f || a <= 0.015f) return;
        fx /= len; fy /= len; fz /= len;
        float ux = Math.abs(fy) < 0.92f ? -fz : 1.0f, uy = 0.0f, uz = Math.abs(fy) < 0.92f ? fx : 0.0f;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        quad(mat, vc,
                cx + fx * halfLen, cy + fy * halfLen, cz + fz * halfLen,
                cx + ux * halfW, cy + uy * halfW, cz + uz * halfW,
                cx - fx * halfLen, cy - fy * halfLen, cz - fz * halfLen,
                cx - ux * halfW, cy - uy * halfW, cz - uz * halfW, r, g, b, a);
    }

    private static void emitJaggedBolt(Matrix4f mat, VertexConsumer vc,
                                       float sx, float sy, float sz,
                                       float ex, float ey, float ez,
                                       int segs, float halfW, float jitter, int seed,
                                       float r, float g, float b, float a) {
        if (a <= 0.015f || segs <= 0) return;
        float dx = ex - sx, dy = ey - sy, dz = ez - sz;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.05f) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92f ? -fz : 1.0f, uy = 0.0f, uz = Math.abs(fy) < 0.92f ? fx : 0.0f;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        float px = sx, py = sy, pz = sz;
        for (int i = 1; i <= segs; i++) {
            float u = (float) i / segs;
            float env = Mth.sin(u * Mth.PI);
            float h1 = hashSigned(seed * 31 + i * 13) * jitter * env;
            float h2 = hashSigned(seed * 57 + i * 29) * jitter * env;
            float nx = Mth.lerp(u, sx, ex) + ux * h1 + vx * h2;
            float ny = Mth.lerp(u, sy, ey) + uy * h1 + vy * h2;
            float nz = Mth.lerp(u, sz, ez) + uz * h1 + vz * h2;
            float w0 = halfW * (1.0f - (float) (i - 1) / segs * 0.65f);
            float w1 = halfW * (1.0f - u * 0.65f);
            emitRibbonSegment(mat, vc, px, py, pz, nx, ny, nz, w0, w1, r, g, b, a, a * (1.0f - u * 0.35f));
            px = nx; py = ny; pz = nz;
        }
    }

    private static void emitHelixRibbon(Matrix4f mat, VertexConsumer vc,
                                        float ox, float oy, float oz,
                                        float fx, float fy, float fz,
                                        float len, int segs, float radius, float turns,
                                        float phase, float halfW,
                                        float r, float g, float b, float a) {
        if (a <= 0.015f) return;
        float ux = Math.abs(fy) < 0.92f ? -fz : 1.0f, uy = 0.0f, uz = Math.abs(fy) < 0.92f ? fx : 0.0f;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        float px = ox, py = oy, pz = oz;
        for (int i = 0; i <= segs; i++) {
            float u = (float) i / segs;
            float env = 0.35f + 0.65f * Mth.sin(u * Mth.PI);
            float rad = radius * env;
            float ang = phase + u * turns * Mth.TWO_PI;
            float c = Mth.cos(ang) * rad, s = Mth.sin(ang) * rad;
            float x = ox + fx * (u * len) + ux * c + vx * s;
            float y = oy + fy * (u * len) + uy * c + vy * s;
            float z = oz + fz * (u * len) + uz * c + vz * s;
            if (i > 0) {
                emitRibbonSegment(mat, vc, px, py, pz, x, y, z, halfW, halfW, r, g, b, a * 0.85f, a);
            }
            px = x; py = y; pz = z;
        }
    }

    private static void emitThinFlatRing(Matrix4f mat, VertexConsumer vc, float cx, float y, float cz,
                                         float radius, float width, int segs,
                                         float r, float g, float b, float a) {
        if (a <= 0.015f || radius <= 0.05f) return;
        float rIn = Math.max(0.04f, radius - width);
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, cx + c0 * rIn, y, cz + s0 * rIn).color(r, g, b, a * 0.45f).endVertex();
            vc.vertex(mat, cx + c0 * radius, y, cz + s0 * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + c1 * radius, y, cz + s1 * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + c1 * rIn, y, cz + s1 * rIn).color(r, g, b, a * 0.45f).endVertex();
        }
    }

    private static void emitThinOrientedRing(Matrix4f mat, VertexConsumer vc, float cx, float cy, float cz,
                                             float nx, float ny, float nz, float radius, float width, int segs,
                                             float spin, float r, float g, float b, float a) {
        if (a <= 0.015f || radius <= 0.05f) return;
        float nLen = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (nLen < 1.0e-4f) {
            nx = 0.0f; ny = 1.0f; nz = 0.0f;
        } else {
            nx /= nLen; ny /= nLen; nz /= nLen;
        }
        float ux = Math.abs(ny) < 0.92f ? -nz : 1.0f, uy = 0.0f, uz = Math.abs(ny) < 0.92f ? nx : 0.0f;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = ny * uz - nz * uy, vy = nz * ux - nx * uz, vz = nx * uy - ny * ux;
        float rIn = Math.max(0.04f, radius - width);
        for (int i = 0; i < segs; i++) {
            float a0 = spin + i * Mth.TWO_PI / segs, a1 = spin + (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float d0x = ux * c0 + vx * s0, d0y = uy * c0 + vy * s0, d0z = uz * c0 + vz * s0;
            float d1x = ux * c1 + vx * s1, d1y = uy * c1 + vy * s1, d1z = uz * c1 + vz * s1;
            vc.vertex(mat, cx + d0x * rIn, cy + d0y * rIn, cz + d0z * rIn).color(r, g, b, a * 0.45f).endVertex();
            vc.vertex(mat, cx + d0x * radius, cy + d0y * radius, cz + d0z * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + d1x * radius, cy + d1y * radius, cz + d1z * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + d1x * rIn, cy + d1y * rIn, cz + d1z * rIn).color(r, g, b, a * 0.45f).endVertex();
        }
    }

    private static void emitStarBurst(Matrix4f mat, VertexConsumer vc, float cx, float cy, float cz,
                                      int rays, float len, float halfW, float spin,
                                      float r, float g, float b, float a) {
        if (a <= 0.015f) return;
        for (int i = 0; i < rays; i++) {
            float az = spin + i * (Mth.TWO_PI / rays);
            float el = ((i % 3) - 1) * 0.52f;
            float ce = Mth.cos(el);
            float dx = Mth.cos(az) * ce * len;
            float dy = Mth.sin(el) * len;
            float dz = Mth.sin(az) * ce * len;
            emitRibbonSegment(mat, vc, cx, cy, cz, cx + dx, cy + dy, cz + dz, halfW, 0.008f, r, g, b, a, 0.0f);
        }
    }

    private static void emitRibbonSegment(Matrix4f mat, VertexConsumer vc,
                                          float x0, float y0, float z0,
                                          float x1, float y1, float z1,
                                          float w0, float w1,
                                          float r, float g, float b, float a0, float a1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-4f) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92f ? -fz : 1.0f, uy = 0.0f, uz = Math.abs(fy) < 0.92f ? fx : 0.0f;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        vc.vertex(mat, x0 - ux * w0, y0 - uy * w0, z0 - uz * w0).color(r, g, b, a0).endVertex();
        vc.vertex(mat, x0 + ux * w0, y0 + uy * w0, z0 + uz * w0).color(r, g, b, a0).endVertex();
        vc.vertex(mat, x1 + ux * w1, y1 + uy * w1, z1 + uz * w1).color(r, g, b, a1).endVertex();
        vc.vertex(mat, x1 - ux * w1, y1 - uy * w1, z1 - uz * w1).color(r, g, b, a1).endVertex();

        vc.vertex(mat, x0 - vx * w0, y0 - vy * w0, z0 - vz * w0).color(r, g, b, a0).endVertex();
        vc.vertex(mat, x0 + vx * w0, y0 + vy * w0, z0 + vz * w0).color(r, g, b, a0).endVertex();
        vc.vertex(mat, x1 + vx * w1, y1 + vy * w1, z1 + vz * w1).color(r, g, b, a1).endVertex();
        vc.vertex(mat, x1 - vx * w1, y1 - vy * w1, z1 - vz * w1).color(r, g, b, a1).endVertex();
    }

    private static void quad(Matrix4f mat, VertexConsumer vc,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float r, float g, float b, float a) {
        vc.vertex(mat, x0, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, a).endVertex();
    }

    private static float easeOut(float t) {
        float u = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
        return 1.0f - u * u * u;
    }

    private static float hashSigned(int n) {
        int h = n * 0x27d4eb2d;
        h = (h ^ (h >>> 15)) * 0x165667b1;
        h ^= (h >>> 16);
        return ((h & 0xFFFF) / 32767.5f) - 1.0f;
    }
}
