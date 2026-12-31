package com.ember.duality.combat.dash.client;

import com.ember.duality.Duality;
import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.combat.dash.S2CPhantomDashVfxPacket;
import com.ember.duality.registry.ModSounds;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Depth-tested, cloud-safe procedural VFX renderer for the Toji-style Phantom Flash Dash.
 *
 * <p>Rendered during {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES} using
 * {@link DualityVfxRenderTypes#SOLID_STREAK}, {@link DualityVfxRenderTypes#DARK_STREAK}, and
 * {@link DualityVfxRenderTypes#ADD_STREAK} (zero wall/cloud bleed-through, zero opaque billboard
 * blobs, zero per-frame allocations):</p>
 * <ul>
 *   <li>3 fading articulated low-poly humanoid silhouettes evenly spaced along the dash path (8 ticks).</li>
 *   <li>Expanding compressed sonic air-ring at origin perpendicular to the dash vector (10 ticks).</li>
 *   <li>Razor speed-streak line along the trajectory using {@code SOLID_STREAK} (6 ticks).</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class PhantomDashVfxRenderer {

    private static final int MAX_ACTIVE = 24;
    private static final double CULL_DIST_SQ = 72.0 * 72.0;

    private static final float AFTERIMAGE_LIFE = 8.0f;
    private static final float SONIC_RING_LIFE = 10.0f;
    private static final float STREAK_LIFE = 6.0f;
    private static final int TOTAL_LIFE_TICKS = 10;

    // Normal Phantom Flash palette (#1A0A14 core, #D82A4F crimson / #8A4FFF twilight rim)
    private static final float CORE_R = 0.102f, CORE_G = 0.039f, CORE_B = 0.078f;
    private static final float CRIMSON_R = 0.847f, CRIMSON_G = 0.165f, CRIMSON_B = 0.310f;
    private static final float VIOLET_R = 0.541f, VIOLET_G = 0.310f, VIOLET_B = 1.000f;

    // Perfect Flash palette (#FFE07D radiant gold + #B87CFF violet accent)
    private static final float GOLD_R = 1.000f, GOLD_G = 0.878f, GOLD_B = 0.490f;
    private static final float PF_VIOLET_R = 0.722f, PF_VIOLET_G = 0.486f, PF_VIOLET_B = 1.000f;

    private static final float[] GHOST_FRACTIONS = {0.08f, 0.42f, 0.76f};

    private static final List<DashFx> ACTIVE = new CopyOnWriteArrayList<>();
    private static final List<DashFx> VISIBLE_SCRATCH = new ArrayList<>(MAX_ACTIVE);
    private static final List<DashFx> EXPIRED_SCRATCH = new ArrayList<>(8);
    private static final float[] BOX_X = new float[8];
    private static final float[] BOX_Y = new float[8];
    private static final float[] BOX_Z = new float[8];

    private record DashFx(
            double sx, double sy, double sz,
            double ex, double ey, double ez,
            double dirX, double dirZ,
            float yawDeg, boolean perfectFlash,
            long startTick) {}

    private PhantomDashVfxRenderer() {}

    public static void onVfxPacket(S2CPhantomDashVfxPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long now = mc.level.getGameTime();
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        ACTIVE.add(new DashFx(
                msg.startX, msg.startY, msg.startZ,
                msg.endX, msg.endY, msg.endZ,
                msg.dirX, msg.dirZ,
                msg.yaw, msg.perfectFlash, now));

        // Bespoke Toji Flash Step & Perfect Flash audio cues
        if (msg.perfectFlash) {
            mc.level.playLocalSound(msg.endX, msg.endY + 0.9, msg.endZ,
                    ModSounds.ANIME_PERFECT_FLASH.get(), SoundSource.PLAYERS, 0.92f, 1.02f, false);
        } else {
            mc.level.playLocalSound(msg.startX, msg.startY + 0.9, msg.startZ,
                    ModSounds.ANIME_FLASH_DASH.get(), SoundSource.PLAYERS, 0.84f, 1.00f, false);
        }
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
        PhantomDashClientState.clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        Matrix4f mat = event.getPoseStack().last().pose();

        VISIBLE_SCRATCH.clear();
        EXPIRED_SCRATCH.clear();
        for (DashFx fx : ACTIVE) {
            float age = (now - fx.startTick) + partial;
            if (age < 0.0f || age >= TOTAL_LIFE_TICKS) {
                EXPIRED_SCRATCH.add(fx);
                continue;
            }
            double dx = fx.sx - cam.x;
            double dy = fx.sy - cam.y;
            double dz = fx.sz - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) {
                continue;
            }
            VISIBLE_SCRATCH.add(fx);
        }
        if (!EXPIRED_SCRATCH.isEmpty()) {
            ACTIVE.removeAll(EXPIRED_SCRATCH);
        }
        if (VISIBLE_SCRATCH.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // PASS 1: Razor speed-streak core along dash trajectory using SOLID_STREAK (depth-tested)
        VertexConsumer solidVc = buffers.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
        for (DashFx fx : VISIBLE_SCRATCH) {
            float age = (now - fx.startTick) + partial;
            if (age >= STREAK_LIFE) continue;
            float t = Mth.clamp(age / STREAK_LIFE, 0.0f, 1.0f);
            float width = (fx.perfectFlash ? 0.085f : 0.060f) * (1.0f - t);
            if (width <= 0.004f) continue;

            float ox = (float) (fx.sx - cam.x);
            float oy = (float) (fx.sy + 0.92 - cam.y);
            float oz = (float) (fx.sz - cam.z);
            float ex = (float) (fx.ex - cam.x);
            float ey = (float) (fx.ey + 0.92 - cam.y);
            float ez = (float) (fx.ez - cam.z);

            float r = fx.perfectFlash ? GOLD_R : CRIMSON_R;
            float g = fx.perfectFlash ? GOLD_G : CRIMSON_G;
            float b = fx.perfectFlash ? GOLD_B : CRIMSON_B;

            // Horizontal + vertical crossed razor blades along trajectory so visible from every angle
            emitCrossedStreak(mat, solidVc, ox, oy, oz, ex, ey, ez, width, r, g, b, 1.0f);
        }
        buffers.endBatch(DualityVfxRenderTypes.SOLID_STREAK);

        // PASS 2: Dark-crimson obsidian core of the 3 articulated humanoid silhouettes (8 ticks)
        VertexConsumer darkVc = buffers.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        for (DashFx fx : VISIBLE_SCRATCH) {
            float age = (now - fx.startTick) + partial;
            if (age >= AFTERIMAGE_LIFE) continue;
            float t = Mth.clamp(age / AFTERIMAGE_LIFE, 0.0f, 1.0f);

            float faceYawRad = resolveBodyYawRad(fx);
            for (int i = 0; i < GHOST_FRACTIONS.length; i++) {
                float frac = GHOST_FRACTIONS[i];
                // Trailing ghosts fade slightly earlier than the leading ghost
                float stagger = Mth.clamp((age - i * 0.65f) / (AFTERIMAGE_LIFE - i * 0.65f), 0.0f, 1.0f);
                float alpha = (1.0f - stagger * stagger) * (0.48f + i * 0.10f);
                if (alpha <= 0.02f) continue;

                float gx = (float) (Mth.lerp(frac, fx.sx, fx.ex) - cam.x);
                float gy = (float) (Mth.lerp(frac, fx.sy, fx.ey) - cam.y);
                float gz = (float) (Mth.lerp(frac, fx.sz, fx.ez) - cam.z);

                float stridePhase = (i - 1) * 0.25f;
                emitHumanoidSilhouette(mat, darkVc, gx, gy, gz, faceYawRad, 1.0f, stridePhase,
                        CORE_R, CORE_G, CORE_B, alpha);
            }
        }
        buffers.endBatch(DualityVfxRenderTypes.DARK_STREAK);

        // PASS 3: Additive crimson/violet (or gold-violet Perfect Flash) silhouette rim, sonic air-ring, & glint streak
        VertexConsumer addVc = buffers.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        for (DashFx fx : VISIBLE_SCRATCH) {
            float age = (now - fx.startTick) + partial;

            // 3A. Rim glow shell around each articulated humanoid afterimage (8 ticks)
            if (age < AFTERIMAGE_LIFE) {
                float faceYawRad = resolveBodyYawRad(fx);
                for (int i = 0; i < GHOST_FRACTIONS.length; i++) {
                    float frac = GHOST_FRACTIONS[i];
                    float stagger = Mth.clamp((age - i * 0.65f) / (AFTERIMAGE_LIFE - i * 0.65f), 0.0f, 1.0f);
                    float alpha = (1.0f - stagger) * (1.0f - stagger) * (fx.perfectFlash ? 0.68f : 0.46f);
                    if (alpha <= 0.02f) continue;

                    float gx = (float) (Mth.lerp(frac, fx.sx, fx.ex) - cam.x);
                    float gy = (float) (Mth.lerp(frac, fx.sy, fx.ey) - cam.y);
                    float gz = (float) (Mth.lerp(frac, fx.sz, fx.ez) - cam.z);

                    float mix = i / 2.0f;
                    float rr = fx.perfectFlash ? Mth.lerp(mix, PF_VIOLET_R, GOLD_R) : Mth.lerp(mix, VIOLET_R, CRIMSON_R);
                    float rg = fx.perfectFlash ? Mth.lerp(mix, PF_VIOLET_G, GOLD_G) : Mth.lerp(mix, VIOLET_G, CRIMSON_G);
                    float rb = fx.perfectFlash ? Mth.lerp(mix, PF_VIOLET_B, GOLD_B) : Mth.lerp(mix, VIOLET_B, CRIMSON_B);

                    float stridePhase = (i - 1) * 0.25f;
                    emitHumanoidSilhouette(mat, addVc, gx, gy, gz, faceYawRad, 1.042f, stridePhase,
                            rr, rg, rb, alpha);
                }
            }

            // 3B. Sharper compressed sonic air-cone shockwave & double Mach rings at origin (10 ticks)
            if (age < SONIC_RING_LIFE) {
                float rt = Mth.clamp(age / SONIC_RING_LIFE, 0.0f, 1.0f);
                float ease = 1.0f - (1.0f - rt) * (1.0f - rt);
                float radius = (fx.perfectFlash ? 0.50f : 0.38f) + ease * (fx.perfectFlash ? 1.68f : 1.24f);
                float thickness = (fx.perfectFlash ? 0.11f : 0.075f) * (1.0f - rt * 0.68f);
                float ringAlpha = (1.0f - rt) * (1.0f - rt) * (fx.perfectFlash ? 0.88f : 0.68f);

                double ringShift = 0.24 + ease * 0.42;
                float rx = (float) (fx.sx + fx.dirX * ringShift - cam.x);
                float ry = (float) (fx.sy + 0.95 - cam.y);
                float rz = (float) (fx.sz + fx.dirZ * ringShift - cam.z);

                float rr = fx.perfectFlash ? GOLD_R : VIOLET_R;
                float rg = fx.perfectFlash ? GOLD_G : VIOLET_G;
                float rb = fx.perfectFlash ? GOLD_B : VIOLET_B;

                // Compressed hollow 3D sonic air-cone tapering along the dash vector
                float coneLen = (fx.perfectFlash ? 1.45f : 1.12f) * (0.45f + 0.55f * ease);
                emitSonicAirCone(mat, addVc, rx, ry, rz,
                        (float) fx.dirX, (float) fx.dirZ,
                        radius * 0.28f, radius * 0.96f, coneLen, 20,
                        fx.perfectFlash ? 1.0f : CRIMSON_R,
                        fx.perfectFlash ? 0.96f : CRIMSON_G,
                        fx.perfectFlash ? 0.82f : CRIMSON_B,
                        ringAlpha * 0.62f);

                emitPerpendicularRing(mat, addVc, rx, ry, rz,
                        (float) fx.dirX, (float) fx.dirZ,
                        radius, thickness, 22, rr, rg, rb, ringAlpha);

                // Secondary razor-crisp inner Mach shockwave ring slightly ahead
                float rx2 = (float) (fx.sx + fx.dirX * (ringShift + 0.34) - cam.x);
                float rz2 = (float) (fx.sz + fx.dirZ * (ringShift + 0.34) - cam.z);
                emitPerpendicularRing(mat, addVc, rx2, ry, rz2,
                        (float) fx.dirX, (float) fx.dirZ,
                        radius * 0.64f, thickness * 0.52f, 18,
                        fx.perfectFlash ? 1.0f : CRIMSON_R,
                        fx.perfectFlash ? 0.98f : CRIMSON_G,
                        fx.perfectFlash ? 0.88f : CRIMSON_B,
                        ringAlpha * 0.90f);
            }

            // 3C. Subtle additive outer speed-line sheen along trajectory (6 ticks)
            if (age < STREAK_LIFE) {
                float st = Mth.clamp(age / STREAK_LIFE, 0.0f, 1.0f);
                float ox = (float) (fx.sx - cam.x);
                float oy = (float) (fx.sy + 0.92 - cam.y);
                float oz = (float) (fx.sz - cam.z);
                float ex = (float) (fx.ex - cam.x);
                float ey = (float) (fx.ey + 0.92 - cam.y);
                float ez = (float) (fx.ez - cam.z);
                float alpha = (1.0f - st) * (fx.perfectFlash ? 0.78f : 0.52f);
                float r = fx.perfectFlash ? GOLD_R : VIOLET_R;
                float g = fx.perfectFlash ? GOLD_G : VIOLET_G;
                float b = fx.perfectFlash ? GOLD_B : VIOLET_B;
                emitCrossedStreak(mat, addVc, ox, oy, oz, ex, ey, ez,
                        (fx.perfectFlash ? 0.13f : 0.095f) * (1.0f - st * 0.5f), r, g, b, alpha);
            }
        }
        buffers.endBatch(DualityVfxRenderTypes.ADD_STREAK);
    }

    /**
     * Resolves facing angle so the humanoid afterimage faces along the dash vector when moving
     * fast, matching a dynamic Toji sprint flash silhouette.
     */
    private static float resolveBodyYawRad(DashFx fx) {
        double len = Math.hypot(fx.dirX, fx.dirZ);
        if (len > 1.0e-4) {
            return (float) Math.atan2(-fx.dirX, fx.dirZ);
        }
        return fx.yawDeg * Mth.DEG_TO_RAD;
    }

    /**
     * Emits an articulated low-poly 3D humanoid silhouette (head, forward-leaning torso, swept-back
     * arms, and striding legs) oriented to {@code yawRad}.
     */
    private static void emitHumanoidSilhouette(Matrix4f mat, VertexConsumer vc,
                                               float cx, float cy, float cz,
                                               float yawRad, float scale, float stridePhase,
                                               float r, float g, float b, float a) {
        float sin = Mth.sin(yawRad);
        float cos = Mth.cos(yawRad);
        // Forward = (-sin, 0, cos), Right = (-cos, 0, -sin)
        float fx = -sin, fz = cos;
        float rx = -cos, rz = -sin;

        // Head (slightly pitched forward into the flash dash)
        emitOrientedBox(mat, vc, cx, cy, cz, fx, fz, rx, rz,
                0.0f, 1.56f, 0.14f,
                0.18f * scale, 0.19f * scale, 0.18f * scale,
                0.18f, r, g, b, a);

        // Torso (leaned forward ~18 deg)
        emitOrientedBox(mat, vc, cx, cy, cz, fx, fz, rx, rz,
                0.0f, 1.08f, 0.05f,
                0.22f * scale, 0.34f * scale, 0.11f * scale,
                0.30f, r, g, b, a);

        // Right arm (swept back dynamically)
        emitOrientedBox(mat, vc, cx, cy, cz, fx, fz, rx, rz,
                0.30f, 1.04f, -0.14f,
                0.085f * scale, 0.30f * scale, 0.085f * scale,
                -0.68f, r, g, b, a * 0.92f);

        // Left arm (swept back slightly asymmetric)
        emitOrientedBox(mat, vc, cx, cy, cz, fx, fz, rx, rz,
                -0.30f, 1.06f, -0.10f,
                0.085f * scale, 0.30f * scale, 0.085f * scale,
                -0.52f, r, g, b, a * 0.92f);

        // Right leg (leading stride)
        emitOrientedBox(mat, vc, cx, cy, cz, fx, fz, rx, rz,
                0.11f, 0.42f, 0.12f + stridePhase * 0.12f,
                0.095f * scale, 0.36f * scale, 0.095f * scale,
                0.35f + stridePhase * 0.25f, r, g, b, a * 0.95f);

        // Left leg (trailing drive leg)
        emitOrientedBox(mat, vc, cx, cy, cz, fx, fz, rx, rz,
                -0.11f, 0.40f, -0.16f - stridePhase * 0.12f,
                0.095f * scale, 0.36f * scale, 0.095f * scale,
                -0.45f - stridePhase * 0.25f, r, g, b, a * 0.95f);
    }

    /**
     * Emits a 6-face 3D oriented box in local (right, up, forward) coordinates with forward pitch tilt.
     */
    private static void emitOrientedBox(Matrix4f mat, VertexConsumer vc,
                                        float ox, float oy, float oz,
                                        float fx, float fz, float rx, float rz,
                                        float localR, float localY, float localF,
                                        float halfW, float halfH, float halfD,
                                        float tiltRad,
                                        float r, float g, float b, float a) {
        float cosT = Mth.cos(tiltRad);
        float sinT = Mth.sin(tiltRad);

        // Up axis tilted forward: U = (fx * sinT, cosT, fz * sinT)
        float ux = fx * sinT, uy = cosT, uz = fz * sinT;
        // Forward axis tilted: F = (fx * cosT, -sinT, fz * cosT)
        float ftx = fx * cosT, fty = -sinT, ftz = fz * cosT;

        float pcx = ox + rx * localR + fx * localF;
        float pcy = oy + localY;
        float pcz = oz + rz * localR + fz * localF;

        // 8 corners of the articulated limb/torso prism (reuses render-thread scratch arrays)
        float[] px = BOX_X;
        float[] py = BOX_Y;
        float[] pz = BOX_Z;
        int idx = 0;
        for (int sy = -1; sy <= 1; sy += 2) {
            for (int sf = -1; sf <= 1; sf += 2) {
                for (int sr = -1; sr <= 1; sr += 2) {
                    px[idx] = pcx + rx * (sr * halfW) + ux * (sy * halfH) + ftx * (sf * halfD);
                    py[idx] = pcy + uy * (sy * halfH) + fty * (sf * halfD);
                    pz[idx] = pcz + rz * (sr * halfW) + uz * (sy * halfH) + ftz * (sf * halfD);
                    idx++;
                }
            }
        }
        // Corner indices: (sr,sf,sy) -> 0:(-,-,-) 1:(+,-,-) 2:(-,+,-) 3:(+,+,-) 4:(-,-,+) 5:(+,-,+) 6:(-,+,+) 7:(+,+,+)
        // Front (+F): 2, 3, 7, 6
        emitQuad(mat, vc, px[2], py[2], pz[2], px[3], py[3], pz[3], px[7], py[7], pz[7], px[6], py[6], pz[6], r, g, b, a);
        // Back (-F): 1, 0, 4, 5
        emitQuad(mat, vc, px[1], py[1], pz[1], px[0], py[0], pz[0], px[4], py[4], pz[4], px[5], py[5], pz[5], r, g, b, a);
        // Right (+R): 3, 1, 5, 7
        emitQuad(mat, vc, px[3], py[3], pz[3], px[1], py[1], pz[1], px[5], py[5], pz[5], px[7], py[7], pz[7], r, g, b, a);
        // Left (-R): 0, 2, 6, 4
        emitQuad(mat, vc, px[0], py[0], pz[0], px[2], py[2], pz[2], px[6], py[6], pz[6], px[4], py[4], pz[4], r, g, b, a);
        // Top (+Y): 6, 7, 5, 4
        emitQuad(mat, vc, px[6], py[6], pz[6], px[7], py[7], pz[7], px[5], py[5], pz[5], px[4], py[4], pz[4], r, g, b, a);
        // Bottom (-Y): 0, 1, 3, 2
        emitQuad(mat, vc, px[0], py[0], pz[0], px[1], py[1], pz[1], px[3], py[3], pz[3], px[2], py[2], pz[2], r, g, b, a);
    }

    /**
     * Emits a hollow tapered 3D sonic air-cone shockwave aligned with {@code (dirX, 0, dirZ)},
     * with its crisp leading rim ahead and trailing shock skirt flaring behind.
     */
    private static void emitSonicAirCone(Matrix4f mat, VertexConsumer vc,
                                         float cx, float cy, float cz,
                                         float dirX, float dirZ,
                                         float frontRadius, float backRadius, float coneLength, int segments,
                                         float r, float g, float b, float a) {
        if (a <= 0.015f || coneLength <= 0.02f) return;
        float len = Mth.sqrt(dirX * dirX + dirZ * dirZ);
        float fx = len > 1.0e-4f ? dirX / len : 0.0f;
        float fz = len > 1.0e-4f ? dirZ / len : 1.0f;
        float rx = -fz;
        float rz = fx;

        float fcx = cx + fx * (coneLength * 0.55f);
        float fcz = cz + fz * (coneLength * 0.55f);
        float bcx = cx - fx * (coneLength * 0.45f);
        float bcz = cz - fz * (coneLength * 0.45f);

        for (int i = 0; i < segments; i++) {
            float a0 = (float) (i * (Math.PI * 2.0 / segments));
            float a1 = (float) ((i + 1) * (Math.PI * 2.0 / segments));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            float fx0 = fcx + rx * (c0 * frontRadius), fy0 = cy + s0 * frontRadius, fz0 = fcz + rz * (c0 * frontRadius);
            float fx1 = fcx + rx * (c1 * frontRadius), fy1 = cy + s1 * frontRadius, fz1 = fcz + rz * (c1 * frontRadius);
            float bx0 = bcx + rx * (c0 * backRadius), by0 = cy + s0 * backRadius, bz0 = bcz + rz * (c0 * backRadius);
            float bx1 = bcx + rx * (c1 * backRadius), by1 = cy + s1 * backRadius, bz1 = bcz + rz * (c1 * backRadius);

            vc.vertex(mat, fx0, fy0, fz0).color(r, g, b, a).endVertex();
            vc.vertex(mat, bx0, by0, bz0).color(r, g, b, a * 0.14f).endVertex();
            vc.vertex(mat, bx1, by1, bz1).color(r, g, b, a * 0.14f).endVertex();
            vc.vertex(mat, fx1, fy1, fz1).color(r, g, b, a).endVertex();
        }
    }

    /**
     * Emits a hollow polygon ring perpendicular to the horizontal dash vector {@code (dirX, 0, dirZ)}.
     */
    private static void emitPerpendicularRing(Matrix4f mat, VertexConsumer vc,
                                              float cx, float cy, float cz,
                                              float dirX, float dirZ,
                                              float radius, float thickness, int segments,
                                              float r, float g, float b, float a) {
        // Perpendicular horizontal basis right = (-dirZ, 0, dirX), up = (0, 1, 0)
        float len = Mth.sqrt(dirX * dirX + dirZ * dirZ);
        float rx = len > 1.0e-4f ? -dirZ / len : 1.0f;
        float rz = len > 1.0e-4f ? dirX / len : 0.0f;

        float innerR = Math.max(0.02f, radius - thickness * 0.5f);
        float outerR = radius + thickness * 0.5f;

        for (int i = 0; i < segments; i++) {
            float a0 = (float) (i * (Math.PI * 2.0 / segments));
            float a1 = (float) ((i + 1) * (Math.PI * 2.0 / segments));
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            float ix0 = cx + rx * (c0 * innerR), iy0 = cy + s0 * innerR, iz0 = cz + rz * (c0 * innerR);
            float ox0 = cx + rx * (c0 * outerR), oy0 = cy + s0 * outerR, oz0 = cz + rz * (c0 * outerR);
            float ox1 = cx + rx * (c1 * outerR), oy1 = cy + s1 * outerR, oz1 = cz + rz * (c1 * outerR);
            float ix1 = cx + rx * (c1 * innerR), iy1 = cy + s1 * innerR, iz1 = cz + rz * (c1 * innerR);

            emitQuad(mat, vc, ix0, iy0, iz0, ox0, oy0, oz0, ox1, oy1, oz1, ix1, iy1, iz1, r, g, b, a);
        }
    }

    /**
     * Emits two crossed tapered ribbon quads (horizontal + vertical) from start to end.
     */
    private static void emitCrossedStreak(Matrix4f mat, VertexConsumer vc,
                                          float sx, float sy, float sz,
                                          float ex, float ey, float ez,
                                          float halfWidth,
                                          float r, float g, float b, float a) {
        float dx = ex - sx;
        float dz = ez - sz;
        float hLen = Mth.sqrt(dx * dx + dz * dz);
        if (hLen < 0.05f) return;

        float rx = (-dz / hLen) * halfWidth;
        float rz = (dx / hLen) * halfWidth;

        // Horizontal blade ribbon (tapered sharply at start, crisp at end)
        emitQuad(mat, vc,
                sx - rx * 0.25f, sy, sz - rz * 0.25f,
                sx + rx * 0.25f, sy, sz + rz * 0.25f,
                ex + rx, ey, ez + rz,
                ex - rx, ey, ez - rz,
                r, g, b, a);

        // Vertical blade ribbon
        emitQuad(mat, vc,
                sx, sy - halfWidth * 0.25f, sz,
                sx, sy + halfWidth * 0.25f, sz,
                ex, ey + halfWidth, ez,
                ex, ey - halfWidth, ez,
                r, g, b, a);
    }

    private static void emitQuad(Matrix4f mat, VertexConsumer vc,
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
}
