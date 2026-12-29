package com.ember.duality.saber.client;

import com.ember.duality.Duality;
import com.ember.duality.saber.SaberHitVfxPacket;
import com.ember.duality.saber.SaberTier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Crisp coded-geometry on-hit and passive slash VFX for Zero Sabers (Z Saber &amp; ZX Saber),
 * rendered during {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES} so it reads cleanly even
 * with Minecraft's Particles setting on Minimal.
 *
 * <ul>
 *   <li><b>HIT</b>: diagonal razor energy-cut ribbon + sparks (7 ticks normal, 9 ticks crit).</li>
 *   <li><b>CLEAVE_Z</b>: wide non-blinding emerald plasma crescent arc ribbon + edge glint (8 ticks).</li>
 *   <li><b>RUPTURE_ZX</b>: tight obsidian-black core fissure + white-violet shock ring (10 ticks).</li>
 * </ul>
 * Bounded at {@link #MAX_ACTIVE} entries with zero work when empty; call {@link #clear()} on logout.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SaberHitVfxRenderer {

    public static final int MAX_ACTIVE = 24;
    private static final int NORMAL_LIFE_TICKS = 7;
    private static final int CRIT_LIFE_TICKS = 9;
    private static final int CLEAVE_LIFE_TICKS = 8;
    private static final int RUPTURE_LIFE_TICKS = 10;
    private static final int RING_SEGMENTS = 20;
    private static final int ARC_SEGMENTS = 14;

    private record CutFlash(double x, double y, double z, float yaw, float pitch,
                            SaberTier tier, boolean isCrit, byte fxType,
                            long bornTick, float rollSign) {}

    private static final Deque<CutFlash> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

    private SaberHitVfxRenderer() {}

    public static void enqueue(double x, double y, double z, float yaw, float pitch,
                               SaberTier tier, boolean isCrit, byte fxType) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        byte cleanType = (fxType == SaberHitVfxPacket.FX_CLEAVE_Z
                || fxType == SaberHitVfxPacket.FX_RUPTURE_ZX)
                ? fxType
                : SaberHitVfxPacket.FX_HIT;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        long now = mc.level.getGameTime();
        float rollSign = ((now + ACTIVE.size()) & 1L) == 0L ? 1.0F : -1.0F;
        ACTIVE.addLast(new CutFlash(x, y, z, yaw, pitch, tier, isCrit, cleanType, now, rollSign));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }

        long now = mc.level.getGameTime();
        ACTIVE.removeIf(f -> now - f.bornTick() >= lifeTicksOf(f));
        if (ACTIVE.isEmpty()) return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Pass 1: dark obsidian core strips & rupture fissures (drawn beneath additive plasma halo).
        boolean hasCore = false;
        for (CutFlash f : ACTIVE) {
            if (f.tier() == SaberTier.BLACK || f.fxType() == SaberHitVfxPacket.FX_RUPTURE_ZX) {
                hasCore = true;
                break;
            }
        }
        if (hasCore) {
            VertexConsumer coreConsumer = buffers.getBuffer(SaberRenderTypes.VFX_CORE);
            for (CutFlash f : ACTIVE) {
                if (f.tier() != SaberTier.BLACK && f.fxType() != SaberHitVfxPacket.FX_RUPTURE_ZX) continue;
                float progress = progressOf(f, now, partialTick);
                if (f.fxType() == SaberHitVfxPacket.FX_RUPTURE_ZX) {
                    drawRuptureCore(poseStack.last().pose(), coreConsumer, cam, f, progress);
                } else {
                    drawFlashCore(poseStack.last().pose(), coreConsumer, cam, f, progress);
                }
            }
            buffers.endBatch(SaberRenderTypes.VFX_CORE);
        }

        // Pass 2: true alpha-weighted additive plasma ribbons, arcs, shock rings, and sparks.
        VertexConsumer addConsumer = buffers.getBuffer(SaberRenderTypes.VFX_ADDITIVE);
        for (CutFlash f : ACTIVE) {
            float progress = progressOf(f, now, partialTick);
            switch (f.fxType()) {
                case SaberHitVfxPacket.FX_CLEAVE_Z ->
                        drawCleaveAdditive(poseStack.last().pose(), addConsumer, cam, f, progress);
                case SaberHitVfxPacket.FX_RUPTURE_ZX ->
                        drawRuptureAdditive(poseStack.last().pose(), addConsumer, cam, f, progress);
                default ->
                        drawFlashAdditive(poseStack.last().pose(), addConsumer, cam, f, progress);
            }
        }
        buffers.endBatch(SaberRenderTypes.VFX_ADDITIVE);
    }

    private static int lifeTicksOf(CutFlash f) {
        return switch (f.fxType()) {
            case SaberHitVfxPacket.FX_CLEAVE_Z -> CLEAVE_LIFE_TICKS;
            case SaberHitVfxPacket.FX_RUPTURE_ZX -> RUPTURE_LIFE_TICKS;
            default -> f.isCrit() ? CRIT_LIFE_TICKS : NORMAL_LIFE_TICKS;
        };
    }

    private static float progressOf(CutFlash f, long now, float partialTick) {
        return Mth.clamp(((now - f.bornTick()) + partialTick) / lifeTicksOf(f), 0.0F, 1.0F);
    }

    private static void drawFlashCore(Matrix4f pose, VertexConsumer vc, Vec3 cam, CutFlash f, float p) {
        float[] center = offsetTowardCamera(f, cam);
        float cx = center[0], cy = center[1], cz = center[2];

        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        basisFor(f.yaw(), f.pitch(), right, up);

        float alpha = (1.0F - p) * (1.0F - p) * 0.95F;
        float len = (f.isCrit() ? 1.48F : 1.12F) * (0.70F + 0.48F * p);
        float halfW = (f.isCrit() ? 0.115F : 0.088F) * (1.0F - p * 0.68F);

        float angleA = (38.0F * f.rollSign()) * Mth.DEG_TO_RAD;
        emitRibbon(pose, vc, cx, cy, cz, right, up, angleA, len, halfW, 0.03F, 0.015F, 0.06F, alpha);
        if (f.isCrit()) {
            float angleB = (-38.0F * f.rollSign()) * Mth.DEG_TO_RAD;
            emitRibbon(pose, vc, cx, cy, cz, right, up, angleB, len * 0.96F, halfW * 0.92F, 0.03F, 0.015F, 0.06F, alpha);
        }
    }

    private static void drawCleaveAdditive(Matrix4f pose, VertexConsumer vc, Vec3 cam, CutFlash f, float p) {
        float[] center = offsetTowardCamera(f, cam);
        float cx = center[0], cy = center[1], cz = center[2];

        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        basisFor(f.yaw(), f.pitch(), right, up);

        float easeOut = 1.0F - (1.0F - p) * (1.0F - p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        float tilt = (12.0F * f.rollSign()) * Mth.DEG_TO_RAD;
        float sweepHalfAngle = 62.0F * Mth.DEG_TO_RAD;
        float radius = 1.05F + 1.40F * easeOut;
        float outerWidth = 0.28F * (1.0F - p * 0.62F);
        float edgeWidth = outerWidth * 0.34F;

        // Crisp emerald plasma crescent arc + razor-thin white-emerald cutting edge.
        emitArcRibbon(pose, vc, cx, cy, cz, right, up, tilt, -sweepHalfAngle, sweepHalfAngle,
                radius, outerWidth, 0.14F, 0.94F, 0.34F, fade * 0.72F);
        emitArcRibbon(pose, vc, cx, cy, cz, right, up, tilt, -sweepHalfAngle * 0.92F, sweepHalfAngle * 0.92F,
                radius + outerWidth * 0.26F, edgeWidth, 0.88F, 1.00F, 0.92F, fade * 0.78F);

        // Quick crisp anchor slash across the struck target so the cleave reads tightly on impact.
        float angleA = (32.0F * f.rollSign()) * Mth.DEG_TO_RAD;
        emitRibbon(pose, vc, cx, cy, cz, right, up, angleA, 1.38F * (0.75F + 0.35F * easeOut),
                0.14F * (1.0F - p * 0.60F), 0.16F, 0.96F, 0.34F, fade * 0.68F);

        // 6 slender directional emerald sparks fanning across the crescent.
        for (int i = 0; i < 6; i++) {
            float t = (i / 5.0F) * 2.0F - 1.0F;
            float ang = tilt + t * sweepHalfAngle * 0.85F;
            float dist0 = radius * 0.72F + 0.35F * easeOut;
            float sparkLen = 0.30F * (1.0F - p * 0.55F);
            emitSpark(pose, vc, cx, cy, cz, right, up, ang, dist0, sparkLen, 0.022F * (1.0F - p * 0.60F),
                    i % 2 == 0 ? 0.88F : 0.16F, i % 2 == 0 ? 1.00F : 0.96F, i % 2 == 0 ? 0.92F : 0.34F,
                    fade * 0.80F);
        }
    }

    private static void drawRuptureCore(Matrix4f pose, VertexConsumer vc, Vec3 cam, CutFlash f, float p) {
        float[] center = offsetTowardCamera(f, cam);
        float cx = center[0], cy = center[1], cz = center[2];

        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        basisFor(f.yaw(), f.pitch(), right, up);

        float easeOut = 1.0F - (1.0F - p) * (1.0F - p);
        float alpha = (1.0F - p) * (1.0F - p * 0.45F) * 0.94F;
        float mainAngle = (16.0F * f.rollSign()) * Mth.DEG_TO_RAD;
        float mainLen = 1.65F * (0.65F + 0.48F * easeOut);
        float mainHalfW = 0.14F * (1.0F - p * 0.58F);

        // Tight obsidian-black central reality fissure + twin branching fracture ribs.
        emitRibbon(pose, vc, cx, cy, cz, right, up, mainAngle, mainLen, mainHalfW, 0.03F, 0.015F, 0.06F, alpha);
        emitRibbon(pose, vc, cx, cy, cz, right, up, mainAngle + 0.72F, mainLen * 0.76F, mainHalfW * 0.72F,
                0.03F, 0.015F, 0.06F, alpha * 0.92F);
        emitRibbon(pose, vc, cx, cy, cz, right, up, mainAngle - 0.68F, mainLen * 0.68F, mainHalfW * 0.64F,
                0.03F, 0.015F, 0.06F, alpha * 0.88F);
    }

    private static void drawRuptureAdditive(Matrix4f pose, VertexConsumer vc, Vec3 cam, CutFlash f, float p) {
        float[] center = offsetTowardCamera(f, cam);
        float cx = center[0], cy = center[1], cz = center[2];

        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        basisFor(f.yaw(), f.pitch(), right, up);

        float easeOut = 1.0F - (1.0F - p) * (1.0F - p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        float mainAngle = (16.0F * f.rollSign()) * Mth.DEG_TO_RAD;
        float mainLen = 1.72F * (0.65F + 0.48F * easeOut);
        float edgeBase = 0.145F * (1.0F - p * 0.55F);

        // Electric violet edge accents flanking (never washing out) the obsidian-black fissure core.
        emitEdgeHighlight(pose, vc, cx, cy, cz, right, up, mainAngle, mainLen,
                edgeBase * 0.62F, edgeBase * 1.15F, 0.74F, 0.26F, 1.00F, fade * 0.74F);
        emitEdgeHighlight(pose, vc, cx, cy, cz, right, up, mainAngle + 0.72F, mainLen * 0.74F,
                edgeBase * 0.48F, edgeBase * 0.88F, 0.95F, 0.84F, 1.00F, fade * 0.62F);

        // Crisp white-violet expanding shock ring + subtle outer violet echo ring.
        float shockR = 0.26F + 1.12F * easeOut;
        float shockThick = 0.075F * (1.0F - p * 0.78F);
        emitRing(pose, vc, cx, cy, cz, right, up, shockR, shockThick, 0.94F, 0.80F, 1.00F, fade * 0.68F);
        emitRing(pose, vc, cx, cy, cz, right, up, shockR * 1.18F, shockThick * 0.68F,
                0.62F, 0.18F, 0.98F, fade * 0.46F);

        // 8 sharp radial fracture sparks.
        for (int i = 0; i < 8; i++) {
            float ang = mainAngle + i * (Mth.TWO_PI / 8.0F);
            float dist0 = 0.18F + 0.96F * easeOut;
            float sparkLen = 0.36F * (1.0F - p * 0.52F);
            boolean white = (i & 1) == 0;
            emitSpark(pose, vc, cx, cy, cz, right, up, ang, dist0, sparkLen, 0.024F * (1.0F - p * 0.58F),
                    white ? 0.96F : 0.68F, white ? 0.86F : 0.22F, 1.00F, fade * 0.82F);
        }
    }

    private static void drawFlashAdditive(Matrix4f pose, VertexConsumer vc, Vec3 cam, CutFlash f, float p) {
        float[] center = offsetTowardCamera(f, cam);
        float cx = center[0], cy = center[1], cz = center[2];

        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        basisFor(f.yaw(), f.pitch(), right, up);

        float fade = (1.0F - p) * (1.0F - p * 0.30F);
        float len = (f.isCrit() ? 1.56F : 1.22F) * (0.70F + 0.50F * p);
        float outerW = (f.isCrit() ? 0.215F : 0.165F) * (1.0F - p * 0.60F);
        float innerW = outerW * 0.38F;

        boolean zx = f.tier() == SaberTier.BLACK;
        float er = zx ? 0.68F : 0.16F;
        float eg = zx ? 0.22F : 0.96F;
        float eb = zx ? 1.00F : 0.34F;

        float hr = zx ? 0.98F : 0.92F;
        float hg = zx ? 0.88F : 1.00F;
        float hb = zx ? 1.00F : 0.94F;

        float angleA = (38.0F * f.rollSign()) * Mth.DEG_TO_RAD;
        emitRibbon(pose, vc, cx, cy, cz, right, up, angleA, len, outerW, er, eg, eb, fade * 0.82F);
        if (!zx) {
            emitRibbon(pose, vc, cx, cy, cz, right, up, angleA, len * 0.94F, innerW, hr, hg, hb, fade * 0.95F);
        } else {
            // Sharp white-violet flare accents flanking the pitch-black ZX core.
            emitEdgeHighlight(pose, vc, cx, cy, cz, right, up, angleA, len * 0.96F, outerW * 0.62F, outerW * 0.88F, hr, hg, hb, fade * 0.90F);
        }

        if (f.isCrit()) {
            float angleB = (-38.0F * f.rollSign()) * Mth.DEG_TO_RAD;
            emitRibbon(pose, vc, cx, cy, cz, right, up, angleB, len * 0.96F, outerW * 0.92F, er, eg, eb, fade * 0.78F);
            if (!zx) {
                emitRibbon(pose, vc, cx, cy, cz, right, up, angleB, len * 0.90F, innerW * 0.92F, hr, hg, hb, fade * 0.90F);
            } else {
                emitEdgeHighlight(pose, vc, cx, cy, cz, right, up, angleB, len * 0.92F, outerW * 0.56F, outerW * 0.80F, hr, hg, hb, fade * 0.86F);
            }

            // Brief bright expanding micro-ring on critical hits.
            float ringR = 0.22F + 0.68F * (1.0F - (1.0F - p) * (1.0F - p));
            float ringThick = 0.055F * (1.0F - p * 0.80F);
            emitRing(pose, vc, cx, cy, cz, right, up, ringR, ringThick, hr, hg, hb, fade * 0.72F);
        }

        // Thin directional plasma sparks (4 normal, 6 crit).
        int sparks = f.isCrit() ? 6 : 4;
        for (int i = 0; i < sparks; i++) {
            float ang = angleA + (i * (Mth.TWO_PI / sparks)) + 0.28F;
            float dist0 = 0.10F + 0.72F * p * (f.isCrit() ? 1.25F : 1.0F);
            float sparkLen = (f.isCrit() ? 0.34F : 0.24F) * (1.0F - p * 0.55F);
            float sparkW = 0.022F * (1.0F - p * 0.60F);
            emitSpark(pose, vc, cx, cy, cz, right, up, ang, dist0, sparkLen, sparkW,
                    i % 2 == 0 ? hr : er, i % 2 == 0 ? hg : eg, i % 2 == 0 ? hb : eb, fade * 0.90F);
        }
    }

    /**
     * Pulls the slash plane in front of the target's torso toward the viewer camera so the opaque
     * mob geometry never depth-culls the energy cut flash, cleave arc, or rupture fissure.
     */
    private static float[] offsetTowardCamera(CutFlash f, Vec3 cam) {
        double dx = cam.x - f.x();
        double dy = cam.y - f.y();
        double dz = cam.z - f.z();
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double shift = dist > 1.0e-4D ? Math.min(0.82D, dist * 0.55D) : 0.0D;
        double inv = dist > 1.0e-4D ? shift / dist : 0.0D;
        return new float[]{
                (float) (f.x() + dx * inv - cam.x),
                (float) (f.y() + dy * inv - cam.y),
                (float) (f.z() + dz * inv - cam.z)
        };
    }

    private static void basisFor(float yawDeg, float pitchDeg, Vector3f right, Vector3f up) {
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        float pitch = pitchDeg * Mth.DEG_TO_RAD;
        float sinY = Mth.sin(yaw);
        float cosY = Mth.cos(yaw);
        float sinP = Mth.sin(pitch);
        float cosP = Mth.cos(pitch);
        // Forward = (-sinY * cosP, -sinP, cosY * cosP); Right perpendicular to forward & world up.
        right.set(cosY, 0.0F, sinY);
        up.set(sinY * sinP, cosP, -cosY * sinP);
    }

    private static void emitArcRibbon(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                      Vector3f right, Vector3f up, float tilt, float startAng, float endAng,
                                      float radius, float peakWidth, float r, float g, float b, float a) {
        for (int i = 0; i < ARC_SEGMENTS; i++) {
            float t0 = i / (float) ARC_SEGMENTS;
            float t1 = (i + 1) / (float) ARC_SEGMENTS;
            float a0 = tilt + Mth.lerp(t0, startAng, endAng);
            float a1 = tilt + Mth.lerp(t1, startAng, endAng);
            float w0 = peakWidth * Mth.sin(t0 * Mth.PI);
            float w1 = peakWidth * Mth.sin(t1 * Mth.PI);
            float alpha0 = a * Mth.sin(t0 * Mth.PI);
            float alpha1 = a * Mth.sin(t1 * Mth.PI);

            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;

            float rIn0 = Math.max(0.05F, radius - w0 * 0.5F);
            float rOut0 = radius + w0 * 0.5F;
            float rIn1 = Math.max(0.05F, radius - w1 * 0.5F);
            float rOut1 = radius + w1 * 0.5F;

            vc.vertex(pose, cx + x0 * rIn0, cy + y0 * rIn0, cz + z0 * rIn0).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx + x0 * rOut0, cy + y0 * rOut0, cz + z0 * rOut0).color(r, g, b, alpha0).endVertex();
            vc.vertex(pose, cx + x1 * rOut1, cy + y1 * rOut1, cz + z1 * rOut1).color(r, g, b, alpha1).endVertex();
            vc.vertex(pose, cx + x1 * rIn1, cy + y1 * rIn1, cz + z1 * rIn1).color(r, g, b, 0.0F).endVertex();
        }
    }

    private static void emitRibbon(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                   Vector3f right, Vector3f up, float angle, float halfLen, float halfW,
                                   float r, float g, float b, float a) {
        float ca = Mth.cos(angle);
        float sa = Mth.sin(angle);
        float dx = right.x * ca + up.x * sa;
        float dy = right.y * ca + up.y * sa;
        float dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca;
        float ny = -right.y * sa + up.y * ca;
        float nz = -right.z * sa + up.z * ca;

        // Tapered 4-point diamond ribbon: sharp at both ends, bright wide belly in center.
        vc.vertex(pose, cx - dx * halfLen, cy - dy * halfLen, cz - dz * halfLen).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx + nx * halfW, cy + ny * halfW, cz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx + dx * halfLen, cy + dy * halfLen, cz + dz * halfLen).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx - nx * halfW, cy - ny * halfW, cz - nz * halfW).color(r, g, b, a).endVertex();
    }

    private static void emitEdgeHighlight(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          Vector3f right, Vector3f up, float angle, float halfLen,
                                          float innerOff, float outerOff, float r, float g, float b, float a) {
        float ca = Mth.cos(angle);
        float sa = Mth.sin(angle);
        float dx = right.x * ca + up.x * sa;
        float dy = right.y * ca + up.y * sa;
        float dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca;
        float ny = -right.y * sa + up.y * ca;
        float nz = -right.z * sa + up.z * ca;

        for (float s = -1.0F; s <= 1.0F; s += 2.0F) {
            vc.vertex(pose, cx - dx * halfLen * 0.72F + nx * innerOff * s * 0.35F,
                    cy - dy * halfLen * 0.72F + ny * innerOff * s * 0.35F,
                    cz - dz * halfLen * 0.72F + nz * innerOff * s * 0.35F).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx + nx * innerOff * s, cy + ny * innerOff * s, cz + nz * innerOff * s).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + dx * halfLen * 0.72F + nx * innerOff * s * 0.35F,
                    cy + dy * halfLen * 0.72F + ny * innerOff * s * 0.35F,
                    cz + dz * halfLen * 0.72F + nz * innerOff * s * 0.35F).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx + nx * outerOff * s, cy + ny * outerOff * s, cz + nz * outerOff * s).color(r, g, b, a * 0.35F).endVertex();
        }
    }

    private static void emitRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 Vector3f right, Vector3f up, float radius, float thickness,
                                 float r, float g, float b, float a) {
        float r0 = Math.max(0.01F, radius - thickness * 0.5F);
        float r1 = radius + thickness * 0.5F;
        for (int i = 0; i < RING_SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / RING_SEGMENTS;
            float a1 = (i + 1) * Mth.TWO_PI / RING_SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;
            vc.vertex(pose, cx + x0 * r0, cy + y0 * r0, cz + z0 * r0).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + x0 * r1, cy + y0 * r1, cz + z0 * r1).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx + x1 * r1, cy + y1 * r1, cz + z1 * r1).color(r, g, b, 0.0F).endVertex();
            vc.vertex(pose, cx + x1 * r0, cy + y1 * r0, cz + z1 * r0).color(r, g, b, a).endVertex();
        }
    }

    private static void emitSpark(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  Vector3f right, Vector3f up, float ang, float startDist,
                                  float len, float halfW, float r, float g, float b, float a) {
        float ca = Mth.cos(ang), sa = Mth.sin(ang);
        float dx = right.x * ca + up.x * sa;
        float dy = right.y * ca + up.y * sa;
        float dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca;
        float ny = -right.y * sa + up.y * ca;
        float nz = -right.z * sa + up.z * ca;

        float sx = cx + dx * startDist, sy = cy + dy * startDist, sz = cz + dz * startDist;
        float mx = cx + dx * (startDist + len * 0.45F), my = cy + dy * (startDist + len * 0.45F), mz = cz + dz * (startDist + len * 0.45F);
        float ex = cx + dx * (startDist + len), ey = cy + dy * (startDist + len), ez = cz + dz * (startDist + len);

        vc.vertex(pose, sx, sy, sz).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, mx + nx * halfW, my + ny * halfW, mz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, ex, ey, ez).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, mx - nx * halfW, my - ny * halfW, mz - nz * halfW).color(r, g, b, a).endVertex();
    }
}
