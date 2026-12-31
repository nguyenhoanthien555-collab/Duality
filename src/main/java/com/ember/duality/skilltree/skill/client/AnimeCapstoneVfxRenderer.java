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
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX && t < 0.74f) {
                    float scale = 1.0f - t / 0.74f;
                    int bolts = Math.min(16, 8 + (int) ((pScale - 1.0f) * 6.0f));
                    for (int i = 0; i < bolts; i++) {
                        float az = i * (Mth.TWO_PI / bolts) + 0.35f;
                        float el = ((i % 3) - 1) * 0.45f;
                        float len = (1.5f + easeOut(t) * 3.1f) * pScale;
                        emitJaggedBolt(mat, vc, ox, oy, oz,
                                ox + Mth.cos(az) * Mth.cos(el) * len,
                                oy + Mth.sin(el) * len,
                                oz + Mth.sin(az) * Mth.cos(el) * len,
                                5, 0.052f * scale * (0.85f + 0.15f * pScale), 0.32f,
                                i * 19 + (int) (age * 0.5f),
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
                    float size = (1.0f - t * 0.16f) * (1.0f + (pScale - 1.0f) * 0.58f);
                    // Solid obsidian inner razor core + blazing blood-crimson edge
                    emitVerticalCrescent(mat, vc, px, py, pz, yaw, 2.70f * size, 0.42f * size, 144.0f,
                            0.24f, OBS_R, OBS_G, OBS_B, 1.0f);
                    emitVerticalCrescent(mat, vc, px, py, pz, yaw, 2.98f * size, 0.24f * size, 148.0f,
                            0.24f, CRIM_R, CRIM_G, CRIM_B, 1.0f);
                }
            }
            case "senbonzakura_bloom" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float fadeIn = Math.min(1.0f, age / 8.0f);
                    float fadeOut = Math.min(1.0f, (fx.durationTicks() - age) / 14.0f);
                    float env = fadeIn * fadeOut;
                    if (env <= 0.04f) return;
                    // Scatter outward gracefully when closing / toggling off
                    float scatter = 1.0f + (1.0f - fadeOut) * 0.72f;
                    float rad = fx.radius() * (0.45f + 0.55f * fadeIn) * scatter;

                    // 3 interlocking sinusoidal silk ribbons of gleaming silver-white & rose-pink 3D blade-petals
                    int petalsPerRibbon = 18;
                    for (int ribbon = 0; ribbon < 3; ribbon++) {
                        float speed = (ribbon == 1 ? -0.15f : 0.17f + ribbon * 0.03f);
                        float phaseOff = ribbon * (Mth.TWO_PI / 3.0f);
                        for (int i = 0; i < petalsPerRibbon; i++) {
                            float frac = i / (float) petalsPerRibbon;
                            float ang = age * speed + frac * Mth.TWO_PI + phaseOff;
                            float radialWave = 0.70f + 0.28f * Mth.sin(ang * 2.0f + ribbon * 1.4f);
                            float ringR = rad * radialWave;
                            float yWave = 1.65f + Mth.sin(ang * 3.0f + age * 0.14f + ribbon * 2.1f) * 1.35f
                                    + (ribbon - 1) * 0.42f;
                            float px = ox + Mth.cos(ang) * ringR;
                            float py = oy + yWave;
                            float pz = oz + Mth.sin(ang) * ringR;

                            float dirSign = ribbon == 1 ? -1.0f : 1.0f;
                            float dx = -Mth.sin(ang) * dirSign;
                            float dz = Mth.cos(ang) * dirSign;
                            float dy = Mth.cos(ang * 3.0f + age * 0.14f + ribbon * 2.1f) * 0.36f;

                            boolean silver = ((i + ribbon) % 3 == 0);
                            emitSakuraBladePetal(mat, vc, px, py, pz, dx, dy, dz,
                                    0.34f * env, 0.115f * env,
                                    silver ? SILVER_R : PINK_R,
                                    silver ? SILVER_G : PINK_G,
                                    silver ? SILVER_B : PINK_B, 1.0f);
                        }
                    }
                }
            }
            case "rasenshuriken_spiral" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.55f;
                    float spin = age * 0.96f;
                    emitOctaSphere(mat, vc, px, py, pz, 0.36f * size, WHITE_R, WHITE_G, WHITE_B, 1.0f);
                    for (int i = 0; i < 4; i++) {
                        float a = spin + i * Mth.HALF_PI;
                        emitShurikenBlade(mat, vc, px, py, pz, a, 1.75f * size, 0.38f * size,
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
                    // 12 solid 3D jade-gold flying swords orbiting the mandala
                    emitOrbitalSwords(mat, vc, ox, oy + 2.85f, oz, 12, fx.radius() * 0.86f, age * 0.055f,
                            2.20f, 0.092f, 0.036f, JADE_R, JADE_G, JADE_B, 1.0f);
                    emitOrbitalSwords(mat, vc, ox, oy + 2.95f, oz, 12, fx.radius() * 0.86f, age * 0.055f,
                            0.65f, 0.14f, 0.048f, GOLD_R, GOLD_G, GOLD_B, 1.0f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float headT = Math.min(1.0f, easeOut(Math.min(1.0f, t * 1.45f)));
                    float hx = Mth.lerp(headT, ox, ex);
                    float hy = Mth.lerp(headT, oy, ey);
                    float hz = Mth.lerp(headT, oz, ez);
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float len = Math.max(0.05f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    emitDiamondSword(mat, vc, hx, hy, hz, dx / len, dy / len, dz / len,
                            2.45f * (0.9f + 0.1f * pScale), 0.10f, 0.040f, JADE_R, JADE_G, JADE_B, 1.0f);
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

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    // Twisted 3D pitch-black fractured spatial diamond tear!
                    float expand = easeOut(t);
                    float tearR = (0.62f + expand * 1.65f) * pScale * (1.0f - t * 0.32f);
                    emitTwistedDiamondTear(mat, vc, ox, oy, oz, tearR, age * 0.32f,
                            OBS_R, OBS_G, OBS_B, fade * 0.92f);
                    emitThinFlatRing(mat, vc, ox, oy - 0.75f, oz, (0.75f + expand * 4.2f) * pScale,
                            0.38f * (1.0f - t * 0.45f), 32, OBS_R, OBS_G, OBS_B, fade * 0.76f);
                    // 10 radiating obsidian spatial fracture cracks
                    for (int i = 0; i < 10; i++) {
                        float a = i * (Mth.TWO_PI / 10.0f) + 0.18f;
                        float rLen = (1.7f + expand * 3.8f) * pScale;
                        emitJaggedBolt(mat, vc, ox, oy - 0.85f, oz,
                                ox + Mth.cos(a) * rLen, oy - 0.85f, oz + Mth.sin(a) * rLen,
                                5, 0.092f * (1.0f - t * 0.48f), 0.26f, i * 31,
                                OBS_R, OBS_G, OBS_B, fade * 0.84f);
                    }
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
                    float size = 1.0f + (pScale - 1.0f) * 0.55f;
                    float pulse = 1.0f + Mth.sin(age * 0.65f) * 0.08f;
                    // Pitch-black void core of colossal Hollow Purple sphere
                    emitOctaSphere(mat, vc, px, py, pz, 1.48f * size * pulse, 0.05f, 0.01f, 0.10f, 0.92f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float r = (0.90f + easeOut(t) * fx.radius() * 0.68f) * (0.85f + 0.15f * pScale);
                    emitOctaSphere(mat, vc, ox, oy, oz, r * (1.0f - t * 0.5f),
                            0.05f, 0.01f, 0.10f, fade * 0.86f);
                }
            }
            case "getsuga_eclipse" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float size = (1.0f - t * 0.14f) * (1.0f + (pScale - 1.0f) * 0.58f);
                    emitVerticalCrescent(mat, vc, px, py, pz, yaw, 3.15f * size, 1.02f * size, 152.0f,
                            0.24f, OBS_R, OBS_G, OBS_B, fade * 0.90f);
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
                    float r = (1.2f + expand * fx.radius()) * (0.88f + 0.12f * pScale);
                    // Rippling concentric obsidian ground pressure waves
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, r, 0.62f * (1.0f - t * 0.4f), 36,
                            OBS_R, OBS_G, OBS_B, fade * 0.86f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.12f, oz, r * 0.62f, 0.42f * (1.0f - t * 0.4f), 28,
                            OBS_R, OBS_G, OBS_B, fade * 0.78f);

                    // Sky-splitting thick pitch-black Haki lightning pillars!
                    int pillars = Math.min(7, 4 + (int) ((pScale - 1.0f) * 3.0f));
                    for (int p = 0; p < pillars; p++) {
                        float pa = p * (Mth.TWO_PI / pillars) + 0.35f;
                        float dist = (p == 0) ? 0.0f : (1.8f + p * 0.65f) * pScale;
                        float px = ox + Mth.cos(pa) * dist;
                        float pz = oz + Mth.sin(pa) * dist;
                        float skyH = (9.5f + (p % 2) * 3.0f) * pScale;
                        emitJaggedBolt(mat, vc, px, oy + 0.1f, pz, px, oy + skyH, pz,
                                7, 0.24f * (1.0f - t * 0.42f) * (0.85f + 0.15f * pScale), 0.68f,
                                p * 43 + (int) (age * 0.4f), OBS_R, OBS_G, OBS_B, fade * 0.90f);
                    }

                    for (int i = 0; i < 12; i++) {
                        float a = i * (Mth.TWO_PI / 12.0f) + 0.12f;
                        float len = (1.6f + expand * fx.radius()) * (0.88f + 0.12f * pScale);
                        emitJaggedBolt(mat, vc, ox, oy + 0.18f, oz,
                                ox + Mth.cos(a) * len, oy + 0.25f + (i % 3) * 0.35f, oz + Mth.sin(a) * len,
                                6, 0.105f * (1.0f - t * 0.4f), 0.40f, i * 23 + (int) (age * 0.4f),
                                OBS_R, OBS_G, OBS_B, fade * 0.88f);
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

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    boolean empowered = pScale >= 1.35f;
                    float expand = easeOut(t);

                    // Dense multi-forked obsidian-core crimson lightning web!
                    int bolts = Math.min(18, 10 + (int) ((pScale - 1.0f) * 6.0f));
                    int seedBase = (int) (age * 0.6f);
                    for (int i = 0; i < bolts; i++) {
                        float az = i * (Mth.TWO_PI / bolts) + 0.18f;
                        float el = ((i % 4) - 1.5f) * 0.40f;
                        float len = (1.7f + expand * 3.8f) * pScale;
                        float bx = ox + Mth.cos(az) * Mth.cos(el) * len;
                        float by = oy + Mth.sin(el) * len;
                        float bz = oz + Mth.sin(az) * Mth.cos(el) * len;
                        emitJaggedBolt(mat, vc, ox, oy, oz, bx, by, bz,
                                6, 0.072f * (1.0f - t * 0.52f), 0.36f, i * 19 + seedBase,
                                CRIM_R, CRIM_G, CRIM_B, fade * 0.96f);

                        // Forked secondary branch splitting off at 55% length
                        if ((i & 1) == 0) {
                            float mx = Mth.lerp(0.55f, ox, bx);
                            float my = Mth.lerp(0.55f, oy, by);
                            float mz = Mth.lerp(0.55f, oz, bz);
                            float forkAz = az + ((i % 4 == 0) ? 0.58f : -0.58f);
                            float forkLen = len * 0.48f;
                            emitJaggedBolt(mat, vc, mx, my, mz,
                                    mx + Mth.cos(forkAz) * forkLen,
                                    my + (hashSigned(i * 37) * 0.65f) * forkLen,
                                    mz + Mth.sin(forkAz) * forkLen,
                                    4, 0.042f * (1.0f - t * 0.52f), 0.24f, i * 41 + seedBase,
                                    empowered ? SCARLET_R : CRIM_R,
                                    empowered ? SCARLET_G : CRIM_G,
                                    empowered ? SCARLET_B : CRIM_B, fade * 0.90f);
                        }
                    }

                    // Double expanding compression shock-rings (ground + impact-normal)
                    emitThinFlatRing(mat, vc, ox, oy - 0.75f, oz, (0.8f + expand * 4.6f) * pScale,
                            0.16f * (1.0f - t * 0.48f), 36, CRIM_R, CRIM_G, CRIM_B, fade * 0.90f);
                    emitThinFlatRing(mat, vc, ox, oy - 0.72f, oz, (0.5f + expand * 3.1f) * pScale,
                            0.10f * (1.0f - t * 0.48f), 28, SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.85f);
                    emitThinOrientedRing(mat, vc, ox, oy, oz,
                            (float) (fx.tx() - fx.x()), (float) (fx.ty() - fx.y()), (float) (fx.tz() - fx.z()),
                            (0.65f + expand * 3.0f) * pScale, 0.12f * (1.0f - t * 0.42f), 26, age * 0.22f,
                            SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.92f);

                    // Flying crimson-black ink ember ribbons whipping outward
                    for (int e = 0; e < 12; e++) {
                        float ea = e * (Mth.TWO_PI / 12.0f) + age * 0.08f;
                        float elev = ((e % 5) - 2) * 0.28f;
                        float rTail = (0.4f + expand * 2.4f) * pScale;
                        float rHead = rTail + (0.75f + 0.45f * expand) * pScale;
                        float ce = Mth.cos(elev);
                        emitRibbonSegment(mat, vc,
                                ox + Mth.cos(ea) * ce * rTail, oy + Mth.sin(elev) * rTail, oz + Mth.sin(ea) * ce * rTail,
                                ox + Mth.cos(ea) * ce * rHead, oy + Mth.sin(elev) * rHead, oz + Mth.sin(ea) * ce * rHead,
                                0.015f, 0.055f * (1.0f - t * 0.5f),
                                (e % 3 == 0) ? WHITE_R : CRIM_R,
                                (e % 3 == 0) ? WHITE_G : CRIM_G,
                                (e % 3 == 0) ? WHITE_B : CRIM_B,
                                0.0f, fade * 0.90f);
                    }

                    emitStarBurst(mat, vc, ox, oy, oz, 12, (1.1f + expand * 2.9f) * pScale, 0.070f, age * 0.14f,
                            empowered ? GOLD_R : WHITE_R, empowered ? GOLD_G : WHITE_G, empowered ? GOLD_B : WHITE_B,
                            fade * 0.88f);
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
                    float size = 1.0f + (pScale - 1.0f) * 0.55f;
                    float pulse = 1.0f + Mth.sin(age * 0.65f) * 0.09f;
                    float spin = age * 0.30f;

                    // Glowing violet-magenta plasma shell + 3 counter-rotating accretion rings
                    emitOctaSphere(mat, vc, px, py, pz, 1.82f * size * pulse, VIO_R, VIO_G, VIO_B, 0.46f);
                    emitOctaSphere(mat, vc, px, py, pz, 2.08f * size * pulse, MAG_R, MAG_G, MAG_B, 0.24f);
                    emitThinOrientedRing(mat, vc, px, py, pz, 0.25f, 0.94f, 0.22f,
                            2.50f * size * pulse, 0.16f * size, 30, spin, VIO_R, VIO_G, VIO_B, 0.90f);
                    emitThinOrientedRing(mat, vc, px, py, pz, -0.78f, 0.42f, 0.46f,
                            2.82f * size * pulse, 0.14f * size, 30, -spin * 1.35f, MAG_R, MAG_G, MAG_B, 0.84f);
                    emitThinOrientedRing(mat, vc, px, py, pz, 0.48f, -0.35f, 0.80f,
                            2.18f * size * pulse, 0.10f * size, 26, spin * 1.65f, WHITE_R, WHITE_G, WHITE_B, 0.80f);

                    // Trailing spatial ripple rings left behind along the flight vector!
                    float fdx = ex - ox, fdy = ey - oy, fdz = ez - oz;
                    for (int r = 1; r <= 3; r++) {
                        float trailT = Math.max(0.0f, t - r * 0.08f);
                        float rx = Mth.lerp(trailT, ox, ex);
                        float ry = Mth.lerp(trailT, oy, ey);
                        float rz = Mth.lerp(trailT, oz, ez);
                        float rippleR = (1.65f + r * 0.52f) * size;
                        emitThinOrientedRing(mat, vc, rx, ry, rz, fdx, fdy, fdz,
                                rippleR, 0.085f * size, 24, spin * (r % 2 == 0 ? 1.0f : -1.0f),
                                r == 2 ? MAG_R : VIO_R, r == 2 ? MAG_G : VIO_G, r == 2 ? MAG_B : VIO_B,
                                0.62f / r);
                    }

                    // Inward-pulling gravity distortion streaks
                    for (int i = 0; i < 8; i++) {
                        float a = spin * 1.2f + i * (Mth.TWO_PI / 8.0f);
                        float el = ((i % 3) - 1) * 0.55f;
                        float ce = Mth.cos(el);
                        float rOut = (3.4f - ((age * 0.35f + i * 0.4f) % 1.9f)) * size;
                        float rIn = Math.max(1.2f * size, rOut - 1.20f * size);
                        emitRibbonSegment(mat, vc,
                                px + Mth.cos(a) * ce * rOut, py + Mth.sin(el) * rOut, pz + Mth.sin(a) * ce * rOut,
                                px + Mth.cos(a) * ce * rIn, py + Mth.sin(el) * rIn, pz + Mth.sin(a) * ce * rIn,
                                0.015f, 0.060f * size, WHITE_R, WHITE_G, WHITE_B, 0.15f, 0.88f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float expand = easeOut(t);
                    float r = (1.0f + expand * fx.radius() * 1.18f) * (0.85f + 0.15f * pScale);
                    emitThinFlatRing(mat, vc, ox, oy, oz, r, 0.24f * (1.0f - t * 0.5f), 38,
                            VIO_R, VIO_G, VIO_B, fade * 0.94f);
                    emitThinOrientedRing(mat, vc, ox, oy, oz, 0.6f, 0.6f, 0.5f, r * 0.92f, 0.16f, 28, age * 0.2f,
                            MAG_R, MAG_G, MAG_B, fade * 0.88f);
                    emitThinOrientedRing(mat, vc, ox, oy, oz, -0.5f, 0.7f, 0.5f, r * 0.78f, 0.12f, 24, -age * 0.25f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.88f);
                    emitStarBurst(mat, vc, ox, oy, oz, 14, (1.4f + expand * fx.radius()) * (0.85f + 0.15f * pScale),
                            0.090f, age * 0.12f, WHITE_R, WHITE_G, WHITE_B, fade * 0.92f);
                }
            }
            case "getsuga_eclipse" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    // Scales MASSIVELY with fx.intensity()!
                    float size = (1.0f - t * 0.12f) * (1.0f + (pScale - 1.0f) * 0.58f);

                    emitVerticalCrescent(mat, vc, px, py, pz, yaw, 3.30f * size, 0.82f * size, 158.0f,
                            0.24f, CRIM_R, CRIM_G, CRIM_B, fade * 0.94f);
                    emitVerticalCrescent(mat, vc, px, py, pz, yaw, 3.38f * size, 0.18f * size, 150.0f,
                            0.24f, SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.98f);

                    // Spiraling dark-crimson reiatsu wake ribbons + trailing slash sparks
                    float bx = -Mth.cos(yaw), bz = -Mth.sin(yaw);
                    float rx = -bz, rz = bx;
                    emitHelixRibbon(mat, vc, px, py, pz, bx, 0.0f, bz,
                            4.6f * size, 18, 0.95f * size, 1.4f, age * 0.55f, 0.10f * size,
                            CRIM_R, CRIM_G, CRIM_B, fade * 0.82f);
                    emitHelixRibbon(mat, vc, px, py, pz, bx, 0.0f, bz,
                            4.2f * size, 16, 0.72f * size, 1.4f, age * 0.55f + Mth.PI, 0.065f * size,
                            SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.76f);
                    for (int i = -2; i <= 2; i++) {
                        float yOff = i * 0.70f * size;
                        float sOff = i * 0.44f * size;
                        float len = (3.4f + (2 - Math.abs(i)) * 0.8f) * size;
                        emitRibbonSegment(mat, vc,
                                px + rx * sOff, py + yOff, pz + rz * sOff,
                                px + rx * sOff + bx * len, py + yOff, pz + rz * sOff + bz * len,
                                0.095f * size, 0.012f,
                                (i == 0) ? SCARLET_R : CRIM_R,
                                (i == 0) ? SCARLET_G : CRIM_G,
                                (i == 0) ? SCARLET_B : CRIM_B,
                                fade * 0.82f, 0.0f);
                    }
                }
            }
            case "senbonzakura_bloom" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float fadeIn = Math.min(1.0f, age / 8.0f);
                    float fadeOut = Math.min(1.0f, (fx.durationTicks() - age) / 14.0f);
                    float env = fadeIn * fadeOut;
                    if (env <= 0.03f) return;
                    float scatter = 1.0f + (1.0f - fadeOut) * 0.72f;
                    float rad = fx.radius() * (0.45f + 0.55f * fadeIn) * scatter;

                    emitThinFlatRing(mat, vc, ox, oy + 0.08f, oz, rad, 0.13f, 44, PINK_R, PINK_G, PINK_B, env * 0.72f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, rad * 0.62f, 0.060f, 32, SILVER_R, SILVER_G, SILVER_B, env * 0.52f);

                    // 3 interlocking sinusoidal silk wind ribbons carrying the gleaming petals
                    for (int k = 0; k < 3; k++) {
                        float yaw = age * (k == 1 ? -0.18f : 0.20f + k * 0.03f) + k * (Mth.TWO_PI / 3.0f);
                        float rBand = rad * (0.58f + k * 0.14f);
                        emitRazorCrescent(mat, vc, ox, oy + 0.85f + k * 0.72f, oz,
                                yaw, rBand, 0.26f, 138.0f, (k % 2 == 0 ? 0.18f : -0.18f),
                                k == 1 ? SILVER_R : PINK_R,
                                k == 1 ? SILVER_G : PINK_G,
                                k == 1 ? SILVER_B : PINK_B,
                                env * 0.62f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float expand = easeOut(t);
                    for (int k = 0; k < 3; k++) {
                        float yaw = age * 0.48f + k * (Mth.TWO_PI / 3.0f);
                        emitRazorCrescent(mat, vc, ox, oy + 0.9f + k * 0.48f, oz,
                                yaw, fx.radius() * (0.45f + 0.48f * expand), 0.30f, 136.0f, (k - 1) * 0.24f,
                                k == 1 ? SILVER_R : PINK_R,
                                k == 1 ? SILVER_G : PINK_G,
                                k == 1 ? SILVER_B : PINK_B,
                                fade * 0.88f);
                    }
                }
            }
            case "rasenshuriken_spiral" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.55f;
                    float spin = age * 0.96f;
                    emitThinFlatRing(mat, vc, px, py, pz, 1.90f * size, 0.18f * size, 30, CYAN_R, CYAN_G, CYAN_B, 0.90f);
                    for (int i = 0; i < 4; i++) {
                        float a = spin + i * Mth.HALF_PI;
                        emitShurikenBlade(mat, vc, px, py, pz, a, 2.05f * size, 0.48f * size,
                                WHITE_R, WHITE_G, WHITE_B, 0.85f);
                    }
                    emitRibbonSegment(mat, vc, ox, oy, oz, px, py, pz, 0.03f, 0.22f * size,
                            CYAN_R, CYAN_G, CYAN_B, 0.0f, 0.60f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Towering multi-ring swirling translucent white-cyan cellular wind dome laced with needle slash arcs!
                    float env = Math.min(1.0f, age / 5.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 10.0f);
                    float size = 0.85f + 0.15f * pScale;
                    float r = fx.radius() * (0.35f + 0.65f * easeOut(Math.min(1.0f, age / 8.0f))) * size;
                    float spin = age * 0.50f;

                    emitOctaSphere(mat, vc, ox, oy + 2.2f, oz, r * 0.36f, WHITE_R, WHITE_G, WHITE_B, env * 0.58f);
                    // Multi-tiered concentric swirling wind dome rings
                    for (int tier = 0; tier < 4; tier++) {
                        float tierFrac = tier / 3.0f;
                        float tierY = oy + 0.15f + tierFrac * (4.6f * size);
                        float tierR = r * Mth.sin(0.28f + tierFrac * 1.15f);
                        emitThinFlatRing(mat, vc, ox, tierY, oz, tierR, 0.16f, 36,
                                (tier & 1) == 0 ? CYAN_R : WHITE_R,
                                (tier & 1) == 0 ? CYAN_G : WHITE_G,
                                (tier & 1) == 0 ? CYAN_B : WHITE_B, env * 0.84f);
                    }
                    // 6 ascending helical cellular wind ribbons
                    for (int h = 0; h < 6; h++) {
                        emitHelixRibbon(mat, vc, ox, oy + 0.1f, oz, 0.0f, 1.0f, 0.0f,
                                6.2f * size, 26, r * 0.84f, 2.0f, spin + h * (Mth.TWO_PI / 6.0f), 0.10f,
                                (h & 1) == 0 ? CYAN_R : WHITE_R,
                                (h & 1) == 0 ? CYAN_G : WHITE_G,
                                (h & 1) == 0 ? CYAN_B : WHITE_B,
                                env * 0.88f);
                    }
                    // Criss-crossing cellular needle slash arcs slicing across the dome interior
                    for (int k = 0; k < 5; k++) {
                        float dir = (k & 1) == 0 ? -1.35f : 1.20f;
                        emitRazorCrescent(mat, vc, ox, oy + 0.65f + k * 0.95f * size, oz,
                                spin * dir + k * 1.45f, r * (0.72f + (k % 2) * 0.18f),
                                0.18f, 155.0f, (k - 2) * 0.18f,
                                WHITE_R, WHITE_G, WHITE_B, env * 0.84f);
                    }
                }
            }
            case "chidori_raikiri" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float len = Math.max(0.1f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    int seedBase = (int) (age * 1.8f);
                    // Searing forked lightning corridor along the lunge!
                    emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez, 11, 0.14f * pScale * (1.0f - t * 0.48f), 0.40f,
                            seedBase + 3, ELEC_R, ELEC_G, ELEC_B, fade * 0.98f);
                    int branches = Math.min(14, 7 + (int) ((pScale - 1.0f) * 5.0f));
                    for (int i = 0; i < branches; i++) {
                        float frac = 0.08f + (i / (float) branches) * 0.86f;
                        float bx = Mth.lerp(frac, ox, ex);
                        float by = Mth.lerp(frac, oy, ey);
                        float bz = Mth.lerp(frac, oz, ez);
                        float a = i * 1.92f + age * 0.40f;
                        float blen = (1.35f + (i % 3) * 0.55f) * pScale;
                        emitJaggedBolt(mat, vc, bx, by, bz,
                                bx + Mth.cos(a) * blen, by + ((i % 3) - 1) * 0.82f, bz + Mth.sin(a) * blen,
                                5, 0.058f * (1.0f - t * 0.48f), 0.30f, i * 29 + seedBase,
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

                    // Swirling orange-gold-crimson fire-dragon ribbon coils
                    for (int k = 0; k < 3; k++) {
                        float yaw = spin + k * (Mth.TWO_PI / 3.0f);
                        float tilt = (k - 1) * 0.18f;
                        float yOff = oy + 0.85f + k * 0.22f;
                        emitRazorCrescent(mat, vc, ox, yOff, oz, yaw, r, 0.56f, 156.0f, tilt,
                                k == 0 ? GOLD_R : (k == 1 ? SOLAR_R : CRIM_R),
                                k == 0 ? GOLD_G : (k == 1 ? SOLAR_G : CRIM_G),
                                k == 0 ? GOLD_B : (k == 1 ? SOLAR_B : CRIM_B),
                                fade * 0.92f);
                    }
                    emitHelixRibbon(mat, vc, ox, oy + 0.2f, oz, 0.0f, 1.0f, 0.0f,
                            3.6f * size, 22, r * 0.78f, 1.6f, spin, 0.13f,
                            SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.84f);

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

                    // Rippling concentric obsidian-crimson ground pressure waves (3 staggered rings)
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, r, 0.28f * (1.0f - t * 0.48f), 40,
                            CRIM_R, CRIM_G, CRIM_B, fade * 0.94f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.28f, oz, r * 0.72f, 0.18f * (1.0f - t * 0.48f), 32,
                            SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.88f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.42f, oz, r * 0.45f, 0.12f * (1.0f - t * 0.48f), 24,
                            MAG_R, MAG_G, MAG_B, fade * 0.82f);

                    // Sky-splitting crimson-rimmed Haki lightning pillars!
                    int pillars = Math.min(7, 4 + (int) ((pScale - 1.0f) * 3.0f));
                    for (int p = 0; p < pillars; p++) {
                        float pa = p * (Mth.TWO_PI / pillars) + 0.35f;
                        float dist = (p == 0) ? 0.0f : (1.8f + p * 0.65f) * pScale;
                        float px = ox + Mth.cos(pa) * dist;
                        float pz = oz + Mth.sin(pa) * dist;
                        float skyH = (9.5f + (p % 2) * 3.0f) * pScale;
                        emitJaggedBolt(mat, vc, px, oy + 0.1f, pz, px, oy + skyH, pz,
                                7, 0.18f * (1.0f - t * 0.42f) * size, 0.72f,
                                p * 43 + (int) (age * 0.4f),
                                (p % 2 == 0) ? CRIM_R : SCARLET_R,
                                (p % 2 == 0) ? CRIM_G : SCARLET_G,
                                (p % 2 == 0) ? CRIM_B : SCARLET_B, fade * 0.96f);
                    }

                    // 12 obsidian-crimson Conqueror Haki lightning arcs radiating across the ground
                    for (int i = 0; i < 12; i++) {
                        float a = i * (Mth.TWO_PI / 12.0f) + 0.12f;
                        float len = (1.6f + expand * fx.radius() * 1.08f) * size;
                        emitJaggedBolt(mat, vc, ox, oy + 0.20f, oz,
                                ox + Mth.cos(a) * len, oy + 0.30f + (i % 3) * 0.40f, oz + Mth.sin(a) * len,
                                6, 0.080f * (1.0f - t * 0.45f), 0.42f, i * 23 + (int) (age * 0.4f),
                                (i % 3 == 0) ? MAG_R : CRIM_R,
                                (i % 3 == 0) ? MAG_G : CRIM_G,
                                (i % 3 == 0) ? MAG_B : CRIM_B, fade * 0.96f);
                    }
                }
            }
            case "azure_lotus_domain" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float env = Math.min(1.0f, age / 10.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 16.0f);
                    if (env <= 0.03f) return;
                    float rad = fx.radius();
                    float spin = age * 0.032f;

                    // Glowing 12-petal geometric jade lotus mandala etched flat on the ground!
                    emitThinFlatRing(mat, vc, ox, oy + 0.09f, oz, rad, 0.17f, 48, JADE_R, JADE_G, JADE_B, env * 0.90f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, rad * 0.78f, 0.065f, 36, GOLD_R, GOLD_G, GOLD_B, env * 0.74f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.11f, oz, rad * 0.44f, 0.085f, 32, CYAN_R, CYAN_G, CYAN_B, env * 0.78f);

                    for (int p = 0; p < 12; p++) {
                        float a = spin + p * (Mth.TWO_PI / 12.0f);
                        float c = Mth.cos(a), s = Mth.sin(a);
                        float cL = Mth.cos(a - 0.21f), sL = Mth.sin(a - 0.21f);
                        float cR = Mth.cos(a + 0.21f), sR = Mth.sin(a + 0.21f);
                        float tipR = rad * 1.03f;
                        float midR = rad * 0.62f;
                        float baseR = rad * 0.44f;
                        emitRibbonSegment(mat, vc,
                                ox + cL * midR, oy + 0.12f, oz + sL * midR,
                                ox + c * tipR, oy + 0.14f, oz + s * tipR,
                                0.048f, 0.022f, JADE_R, JADE_G, JADE_B, env * 0.78f, env * 0.94f);
                        emitRibbonSegment(mat, vc,
                                ox + cR * midR, oy + 0.12f, oz + sR * midR,
                                ox + c * tipR, oy + 0.14f, oz + s * tipR,
                                0.048f, 0.022f, JADE_R, JADE_G, JADE_B, env * 0.78f, env * 0.94f);
                        emitRibbonSegment(mat, vc,
                                ox + c * baseR, oy + 0.11f, oz + s * baseR,
                                ox + cL * midR, oy + 0.12f, oz + sL * midR,
                                0.032f, 0.038f, GOLD_R, GOLD_G, GOLD_B, env * 0.68f, env * 0.78f);
                    }
                    // Luminous jade-gold halo around the 12 orbiting swords
                    emitOrbitalSwords(mat, vc, ox, oy + 2.85f, oz, 12, rad * 0.86f, age * 0.055f,
                            2.22f, 0.088f, 0.036f, JADE_R, JADE_G, JADE_B, env * 0.92f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float headT = Math.min(1.0f, easeOut(Math.min(1.0f, t * 1.45f)));
                    float tailT = Math.max(0.0f, headT - 0.60f);
                    float hx = Mth.lerp(headT, ox, ex), hy = Mth.lerp(headT, oy, ey), hz = Mth.lerp(headT, oz, ez);
                    float tx = Mth.lerp(tailT, ox, ex), ty = Mth.lerp(tailT, oy, ey), tz = Mth.lerp(tailT, oz, ez);
                    emitRibbonSegment(mat, vc, tx, ty, tz, hx, hy, hz, 0.015f, 0.11f,
                            JADE_R, JADE_G, JADE_B, 0.0f, fade * 0.92f);
                    emitRibbonSegment(mat, vc, tx, ty, tz, hx, hy, hz, 0.008f, 0.055f,
                            GOLD_R, GOLD_G, GOLD_B, 0.0f, fade * 0.88f);
                    emitStarBurst(mat, vc, ex, ey, ez, 6, 0.45f + easeOut(t) * 1.35f, 0.045f, age * 0.2f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.90f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Colossal descending sky-sword plunge!
                    float slam = Math.min(1.0f, t * 2.4f);
                    float wScale = 0.88f + 0.18f * pScale;
                    float tipY = Mth.lerp(slam, oy + 15.0f, oy + 0.2f);
                    float w = 0.82f * wScale * (1.0f - t * 0.20f);
                    emitDiamondSword(mat, vc, ox, tipY, oz, 0.0f, -1.0f, 0.0f,
                            12.5f * wScale, w, w * 0.36f, JADE_R, JADE_G, JADE_B, fade * 0.94f);
                    emitDiamondSword(mat, vc, ox, tipY, oz, 0.0f, -1.0f, 0.0f,
                            12.0f * wScale, w * 0.46f, w * 0.20f, WHITE_R, WHITE_G, WHITE_B, fade * 0.98f);
                    float ringR = (1.0f + easeOut(t) * fx.radius() * 1.30f) * wScale;
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, ringR, 0.24f * (1.0f - t * 0.5f), 44,
                            JADE_R, JADE_G, JADE_B, fade * 0.94f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.24f, oz, ringR * 0.72f, 0.14f, 34,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.88f);
                    emitStarBurst(mat, vc, ox, oy + 0.55f, oz, 14, (1.8f + easeOut(t) * 5.2f) * wScale, 0.090f, age * 0.1f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.92f);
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

                    // 6 rising helical flame serpents spiraling skyward around the lotus blast
                    float spin = age * 0.24f;
                    for (int h = 0; h < 6; h++) {
                        int mod = h % 3;
                        float hr = mod == 0 ? FLAME_EM_R : (mod == 1 ? GOLD_R : MAG_R);
                        float hg = mod == 0 ? FLAME_EM_G : (mod == 1 ? GOLD_G : CRIM_G);
                        float hb = mod == 0 ? FLAME_EM_B : (mod == 1 ? GOLD_B : VIO_B);
                        emitHelixRibbon(mat, vc, ox, oy + 0.15f, oz, 0.0f, 1.0f, 0.0f,
                                (6.8f * expand + 1.2f) * size, 24, r * 0.62f, 1.75f,
                                spin + h * (Mth.TWO_PI / 6.0f), 0.16f * (1.0f - t * 0.35f),
                                hr, hg, hb, fade * 0.90f);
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

    private static void renderWindupAura(Matrix4f mat, VertexConsumer vc, String branchId,
                                         float ox, float oy, float oz, float age, float t, float fade, float pScale) {
        if ("hollow_collapse".equals(branchId)) {
            // Literally spin Azure Blue & Reversal Red spheres orbiting closer until violet-white fusion!
            float orbitR = (1.35f - easeOut(t) * 1.15f) * pScale;
            float spin = age * 0.42f;
            float orbR = (0.28f + 0.18f * t) * pScale;
            emitOctaSphere(mat, vc, ox + Mth.cos(spin) * orbitR, oy + 1.25f, oz + Mth.sin(spin) * orbitR,
                    orbR, CYAN_R, CYAN_G, CYAN_B, 0.88f);
            emitOctaSphere(mat, vc, ox - Mth.cos(spin) * orbitR, oy + 1.25f, oz - Mth.sin(spin) * orbitR,
                    orbR, CRIM_R, CRIM_G, CRIM_B, 0.88f);
            if (t > 0.65f) {
                float fuse = (t - 0.65f) / 0.35f;
                emitOctaSphere(mat, vc, ox, oy + 1.25f, oz, 0.48f * fuse * pScale, WHITE_R, 0.86f, 1.0f, 0.92f);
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
                float yawRad = Mth.lerp(partial, ent.yRotO, ent.getYRot()) * Mth.DEG_TO_RAD;
                // Forward vector in MC: (-sin, 0, cos) -> back offset is (+sin, 0, -cos)
                float backX = Mth.sin(yawRad);
                float backZ = -Mth.cos(yawRad);
                float haloX = cx + backX * 0.58f;
                float haloY = cy + ent.getBbHeight() * 0.72f + Mth.sin(time * 0.10f) * 0.05f;
                float haloZ = cz + backZ * 0.58f;

                // Translucent rotating golden celestial meridian halo hovering behind player's back!
                emitThinOrientedRing(mat, vc, haloX, haloY, haloZ, backX, 0.0f, backZ,
                        1.15f, 0.080f, 32, time * 0.06f, GOLD_R, GOLD_G, GOLD_B, 0.76f * rem);
                emitThinOrientedRing(mat, vc, haloX, haloY, haloZ, backX, 0.0f, backZ,
                        0.76f, 0.050f, 24, -time * 0.09f, WHITE_R, WHITE_G, GOLD_B, 0.70f * rem);

                // 8 golden celestial meridian spokes on the back halo
                float rightX = -backZ, rightZ = backX;
                for (int i = 0; i < 8; i++) {
                    float a = time * 0.06f + i * (Mth.TWO_PI / 8.0f);
                    float ca = Mth.cos(a), sa = Mth.sin(a);
                    float inner = 0.74f, outer = 1.38f;
                    emitRibbonSegment(mat, vc,
                            haloX + rightX * (ca * inner), haloY + sa * inner, haloZ + rightZ * (ca * inner),
                            haloX + rightX * (ca * outer), haloY + sa * outer, haloZ + rightZ * (ca * outer),
                            0.042f, 0.008f, GOLD_R, GOLD_G, GOLD_B, 0.72f * rem, 0.18f * rem);
                }

                // Floating rune rings orbiting tilted around torso
                emitThinOrientedRing(mat, vc, cx, cy + 1.15f, cz, 0.34f, 0.88f, 0.34f,
                        1.26f, 0.052f, 28, time * 0.08f, GOLD_R, GOLD_G, GOLD_B, 0.66f * rem);
                emitThinOrientedRing(mat, vc, cx, cy + 1.15f, cz, -0.38f, 0.85f, -0.36f,
                        1.40f, 0.040f, 28, -time * 0.07f, SOLAR_R, SOLAR_G, SOLAR_B, 0.56f * rem);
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

    private static void emitOctaSphere(Matrix4f mat, VertexConsumer vc,
                                       float cx, float cy, float cz, float radius,
                                       float r, float g, float b, float a) {
        if (a <= 0.015f || radius <= 0.02f) return;
        float tx = cx, ty = cy + radius, tz = cz;
        float bx = cx, by = cy - radius, bz = cz;
        float ex = cx + radius, wx = cx - radius;
        float sz = cz + radius, nz = cz - radius;

        quad(mat, vc, tx, ty, tz, ex, cy, cz, cx, cy, sz, tx, ty, tz, r, g, b, a);
        quad(mat, vc, tx, ty, tz, cx, cy, sz, wx, cy, cz, tx, ty, tz, r, g, b, a * 0.90f);
        quad(mat, vc, tx, ty, tz, wx, cy, cz, cx, cy, nz, tx, ty, tz, r, g, b, a * 0.85f);
        quad(mat, vc, tx, ty, tz, cx, cy, nz, ex, cy, cz, tx, ty, tz, r, g, b, a * 0.95f);
        quad(mat, vc, bx, by, bz, cx, cy, sz, ex, cy, cz, bx, by, bz, r, g, b, a * 0.85f);
        quad(mat, vc, bx, by, bz, wx, cy, cz, cx, cy, sz, bx, by, bz, r, g, b, a * 0.80f);
        quad(mat, vc, bx, by, bz, cx, cy, nz, wx, cy, cz, bx, by, bz, r, g, b, a * 0.78f);
        quad(mat, vc, bx, by, bz, ex, cy, cz, cx, cy, nz, bx, by, bz, r, g, b, a * 0.88f);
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
            float w0 = maxBand * (float) Math.pow(Math.max(0.0f, 1.0f - u0 * u0), 1.55);
            float w1 = maxBand * (float) Math.pow(Math.max(0.0f, 1.0f - u1 * u1), 1.55);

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
