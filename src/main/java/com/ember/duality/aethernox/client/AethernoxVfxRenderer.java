package com.ember.duality.aethernox.client;

import com.ember.duality.Duality;
import com.ember.duality.aethernox.AethernoxVfxPacket;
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
 * AAA coded-geometry 3D VFX renderer for Aethernox Bow, drawn during
 * {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES} with true alpha-weighted additive blending
 * ({@code SRC_ALPHA, ONE}) and translucent midnight-obsidian cores — crisp in daylight, never blinding.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AethernoxVfxRenderer {

    public static final int MAX_ACTIVE = 32;
    private static final int RING_SEGMENTS = 28;
    private static final int DISC_SEGMENTS = 24;

    private record VfxInstance(byte kind, double x, double y, double z,
                               double tx, double ty, double tz,
                               int stateOrdinal, int stacks, int stage,
                               long bornTick, int lifeTicks, float rollSign) {}

    private static final Deque<VfxInstance> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

    private AethernoxVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz,
                               int stateOrdinal, int stacks, int stage) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        int life = switch (kind) {
            case AethernoxVfxPacket.KIND_EXECUTION_ARM -> 40;
            case AethernoxVfxPacket.KIND_EXECUTION_DETONATE -> 16;
            case AethernoxVfxPacket.KIND_EQUILIBRIUM_COLLAPSE -> 18;
            case AethernoxVfxPacket.KIND_LANCE_IMPACT -> 15;
            case AethernoxVfxPacket.KIND_LANCE_CHAIN -> 11;
            case AethernoxVfxPacket.KIND_FIELD_PULSE -> 11;
            case AethernoxVfxPacket.KIND_RELEASE_BURST -> 10;
            case AethernoxVfxPacket.KIND_DRAW_READY -> 10;
            case AethernoxVfxPacket.KIND_EQUILIBRIUM_SEED -> 11;
            default -> 9; // MARK_HIT
        };
        long now = mc.level.getGameTime();
        float rollSign = ((now + ACTIVE.size()) & 1L) == 0L ? 1.0F : -1.0F;
        ACTIVE.addLast(new VfxInstance(kind, x, y, z, tx, ty, tz,
                stateOrdinal, stacks, stage, now, life, rollSign));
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
        ACTIVE.removeIf(v -> now - v.bornTick() >= v.lifeTicks());
        if (ACTIVE.isEmpty()) return;

        Matrix4f pose = event.getPoseStack().last().pose();
        Vec3 cam = event.getCamera().getPosition();
        float pt = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Pass 1: Obsidian dark cores (Execution implosion & Equilibrium collapse).
        VertexConsumer darkVc = buffers.getBuffer(AethernoxRenderTypes.DARK_CORE);
        for (VfxInstance v : ACTIVE) {
            float p = Mth.clamp(((now - v.bornTick()) + pt) / v.lifeTicks(), 0.0F, 1.0F);
            drawDark(pose, darkVc, cam, v, p);
        }
        buffers.endBatch(AethernoxRenderTypes.DARK_CORE);

        // Pass 2: True alpha-additive celestial geometry.
        VertexConsumer addVc = buffers.getBuffer(AethernoxRenderTypes.ADDITIVE);
        for (VfxInstance v : ACTIVE) {
            float p = Mth.clamp(((now - v.bornTick()) + pt) / v.lifeTicks(), 0.0F, 1.0F);
            drawAdditive(pose, addVc, cam, v, p);
        }
        buffers.endBatch(AethernoxRenderTypes.ADDITIVE);
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static float[] palette(int stateOrdinal) {
        // {pr, pg, pb, sr, sg, sb}
        return switch (stateOrdinal) {
            case 0 -> new float[]{1.00F, 0.78F, 0.22F, 1.00F, 0.96F, 0.74F}; // Solar Light Gold
            case 1 -> new float[]{0.64F, 0.20F, 1.00F, 0.92F, 0.56F, 1.00F}; // Void Abyss Violet
            default -> new float[]{1.00F, 0.76F, 0.18F, 0.66F, 0.22F, 1.00F}; // Equilibrium Dual
        };
    }

    private static void drawDark(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        if (v.kind() != AethernoxVfxPacket.KIND_EXECUTION_DETONATE
                && v.kind() != AethernoxVfxPacket.KIND_EQUILIBRIUM_COLLAPSE
                && v.kind() != AethernoxVfxPacket.KIND_EXECUTION_ARM) {
            return;
        }
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(v.x(), v.y(), v.z(), cam, right, up);
        float[] c = camOffset(v.x(), v.y(), v.z(), cam, 0.65D);

        if (v.kind() == AethernoxVfxPacket.KIND_EXECUTION_ARM) {
            float r = Mth.lerp(p, 0.18F, 0.42F);
            emitDisc(pose, vc, c[0], c[1], c[2], right, up, r, 0.04F, 0.01F, 0.10F, 0.35F + 0.42F * p);
            return;
        }

        float s = (v.kind() == AethernoxVfxPacket.KIND_EQUILIBRIUM_COLLAPSE) ? 1.25F : 1.05F;
        float coreR = p < 0.26F
                ? Mth.lerp(easeOutCubic(p / 0.26F), 0.12F, 0.62F) * s
                : Mth.lerp((p - 0.26F) / 0.74F, 0.62F, 0.08F) * s;
        float a = (1.0F - p * p) * 0.92F;
        emitDisc(pose, vc, c[0], c[1], c[2], right, up, coreR, 0.035F, 0.010F, 0.095F, a);
        emitRing(pose, vc, c[0], c[1], c[2], right, up, coreR, coreR + 0.28F * s,
                0.055F, 0.015F, 0.14F, a * 0.72F, 0.0F);
    }

    private static void drawAdditive(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float[] pal = palette(v.stateOrdinal());
        float pr = pal[0], pg = pal[1], pb = pal[2];
        float sr = pal[3], sg = pal[4], sb = pal[5];
        float ease = easeOutCubic(p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        Vector3f worldX = new Vector3f(1.0F, 0.0F, 0.0F);
        Vector3f worldZ = new Vector3f(0.0F, 0.0F, 1.0F);
        Vector3f worldUp = new Vector3f(0.0F, 1.0F, 0.0F);

        float cx = (float) (v.x() - cam.x);
        float cy = (float) (v.y() - cam.y);
        float cz = (float) (v.z() - cam.z);

        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(v.x(), v.y(), v.z(), cam, right, up);
        float[] c = camOffset(v.x(), v.y(), v.z(), cam, 0.68D);

        switch (v.kind()) {
            case AethernoxVfxPacket.KIND_DRAW_READY -> {
                float r = 0.72F + 0.52F * ease;
                emitRing(pose, vc, cx, cy - 0.55F, cz, worldX, worldZ, r - 0.10F, r + 0.14F, pr, pg, pb, fade * 0.78F, 0.0F);
                emitRing(pose, vc, cx, cy - 0.35F, cz, worldX, worldZ, r * 0.80F, r * 0.80F + 0.09F, sr, sg, sb, fade * 0.62F, 0.0F);
                for (int i = 0; i < 6; i++) {
                    float a = p * 1.4F + i * (Mth.TWO_PI / 6.0F);
                    emitSpark(pose, vc, cx, cy - 0.50F, cz, worldX, worldZ, a, r * 0.78F, 0.34F, 0.045F,
                            (i & 1) == 0 ? pr : sr, (i & 1) == 0 ? pg : sg, (i & 1) == 0 ? pb : sb, fade * 0.82F);
                }
            }
            case AethernoxVfxPacket.KIND_RELEASE_BURST -> {
                float r = 0.22F + 0.34F * ease;
                emitRing(pose, vc, cx, cy, cz, right, up, Math.max(0.04F, r - 0.05F), r + 0.06F, pr, pg, pb, fade * 0.56F, 0.0F);
                emitRing(pose, vc, cx, cy, cz, right, up, r * 0.62F, r * 0.62F + 0.04F, sr, sg, sb, fade * 0.46F, 0.0F);
                emitStar(pose, vc, cx, cy, cz, right, up, p * 0.9F * v.rollSign(),
                        (0.24F + 0.07F * v.stage()) * (1.0F - p * 0.4F), 0.022F, sr, sg, sb, fade * 0.58F);
            }
            case AethernoxVfxPacket.KIND_MARK_HIT -> {
                float s = 0.75F + 0.22F * v.stacks();
                float r = (0.34F + 0.44F * ease) * s;
                emitRing(pose, vc, c[0], c[1], c[2], right, up, Math.max(0.04F, r - 0.07F), r + 0.08F, pr, pg, pb, fade * 0.80F, 0.0F);
                emitStar(pose, vc, c[0], c[1], c[2], right, up, 0.4F * v.stacks() + p * 0.7F,
                        0.48F * s * (1.0F - p * 0.35F), 0.045F * s, sr, sg, sb, fade * 0.90F);
                if (v.stacks() >= 3) {
                    emitRing(pose, vc, cx, cy - 0.70F, cz, worldX, worldZ, r * 1.15F, r * 1.15F + 0.12F, pr, pg, pb, fade * 0.65F, 0.0F);
                }
            }
            case AethernoxVfxPacket.KIND_LANCE_IMPACT -> {
                // Descending golden Heavenly Judgement Pillar + expanding concentric halo sigil.
                float pillarH = 5.4F * (1.0F - p * 0.22F);
                float pillarW = 0.28F * (1.0F - p * 0.62F);
                emitLance(pose, vc, cx, cy - 0.85F, cz, right, worldUp, pillarH, pillarW, pr, pg, pb, fade * 0.72F);
                emitLance(pose, vc, cx, cy - 0.85F, cz, right, worldUp, pillarH * 0.96F, pillarW * 0.38F, sr, sg, sb, fade * 0.92F);
                float r = 0.55F + 2.65F * ease;
                emitRing(pose, vc, cx, cy - 0.82F, cz, worldX, worldZ, Math.max(0.05F, r - 0.22F), r + 0.12F, pr, pg, pb, fade * 0.76F, 0.0F);
                emitRing(pose, vc, cx, cy - 0.75F, cz, worldX, worldZ, r * 0.62F, r * 0.62F + 0.12F, sr, sg, sb, fade * 0.62F, 0.0F);
                for (int i = 0; i < 8; i++) {
                    float a = p * 0.9F + i * (Mth.TWO_PI / 8.0F);
                    emitSpark(pose, vc, cx, cy - 0.78F, cz, worldX, worldZ, a, r * 0.45F, 0.62F, 0.065F,
                            (i & 1) == 0 ? pr : sr, (i & 1) == 0 ? pg : sg, (i & 1) == 0 ? pb : sb, fade * 0.78F);
                }
            }
            case AethernoxVfxPacket.KIND_LANCE_CHAIN -> {
                float tx = (float) (v.tx() - cam.x);
                float ty = (float) (v.ty() - cam.y);
                float tz = (float) (v.tz() - cam.z);
                emitBeam(pose, vc, cx, cy, cz, tx, ty, tz, cam, 0.075F * (1.0F - p * 0.55F), pr, pg, pb, fade * 0.78F);
                emitBeam(pose, vc, cx, cy, cz, tx, ty, tz, cam, 0.030F * (1.0F - p * 0.55F), sr, sg, sb, fade * 0.95F);
            }
            case AethernoxVfxPacket.KIND_EXECUTION_ARM -> {
                // Contracting 40-tick Abyssal Countdown Ring accelerating into detonation!
                float r = Mth.lerp(p * p, 1.85F, 0.34F);
                float pulse = 0.62F + 0.38F * Mth.sin(p * p * 26.0F);
                float spin = p * p * 9.0F;
                emitRing(pose, vc, cx, cy - 0.68F, cz, worldX, worldZ, Math.max(0.06F, r - 0.14F), r + 0.10F,
                        pr, pg, pb, (0.45F + 0.45F * p) * pulse, 0.0F);
                drawTiltedRing(pose, vc, cx, cy, cz, 26.0F * Mth.DEG_TO_RAD, spin,
                        r * 0.85F, 0.085F, sr, sg, sb, (0.40F + 0.48F * p) * pulse);
                drawTiltedRing(pose, vc, cx, cy, cz, -26.0F * Mth.DEG_TO_RAD, -spin * 1.2F,
                        r * 0.72F, 0.070F, pr, pg, pb, (0.35F + 0.45F * p) * pulse);
            }
            case AethernoxVfxPacket.KIND_EXECUTION_DETONATE -> {
                float r = 0.52F + 2.55F * ease;
                emitRing(pose, vc, c[0], c[1], c[2], right, up, 0.55F + 0.48F * ease, 0.82F + 0.68F * ease,
                        pr, pg, pb, fade * 0.84F, 0.0F);
                emitRing(pose, vc, cx, cy - 0.78F, cz, worldX, worldZ, Math.max(0.05F, r - 0.24F), r + 0.16F,
                        pr, pg, pb, fade * 0.72F, 0.0F);
                emitLance(pose, vc, cx, cy - 0.78F, cz, right, worldUp, 3.6F * (0.5F + 0.6F * ease), 0.24F * (1.0F - p * 0.6F),
                        pr, pg, pb, fade * 0.68F);
                emitStar(pose, vc, c[0], c[1], c[2], right, up, p * 1.1F, 1.35F * (1.0F - p * 0.35F), 0.065F,
                        sr, sg, sb, fade * 0.86F);
                for (int i = 0; i < 12; i++) {
                    float a = i * (Mth.TWO_PI / 12.0F) + p * 0.6F;
                    emitSpark(pose, vc, c[0], c[1], c[2], right, up, a, 0.42F + 1.65F * ease, 0.48F, 0.042F,
                            (i & 1) == 0 ? pr : sr, (i & 1) == 0 ? pg : sg, (i & 1) == 0 ? pb : sb, fade * 0.85F);
                }
            }
            case AethernoxVfxPacket.KIND_EQUILIBRIUM_COLLAPSE -> {
                // Full Solar-Lunar Astrolabe Collapse!
                float r = 0.68F + 2.95F * ease;
                emitRing(pose, vc, c[0], c[1], c[2], right, up, 0.64F + 0.55F * ease, 0.88F + 0.82F * ease,
                        pr, pg, pb, fade * 0.82F, 0.0F);
                emitRing(pose, vc, c[0], c[1], c[2], right, up, 0.78F + 0.65F * ease, 0.92F + 0.95F * ease,
                        sr, sg, sb, fade * 0.72F, 0.0F);
                float spinY = p * 2.4F;
                drawTiltedRing(pose, vc, cx, cy, cz, 36.0F * Mth.DEG_TO_RAD, spinY,
                        1.05F + 1.05F * ease, 0.11F * (1.0F - p * 0.5F), pr, pg, pb, fade * 0.78F);
                drawTiltedRing(pose, vc, cx, cy, cz, -36.0F * Mth.DEG_TO_RAD, -spinY * 1.1F,
                        1.15F + 1.12F * ease, 0.11F * (1.0F - p * 0.5F), sr, sg, sb, fade * 0.74F);
                emitLance(pose, vc, cx, cy - 0.82F, cz, right, worldUp, 3.8F * (0.5F + 0.6F * ease), 0.22F * (1.0F - p * 0.6F),
                        pr, pg, pb, fade * 0.62F);
                emitLance(pose, vc, cx, cy + 0.65F, cz, right, worldUp, -2.2F * (0.5F + 0.6F * ease), 0.20F * (1.0F - p * 0.6F),
                        sr, sg, sb, fade * 0.56F);
                emitRing(pose, vc, cx, cy - 0.80F, cz, worldX, worldZ, Math.max(0.05F, r - 0.26F), r + 0.18F,
                        pr, pg, pb, fade * 0.68F, 0.0F);
                emitRing(pose, vc, cx, cy - 0.72F, cz, worldX, worldZ, r * 0.74F, r * 0.74F + 0.15F,
                        sr, sg, sb, fade * 0.62F, 0.0F);
                for (int i = 0; i < 16; i++) {
                    float a = i * (Mth.TWO_PI / 16.0F) + p * 0.5F * ((i & 1) == 0 ? 1.0F : -1.0F);
                    emitSpark(pose, vc, c[0], c[1], c[2], right, up, a, 0.45F + 1.85F * ease, 0.52F, 0.044F,
                            (i & 1) == 0 ? pr : sr, (i & 1) == 0 ? pg : sg, (i & 1) == 0 ? pb : sb, fade * 0.88F);
                }
            }
            case AethernoxVfxPacket.KIND_EQUILIBRIUM_SEED -> {
                float r = 0.45F + 0.78F * ease;
                emitRing(pose, vc, c[0], c[1], c[2], right, up, Math.max(0.05F, r - 0.08F), r + 0.10F, pr, pg, pb, fade * 0.72F, 0.0F);
                emitRing(pose, vc, c[0], c[1], c[2], right, up, r * 0.72F, r * 0.72F + 0.08F, sr, sg, sb, fade * 0.68F, 0.0F);
            }
            case AethernoxVfxPacket.KIND_FIELD_PULSE -> {
                // Eternal 5.0-block Celestial Domain ground ring!
                float radius = 5.0F;
                float rPulse = radius * (0.28F + 0.72F * ease);
                emitRing(pose, vc, cx, cy + 0.12F, cz, worldX, worldZ, radius - 0.22F, radius + 0.16F,
                        pr, pg, pb, fade * 0.48F, 0.0F);
                emitRing(pose, vc, cx, cy + 0.16F, cz, worldX, worldZ, Math.max(0.08F, rPulse - 0.16F), rPulse + 0.12F,
                        sr, sg, sb, fade * 0.56F, 0.0F);
                for (int i = 0; i < 8; i++) {
                    float a = p * 0.45F + i * (Mth.TWO_PI / 8.0F);
                    emitSpark(pose, vc, cx, cy + 0.14F, cz, worldX, worldZ, a, radius * 0.84F, 0.65F, 0.08F,
                            (i & 1) == 0 ? pr : sr, (i & 1) == 0 ? pg : sg, (i & 1) == 0 ? pb : sb, fade * 0.54F);
                }
            }
            default -> {}
        }
    }

    private static float[] camOffset(double x, double y, double z, Vec3 cam, double pull) {
        double dx = cam.x - x, dy = cam.y - y, dz = cam.z - z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double shift = dist > 1.0e-4D ? Math.min(pull, dist * 0.46D) : 0.0D;
        double inv = dist > 1.0e-4D ? shift / dist : 0.0D;
        return new float[]{(float) (x + dx * inv - cam.x), (float) (y + dy * inv - cam.y), (float) (z + dz * inv - cam.z)};
    }

    private static void billboardBasis(double x, double y, double z, Vec3 cam, Vector3f right, Vector3f up) {
        Vector3f toCam = new Vector3f((float) (cam.x - x), (float) (cam.y - y), (float) (cam.z - z));
        if (toCam.lengthSquared() < 1.0e-6F) {
            right.set(1.0F, 0.0F, 0.0F);
            up.set(0.0F, 1.0F, 0.0F);
            return;
        }
        toCam.normalize();
        Vector3f refUp = Math.abs(toCam.y) > 0.94F ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(0.0F, 1.0F, 0.0F);
        right.set(refUp).cross(toCam).normalize();
        up.set(toCam).cross(right).normalize();
    }

    private static void drawTiltedRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                       float tiltX, float spinY, float radius, float thickness,
                                       float r, float g, float b, float a) {
        float cosY = Mth.cos(spinY), sinY = Mth.sin(spinY);
        float cosX = Mth.cos(tiltX), sinX = Mth.sin(tiltX);
        Vector3f u = new Vector3f(cosY, 0.0F, sinY);
        Vector3f v = new Vector3f(-sinY * cosX, sinX, cosY * cosX);
        emitRing(pose, vc, cx, cy, cz, u, v, Math.max(0.04F, radius - thickness * 0.5F), radius + thickness * 0.5F,
                r, g, b, a, 0.0F);
    }

    private static void emitDisc(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 Vector3f right, Vector3f up, float radius, float r, float g, float b, float a) {
        for (int i = 0; i < DISC_SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / DISC_SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / DISC_SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;
            vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + x0 * radius, cy + y0 * radius, cz + z0 * radius).color(r, g, b, a * 0.88F).endVertex();
            vc.vertex(pose, cx + x1 * radius, cy + y1 * radius, cz + z1 * radius).color(r, g, b, a * 0.88F).endVertex();
            vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
        }
    }

    private static void emitRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 Vector3f right, Vector3f up, float rIn, float rOut,
                                 float r, float g, float b, float aIn, float aOut) {
        float inner = Math.max(0.02F, rIn);
        float outer = Math.max(inner + 0.01F, rOut);
        for (int i = 0; i < RING_SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / RING_SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / RING_SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;
            vc.vertex(pose, cx + x0 * inner, cy + y0 * inner, cz + z0 * inner).color(r, g, b, aIn).endVertex();
            vc.vertex(pose, cx + x0 * outer, cy + y0 * outer, cz + z0 * outer).color(r, g, b, aOut).endVertex();
            vc.vertex(pose, cx + x1 * outer, cy + y1 * outer, cz + z1 * outer).color(r, g, b, aOut).endVertex();
            vc.vertex(pose, cx + x1 * inner, cy + y1 * inner, cz + z1 * inner).color(r, g, b, aIn).endVertex();
        }
    }

    private static void emitStar(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 Vector3f right, Vector3f up, float rot, float halfLen, float halfW,
                                 float r, float g, float b, float a) {
        emitDiamond(pose, vc, cx, cy, cz, right, up, rot, halfLen, halfW, r, g, b, a);
        emitDiamond(pose, vc, cx, cy, cz, right, up, rot + Mth.HALF_PI, halfLen, halfW, r, g, b, a);
    }

    private static void emitDiamond(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                    Vector3f right, Vector3f up, float angle, float halfLen, float halfW,
                                    float r, float g, float b, float a) {
        float ca = Mth.cos(angle), sa = Mth.sin(angle);
        float dx = right.x * ca + up.x * sa, dy = right.y * ca + up.y * sa, dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca, ny = -right.y * sa + up.y * ca, nz = -right.z * sa + up.z * ca;
        vc.vertex(pose, cx - dx * halfLen, cy - dy * halfLen, cz - dz * halfLen).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx + nx * halfW, cy + ny * halfW, cz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx + dx * halfLen, cy + dy * halfLen, cz + dz * halfLen).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx - nx * halfW, cy - ny * halfW, cz - nz * halfW).color(r, g, b, a).endVertex();
    }

    private static void emitLance(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  Vector3f side, Vector3f axis, float height, float halfBaseW,
                                  float r, float g, float b, float a) {
        float tx = cx + axis.x * height, ty = cy + axis.y * height, tz = cz + axis.z * height;
        vc.vertex(pose, cx - side.x * halfBaseW, cy - side.y * halfBaseW, cz - side.z * halfBaseW).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx + side.x * halfBaseW, cy + side.y * halfBaseW, cz + side.z * halfBaseW).color(r, g, b, a).endVertex();
        vc.vertex(pose, tx, ty, tz).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx - side.x * halfBaseW, cy - side.y * halfBaseW, cz - side.z * halfBaseW).color(r, g, b, a).endVertex();
    }

    private static void emitBeam(Matrix4f pose, VertexConsumer vc, float ax, float ay, float az,
                                 float bx, float by, float bz, Vec3 cam, float halfW,
                                 float r, float g, float b, float a) {
        Vector3f dir = new Vector3f(bx - ax, by - ay, bz - az);
        if (dir.lengthSquared() < 1.0e-5F) return;
        dir.normalize();
        Vector3f mid = new Vector3f((ax + bx) * 0.5F, (ay + by) * 0.5F, (az + bz) * 0.5F);
        // Camera is at origin in RenderLevelStageEvent pose space.
        Vector3f toCam = new Vector3f(-mid.x, -mid.y, -mid.z);
        if (toCam.lengthSquared() < 1.0e-5F) toCam.set(0, 1, 0);
        else toCam.normalize();
        Vector3f side = new Vector3f(dir).cross(toCam);
        if (side.lengthSquared() < 1.0e-5F) side.set(1, 0, 0);
        else side.normalize();
        side.mul(halfW);

        vc.vertex(pose, ax - side.x, ay - side.y, az - side.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, ax + side.x, ay + side.y, az + side.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, bx + side.x, by + side.y, bz + side.z).color(r, g, b, a).endVertex();
        vc.vertex(pose, bx - side.x, by - side.y, bz - side.z).color(r, g, b, a).endVertex();
    }

    private static void emitSpark(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                  Vector3f right, Vector3f up, float ang, float startDist,
                                  float len, float halfW, float r, float g, float b, float a) {
        float ca = Mth.cos(ang), sa = Mth.sin(ang);
        float dx = right.x * ca + up.x * sa, dy = right.y * ca + up.y * sa, dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca, ny = -right.y * sa + up.y * ca, nz = -right.z * sa + up.z * ca;
        float sx = cx + dx * startDist, sy = cy + dy * startDist, sz = cz + dz * startDist;
        float mx = cx + dx * (startDist + len * 0.42F), my = cy + dy * (startDist + len * 0.42F), mz = cz + dz * (startDist + len * 0.42F);
        float ex = cx + dx * (startDist + len), ey = cy + dy * (startDist + len), ez = cz + dz * (startDist + len);
        vc.vertex(pose, sx, sy, sz).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, mx + nx * halfW, my + ny * halfW, mz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, ex, ey, ez).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, mx - nx * halfW, my - ny * halfW, mz - nz * halfW).color(r, g, b, a).endVertex();
    }
}
