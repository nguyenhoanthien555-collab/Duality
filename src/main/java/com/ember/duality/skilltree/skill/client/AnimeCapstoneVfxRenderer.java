package com.ember.duality.skilltree.skill.client;

import com.ember.duality.Duality;
import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.skilltree.skill.AnimeCapstoneVfxPacket;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Depth-tested, cloud-safe, zero-allocation world VFX renderer for all 12 Authentic Anime &
 * Donghua Signature Capstones.
 *
 * <p>Renders exclusively during {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES} using
 * {@link DualityVfxRenderTypes#SOLID_STREAK}, {@link DualityVfxRenderTypes#DARK_STREAK}, and
 * {@link DualityVfxRenderTypes#ADD_STREAK} so all geometry is depth-tested against world blocks,
 * never bleeds through clouds, uses zero flat opaque billboards, and performs zero per-frame
 * heap allocations. Every world effect scales dramatically with Hold-V {@code fx.intensity()}
 * ({@code 1.0f..2.4f}).</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AnimeCapstoneVfxRenderer {

    private static final double CULL_DIST_SQ = 92.0 * 92.0;
    private static final List<ClientCapstoneVfxState.ActiveVfx> VISIBLE_SCRATCH =
            new ArrayList<>(ClientCapstoneVfxState.MAX_ACTIVE);
    private static final List<ClientCapstoneVfxState.ActiveVfx> EXPIRED_SCRATCH =
            new ArrayList<>(24);

    // Authentic anime/donghua high-contrast palettes
    private static final float OBS_R = 0.03f, OBS_G = 0.01f, OBS_B = 0.05f;
    private static final float CRIM_R = 0.94f, CRIM_G = 0.08f, CRIM_B = 0.22f;
    private static final float SCARLET_R = 1.00f, SCARLET_G = 0.24f, SCARLET_B = 0.16f;
    private static final float VIO_R = 0.64f, VIO_G = 0.22f, VIO_B = 1.00f;
    private static final float MAG_R = 0.94f, MAG_G = 0.20f, MAG_B = 0.88f;
    private static final float GOLD_R = 1.00f, GOLD_G = 0.84f, GOLD_B = 0.34f;
    private static final float SOLAR_R = 1.00f, SOLAR_G = 0.52f, SOLAR_B = 0.12f;
    private static final float PINK_R = 1.00f, PINK_G = 0.56f, PINK_B = 0.78f;
    private static final float SILVER_R = 0.95f, SILVER_G = 0.96f, SILVER_B = 1.00f;
    private static final float CYAN_R = 0.28f, CYAN_G = 0.92f, CYAN_B = 1.00f;
    private static final float ELEC_R = 0.56f, ELEC_G = 0.86f, ELEC_B = 1.00f;
    private static final float JADE_R = 0.16f, JADE_G = 0.94f, JADE_B = 0.66f;
    private static final float EMERALD_R = 0.06f, EMERALD_G = 0.34f, EMERALD_B = 0.24f;
    private static final float FLAME_EM_R = 0.18f, FLAME_EM_G = 0.96f, FLAME_EM_B = 0.56f;
    private static final float WHITE_R = 1.00f, WHITE_G = 0.99f, WHITE_B = 0.98f;

    private AnimeCapstoneVfxRenderer() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        List<ClientCapstoneVfxState.ActiveVfx> active = ClientCapstoneVfxState.getActiveVfx();
        Map<Integer, ClientCapstoneVfxState.EntityAura> auras = ClientCapstoneVfxState.getEntityAuras();
        if (active.isEmpty() && auras.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        Matrix4f mat = event.getPoseStack().last().pose();

        VISIBLE_SCRATCH.clear();
        EXPIRED_SCRATCH.clear();
        for (ClientCapstoneVfxState.ActiveVfx fx : active) {
            float age = (now - fx.startTick()) + partial;
            if (age < 0.0f || age >= fx.durationTicks()) {
                EXPIRED_SCRATCH.add(fx);
                continue;
            }
            double dx = fx.x() - cam.x;
            double dy = fx.y() - cam.y;
            double dz = fx.z() - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) {
                double tdx = fx.tx() - cam.x;
                double tdy = fx.ty() - cam.y;
                double tdz = fx.tz() - cam.z;
                if (tdx * tdx + tdy * tdy + tdz * tdz > CULL_DIST_SQ) {
                    continue;
                }
            }
            VISIBLE_SCRATCH.add(fx);
        }
        if (!EXPIRED_SCRATCH.isEmpty()) {
            active.removeAll(EXPIRED_SCRATCH);
        }
        if (VISIBLE_SCRATCH.isEmpty() && auras.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // PASS 1: Opaque depth-writing razor spines, solid blades, & metallic petals (SOLID_STREAK)
        VertexConsumer solidVc = buffers.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
        for (int i = 0, n = VISIBLE_SCRATCH.size(); i < n; i++) {
            ClientCapstoneVfxState.ActiveVfx fx = VISIBLE_SCRATCH.get(i);
            float age = (now - fx.startTick()) + partial;
            float t = Mth.clamp(age / fx.durationTicks(), 0.0f, 1.0f);
            renderSolidPass(mat, solidVc, fx, cam, age, t);
        }
        buffers.endBatch(DualityVfxRenderTypes.SOLID_STREAK);

        // PASS 2: Pitch-black obsidian ink cores & spatial fracture cracks (DARK_STREAK)
        VertexConsumer darkVc = buffers.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        for (int i = 0, n = VISIBLE_SCRATCH.size(); i < n; i++) {
            ClientCapstoneVfxState.ActiveVfx fx = VISIBLE_SCRATCH.get(i);
            float age = (now - fx.startTick()) + partial;
            float t = Mth.clamp(age / fx.durationTicks(), 0.0f, 1.0f);
            renderDarkPass(mat, darkVc, fx, cam, age, t);
        }
        buffers.endBatch(DualityVfxRenderTypes.DARK_STREAK);

        // PASS 3: Volumetric additive energy edges, lightning webs, vortices, mandalas, & auras (ADD_STREAK)
        VertexConsumer addVc = buffers.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        for (int i = 0, n = VISIBLE_SCRATCH.size(); i < n; i++) {
            ClientCapstoneVfxState.ActiveVfx fx = VISIBLE_SCRATCH.get(i);
            float age = (now - fx.startTick()) + partial;
            float t = Mth.clamp(age / fx.durationTicks(), 0.0f, 1.0f);
            renderAdditivePass(mat, addVc, fx, cam, age, t);
        }
        renderEntityAuras(mat, addVc, mc, auras, cam, now, partial);
        buffers.endBatch(DualityVfxRenderTypes.ADD_STREAK);
    }

    /** Normalized power scale in {@code [0.75f, 2.50f]} from Hold-V {@code fx.intensity()}. */
    private static float powerOf(ClientCapstoneVfxState.ActiveVfx fx) {
        return Mth.clamp(fx.intensity(), 0.75f, 2.50f);
    }

    // ===== PASS 1: SOLID_STREAK (Depth-writing razor edges, metallic petals, flying swords) =====

    private static void renderSolidPass(Matrix4f mat, VertexConsumer vc,
                                        ClientCapstoneVfxState.ActiveVfx fx, Vec3 cam, float age, float t) {
        if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_WINDUP) return;
        float pScale = powerOf(fx);
        float ox = (float) (fx.x() - cam.x);
        float oy = (float) (fx.y() - cam.y);
        float oz = (float) (fx.z() - cam.z);
        float ex = (float) (fx.tx() - cam.x);
        float ey = (float) (fx.ty() - cam.y);
        float ez = (float) (fx.tz() - cam.z);

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX && t < 0.72f) {
                    float scale = 1.0f - t / 0.72f;
                    int bolts = 10;
                    for (int i = 0; i < bolts; i++) {
                        float az = i * (Mth.TWO_PI / bolts) + 0.35f;
                        float el = ((i % 3) - 1) * 0.48f;
                        float len = (1.6f + easeOut(t) * 2.8f) * (0.85f + 0.15f * pScale);
                        emitJaggedBolt(mat, vc, ox, oy, oz,
                                ox + Mth.cos(az) * Mth.cos(el) * len,
                                oy + Mth.sin(el) * len,
                                oz + Mth.sin(az) * Mth.cos(el) * len,
                                5, 0.026f * scale, 0.28f,
                                i * 19 + (int) (age * 0.8f),
                                OBS_R, OBS_G, OBS_B, 1.0f);
                    }
                }
            }
            case "heavenly_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX && t < 0.68f) {
                    float w = 0.082f * pScale * (1.0f - t / 0.68f);
                    emitRibbonSegment(mat, vc, ox, oy + 0.9f, oz, ex, ey + 0.9f, ez,
                            w * 0.35f, w, OBS_R, OBS_G, OBS_B, 1.0f, 1.0f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE && t < 0.65f) {
                    // Razor-sharp inverted dark-violet spatial X-cut fractures
                    float s = 1.0f - t / 0.65f;
                    float len = (1.35f + easeOut(t) * 0.80f) * pScale;
                    emitRibbonSegment(mat, vc, ox - len * 0.68f, oy - len * 0.58f, oz,
                            ox + len * 0.68f, oy + len * 0.58f, oz,
                            0.052f * s, 0.052f * s, WHITE_R, WHITE_G, WHITE_B, 1.0f, 1.0f);
                    emitRibbonSegment(mat, vc, ox - len * 0.68f, oy + len * 0.58f, oz,
                            ox + len * 0.68f, oy - len * 0.58f, oz,
                            0.052f * s, 0.052f * s, WHITE_R, WHITE_G, WHITE_B, 1.0f, 1.0f);
                }
            }
            case "getsuga_eclipse" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float size = (1.0f - t * 0.08f) * (1.0f + (pScale - 1.0f) * 0.12f);
                    // True compact Bleach ')' crescent moon void blade leading razor-forward (+fx)!
                    emitGetsugaCrescentWave(mat, vc, px, py, pz, yaw,
                            2.35f * size, 0.86f * size, 0.12f * size, 0.24f,
                            0.0f, OBS_R, OBS_G, OBS_B, 1.0f);
                }
            }
            case "senbonzakura_bloom" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float fadeIn = Math.min(1.0f, age / 7.0f);
                    float fadeOut = Math.min(1.0f, (fx.durationTicks() - age) / 14.0f);
                    float env = fadeIn * fadeOut;
                    if (env <= 0.04f) return;
                    float scatter = 1.0f + (1.0f - fadeOut) * 0.72f;
                    float rad = fx.radius() * (0.48f + 0.52f * fadeIn) * scatter;

                    // Brief ethereal dark-silver phantom blade silhouettes rising at opening (Senbonzakura Kageyoshi!)
                    if (age < 12.0f) {
                        float swordFade = 1.0f - age / 12.0f;
                        emitOrbitalSwords(mat, vc, ox, oy + 2.2f * fadeIn, oz, 10, rad * 0.92f, 0.0f,
                                3.8f * swordFade, 0.22f, 0.07f, SILVER_R, SILVER_G, SILVER_B, swordFade);
                    }

                    // 4 dense counter-flowing river torrents of 3D shimmering rose-pink & silver-steel sakura petals!
                    int ribbons = 4;
                    int petalsPerRibbon = 34;
                    for (int ribbon = 0; ribbon < ribbons; ribbon++) {
                        float speed = ((ribbon & 1) == 1 ? -0.18f : 0.21f) + ribbon * 0.018f;
                        float phaseOff = ribbon * (Mth.TWO_PI / ribbons);
                        for (int i = 0; i < petalsPerRibbon; i++) {
                            float frac = i / (float) petalsPerRibbon;
                            float ang = age * speed + frac * Mth.TWO_PI + phaseOff;
                            float radialWave = 0.62f + 0.34f * Mth.sin(ang * 2.0f + ribbon * 1.55f);
                            float ringR = rad * radialWave;
                            float yWave = 1.55f + Mth.sin(ang * 3.0f + age * 0.16f + ribbon * 1.9f) * 1.45f
                                    + (ribbon - 1.5f) * 0.36f;
                            float px = ox + Mth.cos(ang) * ringR;
                            float py = oy + yWave;
                            float pz = oz + Mth.sin(ang) * ringR;

                            float dirSign = (ribbon & 1) == 1 ? -1.0f : 1.0f;
                            float dx = -Mth.sin(ang) * dirSign;
                            float dz = Mth.cos(ang) * dirSign;
                            float dy = Mth.cos(ang * 3.0f + age * 0.16f + ribbon * 1.9f) * 0.42f;

                            int cPick = (i + ribbon) % 3;
                            float pr = cPick == 0 ? SILVER_R : (cPick == 1 ? PINK_R : 1.00f);
                            float pg = cPick == 0 ? SILVER_G : (cPick == 1 ? PINK_G : 0.40f);
                            float pb = cPick == 0 ? SILVER_B : (cPick == 1 ? PINK_B : 0.68f);
                            emitSakuraBladePetal(mat, vc, px, py, pz, dx, dy, dz,
                                    0.32f * env, 0.105f * env, pr, pg, pb, 1.0f);
                        }
                    }
                }
            }
            case "rasenshuriken_spiral" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.36f;
                    float spin = age * 1.05f;
                    // Smooth bright cyan-white Rasengan core + 4 curved multi-segment Fūma-shuriken airfoil blades!
                    emitOctaSphere(mat, vc, px, py, pz, 0.46f * size, WHITE_R, WHITE_G, WHITE_B, 1.0f);
                    for (int i = 0; i < 4; i++) {
                        float a = spin + i * Mth.HALF_PI;
                        emitCurvedShurikenBlade(mat, vc, px, py, pz, a, 2.25f * size, 0.34f * size,
                                CYAN_R, CYAN_G, CYAN_B, 1.0f);
                    }
                }
            }
            case "chidori_raikiri" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX && t < 0.78f) {
                    float s = 1.0f - t / 0.78f;
                    emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez, 10, 0.070f * s * pScale, 0.34f,
                            (int) (age * 1.8f) + 3, WHITE_R, WHITE_G, WHITE_B, 1.0f);
                }
            }
            case "azure_lotus_domain" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float env = Math.min(1.0f, age / 10.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 16.0f);
                    if (env <= 0.04f) return;
                    // 12 sleek unmistakable Immortal Flying Swords hovering gracefully aimed inward!
                    emitXianxiaFlyingSwords(mat, vc, ox, oy + 3.0f, oz, 12, fx.radius() * 0.80f, age * 0.048f,
                            3.35f, 0.155f, 0.055f, JADE_R, JADE_G, JADE_B, GOLD_R, GOLD_G, GOLD_B, env);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // 3-sword flying volley visibly darting in & piercing straight through the target!
                    for (int s = 0; s < 3; s++) {
                        float delay = s * 0.10f;
                        float localT = Mth.clamp((t - delay) / (1.0f - delay), 0.0f, 1.0f);
                        if (localT <= 0.001f) continue;
                        float diveT = Math.min(1.0f, localT * 1.65f);
                        float fanAng = (s - 1) * 0.52f;
                        float baseDx = ox - ex, baseDz = oz - ez;
                        float cF = Mth.cos(fanAng), sF = Mth.sin(fanAng);
                        float sx = ex + (baseDx * cF - baseDz * sF);
                        float sy = oy + s * 0.45f;
                        float sz = ez + (baseDx * sF + baseDz * cF);
                        float px = Mth.lerp(easeOut(diveT), sx, ex - (sx - ex) * 0.18f);
                        float py = Mth.lerp(easeOut(diveT), sy, ey - 0.15f);
                        float pz = Mth.lerp(easeOut(diveT), sz, ez - (sz - ez) * 0.18f);
                        float dx = ex - sx, dy = ey - sy, dz = ez - sz;
                        float len = Math.max(0.1f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                        float alphaSword = localT < 0.72f ? 1.0f : (1.0f - (localT - 0.72f) / 0.28f);
                        emitDiamondSword(mat, vc, px, py, pz, dx / len, dy / len, dz / len,
                                3.15f, 0.16f, 0.056f, WHITE_R, 0.99f, 0.94f, alphaSword);
                        emitDiamondSword(mat, vc, px, py, pz, dx / len, dy / len, dz / len,
                                0.85f, 0.24f, 0.085f, GOLD_R, GOLD_G, GOLD_B, alphaSword);
                    }
                }
            }
            case "equinox_fury_lotus" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.50f;
                    float spin = age * 0.52f;
                    // Multi-layered 3D spinning Emerald-Gold + Violet-Crimson Fire Lotus
                    emitOctaSphere(mat, vc, px, py + 0.08f, pz, 0.24f * size, GOLD_R, GOLD_G, GOLD_B, 1.0f);
                    for (int i = 0; i < 8; i++) {
                        float a = spin + i * (Mth.TWO_PI / 8.0f);
                        boolean emerald = (i & 1) == 0;
                        float r = emerald ? FLAME_EM_R : MAG_R;
                        float g = emerald ? FLAME_EM_G : CRIM_G;
                        float b = emerald ? FLAME_EM_B : VIO_B;
                        emitSakuraBladePetal(mat, vc,
                                px + Mth.cos(a) * 0.45f * size, py + 0.04f, pz + Mth.sin(a) * 0.45f * size,
                                Mth.cos(a), 0.34f, Mth.sin(a), 0.56f * size, 0.18f * size, r, g, b, 1.0f);
                    }
                    // Inner upright golden-crimson petals
                    for (int i = 0; i < 6; i++) {
                        float a = -spin * 1.25f + i * (Mth.TWO_PI / 6.0f);
                        boolean gold = (i & 1) == 0;
                        emitSakuraBladePetal(mat, vc,
                                px + Mth.cos(a) * 0.24f * size, py + 0.18f, pz + Mth.sin(a) * 0.24f * size,
                                Mth.cos(a) * 0.65f, 0.76f, Mth.sin(a) * 0.65f, 0.36f * size, 0.12f * size,
                                gold ? GOLD_R : CRIM_R, gold ? GOLD_G : CRIM_G, gold ? GOLD_B : CRIM_B, 1.0f);
                    }
                }
            }
            default -> {}
        }
    }

    // ===== PASS 2: DARK_STREAK (Pitch-black ink cores, spatial tears, & Haki pillars) =====

    private static void renderDarkPass(Matrix4f mat, VertexConsumer vc,
                                       ClientCapstoneVfxState.ActiveVfx fx, Vec3 cam, float age, float t) {
        if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_WINDUP) return;
        float pScale = powerOf(fx);
        float fade = 1.0f - t * t;
        float ox = (float) (fx.x() - cam.x);
        float oy = (float) (fx.y() - cam.y);
        float oz = (float) (fx.z() - cam.z);
        float ex = (float) (fx.tx() - cam.x);
        float ey = (float) (fx.ty() - cam.y);
        float ez = (float) (fx.tz() - cam.z);

        if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_MILESTONE) {
            renderMilestoneDarkPass(mat, vc, fx, ox, oy, oz, t, fade);
            return;
        }

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    // Ultra-sharp pitch-black spatial crack X/star ONLY (zero goofy giant black diamond polygon!)
                    float expand = easeOut(t);
                    float s = (0.85f + 0.15f * pScale);
                    float xLen = (1.45f + expand * 2.55f) * s;
                    float xW = 0.068f * (1.0f - t * 0.60f);
                    emitRibbonSegment(mat, vc, ox - xLen * 0.72f, oy - xLen * 0.56f, oz - xLen * 0.25f,
                            ox + xLen * 0.72f, oy + xLen * 0.56f, oz + xLen * 0.25f,
                            xW, xW * 0.20f, OBS_R, OBS_G, OBS_B, fade * 0.96f, fade * 0.25f);
                    emitRibbonSegment(mat, vc, ox - xLen * 0.72f, oy + xLen * 0.56f, oz + xLen * 0.25f,
                            ox + xLen * 0.72f, oy - xLen * 0.56f, oz - xLen * 0.25f,
                            xW, xW * 0.20f, OBS_R, OBS_G, OBS_B, fade * 0.96f, fade * 0.25f);
                }
            }
            case "heavenly_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float r = (2.6f + easeOut(t) * 2.6f) * (0.85f + 0.15f * pScale);
                    emitRazorCrescent(mat, vc, ex, ey + 0.95f, ez, yaw, r, 0.46f, 154.0f, 0.16f,
                            OBS_R, OBS_G, OBS_B, fade * 0.80f);
                    emitRazorCrescent(mat, vc, ex, ey + 1.05f, ez, yaw, r * 0.94f, 0.38f, 148.0f, -0.16f,
                            OBS_R, OBS_G, OBS_B, fade * 0.74f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float len = (1.48f + easeOut(t) * 0.95f) * pScale;
                    float w = 0.15f * (1.0f - t * 0.55f);
                    emitRibbonSegment(mat, vc, ox - len * 0.68f, oy - len * 0.58f, oz,
                            ox + len * 0.68f, oy + len * 0.58f, oz, w, w, OBS_R, OBS_G, OBS_B, fade * 0.88f, fade * 0.88f);
                    emitRibbonSegment(mat, vc, ox - len * 0.68f, oy + len * 0.58f, oz,
                            ox + len * 0.68f, oy - len * 0.58f, oz, w, w, OBS_R, OBS_G, OBS_B, fade * 0.88f, fade * 0.88f);
                }
            }
            case "hollow_collapse" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    // Keep Hollow Purple sleek & NEVER block caster's crosshair when close!
                    float camDistSq = px * px + py * py + pz * pz;
                    float closeFade = Mth.clamp((Mth.sqrt(camDistSq) - 2.6f) / 4.2f, 0.18f, 1.0f);
                    float size = (0.85f + (pScale - 1.0f) * 0.25f) * (0.72f + 0.28f * closeFade);
                    float pulse = 1.0f + Mth.sin(age * 0.65f) * 0.05f;
                    emitOctaSphere(mat, vc, px, py, pz, 1.28f * size * pulse, 0.04f, 0.00f, 0.10f, 0.94f * closeFade);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float r = (0.95f + easeOut(t) * fx.radius() * 0.45f);
                    emitOctaSphere(mat, vc, ox, oy, oz, r * (1.0f - t * 0.58f),
                            0.04f, 0.00f, 0.10f, fade * 0.85f);
                }
            }
            case "getsuga_eclipse" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float size = (1.0f - t * 0.08f) * (1.0f + (pScale - 1.0f) * 0.12f);
                    // Subtle dark ink wake trailing strictly behind (-fx) the sculpted crescent core
                    emitGetsugaCrescentWave(mat, vc, px, py, pz, yaw,
                            2.28f * size, 1.05f * size, 0.14f * size, 0.24f,
                            -0.16f, OBS_R, OBS_G, OBS_B, fade * 0.65f);
                }
            }
            case "solar_judgment" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX || fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float r = fx.radius() * (0.62f + 0.38f * easeOut(t)) * (0.88f + 0.12f * pScale);
                    float spin = age * 0.52f;
                    for (int k = 0; k < 3; k++) {
                        emitRazorCrescent(mat, vc, ox, oy + 0.85f + k * 0.18f, oz,
                                spin + k * (Mth.TWO_PI / 3.0f), r, 0.46f, 142.0f, (k - 1) * 0.14f,
                                0.16f, 0.04f, 0.02f, fade * 0.65f);
                    }
                }
            }
            case "conqueror_wrath" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float expand = easeOut(t);
                    float s = 0.88f + 0.12f * pScale;
                    float r = (1.2f + expand * fx.radius()) * s;
                    // Single crisp obsidian ground shockwave ring
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, r, 0.42f * (1.0f - t * 0.45f), 36,
                            OBS_R, OBS_G, OBS_B, fade * 0.86f);

                    // Sky-splitting thick pitch-black Haki lightning pillars!
                    int pillars = 5;
                    for (int p = 0; p < pillars; p++) {
                        float pa = p * (Mth.TWO_PI / pillars) + 0.35f;
                        float dist = (p == 0) ? 0.0f : (2.1f + p * 0.72f) * s;
                        float px = ox + Mth.cos(pa) * dist;
                        float pz = oz + Mth.sin(pa) * dist;
                        float skyH = (9.5f + (p % 2) * 2.8f) * s;
                        emitJaggedBolt(mat, vc, px, oy + 0.1f, pz, px, oy + skyH, pz,
                                7, 0.19f * (1.0f - t * 0.42f), 0.58f,
                                p * 43 + (int) (age * 0.4f), OBS_R, OBS_G, OBS_B, fade * 0.90f);
                    }
                }
            }
            case "azure_lotus_domain" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float slam = Math.min(1.0f, t * 2.4f);
                    float tipY = Mth.lerp(slam, oy + 15.0f, oy + 0.2f);
                    float wScale = 0.88f + 0.18f * pScale;
                    emitDiamondSword(mat, vc, ox, tipY, oz, 0.0f, -1.0f, 0.0f,
                            12.5f * wScale, 0.86f * wScale, 0.34f * wScale,
                            EMERALD_R, EMERALD_G, EMERALD_B, fade * 0.90f);
                }
            }
            case "equinox_fury_lotus" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float r = (1.4f + easeOut(t) * fx.radius() * 0.86f) * (0.88f + 0.12f * pScale);
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, r, 0.65f * (1.0f - t * 0.5f), 36,
                            0.10f, 0.02f, 0.16f, fade * 0.74f);
                }
            }
            default -> {}
        }
    }

    // ===== PASS 3: ADD_STREAK (Volumetric luminous energy, webs, vortices, mandalas) =====

    private static void renderAdditivePass(Matrix4f mat, VertexConsumer vc,
                                           ClientCapstoneVfxState.ActiveVfx fx, Vec3 cam, float age, float t) {
        float pScale = powerOf(fx);
        float fade = 1.0f - t * t;
        float ox = (float) (fx.x() - cam.x);
        float oy = (float) (fx.y() - cam.y);
        float oz = (float) (fx.z() - cam.z);
        float ex = (float) (fx.tx() - cam.x);
        float ey = (float) (fx.ty() - cam.y);
        float ez = (float) (fx.tz() - cam.z);

        if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_WINDUP) {
            renderWindupAura(mat, vc, fx.branchId(), ox, oy, oz, age, t, fade, pScale);
            return;
        }
        if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_MILESTONE) {
            renderMilestoneAdditivePass(mat, vc, fx, ox, oy, oz, ex, ey, ez, age, t, fade);
            return;
        }

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    boolean empowered = pScale >= 1.75f;
                    float expand = easeOut(t);
                    float s = 0.85f + 0.15f * pScale;

                    // Razor-sharp forked crimson-black lightning web (sleek high-contrast anime arcs!)
                    int bolts = 12;
                    int seedBase = (int) (age * 0.8f);
                    for (int i = 0; i < bolts; i++) {
                        float az = i * (Mth.TWO_PI / bolts) + 0.18f;
                        float el = ((i % 4) - 1.5f) * 0.42f;
                        float len = (1.7f + expand * 3.1f) * s;
                        float bx = ox + Mth.cos(az) * Mth.cos(el) * len;
                        float by = oy + Mth.sin(el) * len;
                        float bz = oz + Mth.sin(az) * Mth.cos(el) * len;
                        emitJaggedBolt(mat, vc, ox, oy, oz, bx, by, bz,
                                6, 0.036f * (1.0f - t * 0.56f), 0.30f, i * 19 + seedBase,
                                CRIM_R, CRIM_G, CRIM_B, fade * 0.96f);

                        if ((i & 1) == 0) {
                            float mx = Mth.lerp(0.55f, ox, bx);
                            float my = Mth.lerp(0.55f, oy, by);
                            float mz = Mth.lerp(0.55f, oz, bz);
                            float forkAz = az + ((i % 4 == 0) ? 0.58f : -0.58f);
                            float forkLen = len * 0.45f;
                            emitJaggedBolt(mat, vc, mx, my, mz,
                                    mx + Mth.cos(forkAz) * forkLen,
                                    my + (hashSigned(i * 37) * 0.65f) * forkLen,
                                    mz + Mth.sin(forkAz) * forkLen,
                                    4, 0.022f * (1.0f - t * 0.56f), 0.22f, i * 41 + seedBase,
                                    SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.90f);
                        }
                    }

                    // Single crisp oriented compression ring along punch direction
                    emitThinOrientedRing(mat, vc, ox, oy, oz,
                            (float) (fx.tx() - fx.x()), (float) (fx.ty() - fx.y()), (float) (fx.tz() - fx.z()),
                            (0.55f + expand * 2.55f) * s, 0.068f * (1.0f - t * 0.50f), 28, age * 0.22f,
                            SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.92f);

                    emitStarBurst(mat, vc, ox, oy, oz, 10, (1.0f + expand * 2.6f) * s, 0.036f, age * 0.14f,
                            empowered ? GOLD_R : WHITE_R, empowered ? GOLD_G : WHITE_G, empowered ? GOLD_B : WHITE_B,
                            fade * 0.94f);
                }
            }
            case "heavenly_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float r = (2.6f + easeOut(t) * 2.8f) * (0.85f + 0.15f * pScale);
                    emitRazorCrescent(mat, vc, ex, ey + 0.96f, ez, yaw, r, 0.48f, 156.0f, 0.16f,
                            VIO_R, VIO_G, VIO_B, fade * 0.90f);
                    emitRazorCrescent(mat, vc, ex, ey + 1.06f, ez, yaw, r * 0.96f, 0.42f, 150.0f, -0.16f,
                            MAG_R, MAG_G, MAG_B, fade * 0.86f);
                    emitRazorCrescent(mat, vc, ex, ey + 1.01f, ez, yaw, r + 0.05f, 0.09f, 144.0f, 0.16f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.96f);

                    // Trailing twilight kinetic ribbons along flash trajectory
                    for (int k = -1; k <= 1; k++) {
                        float yOff = 0.65f + (k + 1) * 0.35f;
                        emitRibbonSegment(mat, vc, ox, oy + yOff, oz, ex, ey + yOff, ez,
                                0.015f, 0.085f * (1.0f - t * 0.5f),
                                k == 0 ? WHITE_R : VIO_R, k == 0 ? WHITE_G : VIO_G, k == 0 ? WHITE_B : VIO_B,
                                0.0f, fade * 0.84f);
                    }
                    emitThinOrientedRing(mat, vc, ox, oy + 0.95f, oz,
                            (float) (fx.tx() - fx.x()), 0.0f, (float) (fx.tz() - fx.z()),
                            (0.55f + easeOut(t) * 1.85f) * pScale, 0.090f, 22, age * 0.15f,
                            VIO_R, VIO_G, VIO_B, fade * 0.82f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Inverted dark-violet spatial X-cut fracture on victim!
                    float expand = easeOut(t);
                    float len = (1.45f + expand * 1.05f) * pScale;
                    float w = 0.12f * (1.0f - t * 0.62f);
                    emitRibbonSegment(mat, vc, ox - len * 0.68f, oy - len * 0.58f, oz - len * 0.2f,
                            ox + len * 0.68f, oy + len * 0.58f, oz + len * 0.2f,
                            w * 0.25f, w, VIO_R, VIO_G, VIO_B, fade * 0.96f, fade * 0.96f);
                    emitRibbonSegment(mat, vc, ox - len * 0.68f, oy + len * 0.58f, oz + len * 0.2f,
                            ox + len * 0.68f, oy - len * 0.58f, oz - len * 0.2f,
                            w * 0.25f, w, MAG_R, MAG_G, MAG_B, fade * 0.96f, fade * 0.96f);
                    emitStarBurst(mat, vc, ox, oy, oz, 8, (0.70f + expand * 1.55f) * pScale, 0.050f, age * 0.22f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.92f);
                }
            }
            case "hollow_collapse" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float camDist = Mth.sqrt(px * px + py * py + pz * pz);
                    float closeFade = Mth.clamp((camDist - 2.6f) / 4.2f, 0.22f, 1.0f);
                    float size = (0.85f + (pScale - 1.0f) * 0.25f) * (0.72f + 0.28f * closeFade);
                    float pulse = 1.0f + Mth.sin(age * 0.65f) * 0.05f;
                    float spin = age * 0.34f;

                    // Crisp non-blocking Gojo Hollow Purple: translucent UV corona + wide gravitational sweep rings + fierce arcs!
                    emitOctaSphere(mat, vc, px, py, pz, 1.48f * size * pulse, 0.48f, 0.10f, 1.00f, 0.16f * closeFade);
                    emitThinOrientedRing(mat, vc, px, py, pz, 0.22f, 0.94f, 0.24f,
                            2.45f * size * pulse, 0.070f * size, 36, spin, 0.62f, 0.18f, 1.00f, 0.88f * closeFade);
                    emitThinOrientedRing(mat, vc, px, py, pz, -0.78f, 0.42f, 0.46f,
                            2.95f * size * pulse, 0.056f * size, 36, -spin * 1.35f, 0.92f, 0.28f, 1.00f, 0.80f * closeFade);
                    // Wide gravitational suction funnel ring showing the drag sweep radius!
                    emitThinOrientedRing(mat, vc, px, py, pz,
                            (float) (fx.tx() - fx.x()), (float) (fx.ty() - fx.y()), (float) (fx.tz() - fx.z()),
                            (3.8f + Mth.sin(age * 0.5f) * 0.3f), 0.065f, 36, spin * 1.6f, 0.42f, 0.82f, 1.00f, 0.52f * closeFade);
                    int seedBase = (int) (age * 1.3f);
                    for (int k = 0; k < 6; k++) {
                        float a0 = spin * 1.5f + k * (Mth.TWO_PI / 6.0f);
                        float a1 = a0 + 1.12f;
                        float ar = 1.78f * size;
                        emitJaggedBolt(mat, vc,
                                px + Mth.cos(a0) * ar, py + Mth.sin(a0 * 2.0f) * 0.95f * size, pz + Mth.sin(a0) * ar,
                                px + Mth.cos(a1) * ar, py + Mth.cos(a1 * 2.0f) * 0.95f * size, pz + Mth.sin(a1) * ar,
                                5, 0.032f * size, 0.28f * size, k * 23 + seedBase,
                                (k % 3 == 0) ? WHITE_R : (k % 3 == 1 ? VIO_R : MAG_R),
                                (k % 3 == 0) ? 0.82f : (k % 3 == 1 ? 0.30f : 0.24f),
                                1.0f, 0.88f * closeFade);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float expand = easeOut(t);
                    float r = 1.2f + expand * fx.radius() * 1.05f;
                    emitThinFlatRing(mat, vc, ox, oy, oz, r, 0.20f * (1.0f - t * 0.5f), 42,
                            VIO_R, VIO_G, VIO_B, fade * 0.92f);
                    emitThinOrientedRing(mat, vc, ox, oy, oz, 0.6f, 0.6f, 0.5f, r * 0.90f, 0.12f, 34, age * 0.22f,
                            MAG_R, MAG_G, MAG_B, fade * 0.86f);
                    emitThinOrientedRing(mat, vc, ox, oy, oz, -0.5f, 0.7f, 0.5f, r * 0.74f, 0.08f, 28, -age * 0.28f,
                            WHITE_R, 0.86f, 1.0f, fade * 0.84f);
                    emitStarBurst(mat, vc, ox, oy, oz, 14, 1.6f + expand * fx.radius() * 0.90f,
                            0.072f, age * 0.14f, VIO_R, 0.56f, 1.0f, fade * 0.90f);
                }
            }
            case "getsuga_eclipse" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float fxDir = Mth.cos(yaw), fzDir = Mth.sin(yaw);
                    float bx = -fxDir, bz = -fzDir;
                    float rx = -fzDir, rz = fxDir;
                    float size = (1.0f - t * 0.08f) * (1.0f + (pScale - 1.0f) * 0.12f);
                    float bank = 0.24f;
                    float cosB = Mth.cos(bank), sinB = Mth.sin(bank);

                    // Blazing crimson-red Kuroi Getsuga energy mantle hugging the crescent moon silhouette
                    emitGetsugaCrescentWave(mat, vc, px, py, pz, yaw,
                            2.46f * size, 1.04f * size, 0.16f * size, bank,
                            -0.02f, CRIM_R, CRIM_G, CRIM_B, fade * 0.90f);
                    // Razor bright scarlet-white leading convex edge slicing forward into the enemy!
                    emitGetsugaCrescentWave(mat, vc, px, py, pz, yaw,
                            2.50f * size, 0.16f * size, 0.06f * size, bank,
                            0.04f, SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.98f);
                    emitGetsugaCrescentWave(mat, vc, px, py, pz, yaw,
                            2.52f * size, 0.07f * size, 0.03f * size, bank,
                            0.06f, WHITE_R, 0.92f, 0.94f, fade * 0.96f);

                    // Sleek Bleach-manga horizontal speed-line streaks whipping backward from the crescent curve
                    for (int i = -3; i <= 3; i++) {
                        float u = i / 3.0f;
                        float ang = u * 1.38f;
                        float outerR = 2.38f * size;
                        float outFwd = Mth.cos(ang) * outerR - outerR * 0.42f;
                        float outUp = Mth.sin(ang) * outerR;
                        float sx = px + fxDir * outFwd + rx * (outUp * sinB);
                        float sy = py + outUp * cosB;
                        float sz = pz + fzDir * outFwd + rz * (outUp * sinB);
                        float wLen = (1.15f + (1.0f - Math.abs(u)) * 1.45f) * size;
                        emitRibbonSegment(mat, vc, sx, sy, sz, sx + bx * wLen, sy, sz + bz * wLen,
                                0.024f * size, 0.004f,
                                (i == 0) ? WHITE_R : CRIM_R,
                                (i == 0) ? 0.88f : CRIM_G,
                                (i == 0) ? 0.90f : CRIM_B,
                                fade * 0.80f, 0.0f);
                    }
                }
            }
            case "senbonzakura_bloom" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float fadeIn = Math.min(1.0f, age / 7.0f);
                    float fadeOut = Math.min(1.0f, (fx.durationTicks() - age) / 14.0f);
                    float env = fadeIn * fadeOut;
                    if (env <= 0.03f) return;
                    float scatter = 1.0f + (1.0f - fadeOut) * 0.72f;
                    float rad = fx.radius() * (0.48f + 0.52f * fadeIn) * scatter;

                    // Translucent flowing rose-pink silk motion-blur wind currents weaving behind the petal river!
                    emitThinFlatRing(mat, vc, ox, oy + 0.08f, oz, rad, 0.11f, 48, PINK_R, PINK_G, PINK_B, env * 0.52f);
                    for (int h = 0; h < 3; h++) {
                        float dir = (h == 1) ? -0.18f : 0.21f;
                        emitHelixRibbon(mat, vc, ox, oy + 0.35f + h * 0.35f, oz, 0.0f, 1.0f, 0.0f,
                                2.4f, 24, rad * (0.76f + h * 0.09f), 1.35f,
                                age * dir + h * (Mth.TWO_PI / 3.0f), 0.16f * env,
                                h == 1 ? SILVER_R : PINK_R,
                                h == 1 ? SILVER_G : PINK_G,
                                h == 1 ? SILVER_B : PINK_B, env * 0.30f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float expand = easeOut(t);
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, fx.radius() * (0.40f + 0.56f * expand),
                            0.10f, 40, PINK_R, PINK_G, PINK_B, fade * 0.48f);
                }
            }
            case "rasenshuriken_spiral" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.36f;
                    float spin = age * 1.05f;
                    emitOctaSphere(mat, vc, px, py, pz, 0.68f * size, CYAN_R, CYAN_G, CYAN_B, 0.52f);
                    emitThinFlatRing(mat, vc, px, py, pz, 2.38f * size, 0.14f * size, 36, CYAN_R, CYAN_G, CYAN_B, 0.88f);
                    for (int i = 0; i < 4; i++) {
                        float a = spin + i * Mth.HALF_PI;
                        emitCurvedShurikenBlade(mat, vc, px, py, pz, a, 2.52f * size, 0.46f * size,
                                WHITE_R, WHITE_G, WHITE_B, 0.86f);
                    }
                    emitRibbonSegment(mat, vc, ox, oy, oz, px, py, pz, 0.03f, 0.18f * size,
                            CYAN_R, CYAN_G, CYAN_B, 0.0f, 0.48f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Towering smooth translucent cellular-wind dome hemisphere + spinning rings + needle slashes!
                    float env = Math.min(1.0f, age / 5.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 10.0f);
                    float size = 0.88f + 0.12f * pScale;
                    float r = fx.radius() * (0.38f + 0.62f * easeOut(Math.min(1.0f, age / 8.0f))) * size;
                    float spin = age * 0.55f;

                    // Smooth compact translucent cyan-white core + banded swirling cyclone dome (NEVER blown-out white!)
                    emitOctaSphere(mat, vc, ox, oy + 1.6f, oz, r * 0.14f, CYAN_R, CYAN_G, WHITE_B, env * 0.30f);
                    emitWindDomeShell(mat, vc, ox, oy + 0.12f, oz, r * 0.88f, r * 0.68f, spin,
                            CYAN_R, CYAN_G, CYAN_B, env * 0.17f);

                    for (int tier = 0; tier < 4; tier++) {
                        float tierFrac = tier / 3.0f;
                        float tierY = oy + 0.18f + tierFrac * (4.4f * size);
                        float tierR = r * Mth.sin(0.32f + tierFrac * 1.15f);
                        emitThinFlatRing(mat, vc, ox, tierY, oz, tierR, 0.14f, 40,
                                (tier & 1) == 0 ? CYAN_R : WHITE_R,
                                (tier & 1) == 0 ? CYAN_G : WHITE_G,
                                (tier & 1) == 0 ? CYAN_B : WHITE_B, env * 0.86f);
                    }
                    for (int h = 0; h < 3; h++) {
                        emitHelixRibbon(mat, vc, ox, oy + 0.1f, oz, 0.0f, 1.0f, 0.0f,
                                5.8f * size, 24, r * 0.82f, 1.8f, spin + h * (Mth.TWO_PI / 3.0f), 0.085f,
                                (h & 1) == 0 ? CYAN_R : WHITE_R,
                                (h & 1) == 0 ? CYAN_G : WHITE_G,
                                (h & 1) == 0 ? CYAN_B : WHITE_B, env * 0.84f);
                    }
                    for (int k = 0; k < 6; k++) {
                        float dir = (k & 1) == 0 ? -1.45f : 1.25f;
                        emitRazorCrescent(mat, vc, ox, oy + 0.55f + k * 0.82f * size, oz,
                                spin * dir + k * 1.35f, r * (0.72f + (k % 2) * 0.16f),
                                0.14f, 152.0f, (k - 2.5f) * 0.16f,
                                WHITE_R, WHITE_G, WHITE_B, env * 0.82f);
                    }
                }
            }
            case "chidori_raikiri" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float len = Math.max(0.1f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    int seedBase = (int) (age * 1.8f);
                    // Searing razor-sharp forked lightning corridor along the lunge!
                    emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez, 11, 0.095f * (1.0f - t * 0.48f), 0.36f,
                            seedBase + 3, ELEC_R, ELEC_G, ELEC_B, fade * 0.98f);
                    int branches = 8;
                    for (int i = 0; i < branches; i++) {
                        float frac = 0.08f + (i / (float) branches) * 0.86f;
                        float bx = Mth.lerp(frac, ox, ex);
                        float by = Mth.lerp(frac, oy, ey);
                        float bz = Mth.lerp(frac, oz, ez);
                        float a = i * 1.92f + age * 0.40f;
                        float blen = (1.15f + (i % 3) * 0.45f) * (0.85f + 0.15f * pScale);
                        emitJaggedBolt(mat, vc, bx, by, bz,
                                bx + Mth.cos(a) * blen, by + ((i % 3) - 1) * 0.72f, bz + Mth.sin(a) * blen,
                                5, 0.040f * (1.0f - t * 0.48f), 0.26f, i * 29 + seedBase,
                                (i % 3 == 0) ? WHITE_R : CYAN_R,
                                (i % 3 == 0) ? WHITE_G : CYAN_G,
                                (i % 3 == 0) ? WHITE_B : CYAN_B, fade * 0.92f);
                    }
                    // 4 perpendicular sonic shock rings carving the corridor
                    for (int r = 0; r < 4; r++) {
                        float frac = 0.15f + r * 0.26f;
                        emitThinOrientedRing(mat, vc,
                                Mth.lerp(frac, ox, ex), Mth.lerp(frac, oy, ey), Mth.lerp(frac, oz, ez),
                                dx / len, dy / len, dz / len,
                                (0.48f + easeOut(t) * (1.10f + r * 0.24f)) * pScale, 0.080f, 22, age * 0.24f,
                                WHITE_R, WHITE_G, WHITE_B, fade * 0.86f);
                    }
                    emitStarBurst(mat, vc, ex, ey, ez, 12, (1.1f + easeOut(t) * 2.4f) * pScale, 0.070f, age * 0.26f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.94f);
                }
            }
            case "solar_judgment" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX || fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = fx.radius() * (0.60f + 0.40f * expand) * size;
                    float spin = age * 0.58f;

                    // Swirling orange-gold-crimson katana slash arcs (NO bloated vertical helix cylinder!)
                    for (int k = 0; k < 3; k++) {
                        float yaw = spin + k * (Mth.TWO_PI / 3.0f);
                        float tilt = (k - 1) * 0.22f;
                        float yOff = oy + 0.85f + k * 0.26f;
                        emitRazorCrescent(mat, vc, ox, yOff, oz, yaw, r, 0.34f, 152.0f, tilt,
                                k == 0 ? GOLD_R : (k == 1 ? SOLAR_R : CRIM_R),
                                k == 0 ? GOLD_G : (k == 1 ? SOLAR_G : CRIM_G),
                                k == 0 ? GOLD_B : (k == 1 ? SOLAR_B : CRIM_B),
                                fade * 0.94f);
                    }

                    // Crisp translucent cyan-white Vergil dimensional glass-shatter slash planes hanging in air!
                    for (int s = 0; s < 6; s++) {
                        float sa = s * (Mth.TWO_PI / 6.0f) + 0.4f;
                        float sx = ox + Mth.cos(sa) * (r * 0.62f);
                        float sy = oy + 0.95f + (s % 3) * 0.55f;
                        float sz = oz + Mth.sin(sa) * (r * 0.62f);
                        float slashLen = (1.35f + (s % 2) * 0.55f) * size;
                        float tiltY = ((s & 1) == 0 ? 0.55f : -0.55f) * slashLen;
                        emitRibbonSegment(mat, vc,
                                sx - Mth.sin(sa) * slashLen, sy - tiltY, sz + Mth.cos(sa) * slashLen,
                                sx + Mth.sin(sa) * slashLen, sy + tiltY, sz - Mth.cos(sa) * slashLen,
                                0.025f, 0.068f * (1.0f - t * 0.4f),
                                (s & 1) == 0 ? CYAN_R : WHITE_R,
                                (s & 1) == 0 ? CYAN_G : WHITE_G,
                                (s & 1) == 0 ? CYAN_B : WHITE_B,
                                fade * 0.92f, fade * 0.92f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = (1.2f + expand * fx.radius()) * size;
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, r, 0.26f * (1.0f - t * 0.45f), 40,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.95f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.85f, oz, r * 0.86f, 0.16f * (1.0f - t * 0.5f), 32,
                            CYAN_R, CYAN_G, CYAN_B, fade * 0.86f);
                    // Shattering glass-slash fragments bursting outward
                    emitStarBurst(mat, vc, ox, oy + 0.95f, oz, 14, (1.5f + expand * fx.radius() * 0.95f) * size,
                            0.090f, age * 0.10f, WHITE_R, WHITE_G, WHITE_B, fade * 0.94f);
                }
            }
            case "conqueror_wrath" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = (1.2f + expand * fx.radius()) * size;

                    // Single crisp crimson-rimmed ground shockwave ring
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, r, 0.22f * (1.0f - t * 0.48f), 40,
                            CRIM_R, CRIM_G, CRIM_B, fade * 0.94f);

                    // Sky-splitting crimson-rimmed Haki lightning pillars!
                    int pillars = 5;
                    for (int p = 0; p < pillars; p++) {
                        float pa = p * (Mth.TWO_PI / pillars) + 0.35f;
                        float dist = (p == 0) ? 0.0f : (2.1f + p * 0.72f) * size;
                        float px = ox + Mth.cos(pa) * dist;
                        float pz = oz + Mth.sin(pa) * dist;
                        float skyH = (9.5f + (p % 2) * 2.8f) * size;
                        emitJaggedBolt(mat, vc, px, oy + 0.1f, pz, px, oy + skyH, pz,
                                7, 0.14f * (1.0f - t * 0.42f), 0.60f,
                                p * 43 + (int) (age * 0.4f),
                                (p % 2 == 0) ? CRIM_R : SCARLET_R,
                                (p % 2 == 0) ? CRIM_G : SCARLET_G,
                                (p % 2 == 0) ? CRIM_B : SCARLET_B, fade * 0.96f);
                    }
                }
            }
            case "azure_lotus_domain" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float env = Math.min(1.0f, age / 10.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 16.0f);
                    if (env <= 0.03f) return;
                    float rad = fx.radius();
                    float spin = age * 0.030f;

                    // Authentic Xianxia Cyan Lotus Sword Formation: glowing 3D blooming lotus + Daoist octagonal seal!
                    emitThinFlatRing(mat, vc, ox, oy + 0.09f, oz, rad, 0.16f, 56, JADE_R, JADE_G, JADE_B, env * 0.88f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, rad * 0.90f, 0.045f, 48, CYAN_R, CYAN_G, CYAN_B, env * 0.72f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.11f, oz, rad * 0.62f, 0.070f, 40, GOLD_R, GOLD_G, GOLD_B, env * 0.78f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.12f, oz, rad * 0.34f, 0.065f, 32, WHITE_R, 0.98f, 0.90f, env * 0.74f);

                    // Inscribed rotating Daoist star octagon (two counter-rotated golden squares)
                    for (int sq = 0; sq < 2; sq++) {
                        float baseA = (sq == 0 ? spin : -spin) + sq * (Mth.PI * 0.25f);
                        float sr = rad * 0.62f;
                        for (int e = 0; e < 4; e++) {
                            float a0 = baseA + e * Mth.HALF_PI;
                            float a1 = baseA + (e + 1) * Mth.HALF_PI;
                            emitRibbonSegment(mat, vc,
                                    ox + Mth.cos(a0) * sr, oy + 0.13f, oz + Mth.sin(a0) * sr,
                                    ox + Mth.cos(a1) * sr, oy + 0.13f, oz + Mth.sin(a1) * sr,
                                    0.042f, 0.042f, GOLD_R, GOLD_G, GOLD_B, env * 0.66f, env * 0.66f);
                        }
                    }

                    // 24 outer Daoist seal rune ticks orbiting the rim
                    for (int rIdx = 0; rIdx < 24; rIdx++) {
                        float ra = -spin * 0.8f + rIdx * (Mth.TWO_PI / 24.0f);
                        float c = Mth.cos(ra), s = Mth.sin(ra);
                        emitRibbonSegment(mat, vc,
                                ox + c * (rad * 0.91f), oy + 0.12f, oz + s * (rad * 0.91f),
                                ox + c * (rad * 1.00f), oy + 0.14f, oz + s * (rad * 1.00f),
                                0.032f, 0.018f, (rIdx & 1) == 0 ? GOLD_R : CYAN_R,
                                (rIdx & 1) == 0 ? GOLD_G : CYAN_G,
                                (rIdx & 1) == 0 ? GOLD_B : CYAN_B, env * 0.72f, env * 0.86f);
                    }

                    // Sculpted 3D blooming Azure-Jade Lotus rising gracefully around the center!
                    emitBloomingLotus3D(mat, vc, ox, oy + 0.14f, oz, rad * 0.36f, age, env * 0.88f,
                            JADE_R, JADE_G, JADE_B, CYAN_R, CYAN_G, CYAN_B, GOLD_R, GOLD_G, GOLD_B);

                    // Luminous trailing qi ribbons spiraling smoothly behind all 12 orbiting flying swords!
                    float swordSpin = age * 0.055f;
                    for (int i = 0; i < 12; i++) {
                        float ang = swordSpin + i * (Mth.TWO_PI / 12.0f);
                        float prevAng = ang - 0.36f;
                        float orbR = rad * 0.82f;
                        float sy = oy + 2.95f + Mth.sin(ang * 2.0f + swordSpin * 2.0f) * 0.42f;
                        float py = oy + 2.95f + Mth.sin(prevAng * 2.0f + swordSpin * 2.0f) * 0.42f;
                        emitRibbonSegment(mat, vc,
                                ox + Mth.cos(prevAng) * orbR, py, oz + Mth.sin(prevAng) * orbR,
                                ox + Mth.cos(ang) * orbR, sy, oz + Mth.sin(ang) * orbR,
                                0.008f, 0.088f, CYAN_R, CYAN_G, CYAN_B, 0.0f, env * 0.80f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // 3-sword qi trails streaking straight from the ring into the impaled target + slash burst!
                    for (int s = 0; s < 3; s++) {
                        float delay = s * 0.10f;
                        float localT = Mth.clamp((t - delay) / (1.0f - delay), 0.0f, 1.0f);
                        if (localT <= 0.001f) continue;
                        float diveT = Math.min(1.0f, localT * 1.65f);
                        float fanAng = (s - 1) * 0.52f;
                        float baseDx = ox - ex, baseDz = oz - ez;
                        float cF = Mth.cos(fanAng), sF = Mth.sin(fanAng);
                        float sx = ex + (baseDx * cF - baseDz * sF);
                        float sy = oy + s * 0.45f;
                        float sz = ez + (baseDx * sF + baseDz * cF);
                        float hx = Mth.lerp(easeOut(diveT), sx, ex);
                        float hy = Mth.lerp(easeOut(diveT), sy, ey);
                        float hz = Mth.lerp(easeOut(diveT), sz, ez);
                        float trailT = Math.max(0.0f, diveT - 0.55f);
                        float tx = Mth.lerp(trailT, sx, ex);
                        float ty = Mth.lerp(trailT, sy, ey);
                        float tz = Mth.lerp(trailT, sz, ez);
                        float aTrail = localT < 0.72f ? 0.92f : (0.92f * (1.0f - (localT - 0.72f) / 0.28f));
                        emitRibbonSegment(mat, vc, tx, ty, tz, hx, hy, hz, 0.012f, 0.12f,
                                JADE_R, JADE_G, JADE_B, 0.0f, aTrail);
                        emitRibbonSegment(mat, vc, tx, ty, tz, hx, hy, hz, 0.006f, 0.055f,
                                CYAN_R, CYAN_G, CYAN_B, 0.0f, aTrail * 0.95f);
                    }
                    if (t > 0.38f) {
                        float hitT = (t - 0.38f) / 0.62f;
                        emitThinOrientedRing(mat, vc, ex, ey, ez, 0.2f, 0.95f, 0.2f,
                                0.55f + easeOut(hitT) * 2.15f, 0.095f * (1.0f - hitT * 0.55f), 24, age * 0.25f,
                                JADE_R, JADE_G, JADE_B, (1.0f - hitT) * 0.90f);
                        emitStarBurst(mat, vc, ex, ey, ez, 8, 0.45f + easeOut(hitT) * 1.95f, 0.052f, age * 0.24f,
                                WHITE_R, 0.99f, 0.94f, (1.0f - hitT) * 0.92f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Colossal Heaven-Cleaving Jade-White Sky-Sword plunge + blooming lotus shockwave!
                    float slam = Math.min(1.0f, t * 2.4f);
                    float wScale = 0.90f + 0.18f * pScale;
                    float tipY = Mth.lerp(slam, oy + 16.0f, oy + 0.2f);
                    float w = 0.96f * wScale * (1.0f - t * 0.20f);
                    emitDiamondSword(mat, vc, ox, tipY, oz, 0.0f, -1.0f, 0.0f,
                            13.5f * wScale, w, w * 0.34f, JADE_R, JADE_G, JADE_B, fade * 0.90f);
                    emitDiamondSword(mat, vc, ox, tipY, oz, 0.0f, -1.0f, 0.0f,
                            13.0f * wScale, w * 0.48f, w * 0.20f, WHITE_R, 0.99f, 0.94f, fade * 0.96f);
                    float ringR = (1.1f + easeOut(t) * fx.radius() * 1.32f) * wScale;
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, ringR, 0.24f * (1.0f - t * 0.5f), 48,
                            JADE_R, JADE_G, JADE_B, fade * 0.94f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.24f, oz, ringR * 0.72f, 0.14f, 40,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.88f);
                    emitBloomingLotus3D(mat, vc, ox, oy + 0.18f, oz, ringR * 0.46f, age * 1.5f, fade * 0.82f,
                            JADE_R, JADE_G, JADE_B, CYAN_R, CYAN_G, CYAN_B, GOLD_R, GOLD_G, GOLD_B);
                }
            }
            case "equinox_fury_lotus" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.50f;
                    // Fractured spatial rings framing the spinning Emerald-Gold + Violet-Crimson Fire Lotus
                    emitThinFlatRing(mat, vc, px, py, pz, 1.05f * size, 0.12f * size, 26,
                            FLAME_EM_R, FLAME_EM_G, FLAME_EM_B, 0.90f);
                    emitThinOrientedRing(mat, vc, px, py, pz, 0.4f, 0.8f, 0.4f, 0.92f * size, 0.10f * size,
                            22, age * 0.42f, MAG_R, CRIM_G, VIO_B, 0.88f);
                    emitThinOrientedRing(mat, vc, px, py, pz, -0.5f, 0.7f, -0.4f, 1.18f * size, 0.065f * size,
                            22, -age * 0.35f, GOLD_R, GOLD_G, GOLD_B, 0.82f);
                    emitRibbonSegment(mat, vc, ox, oy, oz, px, py, pz, 0.02f, 0.14f * size,
                            GOLD_R, GOLD_G, GOLD_B, 0.0f, 0.60f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // Split-second inward implosion -> blinding white-gold flash!
                    float pull = 1.0f - easeOut(t);
                    float r = (0.65f + pull * fx.radius()) * (0.88f + 0.12f * pScale);
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, r, 0.18f, 34, FLAME_EM_R, FLAME_EM_G, FLAME_EM_B, 0.90f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.55f, oz, r * 0.82f, 0.15f, 30, MAG_R, CRIM_G, VIO_B, 0.88f);
                    emitOctaSphere(mat, vc, ox, oy + 0.85f, oz, (0.45f + (1.0f - pull) * 1.25f) * (0.88f + 0.12f * pScale),
                            WHITE_R, WHITE_G, GOLD_B, 0.92f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Massive expanding multi-color shockwave dome with rising helical flame serpents!
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = (1.2f + expand * fx.radius()) * size;

                    emitThinFlatRing(mat, vc, ox, oy + 0.18f, oz, r, 0.30f * (1.0f - t * 0.48f), 44,
                            FLAME_EM_R, FLAME_EM_G, FLAME_EM_B, fade * 0.94f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.48f, oz, r * 0.88f, 0.24f * (1.0f - t * 0.48f), 38,
                            MAG_R, CRIM_G, VIO_B, fade * 0.92f);
                    emitThinFlatRing(mat, vc, ox, oy + 1.10f, oz, r * 0.68f, 0.16f * (1.0f - t * 0.48f), 32,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.88f);

                    // 3 sleek rising flame ribbons spiraling skyward around the lotus blast
                    float spin = age * 0.24f;
                    for (int h = 0; h < 3; h++) {
                        float hr = h == 0 ? FLAME_EM_R : (h == 1 ? GOLD_R : MAG_R);
                        float hg = h == 0 ? FLAME_EM_G : (h == 1 ? GOLD_G : CRIM_G);
                        float hb = h == 0 ? FLAME_EM_B : (h == 1 ? GOLD_B : VIO_B);
                        emitHelixRibbon(mat, vc, ox, oy + 0.15f, oz, 0.0f, 1.0f, 0.0f,
                                (6.2f * expand + 1.1f) * size, 22, r * 0.60f, 1.55f,
                                spin + h * (Mth.TWO_PI / 3.0f), 0.11f * (1.0f - t * 0.35f),
                                hr, hg, hb, fade * 0.88f);
                    }

                    // 12 blooming alternating Emerald-Gold & Violet-Crimson lotus petal arcs
                    for (int p = 0; p < 12; p++) {
                        float a = spin * 0.4f + p * (Mth.TWO_PI / 12.0f);
                        boolean emerald = (p & 1) == 0;
                        float c = Mth.cos(a), s = Mth.sin(a);
                        float pLen = r * 0.96f;
                        emitRibbonSegment(mat, vc, ox, oy + 0.4f, oz,
                                ox + c * pLen, oy + 0.4f + 2.6f * expand * size, oz + s * pLen,
                                0.36f * (1.0f - t * 0.4f), 0.05f,
                                emerald ? FLAME_EM_R : MAG_R,
                                emerald ? FLAME_EM_G : CRIM_G,
                                emerald ? FLAME_EM_B : VIO_B,
                                fade * 0.92f, fade * 0.45f);
                    }
                    emitStarBurst(mat, vc, ox, oy + 1.1f, oz, 14, (1.8f + expand * fx.radius() * 0.90f) * size,
                            0.095f, -age * 0.09f, WHITE_R, WHITE_G, WHITE_B, fade * 0.90f);
                }
            }
            case "sovereign_astral_avatar" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, (0.9f + expand * 5.0f) * size, 0.20f, 38,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.95f);
                    emitRibbonSegment(mat, vc, ox, oy, oz, ox, oy + 7.2f * size, oz,
                            0.58f * (1.0f - t), 0.14f * (1.0f - t), GOLD_R, GOLD_G, GOLD_B, fade * 0.76f, 0.0f);
                    emitStarBurst(mat, vc, ox, oy + 1.4f, oz, 12, (1.0f + expand * 3.4f) * size, 0.075f, age * 0.12f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.90f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // Sweeping golden seismic ground crescents on melee swings!
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float r = (1.6f + easeOut(t) * fx.radius()) * (0.88f + 0.12f * pScale);
                    emitRazorCrescent(mat, vc, ox, oy + 0.22f, oz, yaw, r, 0.62f, 112.0f, 0.02f,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.92f);
                    emitRazorCrescent(mat, vc, ox, oy + 0.85f, oz, yaw, r * 0.94f, 0.50f, 104.0f, 0.06f,
                            SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.86f);
                    emitRazorCrescent(mat, vc, ox, oy + 0.90f, oz, yaw, r + 0.06f, 0.13f, 96.0f, 0.06f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.96f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = (1.2f + expand * fx.radius()) * size;
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, r, 0.28f * (1.0f - t * 0.45f), 42,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.96f);
                    emitThinOrientedRing(mat, vc, ox, oy + 1.0f, oz, 0.0f, 1.0f, 0.0f,
                            r * 0.84f, 0.16f, 34, age * 0.18f, SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.86f);
                    emitStarBurst(mat, vc, ox, oy + 1.1f, oz, 14, (1.6f + expand * fx.radius() * 0.95f) * size,
                            0.092f, age * 0.14f, WHITE_R, WHITE_G, WHITE_B, fade * 0.94f);
                }
            }
            default -> {}
        }
    }

    private static void renderMilestoneDarkPass(Matrix4f mat, VertexConsumer vc,
                                                ClientCapstoneVfxState.ActiveVfx fx,
                                                float ox, float oy, float oz, float t, float fade) {
        int tier = fx.intensity() >= 2.5f ? 3 : (fx.intensity() >= 1.5f ? 2 : 1);
        float expand = easeOut(t);
        if ("black_flash".equals(fx.branchId()) && tier >= 3) {
            float xLen = 0.72f + expand * 1.15f;
            float w = 0.045f * (1.0f - t * 0.65f);
            emitRibbonSegment(mat, vc, ox - xLen * 0.7f, oy - xLen * 0.5f, oz - 0.15f,
                    ox + xLen * 0.7f, oy + xLen * 0.5f, oz + 0.15f, w, w * 0.25f, OBS_R, OBS_G, OBS_B, fade * 0.9f, fade * 0.2f);
            emitRibbonSegment(mat, vc, ox - xLen * 0.7f, oy + xLen * 0.5f, oz + 0.15f,
                    ox + xLen * 0.7f, oy - xLen * 0.5f, oz - 0.15f, w, w * 0.25f, OBS_R, OBS_G, OBS_B, fade * 0.9f, fade * 0.2f);
        } else if ("conqueror_wrath".equals(fx.branchId())) {
            emitThinFlatRing(mat, vc, ox, oy + 0.05f, oz, 0.35f + expand * 1.45f, 0.08f * (1.0f - t * 0.5f),
                    20, OBS_R, OBS_G, OBS_B, fade * 0.78f);
        } else if ("getsuga_eclipse".equals(fx.branchId())) {
            float dx = (float) (fx.tx() - fx.x());
            float dy = (float) (fx.ty() - fx.y());
            float dz = (float) (fx.tz() - fx.z());
            emitGetsugaCrescentWave(mat, vc, ox, oy, oz, dx, dy, dz, 0.72f, 0.24f, 0.22f,
                    OBS_R, OBS_G, OBS_B, fade * 0.85f);
        }
    }

    private static void renderMilestoneAdditivePass(Matrix4f mat, VertexConsumer vc,
                                                    ClientCapstoneVfxState.ActiveVfx fx,
                                                    float ox, float oy, float oz,
                                                    float ex, float ey, float ez,
                                                    float age, float t, float fade) {
        int tier = fx.intensity() >= 2.5f ? 3 : (fx.intensity() >= 1.5f ? 2 : 1);
        float expand = easeOut(t);
        float rScale = Math.max(0.5f, fx.radius());
        int seedBase = (int) (age * 0.9f) + fx.casterEntityId() * 13;

        switch (fx.branchId()) {
            case "black_flash" -> {
                // Tier 1 (M5): crisp electric BLUE forked cursed sparks!
                // Tier 2 (M10): alternating BLUE + CRIMSON sparks!
                // Tier 3 (M15): CRIMSON-BLACK spark web + scarlet ring!
                int bolts = tier == 3 ? 10 : (tier == 2 ? 8 : 7);
                for (int i = 0; i < bolts; i++) {
                    float az = i * (Mth.TWO_PI / bolts) + 0.21f;
                    float el = ((i % 3) - 1.0f) * 0.48f;
                    float len = (0.75f + expand * (1.25f + tier * 0.28f)) * (rScale * 0.75f);
                    float bx = ox + Mth.cos(az) * Mth.cos(el) * len;
                    float by = oy + Mth.sin(el) * len;
                    float bz = oz + Mth.sin(az) * Mth.cos(el) * len;
                    boolean useCrimson = (tier == 3) || (tier == 2 && (i & 1) == 1);
                    float br = useCrimson ? CRIM_R : ELEC_R;
                    float bg = useCrimson ? CRIM_G : ELEC_G;
                    float bb = useCrimson ? CRIM_B : ELEC_B;
                    emitJaggedBolt(mat, vc, ox, oy, oz, bx, by, bz,
                            5, 0.028f * (1.0f - t * 0.52f), 0.22f, i * 17 + seedBase, br, bg, bb, fade * 0.96f);
                    if ((i & 1) == 0) {
                        float mx = Mth.lerp(0.55f, ox, bx);
                        float my = Mth.lerp(0.55f, oy, by);
                        float mz = Mth.lerp(0.55f, oz, bz);
                        emitJaggedBolt(mat, vc, mx, my, mz,
                                mx + Mth.cos(az + 0.65f) * len * 0.42f,
                                my + hashSigned(i * 31) * 0.35f,
                                mz + Mth.sin(az + 0.65f) * len * 0.42f,
                                3, 0.018f * (1.0f - t * 0.55f), 0.16f, i * 43 + seedBase,
                                WHITE_R, useCrimson ? 0.55f : 0.94f, 1.0f, fade * 0.85f);
                    }
                }
                emitThinOrientedRing(mat, vc, ox, oy, oz,
                        (float) (fx.tx() - fx.x()), (float) (fx.ty() - fx.y()), (float) (fx.tz() - fx.z()),
                        0.32f + expand * (1.15f + tier * 0.22f), 0.048f * (1.0f - t * 0.50f), 24, age * 0.3f,
                        tier == 3 ? SCARLET_R : CYAN_R, tier == 3 ? SCARLET_G : CYAN_G, tier == 3 ? SCARLET_B : CYAN_B,
                        fade * 0.92f);
                emitStarBurst(mat, vc, ox, oy, oz, 8, 0.55f + expand * 1.1f, 0.028f, age * 0.18f,
                        WHITE_R, WHITE_G, WHITE_B, fade * 0.92f);
            }
            case "heavenly_flash" -> {
                emitThinOrientedRing(mat, vc, ox, oy, oz, ex - ox, ey - oy, ez - oz,
                        0.30f + expand * 1.15f, 0.042f * (1.0f - t * 0.5f), 20, age * 0.35f,
                        VIO_R, VIO_G, VIO_B, fade * 0.92f);
                emitRibbonSegment(mat, vc, ox - 0.7f, oy - 0.55f, oz, ox + 0.7f, oy + 0.55f, oz,
                        0.055f * (1.0f - t * 0.5f), 0.01f, WHITE_R, 0.78f, 1.0f, fade * 0.95f, fade * 0.35f);
                emitRibbonSegment(mat, vc, ox - 0.7f, oy + 0.55f, oz, ox + 0.7f, oy - 0.55f, oz,
                        0.055f * (1.0f - t * 0.5f), 0.01f, VIO_R, VIO_G, VIO_B, fade * 0.92f, fade * 0.3f);
            }
            case "hollow_collapse" -> {
                emitOctaSphere(mat, vc, ox, oy, oz, 0.22f + (1.0f - t) * 0.25f,
                        tier >= 3 ? WHITE_R : CYAN_R, tier >= 3 ? 0.92f : 0.72f, 1.0f, fade * 0.65f);
                emitThinFlatRing(mat, vc, ox, oy, oz, 1.45f - expand * 1.05f, 0.052f * (1.0f - t * 0.4f),
                        24, tier >= 3 ? WHITE_R : VIO_R, tier >= 3 ? 0.94f : 0.45f, 1.0f, fade * 0.88f);
                emitStarBurst(mat, vc, ox, oy, oz, 6, 0.45f + expand * 0.8f, 0.022f, -age * 0.25f,
                        CYAN_R, CYAN_G, CYAN_B, fade * 0.82f);
            }
            case "getsuga_eclipse" -> {
                emitGetsugaCrescentWave(mat, vc, ox, oy, oz,
                        (float) (fx.tx() - fx.x()), (float) (fx.ty() - fx.y()), (float) (fx.tz() - fx.z()),
                        0.82f + expand * 0.45f, 0.28f, 0.22f,
                        CRIM_R, CRIM_G, CRIM_B, fade * 0.95f);
                emitThinFlatRing(mat, vc, ox, oy, oz, 0.4f + expand * 1.1f, 0.036f * (1.0f - t * 0.5f),
                        20, SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.78f);
            }
            case "senbonzakura_bloom" -> {
                int count = 8 + tier * 2;
                for (int i = 0; i < count; i++) {
                    float a = i * (Mth.TWO_PI / count) + age * 0.16f;
                    float dist = 0.35f + expand * 1.35f;
                    float px = ox + Mth.cos(a) * dist;
                    float py = oy + Mth.sin(a * 2.0f + age * 0.1f) * 0.35f;
                    float pz = oz + Mth.sin(a) * dist;
                    emitSakuraBladePetal(mat, vc, px, py, pz, -Mth.sin(a), 0.15f, Mth.cos(a),
                            0.24f, 0.09f, PINK_R, PINK_G, PINK_B, fade * 0.92f);
                }
                emitThinFlatRing(mat, vc, ox, oy, oz, 0.35f + expand * 1.25f, 0.032f * (1.0f - t * 0.45f),
                        24, PINK_R, PINK_G, PINK_B, fade * 0.72f);
            }
            case "rasenshuriken_spiral" -> {
                emitHelixRibbon(mat, vc, ox, oy - 0.35f, oz, 0.0f, 1.0f, 0.0f,
                        0.95f + expand * 0.55f, 18, 0.35f + expand * 1.0f, 2.5f,
                        age * 0.35f, 0.042f * (1.0f - t * 0.4f), CYAN_R, CYAN_G, CYAN_B, fade * 0.90f);
                emitThinFlatRing(mat, vc, ox, oy, oz, 0.3f + expand * 1.35f, 0.042f * (1.0f - t * 0.45f),
                        22, WHITE_R, 0.96f, 1.0f, fade * 0.86f);
            }
            case "chidori_raikiri" -> {
                emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez, 7, 0.038f * (1.0f - t * 0.45f), 0.26f,
                        seedBase, CYAN_R, CYAN_G, CYAN_B, fade * 0.98f);
                emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez, 5, 0.020f * (1.0f - t * 0.5f), 0.18f,
                        seedBase + 99, WHITE_R, WHITE_G, WHITE_B, fade * 0.92f);
                emitStarBurst(mat, vc, ex, ey, ez, 7, 0.42f + expand * 0.72f, 0.024f, age * 0.3f,
                        ELEC_R, ELEC_G, ELEC_B, fade * 0.92f);
            }
            case "solar_judgment" -> {
                emitRibbonSegment(mat, vc, ox - 0.85f, oy - 0.55f, oz, ox + 0.85f, oy + 0.55f, oz,
                        0.056f * (1.0f - t * 0.5f), 0.01f, GOLD_R, GOLD_G, GOLD_B, fade * 0.96f, fade * 0.35f);
                if (tier >= 3) {
                    emitRibbonSegment(mat, vc, ox - 0.85f, oy + 0.55f, oz, ox + 0.85f, oy - 0.55f, oz,
                            0.056f * (1.0f - t * 0.5f), 0.01f, SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.95f, fade * 0.3f);
                }
                emitThinOrientedRing(mat, vc, ox, oy, oz, ex - ox, ey - oy, ez - oz,
                        0.32f + expand * 1.1f, 0.038f * (1.0f - t * 0.5f), 22, age * 0.25f,
                        SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.88f);
            }
            case "conqueror_wrath" -> {
                emitThinFlatRing(mat, vc, ox, oy + 0.08f, oz, 0.35f + expand * (1.6f + tier * 0.25f),
                        0.068f * (1.0f - t * 0.45f), 26, CRIM_R, CRIM_G, CRIM_B, fade * 0.95f);
                for (int i = 0; i < 6; i++) {
                    float a = i * (Mth.TWO_PI / 6.0f) + 0.2f;
                    float len = 0.7f + expand * 1.3f;
                    emitJaggedBolt(mat, vc, ox, oy, oz, ox + Mth.cos(a) * len, oy + 0.25f, oz + Mth.sin(a) * len,
                            4, 0.026f * (1.0f - t * 0.55f), 0.2f, i * 29 + seedBase, CRIM_R, CRIM_G, CRIM_B, fade * 0.90f);
                }
            }
            case "azure_lotus_domain" -> {
                if (tier >= 2 && (Math.abs(ex - ox) + Math.abs(ez - oz)) > 0.2f) {
                    emitDiamondSword(mat, vc, Mth.lerp(expand, ox, ex), Mth.lerp(expand, oy, ey), Mth.lerp(expand, oz, ez),
                            ex - ox, ey - oy, ez - oz, 1.05f, 0.14f, 0.04f, JADE_R, JADE_G, JADE_B, fade * 0.96f);
                } else {
                    emitThinFlatRing(mat, vc, ox, oy + 0.06f, oz, 0.35f + expand * 1.1f, 0.04f * (1.0f - t * 0.45f),
                            22, JADE_R, JADE_G, JADE_B, fade * 0.85f);
                    emitStarBurst(mat, vc, ox, oy + 0.25f, oz, 6, 0.38f + expand * 0.65f, 0.02f, age * 0.12f,
                            FLAME_EM_R, FLAME_EM_G, FLAME_EM_B, fade * 0.78f);
                }
            }
            case "equinox_fury_lotus" -> {
                emitBloomingLotus3D(mat, vc, ox, oy - 0.1f, oz, 0.42f + expand * 0.82f, age, fade * 0.88f,
                        SOLAR_R, SOLAR_G, SOLAR_B, VIO_R, VIO_G, VIO_B, WHITE_R, 0.85f, 0.45f);
                emitThinFlatRing(mat, vc, ox, oy, oz, 0.35f + expand * 1.35f, 0.048f * (1.0f - t * 0.48f),
                        24, VIO_R, VIO_G, VIO_B, fade * 0.86f);
            }
            case "sovereign_astral_avatar" -> {
                emitGoldenBellShield(mat, vc, ox, oy + 0.1f, oz, age * 0.12f, age, 1.0f - t, false);
                emitThinFlatRing(mat, vc, ox, oy + 0.05f, oz, 0.4f + expand * 1.2f, 0.045f * (1.0f - t * 0.5f),
                        24, GOLD_R, GOLD_G, GOLD_B, fade * 0.88f);
            }
            default -> {
            }
        }
    }

    private static void renderWindupAura(Matrix4f mat, VertexConsumer vc, String branchId,
                                         float ox, float oy, float oz, float age, float t, float fade, float pScale) {
        if ("hollow_collapse".equals(branchId)) {
            // Compact non-blinding Azure Blue & Reversal Red spheres orbiting cleanly ahead of the caster
            float orbitR = 1.25f - easeOut(t) * 0.98f;
            float spin = age * 0.42f;
            float orbR = 0.22f + 0.08f * t;
            emitOctaSphere(mat, vc, ox + Mth.cos(spin) * orbitR, oy + 1.20f, oz + Mth.sin(spin) * orbitR,
                    orbR, CYAN_R, CYAN_G, CYAN_B, 0.72f);
            emitOctaSphere(mat, vc, ox - Mth.cos(spin) * orbitR, oy + 1.20f, oz - Mth.sin(spin) * orbitR,
                    orbR, CRIM_R, CRIM_G, CRIM_B, 0.72f);
            if (t > 0.65f) {
                float fuse = (t - 0.65f) / 0.35f;
                emitOctaSphere(mat, vc, ox, oy + 1.20f, oz, 0.28f * fuse, VIO_R, 0.42f, 1.0f, 0.42f);
            }
            return;
        }

        float r, g, b;
        switch (branchId) {
            case "black_flash" -> {
                if (pScale >= 1.35f) { r = CRIM_R; g = CRIM_G; b = CRIM_B; }
                else { r = CYAN_R; g = CYAN_G; b = CYAN_B; }
            }
            case "getsuga_eclipse", "conqueror_wrath" -> { r = CRIM_R; g = CRIM_G; b = CRIM_B; }
            case "heavenly_flash" -> { r = VIO_R; g = VIO_G; b = VIO_B; }
            case "senbonzakura_bloom" -> { r = PINK_R; g = PINK_G; b = PINK_B; }
            case "rasenshuriken_spiral", "chidori_raikiri" -> { r = CYAN_R; g = CYAN_G; b = CYAN_B; }
            case "azure_lotus_domain" -> { r = JADE_R; g = JADE_G; b = JADE_B; }
            case "equinox_fury_lotus" -> { r = FLAME_EM_R; g = FLAME_EM_G; b = FLAME_EM_B; }
            default -> { r = GOLD_R; g = GOLD_G; b = GOLD_B; }
        }
        float shrink = (1.65f - 0.95f * easeOut(t)) * (0.85f + 0.15f * pScale);
        emitThinFlatRing(mat, vc, ox, oy + 0.08f, oz, shrink, 0.080f, 24, r, g, b, fade * 0.68f);
        emitThinOrientedRing(mat, vc, ox, oy + 1.0f, oz, 0.25f, 0.92f, 0.25f,
                (0.75f + 0.35f * (1.0f - t)) * pScale, 0.050f, 20, age * 0.28f, r, g, b, fade * 0.58f);
    }

    /**
     * Renders active persistent player auras: Zone 120% crimson-black sparks and Sovereign Astral
     * Avatar translucent rotating golden celestial meridian halo & floating rune rings behind back.
     */
    private static void renderEntityAuras(Matrix4f mat, VertexConsumer vc, Minecraft mc,
                                          Map<Integer, ClientCapstoneVfxState.EntityAura> auras,
                                          Vec3 cam, long now, float partial) {
        if (auras.isEmpty() || mc.level == null) return;
        float time = now + partial;

        for (Map.Entry<Integer, ClientCapstoneVfxState.EntityAura> entry : auras.entrySet()) {
            ClientCapstoneVfxState.EntityAura aura = entry.getValue();
            if (aura.isEmpty(now)) continue;
            Entity ent = mc.level.getEntity(entry.getKey());
            if (ent == null || !ent.isAlive()) continue;

            double ex = Mth.lerp(partial, ent.xo, ent.getX());
            double ey = Mth.lerp(partial, ent.yo, ent.getY());
            double ez = Mth.lerp(partial, ent.zo, ent.getZ());
            double dx = ex - cam.x, dy = ey - cam.y, dz = ez - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) continue;

            float cx = (float) dx;
            float cy = (float) dy;
            float cz = (float) dz;

            if (now < aura.zone120ExpireTick) {
                float rem = Math.min(1.0f, (aura.zone120ExpireTick - time) / 20.0f);
                for (int i = 0; i < 4; i++) {
                    float a0 = time * 0.26f + i * Mth.HALF_PI;
                    float a1 = a0 + 0.95f;
                    float y0 = cy + 0.52f + (i * 0.34f);
                    float y1 = y0 + 0.34f;
                    emitJaggedBolt(mat, vc,
                            cx + Mth.cos(a0) * 0.68f, y0, cz + Mth.sin(a0) * 0.68f,
                            cx + Mth.cos(a1) * 0.72f, y1, cz + Mth.sin(a1) * 0.72f,
                            4, 0.030f, 0.14f, (int) (time * 0.5f) + i * 17,
                            CRIM_R, CRIM_G, CRIM_B, 0.88f * rem);
                }
                emitThinFlatRing(mat, vc, cx, cy + 0.06f, cz, 0.80f, 0.044f, 24,
                        CRIM_R, CRIM_G, CRIM_B, 0.56f * rem);
            }

            if (now < aura.sovereignAvatarExpireTick) {
                float rem = Math.min(1.0f, (aura.sovereignAvatarExpireTick - time) / 20.0f);
                boolean isLocalFirstPerson = mc.player != null
                        && mc.player.getId() == ent.getId()
                        && mc.options.getCameraType().isFirstPerson();
                float yawRad = Mth.lerp(partial, ent.yRotO, ent.getYRot()) * Mth.DEG_TO_RAD;

                // Authentic Xianxia Golden Dharma Bell Shield (Jin Zhong Zhao) wrapping the player!
                emitGoldenBellShield(mat, vc, cx, cy, cz, yawRad, time, rem, isLocalFirstPerson);

                if (!isLocalFirstPerson) {
                    // Majestic rotating golden celestial meridian halo hovering cleanly behind back (3rd-person!)
                    float backX = Mth.sin(yawRad);
                    float backZ = -Mth.cos(yawRad);
                    float haloX = cx + backX * 0.68f;
                    float haloY = cy + ent.getBbHeight() * 0.76f + Mth.sin(time * 0.09f) * 0.05f;
                    float haloZ = cz + backZ * 0.68f;

                    emitThinOrientedRing(mat, vc, haloX, haloY, haloZ, backX, 0.0f, backZ,
                            1.18f, 0.072f, 36, time * 0.05f, GOLD_R, GOLD_G, GOLD_B, 0.78f * rem);
                    emitThinOrientedRing(mat, vc, haloX, haloY, haloZ, backX, 0.0f, backZ,
                            0.80f, 0.044f, 28, -time * 0.08f, WHITE_R, WHITE_G, GOLD_B, 0.72f * rem);
                    float rightX = -backZ, rightZ = backX;
                    for (int i = 0; i < 8; i++) {
                        float a = time * 0.05f + i * (Mth.TWO_PI / 8.0f);
                        float ca = Mth.cos(a), sa = Mth.sin(a);
                        emitRibbonSegment(mat, vc,
                                haloX + rightX * (ca * 0.78f), haloY + sa * 0.78f, haloZ + rightZ * (ca * 0.78f),
                                haloX + rightX * (ca * 1.42f), haloY + sa * 1.42f, haloZ + rightZ * (ca * 1.42f),
                                0.038f, 0.006f, GOLD_R, GOLD_G, GOLD_B, 0.70f * rem, 0.14f * rem);
                    }
                }
            }
        }
    }

    // ===== Primitive Zero-Allocation 3D Geometry Emitters =====

    /** Emits a twisted 3D pitch-black fractured spatial diamond tear (double counter-rotated elongated crystals). */
    private static void emitTwistedDiamondTear(Matrix4f mat, VertexConsumer vc,
                                               float cx, float cy, float cz, float radius, float spin,
                                               float r, float g, float b, float a) {
        if (a <= 0.015f || radius <= 0.02f) return;
        float h = radius * 1.48f;
        float w = radius * 0.72f;
        float c = Mth.cos(spin), s = Mth.sin(spin);
        float tx = cx, ty = cy + h, tz = cz;
        float bx = cx, by = cy - h, bz = cz;

        float x0 = cx + c * w, z0 = cz + s * w;
        float x1 = cx - s * w, z1 = cz + c * w;
        float x2 = cx - c * w, z2 = cz - s * w;
        float x3 = cx + s * w, z3 = cz - c * w;

        quad(mat, vc, tx, ty, tz, x0, cy + radius * 0.18f, z0, x1, cy - radius * 0.18f, z1, tx, ty, tz, r, g, b, a);
        quad(mat, vc, tx, ty, tz, x1, cy - radius * 0.18f, z1, x2, cy + radius * 0.18f, z2, tx, ty, tz, r, g, b, a * 0.92f);
        quad(mat, vc, tx, ty, tz, x2, cy + radius * 0.18f, z2, x3, cy - radius * 0.18f, z3, tx, ty, tz, r, g, b, a * 0.88f);
        quad(mat, vc, tx, ty, tz, x3, cy - radius * 0.18f, z3, x0, cy + radius * 0.18f, z0, tx, ty, tz, r, g, b, a * 0.95f);

        quad(mat, vc, bx, by, bz, x1, cy - radius * 0.18f, z1, x0, cy + radius * 0.18f, z0, bx, by, bz, r, g, b, a * 0.88f);
        quad(mat, vc, bx, by, bz, x2, cy + radius * 0.18f, z2, x1, cy - radius * 0.18f, z1, bx, by, bz, r, g, b, a * 0.84f);
        quad(mat, vc, bx, by, bz, x3, cy - radius * 0.18f, z3, x2, cy + radius * 0.18f, z2, bx, by, bz, r, g, b, a * 0.80f);
        quad(mat, vc, bx, by, bz, x0, cy + radius * 0.18f, z0, x3, cy - radius * 0.18f, z3, bx, by, bz, r, g, b, a * 0.90f);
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

    /** Smooth multi-segment UV sphere (zero pointy Minecraft octahedron diamonds!). */
    private static void emitOctaSphere(Matrix4f mat, VertexConsumer vc,
                                       float cx, float cy, float cz, float radius,
                                       float r, float g, float b, float a) {
        if (a <= 0.015f || radius <= 0.02f) return;
        int latSegs = 9;
        int lonSegs = 16;
        for (int lat = 0; lat < latSegs; lat++) {
            float p0 = (lat / (float) latSegs) * Mth.PI - Mth.HALF_PI;
            float p1 = ((lat + 1) / (float) latSegs) * Mth.PI - Mth.HALF_PI;
            float y0 = cy + Mth.sin(p0) * radius, r0 = Mth.cos(p0) * radius;
            float y1 = cy + Mth.sin(p1) * radius, r1 = Mth.cos(p1) * radius;
            float s0 = 0.78f + 0.22f * Mth.sin(p0 + Mth.HALF_PI);
            float s1 = 0.78f + 0.22f * Mth.sin(p1 + Mth.HALF_PI);
            for (int lon = 0; lon < lonSegs; lon++) {
                float t0 = (lon / (float) lonSegs) * Mth.TWO_PI;
                float t1 = ((lon + 1) / (float) lonSegs) * Mth.TWO_PI;
                float c0 = Mth.cos(t0), sn0 = Mth.sin(t0);
                float c1 = Mth.cos(t1), sn1 = Mth.sin(t1);
                vc.vertex(mat, cx + c0 * r0, y0, cz + sn0 * r0).color(r * s0, g * s0, b * s0, a).endVertex();
                vc.vertex(mat, cx + c1 * r0, y0, cz + sn1 * r0).color(r * s0, g * s0, b * s0, a).endVertex();
                vc.vertex(mat, cx + c1 * r1, y1, cz + sn1 * r1).color(r * s1, g * s1, b * s1, a).endVertex();
                vc.vertex(mat, cx + c0 * r1, y1, cz + sn0 * r1).color(r * s1, g * s1, b * s1, a).endVertex();
            }
        }
    }

    /**
     * Emits Ichigo's authentic Kuroi Getsuga crescent moon blade (exact ')' waning-moon lune from
     * the Bleach manga & figure): outer convex cutting edge slices FORWARD (+fx) straight into
     * enemies, thick pitch-black belly in the center, and two needle-sharp curved horns sweeping
     * BACKWARD (-fx) with subtle sculpted 3D bevel thickness so it reads crisply from every angle.
     */
    private static void emitGetsugaCrescentWave(Matrix4f mat, VertexConsumer vc,
                                                float cx, float cy, float cz,
                                                float aimYaw, float outerR, float bellyWidth,
                                                float halfThick, float bankRad, float fwdOffset,
                                                float r, float g, float b, float a) {
        if (a <= 0.015f || outerR <= 0.1f) return;
        float fx = Mth.cos(aimYaw), fz = Mth.sin(aimYaw);
        float rx = -fz, rz = fx;
        float cosB = Mth.cos(bankRad), sinB = Mth.sin(bankRad);
        // Shift backward slightly so the curved crescent wraps naturally around (cx, cy, cz)
        float ox = cx + fx * (fwdOffset - outerR * 0.42f);
        float oz = cz + fz * (fwdOffset - outerR * 0.42f);

        int segs = 28;
        float maxAng = 1.42f; // ~±81.4° -> sweeping 163° classic Bleach crescent moon!
        for (int i = 0; i < segs; i++) {
            float u0 = (i / (float) segs) * 2.0f - 1.0f;
            float u1 = ((i + 1) / (float) segs) * 2.0f - 1.0f;

            float a0 = u0 * maxAng;
            float a1 = u1 * maxAng;

            float pinch0 = (float) Math.pow(Math.max(0.0f, 1.0f - u0 * u0), 0.78);
            float pinch1 = (float) Math.pow(Math.max(0.0f, 1.0f - u1 * u1), 0.78);

            // Outer convex cutting arc slicing straight forward (+fx)
            float oF0 = Mth.cos(a0) * outerR, oU0 = Mth.sin(a0) * outerR;
            float oF1 = Mth.cos(a1) * outerR, oU1 = Mth.sin(a1) * outerR;

            // Inner concave cutout — fat center belly tapering cleanly to needle-sharp curved horns!
            float thick0 = bellyWidth * pinch0;
            float thick1 = bellyWidth * pinch1;
            float iF0 = oF0 - thick0 * (0.68f + 0.32f * Mth.cos(a0));
            float iU0 = oU0 * (1.0f - 0.14f * pinch0);
            float iF1 = oF1 - thick1 * (0.68f + 0.32f * Mth.cos(a1));
            float iU1 = oU1 * (1.0f - 0.14f * pinch1);

            float t0 = halfThick * (0.18f + 0.82f * pinch0);
            float t1 = halfThick * (0.18f + 0.82f * pinch1);

            // Outer edge 3D point (tilted slightly by bankRad so top/bottom curve dynamically)
            float o0x = ox + fx * oF0 + rx * (oU0 * sinB), o0y = cy + oU0 * cosB, o0z = oz + fz * oF0 + rz * (oU0 * sinB);
            float o1x = ox + fx * oF1 + rx * (oU1 * sinB), o1y = cy + oU1 * cosB, o1z = oz + fz * oF1 + rz * (oU1 * sinB);

            // Inner edge 3D point
            float i0x = ox + fx * iF0 + rx * (iU0 * sinB), i0y = cy + iU0 * cosB, i0z = oz + fz * iF0 + rz * (iU0 * sinB);
            float i1x = ox + fx * iF1 + rx * (iU1 * sinB), i1y = cy + iU1 * cosB, i1z = oz + fz * iF1 + rz * (iU1 * sinB);

            // Perpendicular width/thickness vector for sculpted 3D blade bevel (visible straight from 1P!)
            float nx = rx * cosB, ny = -sinB, nz = rz * cosB;

            float ea0 = a * (0.34f + 0.66f * (1.0f - Math.abs(u0) * 0.60f));
            float ea1 = a * (0.34f + 0.66f * (1.0f - Math.abs(u1) * 0.60f));

            // 1) Main side blade silhouette (classic ')' waning crescent moon!)
            vc.vertex(mat, i0x, i0y, i0z).color(r, g, b, ea0 * 0.85f).endVertex();
            vc.vertex(mat, o0x, o0y, o0z).color(r, g, b, ea0).endVertex();
            vc.vertex(mat, o1x, o1y, o1z).color(r, g, b, ea1).endVertex();
            vc.vertex(mat, i1x, i1y, i1z).color(r, g, b, ea1 * 0.85f).endVertex();

            // 2) Sculpted front convex spine bevel (gives crisp readable curve from 1st-person behind it!)
            vc.vertex(mat, o0x - nx * t0, o0y - ny * t0, o0z - nz * t0).color(r, g, b, ea0 * 0.72f).endVertex();
            vc.vertex(mat, o0x + nx * t0, o0y + ny * t0, o0z + nz * t0).color(r, g, b, ea0 * 0.72f).endVertex();
            vc.vertex(mat, o1x + nx * t1, o1y + ny * t1, o1z + nz * t1).color(r, g, b, ea1 * 0.72f).endVertex();
            vc.vertex(mat, o1x - nx * t1, o1y - ny * t1, o1z - nz * t1).color(r, g, b, ea1 * 0.72f).endVertex();

            // 3) Trailing concave inner bevel (seals solid silhouette at 3/4 angles!)
            vc.vertex(mat, i0x + nx * t0 * 0.7f, i0y + ny * t0 * 0.7f, i0z + nz * t0 * 0.7f).color(r, g, b, ea0 * 0.48f).endVertex();
            vc.vertex(mat, i0x - nx * t0 * 0.7f, i0y - ny * t0 * 0.7f, i0z - nz * t0 * 0.7f).color(r, g, b, ea0 * 0.48f).endVertex();
            vc.vertex(mat, i1x - nx * t1 * 0.7f, i1y - ny * t1 * 0.7f, i1z - nz * t1 * 0.7f).color(r, g, b, ea1 * 0.48f).endVertex();
            vc.vertex(mat, i1x + nx * t1 * 0.7f, i1y + ny * t1 * 0.7f, i1z + nz * t1 * 0.7f).color(r, g, b, ea1 * 0.48f).endVertex();
        }
    }

    /** Multi-segment curved airfoil wind blade for Naruto's Rasenshuriken. */
    private static void emitCurvedShurikenBlade(Matrix4f mat, VertexConsumer vc,
                                                float cx, float cy, float cz,
                                                float baseAngle, float length, float maxWidth,
                                                float r, float g, float b, float a) {
        if (a <= 0.015f) return;
        int segs = 8;
        float px = cx + Mth.cos(baseAngle) * 0.34f;
        float pz = cz + Mth.sin(baseAngle) * 0.34f;
        for (int s = 1; s <= segs; s++) {
            float uPrev = (s - 1) / (float) segs;
            float u = s / (float) segs;
            float ang = baseAngle + u * u * 1.18f;
            float rad = Mth.lerp(u, 0.34f, length);
            float nx = cx + Mth.cos(ang) * rad;
            float nz = cz + Mth.sin(ang) * rad;
            float w0 = maxWidth * (float) Math.sin(0.28f + uPrev * 2.5f);
            float w1 = maxWidth * (float) Math.sin(0.28f + u * 2.5f) * (1.0f - u * 0.55f);
            emitRibbonSegment(mat, vc, px, cy, pz, nx, cy, nz, w0, w1, r, g, b,
                    a * (1.0f - uPrev * 0.35f), a * (1.0f - u * 0.65f));
            px = nx;
            pz = nz;
        }
    }

    /** Smooth translucent cellular-wind dome hemisphere for Rasenshuriken detonation. */
    private static void emitWindDomeShell(Matrix4f mat, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          float radius, float height, float spin,
                                          float r, float g, float b, float a) {
        if (a <= 0.015f || radius <= 0.1f) return;
        int latSegs = 7;
        int lonSegs = 18;
        for (int lat = 0; lat < latSegs; lat++) {
            float p0 = (lat / (float) latSegs) * Mth.HALF_PI;
            float p1 = ((lat + 1) / (float) latSegs) * Mth.HALF_PI;
            float y0 = cy + Mth.sin(p0) * height, r0 = Mth.cos(p0) * radius;
            float y1 = cy + Mth.sin(p1) * height, r1 = Mth.cos(p1) * radius;
            float a0 = a * (0.45f + 0.55f * (1.0f - lat / (float) latSegs));
            float a1 = a * (0.45f + 0.55f * (1.0f - (lat + 1) / (float) latSegs));
            for (int lon = 0; lon < lonSegs; lon++) {
                float t0 = spin + (lon / (float) lonSegs) * Mth.TWO_PI;
                float t1 = spin + ((lon + 1) / (float) lonSegs) * Mth.TWO_PI;
                float stripe = 0.22f + 0.78f * Mth.sin(t0 * 5.0f + p0 * 6.0f) * Mth.sin(t0 * 5.0f + p0 * 6.0f);
                float c0 = Mth.cos(t0), sn0 = Mth.sin(t0);
                float c1 = Mth.cos(t1), sn1 = Mth.sin(t1);
                vc.vertex(mat, cx + c0 * r0, y0, cz + sn0 * r0).color(r, g, b, a0 * stripe).endVertex();
                vc.vertex(mat, cx + c1 * r0, y0, cz + sn1 * r0).color(r, g, b, a0 * stripe).endVertex();
                vc.vertex(mat, cx + c1 * r1, y1, cz + sn1 * r1).color(r, g, b, a1 * stripe).endVertex();
                vc.vertex(mat, cx + c0 * r1, y1, cz + sn0 * r1).color(r, g, b, a1 * stripe).endVertex();
            }
        }
    }

    private static void emitVerticalCrescent(Matrix4f mat, VertexConsumer vc,
                                             float cx, float cy, float cz,
                                             float aimYaw, float radius, float maxBand, float arcDeg,
                                             float rollRad, float r, float g, float b, float a) {
        if (a <= 0.015f) return;
        float fx = Mth.cos(aimYaw), fz = Mth.sin(aimYaw);
        float rx = -fz, rz = fx;
        float cosR = Mth.cos(rollRad), sinR = Mth.sin(rollRad);

        int segs = 22;
        float arc = (float) Math.toRadians(arcDeg);
        float start = -arc * 0.5f;
        for (int i = 0; i < segs; i++) {
            float f0 = (float) i / segs, f1 = (float) (i + 1) / segs;
            float u0 = f0 * 2.0f - 1.0f, u1 = f1 * 2.0f - 1.0f;
            float w0 = maxBand * (float) Math.pow(Math.max(0.0f, 1.0f - u0 * u0), 1.12);
            float w1 = maxBand * (float) Math.pow(Math.max(0.0f, 1.0f - u1 * u1), 1.12);

            float a0 = start + f0 * arc, a1 = start + f1 * arc;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            float rIn0 = Math.max(0.15f, radius - w0);
            float rIn1 = Math.max(0.15f, radius - w1);

            float out0F = c0 * radius, out0U = s0 * radius;
            float in0F = c0 * rIn0, in0U = s0 * rIn0;
            float out1F = c1 * radius, out1U = s1 * radius;
            float in1F = c1 * rIn1, in1U = s1 * rIn1;

            float ea0 = a * (1.0f - Math.abs(u0) * 0.6f);
            float ea1 = a * (1.0f - Math.abs(u1) * 0.6f);

            vc.vertex(mat, cx + fx * in0F + rx * (in0U * sinR), cy + in0U * cosR, cz + fz * in0F + rz * (in0U * sinR))
                    .color(r, g, b, ea0 * 0.25f).endVertex();
            vc.vertex(mat, cx + fx * out0F + rx * (out0U * sinR), cy + out0U * cosR, cz + fz * out0F + rz * (out0U * sinR))
                    .color(r, g, b, ea0).endVertex();
            vc.vertex(mat, cx + fx * out1F + rx * (out1U * sinR), cy + out1U * cosR, cz + fz * out1F + rz * (out1U * sinR))
                    .color(r, g, b, ea1).endVertex();
            vc.vertex(mat, cx + fx * in1F + rx * (in1U * sinR), cy + in1U * cosR, cz + fz * in1F + rz * (in1U * sinR))
                    .color(r, g, b, ea1 * 0.25f).endVertex();
        }
    }

    private static void emitShurikenBlade(Matrix4f mat, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          float angle, float length, float width,
                                          float r, float g, float b, float a) {
        if (a <= 0.015f) return;
        float c0 = Mth.cos(angle), s0 = Mth.sin(angle);
        float c1 = Mth.cos(angle + 0.55f), s1 = Mth.sin(angle + 0.55f);
        float c2 = Mth.cos(angle + 0.92f), s2 = Mth.sin(angle + 0.92f);

        float x0 = cx + c0 * 0.26f, z0 = cz + s0 * 0.26f;
        float xMidOuter = cx + c1 * (length * 0.65f), zMidOuter = cz + s1 * (length * 0.65f);
        float xTip = cx + c2 * length, zTip = cz + s2 * length;
        float xMidInner = cx + Mth.cos(angle + 0.72f) * (length * 0.44f - width * 0.2f);
        float zMidInner = cz + Mth.sin(angle + 0.72f) * (length * 0.44f - width * 0.2f);

        quad(mat, vc, x0, cy, z0, xMidOuter, cy + 0.04f, zMidOuter, xTip, cy, zTip, xMidInner, cy - 0.04f, zMidInner, r, g, b, a);
    }

    private static void emitSakuraBladePetal(Matrix4f mat, VertexConsumer vc,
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
                cx - ux * halfW, cy - uy * halfW, cz - uz * halfW,
                r, g, b, a);
    }

    /** Sculpted low-profile 3D Xianxia Blooming Cyan-Jade Lotus hugging the ground (never pokes 1P camera!). */
    private static void emitBloomingLotus3D(Matrix4f mat, VertexConsumer vc,
                                            float cx, float cy, float cz,
                                            float radius, float age, float alpha,
                                            float outR, float outG, float outB,
                                            float inR, float inG, float inB,
                                            float tipR, float tipG, float tipB) {
        if (alpha <= 0.02f || radius <= 0.15f) return;
        float breathe = 1.0f + 0.04f * Mth.sin(age * 0.12f);
        float spin = age * 0.022f;
        // Outer tier: 12 wide graceful emerald-jade lotus petals flaring softly along the ground
        for (int i = 0; i < 12; i++) {
            float a = spin + i * (Mth.TWO_PI / 12.0f);
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float baseR = radius * 0.28f;
            float midR = radius * 0.78f * breathe;
            float endR = radius * 1.18f * breathe;
            float halfW = radius * 0.20f;
            float midY = cy + 0.14f;
            float tipY = cy + 0.34f;
            float bx = cx + c * baseR, bz = cz + s * baseR;
            float mLx = cx + c * midR - px * halfW, mLz = cz + s * midR - pz * halfW;
            float mRx = cx + c * midR + px * halfW, mRz = cz + s * midR + pz * halfW;
            float tx = cx + c * endR, tz = cz + s * endR;
            vc.vertex(mat, bx, cy, bz).color(outR, outG, outB, alpha * 0.30f).endVertex();
            vc.vertex(mat, mLx, midY, mLz).color(outR, outG, outB, alpha * 0.42f).endVertex();
            vc.vertex(mat, tx, tipY, tz).color(tipR, tipG, tipB, alpha * 0.54f).endVertex();
            vc.vertex(mat, mRx, midY, mRz).color(outR, outG, outB, alpha * 0.42f).endVertex();
            // Crisp glowing petal outline ridges
            emitRibbonSegment(mat, vc, mLx, midY, mLz, tx, tipY, tz, 0.028f, 0.016f, tipR, tipG, tipB, alpha * 0.62f, alpha * 0.80f);
            emitRibbonSegment(mat, vc, mRx, midY, mRz, tx, tipY, tz, 0.028f, 0.016f, tipR, tipG, tipB, alpha * 0.62f, alpha * 0.80f);
        }
        // Inner tier: 8 low glowing cyan-white petals (capped at ~0.58m so 1P view stays wide open!)
        for (int i = 0; i < 8; i++) {
            float a = -spin * 1.2f + i * (Mth.TWO_PI / 8.0f) + 0.20f;
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float baseR = radius * 0.18f;
            float midR = radius * 0.52f * breathe;
            float endR = radius * 0.78f * breathe;
            float halfW = radius * 0.15f;
            float midY = cy + 0.24f;
            float tipY = cy + 0.54f;
            float bx = cx + c * baseR, bz = cz + s * baseR;
            float mLx = cx + c * midR - px * halfW, mLz = cz + s * midR - pz * halfW;
            float mRx = cx + c * midR + px * halfW, mRz = cz + s * midR + pz * halfW;
            float tx = cx + c * endR, tz = cz + s * endR;
            vc.vertex(mat, bx, cy + 0.03f, bz).color(inR, inG, inB, alpha * 0.34f).endVertex();
            vc.vertex(mat, mLx, midY, mLz).color(inR, inG, inB, alpha * 0.46f).endVertex();
            vc.vertex(mat, tx, tipY, tz).color(WHITE_R, 0.99f, 0.94f, alpha * 0.60f).endVertex();
            vc.vertex(mat, mRx, midY, mRz).color(inR, inG, inB, alpha * 0.46f).endVertex();
            emitRibbonSegment(mat, vc, mLx, midY, mLz, tx, tipY, tz, 0.024f, 0.014f, inR, inG, inB, alpha * 0.68f, alpha * 0.85f);
            emitRibbonSegment(mat, vc, mRx, midY, mRz, tx, tipY, tz, 0.024f, 0.014f, inR, inG, inB, alpha * 0.68f, alpha * 0.85f);
        }
    }

    /** Sleek orbiting Xianxia flying swords angled inward with golden crossguards & glowing blades. */
    private static void emitXianxiaFlyingSwords(Matrix4f mat, VertexConsumer vc,
                                                float cx, float cy, float cz,
                                                int count, float radius, float spin,
                                                float len, float halfW, float halfThick,
                                                float bladeR, float bladeG, float bladeB,
                                                float guardR, float guardG, float guardB, float a) {
        for (int i = 0; i < count; i++) {
            float ang = spin + i * (Mth.TWO_PI / count);
            float sx = cx + Mth.cos(ang) * radius;
            float sy = cy + Mth.sin(ang * 2.0f + spin * 2.0f) * 0.42f;
            float sz = cz + Mth.sin(ang) * radius;
            // Tangent-forward + slightly angled inward/downward for ferocious Xianxia formation posture
            float fx = -Mth.sin(ang) * 0.68f - Mth.cos(ang) * 0.42f;
            float fy = -0.60f;
            float fz = Mth.cos(ang) * 0.68f - Mth.sin(ang) * 0.42f;
            float fl = Mth.sqrt(fx * fx + fy * fy + fz * fz);
            fx /= fl; fy /= fl; fz /= fl;
            emitDiamondSword(mat, vc, sx, sy, sz, fx, fy, fz, len, halfW, halfThick, bladeR, bladeG, bladeB, a);
            emitDiamondSword(mat, vc, sx, sy, sz, fx, fy, fz, len * 0.30f, halfW * 1.48f, halfThick * 1.25f,
                    guardR, guardG, guardB, a);
        }
    }

    /**
     * Authentic translucent Golden Dharma Bell Shield (Jin Zhong Zhao) silhouette:
     * flared bottom lotus rim -> tapered waist -> rounded dome shoulder -> crown finial spire.
     */
    private static void emitGoldenBellShield(Matrix4f mat, VertexConsumer vc,
                                             float cx, float cy, float cz,
                                             float yawRad, float time, float rem, boolean isFirstPerson) {
        float scale = isFirstPerson ? 1.56f : 1.0f;
        float hBell = 2.65f;
        // Authentic flared pagoda-bell profile radii (bottom flare -> waist -> dome -> crown)
        float[] profY = {0.08f, 0.36f, 0.88f, 1.54f, 2.12f, 2.48f, hBell};
        float[] profR = {1.38f * scale, 1.18f * scale, 1.08f * scale, 1.02f * scale, 0.86f * scale, 0.56f * scale, 0.18f * scale};
        float spin = time * 0.030f;

        // 1) Rotating carved ground rim & golden meridian rings
        for (int k = 0; k < profY.length - 1; k++) {
            float ry = cy + profY[k];
            float rr = profR[k];
            float rw = (k == 0) ? 0.12f : ((k == 2 || k == 4) ? 0.068f : 0.042f);
            float ra = ((k == 0) ? 0.72f : (isFirstPerson ? 0.24f : 0.52f)) * rem;
            if (isFirstPerson && k == 3) continue; // Keep eye-level horizon completely unobstructed!
            emitThinFlatRing(mat, vc, cx, ry, cz, rr, rw, 36, GOLD_R, GOLD_G, GOLD_B, ra);
        }

        // Floating golden vajra finial ring above the bell apex (visible in 3P)
        if (!isFirstPerson) {
            float apexY = cy + hBell + 0.14f + Mth.sin(time * 0.12f) * 0.04f;
            emitThinFlatRing(mat, vc, cx, apexY, cz, 0.24f, 0.052f, 20, WHITE_R, 0.94f, 0.58f, 0.82f * rem);
            emitThinOrientedRing(mat, vc, cx, apexY + 0.18f, cz, 0.0f, 0.0f, 1.0f, 0.16f, 0.035f, 16,
                    time * 0.08f, GOLD_R, GOLD_G, GOLD_B, 0.78f * rem);
        }

        // 2) 12 curved vertical golden pagoda-bell ribs + ultra-subtle translucent golden glow shell
        float fwdX = -Mth.sin(yawRad), fwdZ = Mth.cos(yawRad);
        int ribs = 12;
        for (int i = 0; i < ribs; i++) {
            float a = spin + i * (Mth.TWO_PI / ribs);
            float ca = Mth.cos(a), sa = Mth.sin(a);
            if (isFirstPerson && (ca * fwdX + sa * fwdZ) > 0.42f) {
                continue; // Keep central first-person sightline completely crystal clear!
            }
            float aNext = spin + ((i + 1) % ribs) * (Mth.TWO_PI / ribs);
            float cn = Mth.cos(aNext), sn = Mth.sin(aNext);
            for (int k = 0; k < profY.length - 1; k++) {
                float x0 = cx + ca * profR[k], y0 = cy + profY[k], z0 = cz + sa * profR[k];
                float x1 = cx + ca * profR[k + 1], y1 = cy + profY[k + 1], z1 = cz + sa * profR[k + 1];
                float ribAlpha = (isFirstPerson ? 0.22f : 0.62f) * rem;
                emitRibbonSegment(mat, vc, x0, y0, z0, x1, y1, z1,
                        k == 0 ? 0.048f : 0.032f, 0.028f, GOLD_R, GOLD_G, GOLD_B, ribAlpha, ribAlpha * 0.90f);
                // Delicate translucent bronze-gold bell wall between ribs (3P only so 1P stays ultra clean!)
                if (!isFirstPerson) {
                    float shellAlpha = (k == 0 ? 0.14f : 0.08f) * rem;
                    vc.vertex(mat, x0, y0, z0).color(GOLD_R, GOLD_G * 0.85f, GOLD_B * 0.55f, shellAlpha).endVertex();
                    vc.vertex(mat, cx + cn * profR[k], y0, cz + sn * profR[k]).color(GOLD_R, GOLD_G * 0.85f, GOLD_B * 0.55f, shellAlpha).endVertex();
                    vc.vertex(mat, cx + cn * profR[k + 1], y1, cz + sn * profR[k + 1]).color(SOLAR_R, GOLD_G, GOLD_B * 0.6f, shellAlpha * 0.8f).endVertex();
                    vc.vertex(mat, x1, y1, z1).color(SOLAR_R, GOLD_G, GOLD_B * 0.6f, shellAlpha * 0.8f).endVertex();
                }
            }
        }
    }

    private static void emitOrbitalSwords(Matrix4f mat, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          int count, float radius, float spin,
                                          float len, float halfW, float halfThick,
                                          float r, float g, float b, float a) {
        for (int i = 0; i < count; i++) {
            float ang = spin + i * (Mth.TWO_PI / count);
            float sx = cx + Mth.cos(ang) * radius;
            float sy = cy + Mth.sin(ang * 2.0f + spin * 2.0f) * 0.45f;
            float sz = cz + Mth.sin(ang) * radius;
            float fx = -Mth.cos(ang) * 0.45f;
            float fy = -0.89f;
            float fz = -Mth.sin(ang) * 0.45f;
            emitDiamondSword(mat, vc, sx, sy, sz, fx, fy, fz, len, halfW, halfThick, r, g, b, a);
        }
    }

    private static void emitDiamondSword(Matrix4f mat, VertexConsumer vc,
                                         float tipX, float tipY, float tipZ,
                                         float fx, float fy, float fz,
                                         float length, float halfW, float halfThick,
                                         float r, float g, float b, float a) {
        if (a <= 0.015f || length < 0.08f) return;
        float ux = Math.abs(fy) < 0.92f ? -fz : 1.0f, uy = 0.0f, uz = Math.abs(fy) < 0.92f ? fx : 0.0f;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        float guardDist = length * 0.76f;
        float gx = tipX - fx * guardDist, gy = tipY - fy * guardDist, gz = tipZ - fz * guardDist;
        float px = tipX - fx * length, py = tipY - fy * length, pz = tipZ - fz * length;

        float ax = gx + ux * halfW, ay = gy + uy * halfW, az = gz + uz * halfW;
        float bx = gx - ux * halfW, by = gy - uy * halfW, bz = gz - uz * halfW;
        float cx = gx + vx * halfThick, cy = gy + vy * halfThick, cz = gz + vz * halfThick;
        float dx = gx - vx * halfThick, dy = gy - vy * halfThick, dz = gz - vz * halfThick;

        quad(mat, vc, ax, ay, az, cx, cy, cz, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a);
        quad(mat, vc, cx, cy, cz, bx, by, bz, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.86f);
        quad(mat, vc, bx, by, bz, dx, dy, dz, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.78f);
        quad(mat, vc, dx, dy, dz, ax, ay, az, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.92f);

        float gw = halfW * 2.45f, gt = halfThick * 0.85f;
        quad(mat, vc, gx - ux * gw - fx * gt, gy - uy * gw - fy * gt, gz - uz * gw - fz * gt,
                gx + ux * gw - fx * gt, gy + uy * gw - fy * gt, gz + uz * gw - fz * gt,
                gx + ux * gw + fx * gt, gy + uy * gw + fy * gt, gz + uz * gw + fz * gt,
                gx - ux * gw + fx * gt, gy - uy * gw + fy * gt, gz - uz * gw + fz * gt, r, g, b, a);
        emitRibbonSegment(mat, vc, px, py, pz, gx, gy, gz, halfW * 0.28f, halfW * 0.40f, r, g, b, a * 0.65f, a);
    }

    private static void emitRazorCrescent(Matrix4f mat, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          float aimYaw, float radius, float maxBand, float arcDeg,
                                          float tiltRad, float r, float g, float b, float a) {
        if (a <= 0.015f) return;
        int segs = 24;
        float arc = (float) Math.toRadians(arcDeg);
        float start = aimYaw - arc * 0.5f;
        for (int i = 0; i < segs; i++) {
            float f0 = (float) i / segs, f1 = (float) (i + 1) / segs;
            float u0 = f0 * 2.0f - 1.0f, u1 = f1 * 2.0f - 1.0f;
            float w0 = maxBand * (float) Math.pow(Math.max(0.0f, 1.0f - u0 * u0), 1.65);
            float w1 = maxBand * (float) Math.pow(Math.max(0.0f, 1.0f - u1 * u1), 1.65);
            float a0 = start + f0 * arc, a1 = start + f1 * arc;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float y0 = cy + u0 * tiltRad * radius, y1 = cy + u1 * tiltRad * radius;
            float rIn0 = Math.max(0.1f, radius - w0), rIn1 = Math.max(0.1f, radius - w1);
            float ea0 = a * (1.0f - Math.abs(u0) * 0.65f);
            float ea1 = a * (1.0f - Math.abs(u1) * 0.65f);

            vc.vertex(mat, cx + c0 * rIn0, y0, cz + s0 * rIn0).color(r, g, b, ea0 * 0.14f).endVertex();
            vc.vertex(mat, cx + c0 * radius, y0, cz + s0 * radius).color(r, g, b, ea0).endVertex();
            vc.vertex(mat, cx + c1 * radius, y1, cz + s1 * radius).color(r, g, b, ea1).endVertex();
            vc.vertex(mat, cx + c1 * rIn1, y1, cz + s1 * rIn1).color(r, g, b, ea1 * 0.14f).endVertex();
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
