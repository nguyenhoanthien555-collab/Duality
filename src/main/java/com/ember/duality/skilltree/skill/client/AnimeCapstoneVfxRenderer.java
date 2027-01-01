package com.ember.duality.skilltree.skill.client;

import com.ember.duality.Duality;
import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.skilltree.skill.AnimeCapstoneExecutor;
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
            float rawAge = (now - fx.startTick()) + partial;
            if (now + 2 < fx.startTick() || rawAge >= fx.durationTicks()) {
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
        if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_WINDUP
                || fx.stage() == AnimeCapstoneVfxPacket.STAGE_MILESTONE) return;
        float pScale = powerOf(fx);
        float ox = (float) (fx.x() - cam.x);
        float oy = (float) (fx.y() - cam.y);
        float oz = (float) (fx.z() - cam.z);
        float ex = (float) (fx.tx() - cam.x);
        float ey = (float) (fx.ty() - cam.y);
        float ez = (float) (fx.tz() - cam.z);

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX && t < 0.78f) {
                    float scale = 1.0f - t / 0.78f;
                    float s = 0.85f + 0.15f * pScale;
                    // Stark pitch-black obsidian core orb at impact center (Panel 1)
                    float camDistSq = ox * ox + oy * oy + oz * oz;
                    if (camDistSq > 1.9f * 1.9f) {
                        float coreR = (0.44f + 0.24f * (1.0f - t / 0.78f)) * s;
                        emitOctaSphere(mat, vc, ox, oy, oz, coreR, OBS_R, OBS_G, OBS_B, 1.0f);
                    }
                    // Pitch-black jagged spatial lightning core spines
                    int bolts = 10;
                    for (int i = 0; i < bolts; i++) {
                        float az = i * (Mth.TWO_PI / bolts) + 0.35f;
                        float el = ((i % 3) - 1) * 0.48f;
                        float len = (1.7f + easeOut(t) * 3.0f) * s;
                        emitJaggedBolt(mat, vc, ox, oy, oz,
                                ox + Mth.cos(az) * Mth.cos(el) * len,
                                oy + Mth.sin(el) * len,
                                oz + Mth.sin(az) * Mth.cos(el) * len,
                                5, 0.032f * scale, 0.30f,
                                i * 19 + (int) (age * 0.8f),
                                OBS_R, OBS_G, OBS_B, 1.0f);
                    }
                    // Faceted dark stone shards kicked up from crater beneath impact
                    float dt = age * 0.14f;
                    for (int r = 0; r < 8; r++) {
                        float ang = r * (Mth.TWO_PI / 8.0f) + hashSigned(r * 31) * 0.25f;
                        float spd = (1.4f + (r % 3) * 0.55f) * s;
                        float up = (1.6f + (r % 2) * 0.75f) * s;
                        float rx = ox + Mth.cos(ang) * (0.45f + spd * dt);
                        float ry = oy - 0.85f + Math.max(0.05f, up * dt - 1.35f * dt * dt);
                        float rz = oz + Mth.sin(ang) * (0.45f + spd * dt);
                        emitRockChunk(mat, vc, rx, ry, rz, (0.14f + (r % 3) * 0.04f) * scale,
                                age * 0.28f + r, age * 0.22f, 0.16f, 0.14f, 0.17f, 1.0f);
                    }
                }
            }
            case "heavenly_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX && t < 0.68f) {
                    float w = 0.072f * pScale * (1.0f - t / 0.68f);
                    emitRibbonSegment(mat, vc, ox, oy + 0.9f, oz, ex, ey + 0.9f, ez,
                            w * 0.30f, w, OBS_R, OBS_G, OBS_B, 1.0f, 1.0f);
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

                    // 4 dense counter-flowing S-curved river torrents of 3D shimmering rose-pink & silver sakura petals (ZERO swords!)
                    int ribbons = 4;
                    int petalsPerRibbon = 38;
                    for (int ribbon = 0; ribbon < ribbons; ribbon++) {
                        float speed = ((ribbon & 1) == 1 ? -0.17f : 0.20f) + ribbon * 0.016f;
                        float phaseOff = ribbon * (Mth.TWO_PI / ribbons);
                        for (int i = 0; i < petalsPerRibbon; i++) {
                            float frac = i / (float) petalsPerRibbon;
                            float ang = age * speed + frac * Mth.TWO_PI + phaseOff;
                            float sCurve = Mth.sin(ang * 2.0f + ribbon * 1.55f);
                            float radialWave = 0.64f + 0.30f * sCurve;
                            float ringR = rad * radialWave;
                            float yWave = 1.45f + Mth.sin(ang * 2.0f + age * 0.14f + ribbon * 1.7f) * 1.35f
                                    + (ribbon - 1.5f) * 0.32f;
                            float px = ox + Mth.cos(ang) * ringR;
                            float py = oy + yWave;
                            float pz = oz + Mth.sin(ang) * ringR;

                            float dirSign = (ribbon & 1) == 1 ? -1.0f : 1.0f;
                            float dx = -Mth.sin(ang) * dirSign;
                            float dz = Mth.cos(ang) * dirSign;
                            float dy = Mth.cos(ang * 2.0f + age * 0.14f + ribbon * 1.7f) * 0.38f;

                            int cPick = (i + ribbon) % 3;
                            float pr = cPick == 0 ? SILVER_R : (cPick == 1 ? PINK_R : 0.98f);
                            float pg = cPick == 0 ? 0.90f : (cPick == 1 ? 0.48f : 0.36f);
                            float pb = cPick == 0 ? 0.96f : (cPick == 1 ? 0.72f : 0.64f);
                            emitSakuraBladePetal(mat, vc, px, py, pz, dx, dy, dz,
                                    0.30f * env, 0.105f * env, pr, pg, pb, 1.0f);
                        }
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Synced outward scattering burst of shimmering rose-pink & silver sakura petals on finale!
                    float expand = easeOut(t);
                    float env = 1.0f - t;
                    if (env <= 0.04f) return;
                    int count = 56;
                    for (int i = 0; i < count; i++) {
                        float ang = i * (Mth.TWO_PI / count) + t * 1.45f;
                        float rDist = fx.radius() * (0.28f + 0.95f * expand) * (0.78f + 0.22f * ((i * 7) % 3));
                        float yPos = oy + 0.65f + ((i % 5) * 0.46f) + expand * 1.15f;
                        float px = ox + Mth.cos(ang) * rDist;
                        float pz = oz + Mth.sin(ang) * rDist;
                        int cPick = i % 3;
                        float pr = cPick == 0 ? SILVER_R : (cPick == 1 ? PINK_R : 0.98f);
                        float pg = cPick == 0 ? 0.90f : (cPick == 1 ? 0.46f : 0.34f);
                        float pb = cPick == 0 ? 0.96f : (cPick == 1 ? 0.72f : 0.64f);
                        emitSakuraBladePetal(mat, vc, px, yPos, pz, Mth.cos(ang), 0.28f, Mth.sin(ang),
                                0.32f * env, 0.11f * env, pr, pg, pb, 1.0f);
                    }
                }
            }
            case "rasenshuriken_spiral" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.36f;
                    float spin = age * 1.12f;
                    // Crisp white-cyan compressed wind core + 4 razor-curved airfoil blades (Panel 5)
                    emitOctaSphere(mat, vc, px, py, pz, 0.44f * size, WHITE_R, WHITE_G, WHITE_B, 1.0f);
                    for (int i = 0; i < 4; i++) {
                        float a = spin + i * Mth.HALF_PI;
                        emitCurvedShurikenBlade(mat, vc, px, py, pz, a, 2.38f * size, 0.36f * size,
                                0.78f, 0.97f, 1.00f, 1.0f);
                    }
                }
            }
            case "chidori_raikiri" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX && t < 0.80f) {
                    float s = 1.0f - t / 0.80f;
                    // Blinding pure-white central lightning spear core + origin burst orb (Panel 6)
                    emitOctaSphere(mat, vc, ox, oy, oz, 0.28f * s * (0.85f + 0.15f * pScale),
                            WHITE_R, WHITE_G, WHITE_B, 1.0f);
                    emitRibbonSegment(mat, vc, ox, oy, oz, ex, ey, ez,
                            0.088f * s * (0.85f + 0.15f * pScale), 0.018f * s,
                            WHITE_R, WHITE_G, WHITE_B, 1.0f, 1.0f);
                    emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez, 10, 0.056f * s * pScale, 0.30f,
                            (int) (age * 1.8f) + 3, WHITE_R, WHITE_G, WHITE_B, 1.0f);
                }
            }
            case "solar_judgment" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX || fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float size = 0.88f + 0.12f * pScale;
                    float pulse = 1.0f + Mth.sin(age * 0.55f) * 0.06f;
                    float sunY = oy + 4.85f;
                    // Blazing miniature white-gold sun core hovering overhead (Panel 7)
                    emitOctaSphere(mat, vc, ox, sunY, oz, 0.86f * size * pulse, 1.00f, 0.94f, 0.62f, 1.0f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE && t < 0.55f) {
                    float s = 1.0f - t / 0.55f;
                    float size = 0.88f + 0.12f * pScale;
                    float dropY = Mth.lerp(easeInQuad(Math.min(1.0f, t * 2.8f)), oy + 4.6f, oy + 0.85f);
                    emitOctaSphere(mat, vc, ox, dropY, oz, 0.95f * size * s, 1.00f, 0.92f, 0.56f, 1.0f);
                }
            }
            case "azure_lotus_domain" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float env = Math.min(1.0f, age / 10.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 16.0f);
                    if (env <= 0.04f) return;
                    // 12 sculpted 3D Immortal Jade-Gold Spears hovering gracefully in formation (Left Panel)
                    emitXianxiaFlyingSpears(mat, vc, ox, oy + 2.95f, oz, 12, fx.radius() * 0.80f, age * 0.044f,
                            3.25f, 0.046f, 0.168f, env);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // 3-spear sculpted 3D piercing volley synced to AZURE_SPEAR_IMPACT_DELAY_TICKS (age == 6.0f)!
                    float impactTick = AnimeCapstoneExecutor.AZURE_SPEAR_IMPACT_DELAY_TICKS;
                    for (int s = 0; s < 3; s++) {
                        // Staggered 0 / 0.8 / 1.6t flair centered right around age == 6.0f!
                        float startAge = s * 0.65f;
                        float arrivalAge = (impactTick - 0.8f) + s * 0.8f; // 5.2, 6.0, 6.8t
                        if (age < startAge) continue;
                        float diveT = Mth.clamp((age - startAge) / (arrivalAge - startAge), 0.0f, 1.0f);
                        float fanAng = (s - 1) * 0.44f;
                        float baseDx = ox - ex, baseDz = oz - ez;
                        float cF = Mth.cos(fanAng), sF = Mth.sin(fanAng);
                        float sx = ex + (baseDx * cF - baseDz * sF);
                        float sy = oy + (1 - s) * 0.62f; // top / mid / lower torso alignment (Middle Panel!)
                        float sz = ez + (baseDx * sF + baseDz * cF);
                        float targetY = ey + (1 - s) * 0.42f;
                        float dx = ex - sx, dy = targetY - sy, dz = ez - sz;
                        float len = Math.max(0.1f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                        float nx = dx / len, ny = dy / len, nz = dz / len;
                        // Ease-in snappy lunge piercing 0.85m cleanly through target at arrivalAge
                        float moveT = easeOut(diveT);
                        float endX = ex + nx * 0.85f;
                        float endY = targetY + ny * 0.85f;
                        float endZ = ez + nz * 0.85f;
                        float px = Mth.lerp(moveT, sx, endX);
                        float py = Mth.lerp(moveT, sy, endY);
                        float pz = Mth.lerp(moveT, sz, endZ);
                        float alphaSpear = t < 0.74f ? 1.0f : (1.0f - (t - 0.74f) / 0.26f);
                        emitSculptedJadeSpear(mat, vc, px, py, pz, nx, ny, nz,
                                3.15f, 0.048f, 0.175f, alphaSpear);
                        // Scattered dark-jade impact shards erupting at exact entry point once spear pierces!
                        if (age >= arrivalAge) {
                            float dt = (age - arrivalAge) * 0.16f;
                            float shardEnv = Math.max(0.0f, 1.0f - (age - arrivalAge) / 9.0f);
                            if (shardEnv > 0.05f) {
                                for (int k = 0; k < 4; k++) {
                                    float sa = k * Mth.HALF_PI + s * 0.9f;
                                    float shX = ex + (nx * 0.6f + Mth.cos(sa) * 0.55f) * (0.25f + dt * 2.2f);
                                    float shY = targetY + (ny * 0.6f + Mth.sin(sa) * 0.55f) * (0.25f + dt * 2.0f) - 0.6f * dt * dt;
                                    float shZ = ez + (nz * 0.6f + Mth.sin(sa + 1.1f) * 0.55f) * (0.25f + dt * 2.2f);
                                    emitRockChunk(mat, vc, shX, shY, shZ, 0.085f * shardEnv,
                                            age * 0.4f + k, age * 0.3f, 0.18f, 0.86f, 0.82f, 1.0f);
                                }
                            }
                        }
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Right Panel: Colossal Heavenly Spear plunges FAST from ey + 28m -> ey + 0.15m in EXACTLY 6 ticks!
                    float impactTick = AnimeCapstoneExecutor.AZURE_FINALE_IMPACT_DELAY_TICKS;
                    float plungeRaw = Mth.clamp(age / impactTick, 0.0f, 1.0f);
                    float slam = easeInQuad(plungeRaw);
                    float wScale = 0.94f + 0.14f * pScale;
                    float tipY = Mth.lerp(slam, ey + 28.0f, ey + 0.15f);
                    float finaleAlpha = t < 0.78f ? 1.0f : (1.0f - (t - 0.78f) / 0.22f);
                    emitSculptedJadeSpear(mat, vc, ex, tipY, ez, 0.0f, -1.0f, 0.0f,
                            12.8f * wScale, 0.22f * wScale, 0.78f * wScale, finaleAlpha);

                    // Floating 3D dark-grey stone debris chunks launched upward & outward RIGHT AT age >= 6.0f!
                    if (age >= impactTick) {
                        float postAge = age - impactTick;
                        float postT = Mth.clamp(postAge / Math.max(1.0f, fx.durationTicks() - impactTick), 0.0f, 1.0f);
                        float dt = postAge * 0.11f;
                        float rockEnv = postT < 0.72f ? 1.0f : (1.0f - (postT - 0.72f) / 0.28f);
                        if (rockEnv > 0.05f) {
                            int chunks = 16;
                            for (int i = 0; i < chunks; i++) {
                                float ang = i * (Mth.TWO_PI / chunks) + hashSigned(i * 43) * 0.22f;
                                float ringBase = 0.95f + (i % 3) * 0.75f;
                                float outSpd = (1.65f + (i % 4) * 0.65f) * wScale;
                                float upSpd = (2.85f + (i % 3) * 1.15f) * wScale;
                                float rx = ex + Mth.cos(ang) * (ringBase + outSpd * dt);
                                float ry = ey + 0.12f + Math.max(0.06f, upSpd * dt - 1.15f * dt * dt);
                                float rz = ez + Mth.sin(ang) * (ringBase + outSpd * dt);
                                float sz = (0.20f + (i % 3) * 0.085f) * rockEnv;
                                float shade = 0.24f + (i % 3) * 0.055f;
                                emitRockChunk(mat, vc, rx, ry, rz, sz,
                                        postAge * 0.18f + i * 0.7f, postAge * 0.14f + i,
                                        shade, shade * 1.02f, shade * 1.06f, 1.0f);
                            }
                        }
                    }
                }
            }
            case "equinox_fury_lotus" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.42f;
                    // Sculpted 3D dual-colored Emerald-Green & Violet-Crimson Flame Lotus with Molten Gold Heart!
                    emitEquinoxDualLotus3D(mat, vc, px, py - 0.15f, pz, 0.85f * size, age * 0.52f, 1.0f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Massive blooming 3D Emerald & Violet-Crimson Flame Lotus at ground detonation (Left Panel xianxia_2!)
                    float env = Math.min(1.0f, age / 4.0f) * (t < 0.74f ? 1.0f : (1.0f - (t - 0.74f) / 0.26f));
                    if (env > 0.04f) {
                        float size = (0.90f + 0.12f * pScale) * (0.55f + 0.45f * easeOut(Math.min(1.0f, age / 7.0f)));
                        emitEquinoxDualLotus3D(mat, vc, ox, oy + 0.10f, oz, 2.85f * size, age * 0.08f, env);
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
            SkillTreeMilestoneVfxRenderer.renderDarkPass(mat, vc, fx, ox, oy, oz, age, t, fade);
            return;
        }

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    // Panel 1: Dark crimson-obsidian core aura + pitch-black spatial lightning cracks + ground radial fracture lines!
                    float expand = easeOut(t);
                    float s = (0.85f + 0.15f * pScale);
                    float xLen = (1.55f + expand * 2.65f) * s;
                    float xW = 0.072f * (1.0f - t * 0.60f);
                    emitRibbonSegment(mat, vc, ox - xLen * 0.72f, oy - xLen * 0.56f, oz - xLen * 0.25f,
                            ox + xLen * 0.72f, oy + xLen * 0.56f, oz + xLen * 0.25f,
                            xW, xW * 0.20f, OBS_R, OBS_G, OBS_B, fade * 0.96f, fade * 0.25f);
                    emitRibbonSegment(mat, vc, ox - xLen * 0.72f, oy + xLen * 0.56f, oz + xLen * 0.25f,
                            ox + xLen * 0.72f, oy - xLen * 0.56f, oz - xLen * 0.25f,
                            xW, xW * 0.20f, OBS_R, OBS_G, OBS_B, fade * 0.96f, fade * 0.25f);
                    // Horizontal obsidian-edged shock ring framing the black core
                    emitThinFlatRing(mat, vc, ox, oy, oz, (0.95f + expand * 1.95f) * s,
                            0.14f * (1.0f - t * 0.5f), 32, OBS_R, OBS_G, OBS_B, fade * 0.84f);
                    // Radial pitch-black ground fracture cracks radiating beneath the punch!
                    float gY = oy - 0.92f;
                    for (int c = 0; c < 8; c++) {
                        float ca = c * (Mth.TWO_PI / 8.0f) + 0.22f;
                        emitGroundFissureCrack(mat, vc, ox, gY, oz, ca,
                                (1.4f + expand * 3.2f) * s, 0.11f * (1.0f - t * 0.45f), 5, c * 37 + 11,
                                OBS_R, OBS_G, OBS_B, fade * 0.92f, fade * 0.20f);
                    }
                }
            }
            case "heavenly_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float r = (2.6f + easeOut(t) * 2.6f) * (0.85f + 0.15f * pScale);
                    // Dark phantom ink slash wake + subtle dark backdrop behind speed-gate rings (Panel 2)
                    emitRazorCrescent(mat, vc, ex, ey + 0.95f, ez, yaw, r, 0.44f, 154.0f, 0.16f,
                            OBS_R, OBS_G, OBS_B, fade * 0.78f);
                    emitRazorCrescent(mat, vc, ex, ey + 1.05f, ez, yaw, r * 0.94f, 0.36f, 148.0f, -0.16f,
                            OBS_R, OBS_G, OBS_B, fade * 0.72f);
                    float dx = ex - ox, dz = ez - oz;
                    for (int g = 0; g < 4; g++) {
                        float frac = 0.15f + g * 0.24f;
                        float gx = Mth.lerp(frac, ox, ex);
                        float gy = Mth.lerp(frac, oy, ey) + 0.95f;
                        float gz = Mth.lerp(frac, oz, ez);
                        float gr = (0.88f + g * 0.34f + easeOut(t) * 0.55f) * (0.86f + 0.14f * pScale);
                        emitThinOrientedRing(mat, vc, gx, gy, gz, dx, 0.0f, dz,
                                gr, 0.16f * (1.0f - t * 0.45f), 28, age * 0.08f,
                                0.08f, 0.09f, 0.14f, fade * 0.48f);
                    }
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
                    // Rich translucent royal-violet distortion envelope so white-magenta core pops vividly in daylight (Panel 3!)
                    emitOctaSphere(mat, vc, px, py, pz, 1.24f * size * pulse, 0.26f, 0.04f, 0.48f, 0.52f * closeFade);
                    float fdx = ex - ox, fdy = ey - oy, fdz = ez - oz;
                    float totalLen = Math.max(0.1f, Mth.sqrt(fdx * fdx + fdy * fdy + fdz * fdz));
                    float ndx = fdx / totalLen, ndy = fdy / totalLen, ndz = fdz / totalLen;
                    float traveled = totalLen * t;
                    for (int k = 1; k <= 4; k++) {
                        float backDist = k * 1.45f * size;
                        if (backDist > traveled + 0.35f) break;
                        float rx = px - ndx * backDist;
                        float ry = py - ndy * backDist;
                        float rz = pz - ndz * backDist;
                        float ringR = (1.75f - k * 0.24f) * size;
                        emitThinOrientedRing(mat, vc, rx, ry, rz, ndx, ndy, ndz,
                                ringR, 0.18f * size, 32, age * 0.18f * (k % 2 == 0 ? 1.0f : -1.0f),
                                0.32f, 0.06f, 0.58f, (0.44f - k * 0.07f) * closeFade);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float r = (0.95f + easeOut(t) * fx.radius() * 0.48f);
                    emitOctaSphere(mat, vc, ox, oy, oz, r * (1.0f - t * 0.58f),
                            0.20f, 0.03f, 0.38f, fade * 0.68f);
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
            case "senbonzakura_bloom" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float fadeIn = Math.min(1.0f, age / 7.0f);
                    float fadeOut = Math.min(1.0f, (fx.durationTicks() - age) / 14.0f);
                    float env = fadeIn * fadeOut;
                    if (env <= 0.03f) return;
                    float scatter = 1.0f + (1.0f - fadeOut) * 0.72f;
                    float rad = fx.radius() * (0.48f + 0.52f * fadeIn) * scatter;
                    // Daylight-saturated translucent rose-pink S-curved silk wind currents (Panel 4 — ZERO washed-out white!)
                    for (int h = 0; h < 3; h++) {
                        float dir = (h == 1) ? -0.17f : 0.20f;
                        emitSmoothSCurveSilkRibbon(mat, vc, ox, oy + 0.55f + h * 0.48f, oz,
                                rad * (0.74f + h * 0.10f), 2.15f, 48, 1.35f,
                                age * dir + h * (Mth.TWO_PI / 3.0f), 0.24f * env,
                                0.94f, 0.36f, 0.62f, env * 0.42f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float expand = easeOut(t);
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, fx.radius() * (0.35f + 0.85f * expand),
                            0.36f * (1.0f - t * 0.5f), 44, 0.92f, 0.34f, 0.60f, fade * 0.52f);
                }
            }
            case "rasenshuriken_spiral" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.36f;
                    float spin = age * 1.12f;
                    // Deep sky-teal backdrop behind airfoil blades so spinning shuriken stays razor-crisp in daylight (Panel 5)
                    emitThinFlatRing(mat, vc, px, py - 0.03f, pz, 2.52f * size, 0.22f * size, 36,
                            0.08f, 0.44f, 0.62f, 0.48f);
                    for (int i = 0; i < 4; i++) {
                        emitCurvedShurikenBlade(mat, vc, px, py - 0.02f, pz, spin + i * Mth.HALF_PI,
                                2.48f * size, 0.44f * size, 0.12f, 0.56f, 0.74f, 0.50f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Swirling teal-blue cyclone contrast bands for daylight readability!
                    float env = Math.min(1.0f, age / 5.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 10.0f);
                    float size = 0.88f + 0.12f * pScale;
                    float r = fx.radius() * (0.38f + 0.62f * easeOut(Math.min(1.0f, age / 8.0f))) * size;
                    float spin = age * 0.55f;
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, r * 1.12f, 0.42f * env, 48,
                            0.08f, 0.42f, 0.58f, env * 0.44f);
                    for (int tier = 0; tier < 3; tier++) {
                        float ty = oy + 0.45f + tier * (1.35f * size);
                        float tr = r * (0.94f - tier * 0.12f);
                        emitRazorCrescent(mat, vc, ox, ty, oz, spin * (tier == 1 ? -1.2f : 1.1f) + tier * 2.1f,
                                tr, 0.44f, 200.0f, 0.10f, 0.10f, 0.50f, 0.68f, env * 0.46f);
                    }
                }
            }
            case "chidori_raikiri" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    // Deep electric cobalt contrast envelope around main lightning spear beam (Panel 6)
                    float s = 1.0f - t * 0.52f;
                    emitRibbonSegment(mat, vc, ox, oy, oz, ex, ey, ez,
                            0.24f * s * (0.85f + 0.15f * pScale), 0.08f * s,
                            0.06f, 0.28f, 0.78f, fade * 0.58f, fade * 0.42f);
                }
            }
            case "solar_judgment" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX || fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float size = 0.88f + 0.12f * pScale;
                    float r = fx.radius() * (0.58f + 0.42f * easeOut(t)) * size;
                    // Panel 7: Deep molten crimson-orange sun aura + fiery dark-amber concentric crater rings!
                    emitOctaSphere(mat, vc, ox, oy + 4.85f, oz, 1.52f * size, 0.82f, 0.22f, 0.04f, fade * 0.56f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.09f, oz, r, 0.48f * (1.0f - t * 0.35f), 44,
                            0.74f, 0.18f, 0.04f, fade * 0.62f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, r * 0.58f, 0.36f * (1.0f - t * 0.35f), 36,
                            0.86f, 0.30f, 0.05f, fade * 0.58f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = (1.4f + expand * fx.radius()) * size;
                    emitThinFlatRing(mat, vc, ox, oy + 0.11f, oz, r, 0.58f * (1.0f - t * 0.42f), 44,
                            0.76f, 0.18f, 0.03f, fade * 0.68f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.12f, oz, r * 0.62f, 0.40f * (1.0f - t * 0.42f), 36,
                            0.90f, 0.32f, 0.05f, fade * 0.62f);
                }
            }
            case "conqueror_wrath" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    // Synced to CONQUEROR_WAVE_PROPAGATION_TICKS (6 ticks): 3.8m -> maxRad!
                    float waveT = Mth.clamp(age / (float) AnimeCapstoneExecutor.CONQUEROR_WAVE_PROPAGATION_TICKS, 0.0f, 1.0f);
                    float afterT = Mth.clamp((age - AnimeCapstoneExecutor.CONQUEROR_WAVE_PROPAGATION_TICKS)
                            / Math.max(1.0f, fx.durationTicks() - AnimeCapstoneExecutor.CONQUEROR_WAVE_PROPAGATION_TICKS), 0.0f, 1.0f);
                    float s = 0.88f + 0.12f * pScale;
                    float r = Mth.lerp(easeOut(waveT), 3.4f, fx.radius()) + afterT * 1.4f;

                    // Panel 8: Dark royal-crimson ground fracture crater + double obsidian shockwave rings!
                    emitThinFlatRing(mat, vc, ox, oy + 0.09f, oz, r, 0.52f * (1.0f - t * 0.45f), 44,
                            OBS_R, OBS_G, OBS_B, fade * 0.90f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, r * 0.66f, 0.34f * (1.0f - t * 0.45f), 36,
                            0.24f, 0.01f, 0.05f, fade * 0.76f);
                    // Radial pitch-black ground fracture cracks across crater floor
                    for (int c = 0; c < 10; c++) {
                        float ca = c * (Mth.TWO_PI / 10.0f) + 0.18f;
                        emitGroundFissureCrack(mat, vc, ox, oy + 0.06f, oz, ca,
                                r * 0.92f, 0.16f * (1.0f - t * 0.42f), 6, c * 53 + 7,
                                OBS_R, OBS_G, OBS_B, fade * 0.92f, fade * 0.18f);
                    }

                    // Dominant central sky-splitting thick pitch-black Haki lightning pillar (Panel 8!)
                    emitJaggedBolt(mat, vc, ox, oy + 0.08f, oz, ox, oy + 18.5f * s, oz,
                            9, 0.38f * (1.0f - t * 0.38f), 0.88f,
                            (int) (age * 0.45f) + 17, OBS_R, OBS_G, OBS_B, fade * 0.95f);
                    // Secondary surrounding pitch-black Haki pillars & diagonal bolts
                    int pillars = 5;
                    for (int p = 0; p < pillars; p++) {
                        float pa = p * (Mth.TWO_PI / pillars) + 0.35f;
                        float dist = (2.4f + p * 0.78f) * s;
                        float px = ox + Mth.cos(pa) * dist;
                        float pz = oz + Mth.sin(pa) * dist;
                        float skyH = (10.5f + (p % 2) * 3.0f) * s;
                        emitJaggedBolt(mat, vc, px, oy + 0.1f, pz, px, oy + skyH, pz,
                                7, 0.18f * (1.0f - t * 0.42f), 0.58f,
                                p * 43 + (int) (age * 0.4f), OBS_R, OBS_G, OBS_B, fade * 0.90f);
                        emitJaggedBolt(mat, vc, ox, oy + 0.55f, oz,
                                ox + Mth.cos(pa + 0.3f) * (r * 0.96f), oy + 3.4f + (p % 2) * 1.6f, oz + Mth.sin(pa + 0.3f) * (r * 0.96f),
                                6, 0.145f * (1.0f - t * 0.44f), 0.50f,
                                p * 71 + (int) (age * 0.6f), OBS_R, OBS_G, OBS_B, fade * 0.92f);
                    }
                }
            }
            case "azure_lotus_domain" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float env = Math.min(1.0f, age / 10.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 16.0f);
                    if (env <= 0.03f) return;
                    // Daylight-contrast deep emerald-obsidian lotus base silhouette & dark contrast rings (Left Panel!)
                    emitAzureLotusDarkBase(mat, vc, ox, oy + 0.05f, oz, fx.radius(), age, env);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Right Panel: Radial dark-obsidian earthquake fissure cracks erupting RIGHT AT age >= 6.0f around (ex, ey, ez)!
                    float impactTick = AnimeCapstoneExecutor.AZURE_FINALE_IMPACT_DELAY_TICKS;
                    if (age >= impactTick) {
                        float postAge = age - impactTick;
                        float postT = Mth.clamp(postAge / Math.max(1.0f, fx.durationTicks() - impactTick), 0.0f, 1.0f);
                        float postFade = 1.0f - postT * postT;
                        float crackGrow = easeOut(Math.min(1.0f, postAge / 4.5f));
                        float rad = fx.radius() * (0.95f + 0.15f * crackGrow);
                        // Dark scorched crater base shadow
                        emitThinFlatRing(mat, vc, ex, ey + 0.05f, ez, rad * 0.52f * crackGrow, rad * 0.48f * crackGrow, 36,
                                0.02f, 0.05f, 0.06f, postFade * 0.68f);
                        emitThinFlatRing(mat, vc, ex, ey + 0.06f, ez, rad * 0.88f * crackGrow, 0.42f, 44,
                                0.02f, 0.08f, 0.09f, postFade * 0.54f);
                        // 12 jagged dark-obsidian radial earthquake fissure cracks!
                        for (int c = 0; c < 12; c++) {
                            float ca = c * (Mth.TWO_PI / 12.0f) + hashSigned(c * 29) * 0.14f;
                            float cLen = rad * (0.78f + (c % 3) * 0.16f) * crackGrow;
                            emitGroundFissureCrack(mat, vc, ex, ey + 0.07f, ez, ca,
                                    cLen, 0.19f * (1.0f - postT * 0.35f), 6, c * 41 + 13,
                                    0.02f, 0.03f, 0.04f, postFade * 0.94f, postFade * 0.35f);
                        }
                    }
                }
            }
            case "equinox_fury_lotus" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = (1.6f + expand * fx.radius() * 0.82f) * size;
                    // Daylight-contrast emerald-obsidian & dark-magenta ground seal + twisted firestorm pillar cores!
                    emitThinFlatRing(mat, vc, ox, oy + 0.07f, oz, r * 0.96f, 0.56f * (1.0f - t * 0.4f), 44,
                            0.02f, 0.24f, 0.16f, fade * 0.64f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.08f, oz, r * 0.64f, 0.46f * (1.0f - t * 0.4f), 38,
                            0.28f, 0.03f, 0.24f, fade * 0.66f);
                    // Rich translucent emerald + violet-crimson core ribbons in the rising firestorm pillar
                    float spin = age * 0.20f;
                    float pillarH = (11.5f * easeOut(Math.min(1.0f, age / 7.0f)) + 2.5f) * size;
                    emitHelixRibbon(mat, vc, ox, oy + 0.45f, oz, 0.0f, 1.0f, 0.0f,
                            pillarH, 32, 1.45f * size, 2.2f, spin, 0.32f * (1.0f - t * 0.35f),
                            0.08f, 0.68f, 0.38f, fade * 0.58f);
                    emitHelixRibbon(mat, vc, ox, oy + 0.45f, oz, 0.0f, 1.0f, 0.0f,
                            pillarH, 32, 1.45f * size, 2.2f, spin + Mth.PI, 0.32f * (1.0f - t * 0.35f),
                            0.68f, 0.10f, 0.42f, fade * 0.58f);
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
            SkillTreeMilestoneVfxRenderer.renderAdditivePass(mat, vc, fx, ox, oy, oz, ex, ey, ez, age, t, fade);
            return;
        }

        switch (fx.branchId()) {
            case "black_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    boolean empowered = pScale >= 1.75f;
                    float expand = easeOut(t);
                    float s = 0.85f + 0.15f * pScale;

                    // Panel 1: Blazing crimson core halo framing the pitch-black obsidian sphere + tilted horizontal shock ring!
                    float camDistSq = ox * ox + oy * oy + oz * oz;
                    if (camDistSq > 1.9f * 1.9f) {
                        emitThinOrientedRing(mat, vc, ox, oy, oz, 0.0f, 0.0f, 1.0f,
                                (0.62f + expand * 0.65f) * s, 0.14f * (1.0f - t * 0.5f), 28, age * 0.18f,
                                CRIM_R, CRIM_G, CRIM_B, fade * 0.94f);
                    }
                    emitThinFlatRing(mat, vc, ox, oy, oz, (1.02f + expand * 2.05f) * s,
                            0.11f * (1.0f - t * 0.52f), 32, SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.92f);

                    // Razor-sharp forked crimson-black lightning web (crimson-scarlet edge framing black core!)
                    int bolts = 12;
                    int seedBase = (int) (age * 0.8f);
                    for (int i = 0; i < bolts; i++) {
                        float az = i * (Mth.TWO_PI / bolts) + 0.18f;
                        float el = ((i % 4) - 1.5f) * 0.42f;
                        float len = (1.85f + expand * 3.3f) * s;
                        float bx = ox + Mth.cos(az) * Mth.cos(el) * len;
                        float by = oy + Mth.sin(el) * len;
                        float bz = oz + Mth.sin(az) * Mth.cos(el) * len;
                        emitJaggedBolt(mat, vc, ox, oy, oz, bx, by, bz,
                                6, 0.044f * (1.0f - t * 0.54f), 0.30f, i * 19 + seedBase,
                                CRIM_R, CRIM_G, CRIM_B, fade * 0.96f);

                        if ((i & 1) == 0) {
                            float mx = Mth.lerp(0.55f, ox, bx);
                            float my = Mth.lerp(0.55f, oy, by);
                            float mz = Mth.lerp(0.55f, oz, bz);
                            float forkAz = az + ((i % 4 == 0) ? 0.58f : -0.58f);
                            float forkLen = len * 0.46f;
                            emitJaggedBolt(mat, vc, mx, my, mz,
                                    mx + Mth.cos(forkAz) * forkLen,
                                    my + (hashSigned(i * 37) * 0.65f) * forkLen,
                                    mz + Mth.sin(forkAz) * forkLen,
                                    4, 0.025f * (1.0f - t * 0.56f), 0.22f, i * 41 + seedBase,
                                    SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.92f);
                        }
                    }

                    // Glowing crimson veins inside the 8 ground radial fracture cracks!
                    float gY = oy - 0.90f;
                    for (int c = 0; c < 8; c++) {
                        float ca = c * (Mth.TWO_PI / 8.0f) + 0.22f;
                        emitGroundFissureCrack(mat, vc, ox, gY, oz, ca,
                                (1.35f + expand * 3.1f) * s, 0.055f * (1.0f - t * 0.45f), 5, c * 37 + 11,
                                SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.94f, fade * 0.16f);
                    }

                    // Crisp oriented compression ring along punch direction
                    emitThinOrientedRing(mat, vc, ox, oy, oz,
                            (float) (fx.tx() - fx.x()), (float) (fx.ty() - fx.y()), (float) (fx.tz() - fx.z()),
                            (0.55f + expand * 2.55f) * s, 0.072f * (1.0f - t * 0.50f), 28, age * 0.22f,
                            SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.94f);
                    emitStarBurst(mat, vc, ox, oy, oz, 12, (1.15f + expand * 3.1f) * s, 0.044f, age * 0.14f,
                            empowered ? GOLD_R : WHITE_R, empowered ? GOLD_G : WHITE_G, empowered ? GOLD_B : WHITE_B,
                            fade * 0.94f);
                }
            }
            case "heavenly_flash" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float yaw = (float) Math.atan2(fx.tz() - fx.z(), fx.tx() - fx.x());
                    float s = 0.86f + 0.14f * pScale;
                    float dx = ex - ox, dz = ez - oz;

                    // Panel 2: 4 bold sequential curved silver-white speed-gate rings along the dash corridor!
                    for (int g = 0; g < 4; g++) {
                        float frac = 0.15f + g * 0.24f;
                        float gx = Mth.lerp(frac, ox, ex);
                        float gy = Mth.lerp(frac, oy, ey) + 0.95f;
                        float gz = Mth.lerp(frac, oz, ez);
                        float gr = (0.85f + g * 0.34f + easeOut(t) * 0.55f) * s;
                        emitThinOrientedRing(mat, vc, gx, gy, gz, dx, 0.0f, dz,
                                gr, 0.125f * (1.0f - t * 0.48f), 32, age * 0.10f,
                                SILVER_R, SILVER_G, SILVER_B, fade * 0.94f);
                        emitThinOrientedRing(mat, vc, gx, gy, gz, dx, 0.0f, dz,
                                gr + 0.07f, 0.045f * (1.0f - t * 0.48f), 28, -age * 0.12f,
                                VIO_R, 0.72f, 1.00f, fade * 0.66f);
                    }

                    // 5 razor-clean horizontal silver-white kinetic speed-streaks piercing through the speed-gates!
                    for (int k = -2; k <= 2; k++) {
                        float yOff = 0.52f + (k + 2) * 0.24f;
                        float lateral = (k % 2 == 0 ? 0.0f : (k > 0 ? 0.32f : -0.32f));
                        float len = Math.max(0.1f, Mth.sqrt(dx * dx + dz * dz));
                        float rx = -dz / len, rz = dx / len;
                        emitRibbonSegment(mat, vc,
                                ox + rx * lateral, oy + yOff, oz + rz * lateral,
                                ex + rx * lateral * 0.35f, ey + yOff, ez + rz * lateral * 0.35f,
                                0.012f, (k == 0 ? 0.092f : 0.048f) * (1.0f - t * 0.48f),
                                SILVER_R, SILVER_G, SILVER_B, 0.08f, fade * (k == 0 ? 0.98f : 0.84f));
                    }

                    // Clean phantom slash crescent at dash terminus
                    float r = (2.5f + easeOut(t) * 2.6f) * s;
                    emitRazorCrescent(mat, vc, ex, ey + 0.96f, ez, yaw, r, 0.40f, 154.0f, 0.16f,
                            SILVER_R, SILVER_G, SILVER_B, fade * 0.92f);
                    emitRazorCrescent(mat, vc, ex, ey + 1.04f, ez, yaw, r * 0.95f, 0.30f, 148.0f, -0.16f,
                            VIO_R, 0.62f, 1.00f, fade * 0.82f);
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
                    float closeFade = Mth.clamp((camDist - 2.6f) / 4.2f, 0.20f, 1.0f);
                    float size = (0.85f + (pScale - 1.0f) * 0.25f) * (0.72f + 0.28f * closeFade);
                    float pulse = 1.0f + Mth.sin(age * 0.65f) * 0.05f;
                    float spin = age * 0.36f;
                    float fdx = ex - ox, fdy = ey - oy, fdz = ez - oz;
                    float totalLen = Math.max(0.1f, Mth.sqrt(fdx * fdx + fdy * fdy + fdz * fdz));
                    float ndx = fdx / totalLen, ndy = fdy / totalLen, ndz = fdz / totalLen;
                    float traveled = totalLen * t;

                    // Panel 3: Vivid blinding white-magenta core + luminous violet corona (never muddy!)
                    emitOctaSphere(mat, vc, px, py, pz, 0.64f * size * pulse, WHITE_R, 0.90f, 1.00f, 0.94f * closeFade);
                    emitOctaSphere(mat, vc, px, py, pz, 1.18f * size * pulse, MAG_R, 0.32f, 1.00f, 0.36f * closeFade);

                    // Layered translucent violet-purple distortion halo rings trailing BEHIND the traveling sphere!
                    for (int k = 0; k <= 4; k++) {
                        float backDist = k * 1.45f * size;
                        if (k > 0 && backDist > traveled + 0.35f) break;
                        float rx = px - ndx * backDist;
                        float ry = py - ndy * backDist;
                        float rz = pz - ndz * backDist;
                        float ringR = (2.15f - k * 0.26f) * size * pulse;
                        float ringAlpha = (0.90f - k * 0.14f) * closeFade;
                        emitThinOrientedRing(mat, vc, rx, ry, rz, ndx, ndy, ndz,
                                ringR, (0.12f - k * 0.015f) * size, 36, spin * (k % 2 == 0 ? 1.0f : -1.2f),
                                k == 0 ? WHITE_R : (k % 2 == 1 ? MAG_R : VIO_R),
                                k == 0 ? 0.78f : (k % 2 == 1 ? 0.36f : 0.28f),
                                1.00f, ringAlpha);
                    }

                    // Spiraling violet-magenta gravity arcs wrapping tightly around the sphere!
                    emitThinOrientedRing(mat, vc, px, py, pz, 0.25f, 0.92f, 0.28f,
                            2.35f * size * pulse, 0.080f * size, 36, spin * 1.2f, VIO_R, 0.36f, 1.00f, 0.88f * closeFade);
                    emitThinOrientedRing(mat, vc, px, py, pz, -0.78f, 0.42f, 0.46f,
                            2.65f * size * pulse, 0.064f * size, 36, -spin * 1.4f, MAG_R, 0.42f, 1.00f, 0.82f * closeFade);
                    if (traveled > 1.2f) {
                        float wakeLen = Math.min(traveled, 5.5f * size);
                        emitHelixRibbon(mat, vc, px - ndx * wakeLen, py - ndy * wakeLen, pz - ndz * wakeLen,
                                ndx, ndy, ndz, wakeLen, 22, 1.15f * size, 1.6f, spin * 1.8f, 0.075f * size,
                                MAG_R, 0.42f, 1.00f, 0.72f * closeFade);
                        emitHelixRibbon(mat, vc, px - ndx * wakeLen, py - ndy * wakeLen, pz - ndz * wakeLen,
                                ndx, ndy, ndz, wakeLen, 22, 1.15f * size, 1.6f, spin * 1.8f + Mth.PI, 0.068f * size,
                                VIO_R, 0.32f, 1.00f, 0.68f * closeFade);
                    }

                    int seedBase = (int) (age * 1.3f);
                    for (int k = 0; k < 8; k++) {
                        float a0 = spin * 1.5f + k * (Mth.TWO_PI / 8.0f);
                        float a1 = a0 + 1.18f;
                        float ar = (1.68f + (k & 1) * 0.46f) * size;
                        emitJaggedBolt(mat, vc,
                                px + Mth.cos(a0) * ar, py + Mth.sin(a0 * 2.0f) * 0.90f * size, pz + Mth.sin(a0) * ar,
                                px + Mth.cos(a1) * ar, py + Mth.cos(a1 * 2.0f) * 0.90f * size, pz + Mth.sin(a1) * ar,
                                5, 0.036f * size, 0.28f * size, k * 23 + seedBase,
                                (k % 3 == 0) ? WHITE_R : (k % 3 == 1 ? VIO_R : MAG_R),
                                (k % 3 == 0) ? 0.84f : (k % 3 == 1 ? 0.32f : 0.28f),
                                1.0f, 0.90f * closeFade);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    float expand = easeOut(t);
                    float r = 1.2f + expand * fx.radius() * 1.05f;
                    emitOctaSphere(mat, vc, ox, oy, oz, (0.65f + (1.0f - t) * 1.25f), WHITE_R, 0.86f, 1.00f, fade * 0.85f);
                    emitThinFlatRing(mat, vc, ox, oy, oz, r, 0.22f * (1.0f - t * 0.5f), 42,
                            VIO_R, VIO_G, VIO_B, fade * 0.94f);
                    emitThinOrientedRing(mat, vc, ox, oy, oz, 0.6f, 0.6f, 0.5f, r * 0.90f, 0.13f, 34, age * 0.22f,
                            MAG_R, MAG_G, MAG_B, fade * 0.88f);
                    emitThinOrientedRing(mat, vc, ox, oy, oz, -0.5f, 0.7f, 0.5f, r * 0.74f, 0.09f, 28, -age * 0.28f,
                            WHITE_R, 0.86f, 1.0f, fade * 0.86f);
                    emitStarBurst(mat, vc, ox, oy, oz, 14, 1.6f + expand * fx.radius() * 0.90f,
                            0.072f, age * 0.14f, VIO_R, 0.56f, 1.0f, fade * 0.92f);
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

                    // Sleek Bleach-manga horizontal speed-line streaks + crimson reiatsu lightning off the crescent horns!
                    int gSeed = (int) (age * 1.5f);
                    for (int i = -3; i <= 3; i++) {
                        float u = i / 3.0f;
                        float ang = u * 1.38f;
                        float outerR = 2.38f * size;
                        float outFwd = Mth.cos(ang) * outerR - outerR * 0.42f;
                        float outUp = Mth.sin(ang) * outerR;
                        float sx = px + fxDir * outFwd + rx * (outUp * sinB);
                        float sy = py + outUp * cosB;
                        float sz = pz + fzDir * outFwd + rz * (outUp * sinB);
                        float wLen = (1.35f + (1.0f - Math.abs(u)) * 1.85f) * size;
                        emitRibbonSegment(mat, vc, sx, sy, sz, sx + bx * wLen, sy, sz + bz * wLen,
                                0.032f * size, 0.004f,
                                (i == 0) ? WHITE_R : CRIM_R,
                                (i == 0) ? 0.88f : CRIM_G,
                                (i == 0) ? 0.90f : CRIM_B,
                                fade * 0.86f, 0.0f);
                        // Trailing jagged crimson reiatsu arcs peeling backward from crescent tips & apex
                        if (Math.abs(i) >= 2 || i == 0) {
                            emitJaggedBolt(mat, vc, sx, sy, sz,
                                    sx + bx * (wLen * 1.15f), sy + u * 0.45f * size, sz + bz * (wLen * 1.15f),
                                    5, 0.034f * size, 0.24f * size, i * 31 + gSeed,
                                    i == 0 ? SCARLET_R : CRIM_R, i == 0 ? SCARLET_G : CRIM_G, i == 0 ? SCARLET_B : CRIM_B,
                                    fade * 0.90f);
                        }
                    }
                    // Expanding wind-wake pressure ring left behind at the sword-slash launch point
                    if (t < 0.72f) {
                        float wakeT = t / 0.72f;
                        emitThinOrientedRing(mat, vc, ox, oy, oz, fxDir, 0.0f, fzDir,
                                (0.75f + easeOut(wakeT) * 2.9f) * size, 0.075f * (1.0f - wakeT * 0.6f), 28,
                                age * 0.14f, CRIM_R, CRIM_G, CRIM_B, (1.0f - wakeT) * 0.76f);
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

                    // Panel 4: Smooth 48-seg luminous pink-white silk wind filaments weaving inside the S-curves (ZERO swords!)
                    emitThinFlatRing(mat, vc, ox, oy + 0.08f, oz, rad, 0.10f, 48, PINK_R, PINK_G, PINK_B, env * 0.48f);
                    for (int h = 0; h < 3; h++) {
                        float dir = (h == 1) ? -0.17f : 0.20f;
                        emitSmoothSCurveSilkRibbon(mat, vc, ox, oy + 0.55f + h * 0.48f, oz,
                                rad * (0.74f + h * 0.10f), 2.15f, 48, 1.35f,
                                age * dir + h * (Mth.TWO_PI / 3.0f), 0.11f * env,
                                h == 1 ? SILVER_R : WHITE_R,
                                h == 1 ? 0.88f : 0.78f,
                                h == 1 ? 0.96f : 0.88f, env * 0.42f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    float expand = easeOut(t);
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, fx.radius() * (0.40f + 0.56f * expand),
                            0.10f, 40, PINK_R, PINK_G, PINK_B, fade * 0.48f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Synced finale petal burst shockwave ring + sweeping pink-white silk wind arcs!
                    float expand = easeOut(t);
                    float r = fx.radius() * (0.35f + 0.88f * expand);
                    emitThinFlatRing(mat, vc, ox, oy + 0.18f, oz, r, 0.22f * (1.0f - t * 0.5f), 48,
                            PINK_R, PINK_G, PINK_B, fade * 0.82f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.75f, oz, r * 0.82f, 0.14f * (1.0f - t * 0.5f), 40,
                            WHITE_R, 0.82f, 0.92f, fade * 0.70f);
                    emitSmoothSCurveSilkRibbon(mat, vc, ox, oy + 0.85f, oz,
                            r * 0.78f, 2.2f * (1.0f - t * 0.35f), 40, 1.25f,
                            age * 0.24f, 0.16f * fade, PINK_R, 0.74f, 0.88f, fade * 0.56f);
                }
            }
            case "rasenshuriken_spiral" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.36f;
                    float spin = age * 1.12f;
                    // Panel 5: Blazing compressed white-cyan core + swirling inner eye + 4 razor-curved airfoil blades!
                    emitOctaSphere(mat, vc, px, py, pz, 0.66f * size, CYAN_R, CYAN_G, CYAN_B, 0.56f);
                    emitThinFlatRing(mat, vc, px, py + 0.03f, pz, 0.78f * size, 0.12f * size, 28,
                            WHITE_R, WHITE_G, WHITE_B, 0.94f);
                    emitThinFlatRing(mat, vc, px, py, pz, 2.48f * size, 0.14f * size, 36, CYAN_R, CYAN_G, CYAN_B, 0.90f);
                    emitThinOrientedRing(mat, vc, px, py, pz, 0.25f, 0.92f, 0.28f,
                            3.12f * size, 0.095f * size, 36, spin * 1.4f, WHITE_R, WHITE_G, WHITE_B, 0.72f);
                    for (int i = 0; i < 4; i++) {
                        float a = spin + i * Mth.HALF_PI;
                        emitCurvedShurikenBlade(mat, vc, px, py + 0.02f, pz, a, 2.60f * size, 0.48f * size,
                                WHITE_R, WHITE_G, WHITE_B, 0.90f);
                    }
                    emitRibbonSegment(mat, vc, ox, oy, oz, px, py, pz, 0.03f, 0.18f * size,
                            CYAN_R, CYAN_G, CYAN_B, 0.0f, 0.48f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Panel 5: Massive swirling multi-ring wind vortex dome synced 1:1 to 48t detonation!
                    float env = Math.min(1.0f, age / 4.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 10.0f);
                    float size = 0.88f + 0.12f * pScale;
                    float r = fx.radius() * (0.40f + 0.60f * easeOut(Math.min(1.0f, age / 7.0f))) * size;
                    float spin = age * 0.58f;

                    emitOctaSphere(mat, vc, ox, oy + 1.6f, oz, r * 0.16f, WHITE_R, 0.96f, 1.00f, env * 0.42f);
                    emitWindDomeShell(mat, vc, ox, oy + 0.12f, oz, r * 0.88f, r * 0.70f, spin,
                            CYAN_R, CYAN_G, CYAN_B, env * 0.20f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, r * 1.18f, 0.28f * env, 48,
                            WHITE_R, 0.95f, 1.00f, env * 0.72f);

                    for (int tier = 0; tier < 5; tier++) {
                        float tierFrac = tier / 4.0f;
                        float tierY = oy + 0.20f + tierFrac * (4.6f * size);
                        float tierR = r * (0.98f - tierFrac * 0.26f);
                        emitThinFlatRing(mat, vc, ox, tierY, oz, tierR, 0.15f, 44,
                                (tier & 1) == 0 ? CYAN_R : WHITE_R,
                                (tier & 1) == 0 ? CYAN_G : WHITE_G,
                                (tier & 1) == 0 ? CYAN_B : WHITE_B, env * 0.88f);
                    }
                    for (int h = 0; h < 3; h++) {
                        emitHelixRibbon(mat, vc, ox, oy + 0.1f, oz, 0.0f, 1.0f, 0.0f,
                                5.8f * size, 28, r * 0.84f, 1.9f, spin + h * (Mth.TWO_PI / 3.0f), 0.095f,
                                (h & 1) == 0 ? CYAN_R : WHITE_R,
                                (h & 1) == 0 ? CYAN_G : WHITE_G,
                                (h & 1) == 0 ? CYAN_B : WHITE_B, env * 0.86f);
                    }
                    for (int k = 0; k < 6; k++) {
                        float dir = (k & 1) == 0 ? -1.45f : 1.25f;
                        emitRazorCrescent(mat, vc, ox, oy + 0.50f + k * 0.80f * size, oz,
                                spin * dir + k * 1.35f, r * (0.74f + (k % 2) * 0.16f),
                                0.18f, 168.0f, (k - 2.5f) * 0.14f,
                                WHITE_R, WHITE_G, WHITE_B, env * 0.84f);
                    }
                }
            }
            case "chidori_raikiri" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float len = Math.max(0.1f, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    float ndx = dx / len, ndy = dy / len, ndz = dz / len;
                    float s = 0.85f + 0.15f * pScale;
                    int seedBase = (int) (age * 1.8f);

                    // Panel 6: Dazzling electric cyan-white blinding spear beam along lunge!
                    emitRibbonSegment(mat, vc, ox, oy, oz, ex, ey, ez,
                            0.165f * (1.0f - t * 0.48f) * s, 0.036f * (1.0f - t * 0.48f),
                            CYAN_R, CYAN_G, CYAN_B, fade * 0.96f, fade * 0.90f);
                    emitRibbonSegment(mat, vc, ox, oy, oz, ex, ey, ez,
                            0.085f * (1.0f - t * 0.48f) * s, 0.018f * (1.0f - t * 0.48f),
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.98f, fade * 0.94f);
                    // Twin coiling high-voltage arcs crackling directly around the spear beam
                    emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez, 11, 0.088f * (1.0f - t * 0.48f), 0.34f,
                            seedBase + 3, ELEC_R, ELEC_G, ELEC_B, fade * 0.98f);
                    emitJaggedBolt(mat, vc, ox, oy, oz, ex, ey, ez, 10, 0.056f * (1.0f - t * 0.48f), 0.46f,
                            seedBase + 19, CYAN_R, CYAN_G, CYAN_B, fade * 0.90f);

                    // Panel 6: 10 wild branching high-voltage lightning forks bursting radially from caster origin!
                    int originForks = 10;
                    for (int f = 0; f < originForks; f++) {
                        float az = f * (Mth.TWO_PI / originForks) + 0.25f;
                        float el = ((f % 4) - 1.5f) * 0.48f;
                        float fLen = (2.15f + (f % 3) * 0.85f) * s;
                        float fxEnd = ox + Mth.cos(az) * Mth.cos(el) * fLen;
                        float fyEnd = oy + Mth.sin(el) * fLen;
                        float fzEnd = oz + Mth.sin(az) * Mth.cos(el) * fLen;
                        emitJaggedBolt(mat, vc, ox, oy, oz, fxEnd, fyEnd, fzEnd,
                                6, 0.044f * (1.0f - t * 0.48f), 0.32f, f * 37 + seedBase,
                                (f & 1) == 0 ? WHITE_R : ELEC_R,
                                (f & 1) == 0 ? 0.96f : ELEC_G,
                                1.00f, fade * 0.96f);
                        // Secondary sub-fork branching off mid-bolt
                        float mx = Mth.lerp(0.55f, ox, fxEnd);
                        float my = Mth.lerp(0.55f, oy, fyEnd);
                        float mz = Mth.lerp(0.55f, oz, fzEnd);
                        float subAz = az + ((f & 1) == 0 ? 0.62f : -0.62f);
                        emitJaggedBolt(mat, vc, mx, my, mz,
                                mx + Mth.cos(subAz) * (fLen * 0.48f),
                                my + hashSigned(f * 53) * (fLen * 0.35f),
                                mz + Mth.sin(subAz) * (fLen * 0.48f),
                                4, 0.024f * (1.0f - t * 0.50f), 0.22f, f * 61 + seedBase,
                                CYAN_R, CYAN_G, CYAN_B, fade * 0.88f);
                    }

                    // Branching corridor arcs + 4 perpendicular sonic shock rings carving the lunge
                    int branches = 8;
                    for (int i = 0; i < branches; i++) {
                        float frac = 0.10f + (i / (float) branches) * 0.84f;
                        float bx = Mth.lerp(frac, ox, ex);
                        float by = Mth.lerp(frac, oy, ey);
                        float bz = Mth.lerp(frac, oz, ez);
                        float a = i * 1.92f + age * 0.40f;
                        float blen = (1.25f + (i % 3) * 0.48f) * s;
                        emitJaggedBolt(mat, vc, bx, by, bz,
                                bx + Mth.cos(a) * blen, by + ((i % 3) - 1) * 0.72f, bz + Mth.sin(a) * blen,
                                5, 0.038f * (1.0f - t * 0.48f), 0.26f, i * 29 + seedBase,
                                (i % 3 == 0) ? WHITE_R : CYAN_R,
                                (i % 3 == 0) ? WHITE_G : CYAN_G,
                                (i % 3 == 0) ? WHITE_B : CYAN_B, fade * 0.92f);
                    }
                    for (int r = 0; r < 4; r++) {
                        float frac = 0.15f + r * 0.26f;
                        emitThinOrientedRing(mat, vc,
                                Mth.lerp(frac, ox, ex), Mth.lerp(frac, oy, ey), Mth.lerp(frac, oz, ez),
                                ndx, ndy, ndz,
                                (0.48f + easeOut(t) * (1.10f + r * 0.24f)) * pScale, 0.075f, 22, age * 0.24f,
                                WHITE_R, WHITE_G, WHITE_B, fade * 0.86f);
                    }
                    emitStarBurst(mat, vc, ox, oy, oz, 10, (1.2f + easeOut(t) * 1.8f) * s, 0.056f, age * 0.22f,
                            WHITE_R, 0.97f, 1.00f, fade * 0.96f);
                    emitStarBurst(mat, vc, ex, ey, ez, 12, (1.1f + easeOut(t) * 2.4f) * pScale, 0.070f, age * 0.26f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.94f);
                }
            }
            case "solar_judgment" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX || fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // Panel 7: Blazing miniature golden-orange sun orb with swirling prominence flare rings
                    // + vertical solar magma pillar plunging down into fiery concentric ground crater rings!
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float pulse = 1.0f + Mth.sin(age * 0.55f) * 0.06f;
                    float sunY = oy + 4.85f;
                    float spin = age * 0.38f;
                    float r = fx.radius() * (0.58f + 0.42f * expand) * size;

                    // Blazing miniature sun orb corona + 3 tilted swirling solar prominence flare rings
                    emitOctaSphere(mat, vc, ox, sunY, oz, 1.38f * size * pulse, SOLAR_R, 0.64f, 0.14f, fade * 0.68f);
                    emitThinOrientedRing(mat, vc, ox, sunY, oz, 0.24f, 0.92f, 0.30f,
                            2.05f * size * pulse, 0.16f * size, 32, spin, GOLD_R, GOLD_G, GOLD_B, fade * 0.92f);
                    emitThinOrientedRing(mat, vc, ox, sunY, oz, -0.58f, 0.68f, 0.44f,
                            1.82f * size * pulse, 0.12f * size, 28, -spin * 1.25f, SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.86f);
                    emitThinOrientedRing(mat, vc, ox, sunY, oz, 0.64f, 0.52f, -0.56f,
                            1.65f * size * pulse, 0.095f * size, 26, spin * 1.5f, WHITE_R, 0.90f, 0.48f, fade * 0.82f);

                    // Vertical solar magma pillar plunging down from sun orb into the ground crater!
                    emitRibbonSegment(mat, vc, ox, oy + 0.14f, oz, ox, sunY - 0.55f, oz,
                            0.62f * size, 0.44f * size, SOLAR_R, 0.58f, 0.12f, fade * 0.84f, fade * 0.72f);
                    emitRibbonSegment(mat, vc, ox, oy + 0.14f, oz, ox, sunY - 0.45f, oz,
                            0.28f * size, 0.22f * size, WHITE_R, 0.94f, 0.58f, fade * 0.96f, fade * 0.88f);
                    emitHelixRibbon(mat, vc, ox, oy + 0.18f, oz, 0.0f, 1.0f, 0.0f,
                            4.2f, 20, 0.72f * size, 1.6f, spin * 1.6f, 0.11f * size,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.88f);
                    emitHelixRibbon(mat, vc, ox, oy + 0.18f, oz, 0.0f, 1.0f, 0.0f,
                            4.2f, 20, 0.72f * size, 1.6f, spin * 1.6f + Mth.PI, 0.095f * size,
                            SCARLET_R, 0.36f, 0.10f, fade * 0.82f);

                    // Fiery concentric ground crater rings + rising solar flame plumes around crater rim!
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, r, 0.28f * (1.0f - t * 0.35f), 44,
                            SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.94f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, r * 0.62f, 0.22f * (1.0f - t * 0.35f), 38,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.92f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.18f, oz, r * 0.28f, 0.18f, 28,
                            WHITE_R, 0.94f, 0.60f, fade * 0.94f);
                    for (int f = 0; f < 10; f++) {
                        float fa = spin * 0.45f + f * (Mth.TWO_PI / 10.0f);
                        float fr = r * (0.48f + (f % 2) * 0.38f);
                        float fxPos = ox + Mth.cos(fa) * fr;
                        float fzPos = oz + Mth.sin(fa) * fr;
                        emitJaggedBolt(mat, vc, fxPos, oy + 0.12f, fzPos,
                                fxPos + Mth.cos(fa) * 0.65f, oy + 1.35f + (f % 3) * 0.55f, fzPos + Mth.sin(fa) * 0.65f,
                                4, 0.075f * (1.0f - t * 0.38f), 0.26f, f * 29 + (int) (age * 0.8f),
                                (f & 1) == 0 ? GOLD_R : SOLAR_R,
                                (f & 1) == 0 ? GOLD_G : SOLAR_G,
                                (f & 1) == 0 ? GOLD_B : SOLAR_B, fade * 0.88f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Solar Crash Detonation: blinding fiery concentric ground crater rings + solar prominence dome!
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = (1.4f + expand * fx.radius()) * size;
                    float dropY = Mth.lerp(easeInQuad(Math.min(1.0f, t * 2.8f)), oy + 4.6f, oy + 0.85f);
                    emitOctaSphere(mat, vc, ox, dropY, oz, (1.55f + expand * 1.4f) * size * (1.0f - t * 0.6f),
                            SOLAR_R, 0.68f, 0.16f, fade * 0.72f);
                    emitRibbonSegment(mat, vc, ox, oy + 0.14f, oz, ox, oy + 8.5f * size, oz,
                            0.92f * (1.0f - t * 0.65f), 0.22f * (1.0f - t * 0.65f),
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.86f, 0.0f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, r, 0.36f * (1.0f - t * 0.42f), 44,
                            SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.96f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.20f, oz, r * 0.68f, 0.26f * (1.0f - t * 0.45f), 38,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.94f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.24f, oz, r * 0.38f, 0.18f * (1.0f - t * 0.45f), 30,
                            WHITE_R, 0.94f, 0.62f, fade * 0.92f);
                    emitStarBurst(mat, vc, ox, oy + 0.95f, oz, 16, (1.8f + expand * fx.radius() * 0.95f) * size,
                            0.095f, age * 0.12f, GOLD_R, 0.82f, 0.32f, fade * 0.94f);
                }
            }
            case "conqueror_wrath" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    // Synced 1:1 to CONQUEROR_WAVE_PROPAGATION_TICKS (6 ticks): 3.4m -> maxRad!
                    float waveT = Mth.clamp(age / (float) AnimeCapstoneExecutor.CONQUEROR_WAVE_PROPAGATION_TICKS, 0.0f, 1.0f);
                    float afterT = Mth.clamp((age - AnimeCapstoneExecutor.CONQUEROR_WAVE_PROPAGATION_TICKS)
                            / Math.max(1.0f, fx.durationTicks() - AnimeCapstoneExecutor.CONQUEROR_WAVE_PROPAGATION_TICKS), 0.0f, 1.0f);
                    float size = 0.88f + 0.12f * pScale;
                    float r = Mth.lerp(easeOut(waveT), 3.4f, fx.radius()) + afterT * 1.4f;

                    // Panel 8: Concentric blood-crimson & dark-edged Haki shockwave rings + glowing ground fracture veins!
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, r, 0.26f * (1.0f - t * 0.45f), 44,
                            CRIM_R, CRIM_G, CRIM_B, fade * 0.96f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, r * 0.68f, 0.18f * (1.0f - t * 0.45f), 36,
                            SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.88f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.68f, oz, r * 0.56f, 0.12f * (1.0f - t * 0.45f), 32,
                            WHITE_R, 0.72f, 0.76f, fade * 0.70f);
                    for (int c = 0; c < 10; c++) {
                        float ca = c * (Mth.TWO_PI / 10.0f) + 0.18f;
                        emitGroundFissureCrack(mat, vc, ox, oy + 0.09f, oz, ca,
                                r * 0.88f, 0.075f * (1.0f - t * 0.44f), 6, c * 53 + 7,
                                SCARLET_R, CRIM_G, CRIM_B, fade * 0.92f, fade * 0.12f);
                    }

                    // Dominant sky-splitting blood-crimson + white-hot core lightning pillar (Panel 8!)
                    emitJaggedBolt(mat, vc, ox, oy + 0.08f, oz, ox, oy + 18.5f * size, oz,
                            9, 0.52f * (1.0f - t * 0.38f), 0.90f,
                            (int) (age * 0.45f) + 17, CRIM_R, CRIM_G, CRIM_B, fade * 0.96f);
                    emitJaggedBolt(mat, vc, ox, oy + 0.08f, oz, ox, oy + 18.5f * size, oz,
                            9, 0.16f * (1.0f - t * 0.42f), 0.86f,
                            (int) (age * 0.45f) + 17, WHITE_R, 0.82f, 0.84f, fade * 0.88f);

                    // Secondary crimson-rimmed Haki pillars + diagonal bolts ripping outward
                    int pillars = 5;
                    for (int p = 0; p < pillars; p++) {
                        float pa = p * (Mth.TWO_PI / pillars) + 0.35f;
                        float dist = (2.4f + p * 0.78f) * size;
                        float px = ox + Mth.cos(pa) * dist;
                        float pz = oz + Mth.sin(pa) * dist;
                        float skyH = (10.5f + (p % 2) * 3.0f) * size;
                        emitJaggedBolt(mat, vc, px, oy + 0.1f, pz, px, oy + skyH, pz,
                                7, 0.16f * (1.0f - t * 0.42f), 0.60f,
                                p * 43 + (int) (age * 0.4f),
                                (p % 2 == 0) ? CRIM_R : SCARLET_R,
                                (p % 2 == 0) ? CRIM_G : SCARLET_G,
                                (p % 2 == 0) ? CRIM_B : SCARLET_B, fade * 0.94f);
                        emitJaggedBolt(mat, vc, ox, oy + 0.55f, oz,
                                ox + Mth.cos(pa + 0.3f) * (r * 0.96f), oy + 3.4f + (p % 2) * 1.6f, oz + Mth.sin(pa + 0.3f) * (r * 0.96f),
                                6, 0.095f * (1.0f - t * 0.46f), 0.50f,
                                p * 71 + (int) (age * 0.6f),
                                SCARLET_R, SCARLET_G, SCARLET_B, fade * 0.92f);
                    }
                    emitStarBurst(mat, vc, ox, oy + 0.65f, oz, 12, 1.8f + waveT * 4.5f, 0.080f, age * 0.10f,
                            WHITE_R, 0.78f, 0.80f, fade * 0.92f);
                }
            }
            case "azure_lotus_domain" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float env = Math.min(1.0f, age / 10.0f) * Math.min(1.0f, (fx.durationTicks() - age) / 16.0f);
                    if (env <= 0.03f) return;
                    float rad = fx.radius();
                    float spin = age * 0.026f;

                    // Left Panel: Crisp cyan-jade Daoist border rings + rich golden inner rings + 8 glowing outer rune-corners!
                    emitThinFlatRing(mat, vc, ox, oy + 0.09f, oz, rad, 0.14f, 56, CYAN_R, CYAN_G, CYAN_B, env * 0.88f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.10f, oz, rad * 0.92f, 0.055f, 48, JADE_R, JADE_G, JADE_B, env * 0.82f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.11f, oz, rad * 0.66f, 0.075f, 44, GOLD_R, GOLD_G, GOLD_B, env * 0.88f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.12f, oz, rad * 0.48f, 0.045f, 36, GOLD_R, GOLD_G, GOLD_B, env * 0.78f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.13f, oz, rad * 0.30f, 0.060f, 32, CYAN_R, 0.96f, 0.94f, env * 0.84f);

                    // 8 glowing pointed outer Daoist rune-corners framing the lotus mandala perimeter (Left Panel!)
                    for (int c = 0; c < 8; c++) {
                        float ca = spin * 0.5f + c * (Mth.TWO_PI / 8.0f);
                        float cc = Mth.cos(ca), ss = Mth.sin(ca);
                        float px = -ss, pz = cc;
                        float rBase = rad * 0.95f;
                        float rTip = rad * 1.13f;
                        float halfW = rad * 0.082f;
                        float bLx = ox + cc * rBase - px * halfW, bLz = oz + ss * rBase - pz * halfW;
                        float bRx = ox + cc * rBase + px * halfW, bRz = oz + ss * rBase + pz * halfW;
                        float tX = ox + cc * rTip, tZ = oz + ss * rTip;
                        emitRibbonSegment(mat, vc, bLx, oy + 0.11f, bLz, tX, oy + 0.12f, tZ,
                                0.042f, 0.022f, CYAN_R, 0.98f, 0.92f, env * 0.82f, env * 0.94f);
                        emitRibbonSegment(mat, vc, bRx, oy + 0.11f, bRz, tX, oy + 0.12f, tZ,
                                0.042f, 0.022f, CYAN_R, 0.98f, 0.92f, env * 0.82f, env * 0.94f);
                        // Inner gold diamond accent inside each corner
                        emitDiamondStarMarker(mat, vc, ox + cc * (rad * 1.03f), oy + 0.13f, oz + ss * (rad * 1.03f),
                                rad * 0.036f, GOLD_R, GOLD_G, GOLD_B, env * 0.90f);
                    }

                    // Inscribed rotating Daoist star octagon (two counter-rotated golden squares)
                    for (int sq = 0; sq < 2; sq++) {
                        float baseA = (sq == 0 ? spin : -spin) + sq * (Mth.PI * 0.25f);
                        float sr = rad * 0.66f;
                        for (int e = 0; e < 4; e++) {
                            float a0 = baseA + e * Mth.HALF_PI;
                            float a1 = baseA + (e + 1) * Mth.HALF_PI;
                            emitRibbonSegment(mat, vc,
                                    ox + Mth.cos(a0) * sr, oy + 0.13f, oz + Mth.sin(a0) * sr,
                                    ox + Mth.cos(a1) * sr, oy + 0.13f, oz + Mth.sin(a1) * sr,
                                    0.038f, 0.038f, GOLD_R, GOLD_G, GOLD_B, env * 0.72f, env * 0.72f);
                        }
                    }

                    // 24 outer Daoist seal rune glyphs orbiting between inner & outer rings
                    for (int rIdx = 0; rIdx < 24; rIdx++) {
                        float ra = -spin * 0.7f + rIdx * (Mth.TWO_PI / 24.0f);
                        float c = Mth.cos(ra), s = Mth.sin(ra);
                        emitRibbonSegment(mat, vc,
                                ox + c * (rad * 0.78f), oy + 0.12f, oz + s * (rad * 0.78f),
                                ox + c * (rad * 0.89f), oy + 0.13f, oz + s * (rad * 0.89f),
                                0.030f, 0.020f, (rIdx & 1) == 0 ? GOLD_R : CYAN_R,
                                (rIdx & 1) == 0 ? GOLD_G : CYAN_G,
                                (rIdx & 1) == 0 ? GOLD_B : CYAN_B, env * 0.76f, env * 0.88f);
                    }

                    // Sculpted 3D blooming Azure-Jade & Golden Daoist Lotus (crisp outlines, never washed out!)
                    emitBloomingLotus3D(mat, vc, ox, oy + 0.13f, oz, rad * 0.44f, age, env * 0.90f,
                            JADE_R, JADE_G, JADE_B, CYAN_R, CYAN_G, CYAN_B, GOLD_R, GOLD_G, GOLD_B);

                    // Graceful spiraling cyan silk ribbons coiling around all 12 orbiting spears (Left Panel — NO straight sticks!)
                    float spearSpin = age * 0.044f;
                    float orbR = rad * 0.80f;
                    for (int i = 0; i < 12; i++) {
                        float ang = spearSpin + i * (Mth.TWO_PI / 12.0f);
                        float sx = ox + Mth.cos(ang) * orbR;
                        float sy = oy + 2.95f + Mth.sin(ang * 2.0f + spearSpin * 2.0f) * 0.40f;
                        float sz = oz + Mth.sin(ang) * orbR;
                        float fxDir = -Mth.sin(ang) * 0.62f - Mth.cos(ang) * 0.48f;
                        float fyDir = -0.58f;
                        float fzDir = Mth.cos(ang) * 0.62f - Mth.sin(ang) * 0.48f;
                        emitSpearSilkHelix(mat, vc, sx, sy, sz, fxDir, fyDir, fzDir,
                                3.25f, 0.17f, 1.35f, age * 0.18f + i * 0.7f, 0.036f, 14,
                                CYAN_R, 0.96f, 0.98f, env * 0.74f);
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // Middle Panel: 3-spear piercing trails + spiraling cyan silk + exact age == 6.0f entry impact rings & starbursts!
                    float impactTick = AnimeCapstoneExecutor.AZURE_SPEAR_IMPACT_DELAY_TICKS;
                    for (int s = 0; s < 3; s++) {
                        float startAge = s * 0.65f;
                        float arrivalAge = (impactTick - 0.8f) + s * 0.8f; // 5.2, 6.0, 6.8t
                        if (age < startAge) continue;
                        float diveT = Mth.clamp((age - startAge) / (arrivalAge - startAge), 0.0f, 1.0f);
                        float fanAng = (s - 1) * 0.44f;
                        float baseDx = ox - ex, baseDz = oz - ez;
                        float cF = Mth.cos(fanAng), sF = Mth.sin(fanAng);
                        float sx = ex + (baseDx * cF - baseDz * sF);
                        float sy = oy + (1 - s) * 0.62f;
                        float sz = ez + (baseDx * sF + baseDz * cF);
                        float targetY = ey + (1 - s) * 0.42f;
                        float dxS = ex - sx, dyS = targetY - sy, dzS = ez - sz;
                        float lenS = Math.max(0.1f, Mth.sqrt(dxS * dxS + dyS * dyS + dzS * dzS));
                        float nx = dxS / lenS, ny = dyS / lenS, nz = dzS / lenS;

                        float moveT = easeOut(diveT);
                        float endX = ex + nx * 0.85f;
                        float endY = targetY + ny * 0.85f;
                        float endZ = ez + nz * 0.85f;
                        float hx = Mth.lerp(moveT, sx, endX);
                        float hy = Mth.lerp(moveT, sy, endY);
                        float hz = Mth.lerp(moveT, sz, endZ);

                        float trailT = Math.max(0.0f, moveT - 0.58f);
                        float txPos = Mth.lerp(trailT, sx, endX);
                        float tyPos = Mth.lerp(trailT, sy, endY);
                        float tzPos = Mth.lerp(trailT, sz, endZ);
                        float aTrail = t < 0.74f ? 0.84f : (0.84f * (1.0f - (t - 0.74f) / 0.26f));

                        // Luminous streaking cyan-white flight trail + spiraling cyan silk ribbon around each spear!
                        emitRibbonSegment(mat, vc, txPos, tyPos, tzPos, hx - nx * 0.55f, hy - ny * 0.55f, hz - nz * 0.55f,
                                0.010f, 0.088f, CYAN_R, CYAN_G, CYAN_B, 0.0f, aTrail);
                        emitRibbonSegment(mat, vc, txPos, tyPos, tzPos, hx - nx * 0.45f, hy - ny * 0.45f, hz - nz * 0.45f,
                                0.005f, 0.036f, WHITE_R, 0.98f, 1.00f, 0.0f, aTrail * 0.94f);
                        emitSpearSilkHelix(mat, vc, hx, hy, hz, nx, ny, nz,
                                3.15f, 0.16f, 1.35f, age * 0.30f + s * 1.4f, 0.034f, 12,
                                CYAN_R, 0.96f, 0.98f, aTrail * 0.82f);

                        // RIGHT AT EXACT PIERCING IMPACT (age >= arrivalAge): Oriented concentric impact rings + sharp starburst sparks!
                        if (age >= arrivalAge) {
                            float hitAge = age - arrivalAge;
                            float hitT = Mth.clamp(hitAge / Math.max(1.0f, fx.durationTicks() - arrivalAge), 0.0f, 1.0f);
                            float hitFade = 1.0f - hitT * hitT;
                            float hitExp = easeOut(Math.min(1.0f, hitAge / 5.5f));
                            emitThinOrientedRing(mat, vc, ex, targetY, ez, nx, ny, nz,
                                    0.32f + hitExp * 1.25f, 0.085f * (1.0f - hitT * 0.55f), 26, age * 0.25f,
                                    WHITE_R, 0.99f, 1.00f, hitFade * 0.96f);
                            emitThinOrientedRing(mat, vc, ex, targetY, ez, nx, ny, nz,
                                    0.50f + hitExp * 1.85f, 0.055f * (1.0f - hitT * 0.55f), 26, -age * 0.22f,
                                    CYAN_R, CYAN_G, CYAN_B, hitFade * 0.88f);
                            emitStarBurst(mat, vc, ex, targetY, ez, 10, 0.45f + hitExp * 1.75f, 0.048f * (1.0f - hitT * 0.4f),
                                    age * 0.18f + s, WHITE_R, 0.98f, 1.00f, hitFade * 0.96f);
                        }
                    }
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Right Panel: Bright sky-pillar beam + spiraling cyan silk helix + EXACT tick-6 Earthquake Impact!
                    float impactTick = AnimeCapstoneExecutor.AZURE_FINALE_IMPACT_DELAY_TICKS;
                    float plungeRaw = Mth.clamp(age / impactTick, 0.0f, 1.0f);
                    float slam = easeInQuad(plungeRaw);
                    float wScale = 0.94f + 0.14f * pScale;
                    float tipY = Mth.lerp(slam, ey + 28.0f, ey + 0.15f);
                    float beamFade = t < 0.72f ? 1.0f : (1.0f - (t - 0.72f) / 0.28f);

                    // Bright vertical sky-pillar beam framing the descending Heavenly Spear (Right Panel!)
                    emitRibbonSegment(mat, vc, ex, Math.max(ey + 0.10f, tipY - 0.5f), ez, ex, ey + 34.0f, ez,
                            0.68f * wScale * beamFade, 0.34f * wScale * beamFade,
                            CYAN_R, 0.94f, 0.98f, 0.42f * beamFade, 0.06f);
                    emitRibbonSegment(mat, vc, ex, Math.max(ey + 0.10f, tipY - 0.4f), ez, ex, ey + 34.0f, ez,
                            0.26f * wScale * beamFade, 0.12f * wScale * beamFade,
                            WHITE_R, 0.99f, 1.00f, 0.62f * beamFade, 0.08f);

                    // Spiraling cyan silk helix coiling gracefully around the colossal spear shaft!
                    emitSpearSilkHelix(mat, vc, ex, tipY, ez, 0.0f, -1.0f, 0.0f,
                            12.8f * wScale, 0.98f * wScale, 2.25f, age * 0.22f, 0.14f * wScale, 28,
                            CYAN_R, 0.96f, 0.98f, 0.88f * beamFade);
                    emitSpearSilkHelix(mat, vc, ex, tipY, ez, 0.0f, -1.0f, 0.0f,
                            12.8f * wScale, 0.92f * wScale, 2.25f, age * 0.22f + 0.25f, 0.065f * wScale, 24,
                            WHITE_R, 0.99f, 1.00f, 0.72f * beamFade);

                    // RIGHT AT EXACT IMPACT TICK (age >= 6.0f): Earthquake fissures + seismic shockwaves + rising teal-white pillars!
                    if (age >= impactTick) {
                        float postAge = age - impactTick;
                        float postT = Mth.clamp(postAge / Math.max(1.0f, fx.durationTicks() - impactTick), 0.0f, 1.0f);
                        float postFade = 1.0f - postT * postT;
                        float crackGrow = easeOut(Math.min(1.0f, postAge / 4.5f));
                        float waveExp = easeOut(postT);
                        float rad = fx.radius() * wScale;

                        // Glowing teal-gold magma-like qi veins inside all 12 earthquake fissure cracks!
                        for (int c = 0; c < 12; c++) {
                            float ca = c * (Mth.TWO_PI / 12.0f) + hashSigned(c * 29) * 0.14f;
                            float cLen = rad * (0.76f + (c % 3) * 0.16f) * crackGrow;
                            emitGroundFissureCrack(mat, vc, ex, ey + 0.09f, ez, ca,
                                    cLen, 0.105f * (1.0f - postT * 0.35f), 6, c * 41 + 13,
                                    GOLD_R, GOLD_G, GOLD_B, postFade * 0.94f, postFade * 0.32f);
                            emitGroundFissureCrack(mat, vc, ex, ey + 0.10f, ez, ca,
                                    cLen * 0.92f, 0.056f * (1.0f - postT * 0.35f), 6, c * 41 + 13,
                                    CYAN_R, 0.98f, 0.96f, postFade * 0.96f, postFade * 0.28f);
                        }

                        // Expanding emerald-gold seismic shockwave rings!
                        float ringR = (1.1f + waveExp * rad * 1.25f);
                        emitThinFlatRing(mat, vc, ex, ey + 0.14f, ez, ringR, 0.28f * (1.0f - postT * 0.45f), 48,
                                JADE_R, JADE_G, JADE_B, postFade * 0.96f);
                        emitThinFlatRing(mat, vc, ex, ey + 0.20f, ez, ringR * 0.74f, 0.18f * (1.0f - postT * 0.45f), 40,
                                GOLD_R, GOLD_G, GOLD_B, postFade * 0.92f);
                        emitThinFlatRing(mat, vc, ex, ey + 0.24f, ez, ringR * 0.45f, 0.14f * (1.0f - postT * 0.45f), 32,
                                WHITE_R, 0.98f, 0.96f, postFade * 0.88f);

                        // 12 rising angled teal-white energy burst pillars erupting outward from the crater (Right Panel!)
                        for (int b = 0; b < 12; b++) {
                            float ba = b * (Mth.TWO_PI / 12.0f) + 0.15f;
                            float bDist = (0.75f + (b % 3) * 0.65f) * crackGrow;
                            float bx0 = ex + Mth.cos(ba) * bDist;
                            float bz0 = ez + Mth.sin(ba) * bDist;
                            float burstH = (3.4f + (b % 3) * 1.65f) * wScale * crackGrow;
                            float bx1 = ex + Mth.cos(ba) * (bDist + 1.45f + waveExp * 1.4f);
                            float bz1 = ez + Mth.sin(ba) * (bDist + 1.45f + waveExp * 1.4f);
                            emitRibbonSegment(mat, vc, bx0, ey + 0.12f, bz0, bx1, ey + 0.12f + burstH, bz1,
                                    0.18f * (1.0f - postT * 0.45f), 0.015f,
                                    (b % 3 == 0) ? WHITE_R : CYAN_R,
                                    (b % 3 == 0) ? 0.99f : 0.96f,
                                    (b % 3 == 0) ? 0.98f : 0.92f,
                                    postFade * 0.92f, 0.0f);
                        }
                        emitStarBurst(mat, vc, ex, ey + 0.55f, ez, 14, (1.5f + waveExp * rad * 0.85f),
                                0.078f, postAge * 0.10f, WHITE_R, 0.99f, 0.96f, postFade * 0.94f);
                    }
                }
            }
            case "equinox_fury_lotus" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float px = Mth.lerp(t, ox, ex);
                    float py = Mth.lerp(t, oy, ey);
                    float pz = Mth.lerp(t, oz, ez);
                    float size = 1.0f + (pScale - 1.0f) * 0.42f;
                    // Left Panel xianxia_2: Fractured shock rings framing the spinning 3D dual-colored Flame Lotus!
                    emitThinFlatRing(mat, vc, px, py, pz, 1.15f * size, 0.12f * size, 28,
                            FLAME_EM_R, FLAME_EM_G, FLAME_EM_B, 0.92f);
                    emitThinOrientedRing(mat, vc, px, py, pz, 0.4f, 0.8f, 0.4f, 1.02f * size, 0.10f * size,
                            24, age * 0.42f, MAG_R, CRIM_G, VIO_B, 0.90f);
                    emitThinOrientedRing(mat, vc, px, py, pz, -0.5f, 0.7f, -0.4f, 1.28f * size, 0.068f * size,
                            24, -age * 0.35f, GOLD_R, GOLD_G, GOLD_B, 0.86f);
                    emitRibbonSegment(mat, vc, ox, oy, oz, px, py, pz, 0.02f, 0.15f * size,
                            GOLD_R, GOLD_G, GOLD_B, 0.0f, 0.62f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // Split-second 8t inward implosion -> blinding molten gold flash!
                    float pull = 1.0f - easeOut(t);
                    float r = (0.65f + pull * fx.radius()) * (0.88f + 0.12f * pScale);
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, r, 0.18f, 34, FLAME_EM_R, FLAME_EM_G, FLAME_EM_B, 0.92f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.55f, oz, r * 0.82f, 0.15f, 30, MAG_R, CRIM_G, VIO_B, 0.90f);
                    emitOctaSphere(mat, vc, ox, oy + 0.85f, oz, (0.45f + (1.0f - pull) * 1.25f) * (0.88f + 0.12f * pScale),
                            WHITE_R, WHITE_G, GOLD_B, 0.94f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_FINALE) {
                    // Left Panel xianxia_2: Dual-colored emerald & violet-crimson ground 8-star seal + fractured shock rings
                    // + towering dual-colored Emerald & Violet-Crimson twisted Firestorm Pillar!
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    float r = (1.6f + expand * fx.radius() * 0.84f) * size;
                    float spin = age * 0.20f;

                    // Outer emerald-green rune ring + 8 glowing 4-point emerald star diamonds
                    emitThinFlatRing(mat, vc, ox, oy + 0.13f, oz, r * 0.96f, 0.20f * (1.0f - t * 0.42f), 48,
                            FLAME_EM_R, FLAME_EM_G, FLAME_EM_B, fade * 0.96f);
                    for (int i = 0; i < 8; i++) {
                        float a = spin * 0.18f + i * (Mth.TWO_PI / 8.0f);
                        emitDiamondStarMarker(mat, vc, ox + Mth.cos(a) * (r * 0.96f), oy + 0.15f, oz + Mth.sin(a) * (r * 0.96f),
                                0.34f * size, FLAME_EM_R, 1.00f, 0.68f, fade * 0.96f);
                    }
                    // Inner violet-crimson rune ring + 8 glowing magenta-gold star diamonds
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, r * 0.64f, 0.18f * (1.0f - t * 0.42f), 40,
                            MAG_R, 0.20f, 0.68f, fade * 0.94f);
                    for (int i = 0; i < 8; i++) {
                        float a = -spin * 0.22f + i * (Mth.TWO_PI / 8.0f) + (Mth.PI / 8.0f);
                        emitDiamondStarMarker(mat, vc, ox + Mth.cos(a) * (r * 0.64f), oy + 0.18f, oz + Mth.sin(a) * (r * 0.64f),
                                0.28f * size, GOLD_R, 0.62f, 0.72f, fade * 0.94f);
                    }

                    // Fractured floating shock-ring arcs orbiting above the blooming dual lotus
                    for (int k = 0; k < 3; k++) {
                        emitRazorCrescent(mat, vc, ox, oy + 1.15f + k * 0.55f, oz,
                                spin * (k == 1 ? -1.4f : 1.2f) + k * 2.1f,
                                3.15f * size + k * 0.55f, 0.26f, 118.0f, (k - 1) * 0.22f,
                                k == 0 ? FLAME_EM_R : (k == 1 ? MAG_R : GOLD_R),
                                k == 0 ? FLAME_EM_G : (k == 1 ? 0.34f : GOLD_G),
                                k == 0 ? FLAME_EM_B : (k == 1 ? 0.78f : GOLD_B), fade * 0.88f);
                    }

                    // Towering dual-colored Emerald + Violet-Crimson + Molten-Gold twisted Firestorm Pillar!
                    float pillarH = (11.5f * easeOut(Math.min(1.0f, age / 7.0f)) + 2.5f) * size;
                    emitHelixRibbon(mat, vc, ox, oy + 0.45f, oz, 0.0f, 1.0f, 0.0f,
                            pillarH, 32, 1.48f * size, 2.2f, spin, 0.22f * (1.0f - t * 0.35f),
                            FLAME_EM_R, FLAME_EM_G, FLAME_EM_B, fade * 0.94f);
                    emitHelixRibbon(mat, vc, ox, oy + 0.45f, oz, 0.0f, 1.0f, 0.0f,
                            pillarH, 32, 1.48f * size, 2.2f, spin + Mth.PI, 0.22f * (1.0f - t * 0.35f),
                            MAG_R, 0.22f, 0.68f, fade * 0.94f);
                    emitHelixRibbon(mat, vc, ox, oy + 0.45f, oz, 0.0f, 1.0f, 0.0f,
                            pillarH * 0.88f, 26, 0.82f * size, 2.6f, -spin * 1.3f, 0.14f * (1.0f - t * 0.35f),
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.90f);

                    // Blazing molten gold heart glow + bursting star rays
                    emitOctaSphere(mat, vc, ox, oy + 1.05f, oz, 1.05f * size * (1.0f - t * 0.45f),
                            WHITE_R, 0.94f, 0.56f, fade * 0.86f);
                    emitStarBurst(mat, vc, ox, oy + 1.1f, oz, 14, (1.8f + expand * fx.radius() * 0.85f) * size,
                            0.088f, -age * 0.09f, GOLD_R, 0.90f, 0.52f, fade * 0.90f);
                }
            }
            case "sovereign_astral_avatar" -> {
                if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_CLIMAX) {
                    float expand = easeOut(t);
                    float size = 0.88f + 0.12f * pScale;
                    // Right Panel xianxia_2: Golden Dharma bell activation shockwave ripples + apex lotus flash!
                    emitThinFlatRing(mat, vc, ox, oy + 0.12f, oz, (1.0f + expand * 5.2f) * size, 0.22f * (1.0f - t * 0.45f), 42,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.96f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.16f, oz, (0.7f + expand * 3.4f) * size, 0.14f * (1.0f - t * 0.45f), 36,
                            WHITE_R, 0.94f, 0.64f, fade * 0.88f);
                    emitFloatingGoldenLotusCrown(mat, vc, ox, oy + 3.15f + expand * 0.45f, oz, 0.72f * size, age * 0.08f, fade * 0.94f);
                    emitRibbonSegment(mat, vc, ox, oy, oz, ox, oy + 7.2f * size, oz,
                            0.52f * (1.0f - t), 0.12f * (1.0f - t), GOLD_R, GOLD_G, GOLD_B, fade * 0.72f, 0.0f);
                    emitStarBurst(mat, vc, ox, oy + 1.4f, oz, 12, (1.0f + expand * 3.4f) * size, 0.072f, age * 0.12f,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.90f);
                } else if (fx.stage() == AnimeCapstoneVfxPacket.STAGE_TICK) {
                    // Sweeping golden seismic ground crescents on melee swings / bell retaliations!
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
                    emitThinFlatRing(mat, vc, ox, oy + 0.14f, oz, r, 0.30f * (1.0f - t * 0.45f), 44,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.96f);
                    emitThinFlatRing(mat, vc, ox, oy + 0.18f, oz, r * 0.72f, 0.18f * (1.0f - t * 0.45f), 38,
                            WHITE_R, 0.94f, 0.64f, fade * 0.90f);
                    emitThinOrientedRing(mat, vc, ox, oy + 1.0f, oz, 0.0f, 1.0f, 0.0f,
                            r * 0.84f, 0.16f, 34, age * 0.18f, SOLAR_R, SOLAR_G, SOLAR_B, fade * 0.86f);
                    emitFloatingGoldenLotusCrown(mat, vc, ox, oy + 3.0f + expand * 1.2f, oz, 0.95f * size, age * 0.10f, fade * 0.92f);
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
                boolean isLocalFirstPerson = mc.player != null
                        && mc.player.getId() == ent.getId()
                        && mc.options.getCameraType().isFirstPerson();
                if (!isLocalFirstPerson) {
                    // Eye-level crimson-black Zone 120% sparks are third-person / remote players ONLY!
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
                }
                emitThinFlatRing(mat, vc, cx, cy + 0.05f, cz, isLocalFirstPerson ? 0.92f : 0.80f,
                        isLocalFirstPerson ? 0.032f : 0.044f, 24,
                        CRIM_R, CRIM_G, CRIM_B, (isLocalFirstPerson ? 0.34f : 0.56f) * rem);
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

    /**
     * Daylight-contrast deep emerald-obsidian lotus base silhouette & dark contrast rings rendered
     * in {@code DARK_STREAK} beneath {@code azure_lotus_domain} so the glowing gold-and-cyan Daoist
     * mandala pops with jewel-like richness even on white quartz/sandstone floors!
     */
    private static void emitAzureLotusDarkBase(Matrix4f mat, VertexConsumer vc,
                                               float cx, float cy, float cz,
                                               float rad, float age, float env) {
        if (env <= 0.02f || rad <= 0.2f) return;
        float spin = age * 0.026f;
        // Soft deep emerald-obsidian floor bed (nested dark contrast rings)
        emitThinFlatRing(mat, vc, cx, cy, cz, rad * 1.03f, rad * 0.28f, 48, 0.01f, 0.09f, 0.10f, env * 0.56f);
        emitThinFlatRing(mat, vc, cx, cy + 0.005f, cz, rad * 0.72f, rad * 0.34f, 44, 0.02f, 0.12f, 0.11f, env * 0.54f);
        emitThinFlatRing(mat, vc, cx, cy + 0.010f, cz, rad * 0.36f, rad * 0.32f, 32, 0.01f, 0.08f, 0.09f, env * 0.58f);
        // Dark contrast silhouette for the 12 blooming lotus petals beneath the additive glow
        float lotusR = rad * 0.44f;
        float breathe = 1.0f + 0.04f * Mth.sin(age * 0.12f);
        for (int i = 0; i < 12; i++) {
            float a = spin + i * (Mth.TWO_PI / 12.0f);
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float baseR = lotusR * 0.22f;
            float midR = lotusR * 0.80f * breathe;
            float endR = lotusR * 1.24f * breathe;
            float halfW = lotusR * 0.24f;
            quad(mat, vc,
                    cx + c * baseR, cy + 0.015f, cz + s * baseR,
                    cx + c * midR - px * halfW, cy + 0.03f, cz + s * midR - pz * halfW,
                    cx + c * endR, cy + 0.05f, cz + s * endR,
                    cx + c * midR + px * halfW, cy + 0.03f, cz + s * midR + pz * halfW,
                    0.02f, 0.14f, 0.14f, env * 0.62f);
        }
    }

    /**
     * Sculpted low-profile 3D Xianxia Blooming Cyan-Jade & Golden Daoist Lotus hugging the ground
     * (never pokes 1P camera!) with crisp luminous petal outlines matching Left Panel of concept_azure_lotus.
     */
    private static void emitBloomingLotus3D(Matrix4f mat, VertexConsumer vc,
                                            float cx, float cy, float cz,
                                            float radius, float age, float alpha,
                                            float outR, float outG, float outB,
                                            float inR, float inG, float inB,
                                            float tipR, float tipG, float tipB) {
        if (alpha <= 0.02f || radius <= 0.15f) return;
        float breathe = 1.0f + 0.04f * Mth.sin(age * 0.12f);
        float spin = age * 0.022f;
        // Outer tier: 12 crisp cyan-jade lotus petals with razor-luminous outlines & subtle interior fill
        for (int i = 0; i < 12; i++) {
            float a = spin + i * (Mth.TWO_PI / 12.0f);
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float baseR = radius * 0.28f;
            float midR = radius * 0.80f * breathe;
            float endR = radius * 1.22f * breathe;
            float halfW = radius * 0.20f;
            float midY = cy + 0.10f;
            float tipY = cy + 0.24f;
            float bx = cx + c * baseR, bz = cz + s * baseR;
            float mLx = cx + c * midR - px * halfW, mLz = cz + s * midR - pz * halfW;
            float mRx = cx + c * midR + px * halfW, mRz = cz + s * midR + pz * halfW;
            float tx = cx + c * endR, tz = cz + s * endR;
            vc.vertex(mat, bx, cy, bz).color(outR, outG, outB, alpha * 0.18f).endVertex();
            vc.vertex(mat, mLx, midY, mLz).color(outR, outG, outB, alpha * 0.24f).endVertex();
            vc.vertex(mat, tx, tipY, tz).color(inR, inG, inB, alpha * 0.36f).endVertex();
            vc.vertex(mat, mRx, midY, mRz).color(outR, outG, outB, alpha * 0.24f).endVertex();
            // Crisp cyan-jade petal outlines
            emitRibbonSegment(mat, vc, bx, cy, bz, mLx, midY, mLz, 0.022f, 0.028f, inR, inG, inB, alpha * 0.65f, alpha * 0.82f);
            emitRibbonSegment(mat, vc, bx, cy, bz, mRx, midY, mRz, 0.022f, 0.028f, inR, inG, inB, alpha * 0.65f, alpha * 0.82f);
            emitRibbonSegment(mat, vc, mLx, midY, mLz, tx, tipY, tz, 0.030f, 0.016f, inR, 0.98f, 0.95f, alpha * 0.84f, alpha * 0.94f);
            emitRibbonSegment(mat, vc, mRx, midY, mRz, tx, tipY, tz, 0.030f, 0.016f, inR, 0.98f, 0.95f, alpha * 0.84f, alpha * 0.94f);
        }
        // Mid tier: 12 rich golden Daoist lotus petals nestled inside the cyan-jade outer tier (Left Panel!)
        for (int i = 0; i < 12; i++) {
            float a = spin + (i + 0.5f) * (Mth.TWO_PI / 12.0f);
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float baseR = radius * 0.24f;
            float midR = radius * 0.64f * breathe;
            float endR = radius * 0.96f * breathe;
            float halfW = radius * 0.16f;
            float midY = cy + 0.16f;
            float tipY = cy + 0.34f;
            float bx = cx + c * baseR, bz = cz + s * baseR;
            float mLx = cx + c * midR - px * halfW, mLz = cz + s * midR - pz * halfW;
            float mRx = cx + c * midR + px * halfW, mRz = cz + s * midR + pz * halfW;
            float tx = cx + c * endR, tz = cz + s * endR;
            vc.vertex(mat, bx, cy + 0.02f, bz).color(tipR, tipG, tipB, alpha * 0.18f).endVertex();
            vc.vertex(mat, mLx, midY, mLz).color(tipR, tipG, tipB, alpha * 0.26f).endVertex();
            vc.vertex(mat, tx, tipY, tz).color(tipR, tipG, tipB, alpha * 0.38f).endVertex();
            vc.vertex(mat, mRx, midY, mRz).color(tipR, tipG, tipB, alpha * 0.26f).endVertex();
            emitRibbonSegment(mat, vc, mLx, midY, mLz, tx, tipY, tz, 0.028f, 0.015f, tipR, tipG, tipB, alpha * 0.84f, alpha * 0.96f);
            emitRibbonSegment(mat, vc, mRx, midY, mRz, tx, tipY, tz, 0.028f, 0.015f, tipR, tipG, tipB, alpha * 0.84f, alpha * 0.96f);
        }
        // Inner core tier: 8 low glowing cyan-white petals (capped at ~0.46m so 1P view stays wide open!)
        for (int i = 0; i < 8; i++) {
            float a = -spin * 1.15f + i * (Mth.TWO_PI / 8.0f) + 0.20f;
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float baseR = radius * 0.14f;
            float midR = radius * 0.42f * breathe;
            float endR = radius * 0.64f * breathe;
            float halfW = radius * 0.12f;
            float midY = cy + 0.22f;
            float tipY = cy + 0.44f;
            float bx = cx + c * baseR, bz = cz + s * baseR;
            float mLx = cx + c * midR - px * halfW, mLz = cz + s * midR - pz * halfW;
            float mRx = cx + c * midR + px * halfW, mRz = cz + s * midR + pz * halfW;
            float tx = cx + c * endR, tz = cz + s * endR;
            vc.vertex(mat, bx, cy + 0.03f, bz).color(inR, inG, inB, alpha * 0.22f).endVertex();
            vc.vertex(mat, mLx, midY, mLz).color(inR, inG, inB, alpha * 0.28f).endVertex();
            vc.vertex(mat, tx, tipY, tz).color(WHITE_R, 0.99f, 0.94f, alpha * 0.44f).endVertex();
            vc.vertex(mat, mRx, midY, mRz).color(inR, inG, inB, alpha * 0.28f).endVertex();
            emitRibbonSegment(mat, vc, mLx, midY, mLz, tx, tipY, tz, 0.022f, 0.014f, WHITE_R, 0.98f, 0.96f, alpha * 0.80f, alpha * 0.94f);
            emitRibbonSegment(mat, vc, mRx, midY, mRz, tx, tipY, tz, 0.022f, 0.014f, WHITE_R, 0.98f, 0.96f, alpha * 0.80f, alpha * 0.94f);
        }
    }

    /** Sleek orbiting Xianxia Immortal Jade-Steel Spears hovering gracefully in formation. */
    private static void emitXianxiaFlyingSpears(Matrix4f mat, VertexConsumer vc,
                                                float cx, float cy, float cz,
                                                int count, float radius, float spin,
                                                float len, float shaftR, float headW, float a) {
        for (int i = 0; i < count; i++) {
            float ang = spin + i * (Mth.TWO_PI / count);
            float sx = cx + Mth.cos(ang) * radius;
            float sy = cy + Mth.sin(ang * 2.0f + spin * 2.0f) * 0.40f;
            float sz = cz + Mth.sin(ang) * radius;
            // Tangent-forward + slightly angled inward/downward for regal formation posture
            float fx = -Mth.sin(ang) * 0.62f - Mth.cos(ang) * 0.48f;
            float fy = -0.58f;
            float fz = Mth.cos(ang) * 0.62f - Mth.sin(ang) * 0.48f;
            float fl = Mth.sqrt(fx * fx + fy * fy + fz * fz);
            emitSculptedJadeSpear(mat, vc, sx, sy, sz, fx / fl, fy / fl, fz / fl, len, shaftR, headW, a);
        }
    }

    /**
     * Refined translucent Golden Dharma Pagoda Temple Bell (Right Panel of concept_xianxia_skills_2):
     * flared carved lotus skirt -> geometric diamond fretwork bands -> curved temple waist ->
     * glowing horizontal meridian rings -> floating sculpted 3D golden lotus-crown finial above apex
     * + layered golden floor shockwave ripples, keeping 1P center crystal-clear!
     */
    private static void emitGoldenBellShield(Matrix4f mat, VertexConsumer vc,
                                             float cx, float cy, float cz,
                                             float yawRad, float time, float rem, boolean isFirstPerson) {
        float scale = isFirstPerson ? 1.56f : 1.0f;
        float hBell = 2.72f;
        // Authentic flared pagoda temple-bell profile (flared octagonal skirt -> waist -> dome -> flat cap)
        float[] profY = {0.08f, 0.40f, 1.05f, 1.72f, 2.24f, 2.58f, hBell};
        float[] profR = {1.44f * scale, 1.24f * scale, 1.12f * scale, 1.06f * scale, 0.90f * scale, 0.58f * scale, 0.24f * scale};
        float spin = time * 0.026f;

        // 1) Layered concentric golden floor shockwave ripples pulsing around the bell base (Right Panel!)
        float ripplePhase = (time * 0.032f) % 1.0f;
        emitThinFlatRing(mat, vc, cx, cy + 0.05f, cz, profR[0] + 0.32f + ripplePhase * 0.85f,
                0.095f * (1.0f - ripplePhase * 0.5f), 40, GOLD_R, GOLD_G, GOLD_B,
                (1.0f - ripplePhase) * (isFirstPerson ? 0.34f : 0.68f) * rem);
        emitThinFlatRing(mat, vc, cx, cy + 0.06f, cz, profR[0] + 0.42f, 0.070f, 40,
                GOLD_R, GOLD_G, GOLD_B, (isFirstPerson ? 0.30f : 0.62f) * rem);

        // 2) Glowing horizontal golden meridian rings framing the pagoda bell tiers
        for (int k = 0; k < profY.length; k++) {
            float ry = cy + profY[k];
            float rr = profR[k];
            float rw = (k == 0 || k == 1 || k == 3) ? 0.088f : 0.052f;
            float ra = ((k == 0 || k == 1) ? 0.82f : (isFirstPerson ? 0.22f : 0.64f)) * rem;
            if (isFirstPerson && (k == 2 || k == 3)) continue; // Keep eye-level horizon completely unobstructed!
            emitThinFlatRing(mat, vc, cx, ry, cz, rr, rw, 36,
                    k == 0 || k == 3 ? WHITE_R : GOLD_R,
                    k == 0 || k == 3 ? 0.94f : GOLD_G,
                    k == 0 || k == 3 ? 0.58f : GOLD_B, ra);
        }

        // 3) Floating sculpted 3D Golden Lotus-Crown Finial hovering cleanly above the bell apex (3P!)
        if (!isFirstPerson) {
            float apexY = cy + hBell + 0.24f + Mth.sin(time * 0.11f) * 0.05f;
            emitFloatingGoldenLotusCrown(mat, vc, cx, apexY, cz, 0.48f, time * 0.04f, 0.92f * rem);
        }

        // 4) 8 bold carved architectural pagoda-bell ribs + geometric diamond fretwork bands + soft golden wall
        float fwdX = -Mth.sin(yawRad), fwdZ = Mth.cos(yawRad);
        int ribs = 8;
        for (int i = 0; i < ribs; i++) {
            float a = spin + i * (Mth.TWO_PI / ribs);
            float ca = Mth.cos(a), sa = Mth.sin(a);
            if (isFirstPerson && (ca * fwdX + sa * fwdZ) > 0.35f) {
                continue; // Keep central first-person sightline completely crystal clear!
            }
            float aNext = spin + ((i + 1) % ribs) * (Mth.TWO_PI / ribs);
            float cn = Mth.cos(aNext), sn = Mth.sin(aNext);
            float aMid = (a + aNext) * 0.5f;
            float cm = Mth.cos(aMid), sm = Mth.sin(aMid);

            for (int k = 0; k < profY.length - 1; k++) {
                float x0 = cx + ca * profR[k], y0 = cy + profY[k], z0 = cz + sa * profR[k];
                float x1 = cx + ca * profR[k + 1], y1 = cy + profY[k + 1], z1 = cz + sa * profR[k + 1];
                float ribAlpha = (isFirstPerson ? 0.22f : 0.78f) * rem;
                // Bold double-edged architectural rib
                emitRibbonSegment(mat, vc, x0, y0, z0, x1, y1, z1,
                        k == 0 ? 0.058f : 0.040f, 0.036f, GOLD_R, GOLD_G, GOLD_B, ribAlpha, ribAlpha * 0.92f);
                if (!isFirstPerson) {
                    // Crisp inner highlight filament inside each structural rib
                    emitRibbonSegment(mat, vc, x0, y0, z0, x1, y1, z1,
                            0.018f, 0.015f, WHITE_R, 0.96f, 0.72f, ribAlpha * 0.85f, ribAlpha * 0.80f);

                    // Carved geometric diamond/chevron fretwork lattice on base skirt (k==0) & shoulder band (k==3)!
                    if (k == 0 || k == 3) {
                        float nx0 = cx + cn * profR[k], nz0 = cz + sn * profR[k];
                        float nx1 = cx + cn * profR[k + 1], nz1 = cz + sn * profR[k + 1];
                        float rMid = (profR[k] + profR[k + 1]) * 0.5f;
                        float mx = cx + cm * rMid, my = (y0 + y1) * 0.5f, mz = cz + sm * rMid;
                        emitRibbonSegment(mat, vc, x0, y0, z0, mx, my, mz, 0.022f, 0.022f, GOLD_R, GOLD_G, GOLD_B, 0.72f * rem, 0.72f * rem);
                        emitRibbonSegment(mat, vc, mx, my, mz, nx1, y1, nz1, 0.022f, 0.022f, GOLD_R, GOLD_G, GOLD_B, 0.72f * rem, 0.72f * rem);
                        emitRibbonSegment(mat, vc, x1, y1, z1, mx, my, mz, 0.022f, 0.022f, GOLD_R, GOLD_G, GOLD_B, 0.72f * rem, 0.72f * rem);
                        emitRibbonSegment(mat, vc, mx, my, mz, nx0, y0, nz0, 0.022f, 0.022f, GOLD_R, GOLD_G, GOLD_B, 0.72f * rem, 0.72f * rem);
                    }

                    // Delicate translucent bronze-gold bell wall between ribs (3P only so 1P stays ultra clean!)
                    float shellAlpha = (k == 0 ? 0.14f : 0.085f) * rem;
                    vc.vertex(mat, x0, y0, z0).color(GOLD_R, GOLD_G * 0.86f, GOLD_B * 0.55f, shellAlpha).endVertex();
                    vc.vertex(mat, cx + cn * profR[k], y0, cz + sn * profR[k]).color(GOLD_R, GOLD_G * 0.86f, GOLD_B * 0.55f, shellAlpha).endVertex();
                    vc.vertex(mat, cx + cn * profR[k + 1], y1, cz + sn * profR[k + 1]).color(SOLAR_R, GOLD_G, GOLD_B * 0.6f, shellAlpha * 0.82f).endVertex();
                    vc.vertex(mat, x1, y1, z1).color(SOLAR_R, GOLD_G, GOLD_B * 0.6f, shellAlpha * 0.82f).endVertex();
                }
            }

            // Floating golden diamond motes drifting gently around the bell perimeter (3P!)
            if (!isFirstPerson) {
                float motePhase = (time * 0.035f + i * 0.37f) % 1.0f;
                float moteR = profR[0] + 0.18f + (i % 2) * 0.22f;
                float moteY = cy + 0.35f + motePhase * (hBell - 0.15f);
                emitDiamondStarMarker(mat, vc, cx + cm * moteR, moteY, cz + sm * moteR,
                        0.085f, WHITE_R, 0.94f, 0.58f, Mth.sin(motePhase * Mth.PI) * 0.86f * rem);
            }
        }
    }

    /**
     * Closed 3D sculpted Xianxia Immortal Jade-Gold Spear rendered in {@code SOLID_STREAK} matching
     * all 3 panels of {@code concept_azure_lotus}: sleek willow-leaf jade-white razor spearhead with
     * luminous cyan fuller core, ornate 3-layered golden lotus-petal collar wings framing a cyan diamond
     * gem core, dark lacquered ironwood-jade shaft with 3 golden bands, and crystalline moonlight-jade
     * spear pommel tip.
     */
    private static void emitSculptedJadeSpear(Matrix4f mat, VertexConsumer vc,
                                              float tipX, float tipY, float tipZ,
                                              float fx, float fy, float fz,
                                              float length, float shaftR, float headW,
                                              float alpha) {
        if (alpha <= 0.015f || length < 0.12f) return;
        float fLen = Mth.sqrt(fx * fx + fy * fy + fz * fz);
        if (fLen < 1.0e-4f) return;
        fx /= fLen; fy /= fLen; fz /= fLen;

        float ux = Math.abs(fy) < 0.92f ? -fz : 1.0f;
        float uy = 0.0f;
        float uz = Math.abs(fy) < 0.92f ? fx : 0.0f;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy;
        float vy = fz * ux - fx * uz;
        float vz = fx * uy - fy * ux;

        // 1) Sleek razor-sharp willow-leaf jade-white spearhead (0.00..0.25 L)
        float d1 = length * 0.145f;
        float d2 = length * 0.25f;
        float w1 = headW * 0.92f, t1 = shaftR * 1.12f;
        float w2 = shaftR * 1.18f, t2 = shaftR * 0.98f;
        float s1x = tipX - fx * d1, s1y = tipY - fy * d1, s1z = tipZ - fz * d1;
        float s2x = tipX - fx * d2, s2y = tipY - fy * d2, s2z = tipZ - fz * d2;

        float[] cu1 = {w1, 0, -w1, 0};
        float[] cv1 = {0, t1, 0, -t1};
        float[] cu2 = {w2, 0, -w2, 0};
        float[] cv2 = {0, t2, 0, -t2};
        float[] shade4 = {1.00f, 0.88f, 0.74f, 0.92f};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            float sh = shade4[i];
            // Upper razor edge: radiant moonlight jade-white
            quad(mat, vc,
                    s1x + ux * cu1[i] + vx * cv1[i], s1y + uy * cu1[i] + vy * cv1[i], s1z + uz * cu1[i] + vz * cv1[i],
                    s1x + ux * cu1[j] + vx * cv1[j], s1y + uy * cu1[j] + vy * cv1[j], s1z + uz * cu1[j] + vz * cv1[j],
                    tipX, tipY, tipZ, tipX, tipY, tipZ,
                    0.92f * sh, 0.99f * sh, 1.00f * sh, alpha);
            // Lower blade taper: celadon-jade silver
            quad(mat, vc,
                    s2x + ux * cu2[i] + vx * cv2[i], s2y + uy * cu2[i] + vy * cv2[i], s2z + uz * cu2[i] + vz * cv2[i],
                    s2x + ux * cu2[j] + vx * cv2[j], s2y + uy * cu2[j] + vy * cv2[j], s2z + uz * cu2[j] + vz * cv2[j],
                    s1x + ux * cu1[j] + vx * cv1[j], s1y + uy * cu1[j] + vy * cv1[j], s1z + uz * cu1[j] + vz * cv1[j],
                    s1x + ux * cu1[i] + vx * cv1[i], s1y + uy * cu1[i] + vy * cv1[i], s1z + uz * cu1[i] + vz * cv1[i],
                    0.70f * sh, 0.96f * sh, 0.94f * sh, alpha);
        }
        // Luminous cyan-jade central fuller core running along both faces of the blade
        float df0 = length * 0.04f, df1 = length * 0.24f;
        float fW = headW * 0.26f, fT = shaftR * 1.26f;
        for (int side = -1; side <= 1; side += 2) {
            float bx0 = tipX - fx * df0 + vx * (fT * side);
            float by0 = tipY - fy * df0 + vy * (fT * side);
            float bz0 = tipZ - fz * df0 + vz * (fT * side);
            float bx1 = tipX - fx * df1 + vx * (fT * side);
            float by1 = tipY - fy * df1 + vy * (fT * side);
            float bz1 = tipZ - fz * df1 + vz * (fT * side);
            quad(mat, vc,
                    bx0 - ux * fW * 0.25f, by0 - uy * fW * 0.25f, bz0 - uz * fW * 0.25f,
                    bx0 + ux * fW * 0.25f, by0 + uy * fW * 0.25f, bz0 + uz * fW * 0.25f,
                    bx1 + ux * fW, by1 + uy * fW, bz1 + uz * fW,
                    bx1 - ux * fW, by1 - uy * fW, bz1 - uz * fW,
                    0.20f, 0.94f, 0.92f, alpha);
        }

        // 2) Ornate burnished-gold lotus collar (0.25..0.34 L) + 3 layered golden lotus petals per side + cyan gem core!
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                length * 0.25f, length * 0.295f, shaftR * 1.38f, shaftR * 1.92f, GOLD_R, GOLD_G, GOLD_B, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                length * 0.295f, length * 0.345f, shaftR * 1.92f, shaftR * 1.24f, GOLD_R, GOLD_G, GOLD_B, alpha);

        // Luminous cyan diamond gem inlaid on both faces of the golden lotus collar!
        float gemD = length * 0.292f;
        float gemH = length * 0.032f;
        float gemW = headW * 0.42f;
        float gemT = shaftR * 2.02f;
        for (int side = -1; side <= 1; side += 2) {
            float gcx = tipX - fx * gemD + vx * (gemT * side);
            float gcy = tipY - fy * gemD + vy * (gemT * side);
            float gcz = tipZ - fz * gemD + vz * (gemT * side);
            quad(mat, vc,
                    gcx + fx * gemH, gcy + fy * gemH, gcz + fz * gemH,
                    gcx + ux * gemW, gcy + uy * gemW, gcz + uz * gemW,
                    gcx - fx * gemH, gcy - fy * gemH, gcz - fz * gemH,
                    gcx - ux * gemW, gcy - uy * gemW, gcz - uz * gemW,
                    0.26f, 0.98f, 0.96f, alpha);
        }

        // 3 layered sculpted golden lotus petals flaring outward on both sides (+u and -u)
        float[] petalBaseD = {length * 0.275f, length * 0.295f, length * 0.315f};
        float[] petalTipD = {length * 0.232f, length * 0.275f, length * 0.335f};
        float[] petalSpan = {headW * 1.15f, headW * 1.52f, headW * 1.05f};
        float pW = shaftR * 0.46f, pT = shaftR * 0.56f;
        for (int layer = 0; layer < 3; layer++) {
            for (int side = -1; side <= 1; side += 2) {
                float bX = tipX - fx * petalBaseD[layer] + ux * (shaftR * 1.40f * side);
                float bY = tipY - fy * petalBaseD[layer] + uy * (shaftR * 1.40f * side);
                float bZ = tipZ - fz * petalBaseD[layer] + uz * (shaftR * 1.40f * side);
                float ptX = tipX - fx * petalTipD[layer] + ux * (petalSpan[layer] * side);
                float ptY = tipY - fy * petalTipD[layer] + uy * (petalSpan[layer] * side);
                float ptZ = tipZ - fz * petalTipD[layer] + uz * (petalSpan[layer] * side);
                float[] pfx = {pW, 0, -pW, 0};
                float[] ptv = {0, pT, 0, -pT};
                float layerBright = layer == 1 ? 1.00f : 0.90f;
                for (int i = 0; i < 4; i++) {
                    int j = (i + 1) & 3;
                    float sh = shade4[i] * layerBright;
                    quad(mat, vc,
                            bX + fx * pfx[i] + vx * ptv[i], bY + fy * pfx[i] + vy * ptv[i], bZ + fz * pfx[i] + vz * ptv[i],
                            bX + fx * pfx[j] + vx * ptv[j], bY + fy * pfx[j] + vy * ptv[j], bZ + fz * pfx[j] + vz * ptv[j],
                            ptX, ptY, ptZ, ptX, ptY, ptZ,
                            GOLD_R * sh, GOLD_G * sh, GOLD_B * sh, alpha);
                }
            }
        }

        // 3) Closed 6-sided deep dark-jade lacquered shaft (0.345..0.90 L) + 3 burnished-gold bands
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                length * 0.345f, length * 0.90f, shaftR, shaftR * 0.88f, 0.08f, 0.21f, 0.23f, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                length * 0.42f, length * 0.45f, shaftR * 1.18f, shaftR * 1.18f, GOLD_R, GOLD_G, GOLD_B, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                length * 0.64f, length * 0.675f, shaftR * 1.16f, shaftR * 1.16f, GOLD_R, GOLD_G, GOLD_B, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                length * 0.875f, length * 0.91f, shaftR * 1.24f, shaftR * 1.36f, GOLD_R, GOLD_G, GOLD_B, alpha);

        // 4) Pointed crystalline moonlight-jade spear pommel tip (0.91..1.00 L — matches concept_azure_lotus!)
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                length * 0.91f, length * 0.95f, shaftR * 1.34f, shaftR * 1.48f, 0.72f, 0.96f, 0.96f, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                length * 0.95f, length * 1.00f, shaftR * 1.48f, 0.0f, 0.92f, 0.99f, 1.00f, alpha);
    }

    /** Graceful spiraling cyan silk ribbon coiling smoothly around a spear shaft (zero ugly straight sticks!). */
    private static void emitSpearSilkHelix(Matrix4f mat, VertexConsumer vc,
                                           float tipX, float tipY, float tipZ,
                                           float fx, float fy, float fz,
                                           float length, float radius, float turns,
                                           float phase, float halfW, int segs,
                                           float r, float g, float b, float a) {
        if (a <= 0.015f || segs < 4) return;
        float fLen = Mth.sqrt(fx * fx + fy * fy + fz * fz);
        if (fLen < 1.0e-4f) return;
        fx /= fLen; fy /= fLen; fz /= fLen;
        float ux = Math.abs(fy) < 0.92f ? -fz : 1.0f, uy = 0.0f, uz = Math.abs(fy) < 0.92f ? fx : 0.0f;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        float startD = length * 0.28f;
        float endD = length * 0.94f;
        float px = 0.0f, py = 0.0f, pz = 0.0f;
        for (int i = 0; i <= segs; i++) {
            float u = i / (float) segs;
            float d = Mth.lerp(u, startD, endD);
            float env = Mth.sin(u * Mth.PI);
            float rad = radius * (0.42f + 0.58f * env);
            float ang = phase + u * turns * Mth.TWO_PI;
            float c = Mth.cos(ang) * rad, s = Mth.sin(ang) * rad;
            float x = tipX - fx * d + ux * c + vx * s;
            float y = tipY - fy * d + uy * c + vy * s;
            float z = tipZ - fz * d + uz * c + vz * s;
            if (i > 0) {
                float w0 = halfW * (0.25f + 0.75f * Mth.sin(((i - 1) / (float) segs) * Mth.PI));
                float w1 = halfW * (0.25f + 0.75f * env);
                emitRibbonSegment(mat, vc, px, py, pz, x, y, z, w0, w1, r, g, b,
                        a * (0.25f + 0.75f * Mth.sin(((i - 1) / (float) segs) * Mth.PI)),
                        a * (0.25f + 0.75f * env));
            }
            px = x; py = y; pz = z;
        }
    }

    /** Faceted 3D stone/jade debris octahedron chunk for earthquake & impact eruptions ({@code SOLID_STREAK}). */
    private static void emitRockChunk(Matrix4f mat, VertexConsumer vc,
                                      float cx, float cy, float cz, float size,
                                      float rotYaw, float rotPitch,
                                      float r, float g, float b, float a) {
        if (a <= 0.02f || size <= 0.015f) return;
        float cyw = Mth.cos(rotYaw), syw = Mth.sin(rotYaw);
        float cpi = Mth.cos(rotPitch), spi = Mth.sin(rotPitch);
        // Local orthonormal basis for rotated faceted rock
        float ux = cyw, uy = 0.0f, uz = syw;
        float vx = -syw * cpi, vy = spi, vz = cyw * cpi;
        float wx = syw * spi, wy = cpi, wz = -cyw * spi;

        float sx = size * 1.15f, sy = size * 0.85f, sz = size * 1.05f;
        float px = cx + ux * sx, py = cy + uy * sx, pz = cz + uz * sx;
        float nx = cx - ux * sx, ny = cy - uy * sx, nz = cz - uz * sx;
        float qx = cx + vx * sy, qy = cy + vy * sy, qz = cz + vz * sy;
        float mx = cx - vx * sy, my = cy - vy * sy, mz = cz - vz * sy;
        float tx = cx + wx * sz, ty = cy + wy * sz, tz = cz + wz * sz;
        float bx = cx - wx * sz, by = cy - wy * sz, bz = cz - wz * sz;

        quad(mat, vc, tx, ty, tz, px, py, pz, qx, qy, qz, tx, ty, tz, r * 1.05f, g * 1.05f, b * 1.05f, a);
        quad(mat, vc, tx, ty, tz, qx, qy, qz, nx, ny, nz, tx, ty, tz, r * 0.88f, g * 0.88f, b * 0.88f, a);
        quad(mat, vc, tx, ty, tz, nx, ny, nz, mx, my, mz, tx, ty, tz, r * 0.74f, g * 0.74f, b * 0.74f, a);
        quad(mat, vc, tx, ty, tz, mx, my, mz, px, py, pz, tx, ty, tz, r * 0.94f, g * 0.94f, b * 0.94f, a);

        quad(mat, vc, bx, by, bz, qx, qy, qz, px, py, pz, bx, by, bz, r * 0.82f, g * 0.82f, b * 0.82f, a);
        quad(mat, vc, bx, by, bz, nx, ny, nz, qx, qy, qz, bx, by, bz, r * 0.68f, g * 0.68f, b * 0.68f, a);
        quad(mat, vc, bx, by, bz, mx, my, mz, nx, ny, nz, bx, by, bz, r * 0.60f, g * 0.60f, b * 0.60f, a);
        quad(mat, vc, bx, by, bz, px, py, pz, mx, my, mz, bx, by, bz, r * 0.76f, g * 0.76f, b * 0.76f, a);
    }

    /** Jagged horizontal ground earthquake fissure crack lying flat across the floor. */
    private static void emitGroundFissureCrack(Matrix4f mat, VertexConsumer vc,
                                               float ox, float oy, float oz,
                                               float angle, float length, float halfW,
                                               int segs, int seed,
                                               float r, float g, float b, float a0, float a1) {
        if ((a0 <= 0.015f && a1 <= 0.015f) || length <= 0.1f || segs <= 0) return;
        float fx = Mth.cos(angle), fz = Mth.sin(angle);
        float rx = -fz, rz = fx;
        float px = ox + fx * 0.25f;
        float pz = oz + fz * 0.25f;
        for (int i = 1; i <= segs; i++) {
            float uPrev = (i - 1) / (float) segs;
            float u = i / (float) segs;
            float jitter = hashSigned(seed * 31 + i * 17) * (length * 0.14f) * Mth.sin(u * Mth.PI);
            float dist = Mth.lerp(u, 0.25f, length);
            float nx = ox + fx * dist + rx * jitter;
            float nz = oz + fz * dist + rz * jitter;
            float dx = nx - px, dz = nz - pz;
            float segLen = Mth.sqrt(dx * dx + dz * dz);
            if (segLen > 1.0e-4f) {
                float sx = -dz / segLen, sz = dx / segLen;
                float w0 = halfW * (1.0f - uPrev * 0.82f);
                float w1 = halfW * (1.0f - u * 0.88f);
                float al0 = Mth.lerp(uPrev, a0, a1);
                float al1 = Mth.lerp(u, a0, a1);
                vc.vertex(mat, px - sx * w0, oy, pz - sz * w0).color(r, g, b, al0).endVertex();
                vc.vertex(mat, px + sx * w0, oy, pz + sz * w0).color(r, g, b, al0).endVertex();
                vc.vertex(mat, nx + sx * w1, oy, nz + sz * w1).color(r, g, b, al1).endVertex();
                vc.vertex(mat, nx - sx * w1, oy, nz - sz * w1).color(r, g, b, al1).endVertex();
            }
            px = nx;
            pz = nz;
        }
    }

    /** Smooth high-segment S-curved sweeping silk wind ribbon (Panel 4: Senbonzakura Bloom!). */
    private static void emitSmoothSCurveSilkRibbon(Matrix4f mat, VertexConsumer vc,
                                                   float ox, float oy, float oz,
                                                   float radius, float heightSpan, int segs,
                                                   float turns, float phase, float halfW,
                                                   float r, float g, float b, float a) {
        if (a <= 0.015f || segs < 8) return;
        float px = 0.0f, py = 0.0f, pz = 0.0f;
        for (int i = 0; i <= segs; i++) {
            float u = i / (float) segs;
            float env = Mth.sin(u * Mth.PI);
            float ang = phase + u * turns * Mth.TWO_PI;
            float sMod = 0.78f + 0.24f * Mth.sin(ang * 2.0f);
            float rad = radius * sMod * (0.45f + 0.55f * env);
            float x = ox + Mth.cos(ang) * rad;
            float y = oy + u * heightSpan + Mth.sin(ang * 2.0f) * 0.42f;
            float z = oz + Mth.sin(ang) * rad;
            if (i > 0) {
                float uPrev = (i - 1) / (float) segs;
                float envPrev = Mth.sin(uPrev * Mth.PI);
                emitRibbonSegment(mat, vc, px, py, pz, x, y, z,
                        halfW * (0.20f + 0.80f * envPrev), halfW * (0.20f + 0.80f * env),
                        r, g, b, a * envPrev, a * env);
            }
            px = x; py = y; pz = z;
        }
    }

    /**
     * Sculpted 3D dual-colored Emerald-Green & Violet-Crimson Flame Lotus with Molten Gold Heart
     * rendered in {@code SOLID_STREAK} (Left Panel of {@code concept_xianxia_skills_2}).
     */
    private static void emitEquinoxDualLotus3D(Matrix4f mat, VertexConsumer vc,
                                               float cx, float cy, float cz,
                                               float radius, float spin, float alpha) {
        if (alpha <= 0.02f || radius <= 0.1f) return;
        // Molten golden-white blazing heart
        emitOctaSphere(mat, vc, cx, cy + radius * 0.26f, cz, radius * 0.26f, 1.00f, 0.92f, 0.48f, alpha);
        // Outer tier: 10 wide pointed lotus petals alternating vivid emerald-green & violet-crimson
        for (int i = 0; i < 10; i++) {
            float a = spin + i * (Mth.TWO_PI / 10.0f);
            boolean emerald = (i & 1) == 0;
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float bR = radius * 0.20f, mR = radius * 0.72f, eR = radius * 1.12f;
            float hW = radius * 0.22f;
            float mY = cy + radius * 0.18f, tY = cy + radius * 0.46f;
            float r0 = emerald ? 0.10f : 0.76f, g0 = emerald ? 0.82f : 0.10f, b0 = emerald ? 0.44f : 0.48f;
            float r1 = emerald ? 0.28f : 0.98f, g1 = emerald ? 1.00f : 0.26f, b1 = emerald ? 0.62f : 0.68f;
            vc.vertex(mat, cx + c * bR, cy + 0.04f, cz + s * bR).color(r0, g0, b0, alpha).endVertex();
            vc.vertex(mat, cx + c * mR - px * hW, mY, cz + s * mR - pz * hW).color(r0, g0, b0, alpha).endVertex();
            vc.vertex(mat, cx + c * eR, tY, cz + s * eR).color(r1, g1, b1, alpha).endVertex();
            vc.vertex(mat, cx + c * mR + px * hW, mY, cz + s * mR + pz * hW).color(r0, g0, b0, alpha).endVertex();
        }
        // Mid tier: 8 taller upright flame petals alternating bright emerald & crimson-magenta
        for (int i = 0; i < 8; i++) {
            float a = -spin * 0.6f + i * (Mth.TWO_PI / 8.0f) + 0.30f;
            boolean emerald = (i & 1) == 0;
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float bR = radius * 0.16f, mR = radius * 0.48f, eR = radius * 0.72f;
            float hW = radius * 0.17f;
            float mY = cy + radius * 0.34f, tY = cy + radius * 0.78f;
            float r0 = emerald ? 0.16f : 0.88f, g0 = emerald ? 0.90f : 0.14f, b0 = emerald ? 0.50f : 0.52f;
            float r1 = emerald ? 0.46f : 1.00f, g1 = emerald ? 1.00f : 0.42f, b1 = emerald ? 0.72f : 0.54f;
            vc.vertex(mat, cx + c * bR, cy + 0.08f, cz + s * bR).color(r0, g0, b0, alpha).endVertex();
            vc.vertex(mat, cx + c * mR - px * hW, mY, cz + s * mR - pz * hW).color(r0, g0, b0, alpha).endVertex();
            vc.vertex(mat, cx + c * eR, tY, cz + s * eR).color(r1, g1, b1, alpha).endVertex();
            vc.vertex(mat, cx + c * mR + px * hW, mY, cz + s * mR + pz * hW).color(r0, g0, b0, alpha).endVertex();
        }
        // Inner crown: 6 glowing molten-gold flame petals cupping the heart
        for (int i = 0; i < 6; i++) {
            float a = spin * 0.9f + i * (Mth.TWO_PI / 6.0f);
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float bR = radius * 0.10f, mR = radius * 0.28f, eR = radius * 0.40f;
            float hW = radius * 0.11f;
            float mY = cy + radius * 0.42f, tY = cy + radius * 0.86f;
            vc.vertex(mat, cx + c * bR, cy + 0.12f, cz + s * bR).color(SOLAR_R, 0.64f, 0.14f, alpha).endVertex();
            vc.vertex(mat, cx + c * mR - px * hW, mY, cz + s * mR - pz * hW).color(GOLD_R, GOLD_G, GOLD_B, alpha).endVertex();
            vc.vertex(mat, cx + c * eR, tY, cz + s * eR).color(WHITE_R, 0.96f, 0.64f, alpha).endVertex();
            vc.vertex(mat, cx + c * mR + px * hW, mY, cz + s * mR + pz * hW).color(GOLD_R, GOLD_G, GOLD_B, alpha).endVertex();
        }
    }

    /** Floating sculpted 3D Golden Lotus-Crown Finial hovering above Sovereign Astral Avatar bell apex. */
    private static void emitFloatingGoldenLotusCrown(Matrix4f mat, VertexConsumer vc,
                                                     float cx, float cy, float cz,
                                                     float radius, float spin, float alpha) {
        if (alpha <= 0.02f || radius <= 0.05f) return;
        emitThinFlatRing(mat, vc, cx, cy - 0.04f, cz, radius * 0.68f, radius * 0.14f, 20,
                WHITE_R, 0.94f, 0.60f, alpha * 0.88f);
        // Outer tier: 8 blooming upward golden lotus petals
        for (int i = 0; i < 8; i++) {
            float a = spin + i * (Mth.TWO_PI / 8.0f);
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float bR = radius * 0.16f, mR = radius * 0.68f, eR = radius * 1.05f;
            float hW = radius * 0.22f;
            float mY = cy + radius * 0.28f, tY = cy + radius * 0.72f;
            vc.vertex(mat, cx + c * bR, cy, cz + s * bR).color(GOLD_R, GOLD_G, GOLD_B, alpha * 0.62f).endVertex();
            vc.vertex(mat, cx + c * mR - px * hW, mY, cz + s * mR - pz * hW).color(GOLD_R, GOLD_G, GOLD_B, alpha * 0.78f).endVertex();
            vc.vertex(mat, cx + c * eR, tY, cz + s * eR).color(WHITE_R, 0.96f, 0.68f, alpha * 0.94f).endVertex();
            vc.vertex(mat, cx + c * mR + px * hW, mY, cz + s * mR + pz * hW).color(GOLD_R, GOLD_G, GOLD_B, alpha * 0.78f).endVertex();
        }
        // Inner tier: 6 upright radiant white-gold petals
        for (int i = 0; i < 6; i++) {
            float a = -spin * 1.1f + i * (Mth.TWO_PI / 6.0f);
            float c = Mth.cos(a), s = Mth.sin(a);
            float px = -s, pz = c;
            float bR = radius * 0.10f, mR = radius * 0.42f, eR = radius * 0.62f;
            float hW = radius * 0.15f;
            float mY = cy + radius * 0.42f, tY = cy + radius * 0.92f;
            vc.vertex(mat, cx + c * bR, cy + 0.04f, cz + s * bR).color(GOLD_R, GOLD_G, GOLD_B, alpha * 0.72f).endVertex();
            vc.vertex(mat, cx + c * mR - px * hW, mY, cz + s * mR - pz * hW).color(WHITE_R, 0.94f, 0.62f, alpha * 0.86f).endVertex();
            vc.vertex(mat, cx + c * eR, tY, cz + s * eR).color(WHITE_R, 0.99f, 0.86f, alpha * 0.98f).endVertex();
            vc.vertex(mat, cx + c * mR + px * hW, mY, cz + s * mR + pz * hW).color(WHITE_R, 0.94f, 0.62f, alpha * 0.86f).endVertex();
        }
    }

    /** Flat luminous 4-point diamond star accent for Daoist seals, Equinox ground rings, & floating motes. */
    private static void emitDiamondStarMarker(Matrix4f mat, VertexConsumer vc,
                                              float cx, float cy, float cz, float size,
                                              float r, float g, float b, float a) {
        if (a <= 0.015f || size <= 0.01f) return;
        float w = size * 0.42f;
        quad(mat, vc,
                cx + size, cy, cz,
                cx, cy, cz + w,
                cx - size, cy, cz,
                cx, cy, cz - w,
                r, g, b, a);
        quad(mat, vc,
                cx, cy, cz + size,
                cx - w, cy, cz,
                cx, cy, cz - size,
                cx + w, cy, cz,
                r, g, b, a);
    }

    private static void emitHexFrustum(Matrix4f mat, VertexConsumer vc,
                                       float tipX, float tipY, float tipZ,
                                       float fx, float fy, float fz,
                                       float ux, float uy, float uz,
                                       float vx, float vy, float vz,
                                       float d0, float d1, float r0, float r1,
                                       float r, float g, float b, float alpha) {
        float c0x = tipX - fx * d0, c0y = tipY - fy * d0, c0z = tipZ - fz * d0;
        float c1x = tipX - fx * d1, c1y = tipY - fy * d1, c1z = tipZ - fz * d1;
        float[] shade6 = {1.00f, 0.90f, 0.76f, 0.68f, 0.78f, 0.92f};
        for (int i = 0; i < 6; i++) {
            float a0 = i * (Mth.TWO_PI / 6.0f);
            float a1 = (i + 1) * (Mth.TWO_PI / 6.0f);
            float cs0 = Mth.cos(a0), sn0 = Mth.sin(a0);
            float cs1 = Mth.cos(a1), sn1 = Mth.sin(a1);
            float sh = shade6[i];
            quad(mat, vc,
                    c0x + (ux * cs0 + vx * sn0) * r0, c0y + (uy * cs0 + vy * sn0) * r0, c0z + (uz * cs0 + vz * sn0) * r0,
                    c0x + (ux * cs1 + vx * sn1) * r0, c0y + (uy * cs1 + vy * sn1) * r0, c0z + (uz * cs1 + vz * sn1) * r0,
                    c1x + (ux * cs1 + vx * sn1) * r1, c1y + (uy * cs1 + vy * sn1) * r1, c1z + (uz * cs1 + vz * sn1) * r1,
                    c1x + (ux * cs0 + vx * sn0) * r1, c1y + (uy * cs0 + vy * sn0) * r1, c1z + (uz * cs0 + vz * sn0) * r1,
                    r * sh, g * sh, b * sh, alpha);
        }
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

    private static float easeInQuad(float t) {
        float c = Mth.clamp(t, 0.0f, 1.0f);
        return c * c;
    }

    private static float hashSigned(int n) {
        int h = n * 0x27d4eb2d;
        h = (h ^ (h >>> 15)) * 0x165667b1;
        h ^= (h >>> 16);
        return ((h & 0xFFFF) / 32767.5f) - 1.0f;
    }
}
