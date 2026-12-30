package com.ember.duality.eclipse.client;

import com.ember.duality.Duality;
import com.ember.duality.eclipse.EclipseVisualState;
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
 * Crisp coded-geometry 3D world-space Eclipse Burst VFX rendered during
 * {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES} so it reads cleanly even on Minimal particles.
 *
 * <p>Layered non-blinding eclipse composition (~12 ticks, bounded at {@link #MAX_ACTIVE}):
 * <ol>
 *   <li><b>Obsidian Eclipse Core</b>: dark translucent void disc blotting out the burst center.</li>
 *   <li><b>Solar/Lunar Corona Ring</b>: radiant halo ring expanding around the eclipse disc.</li>
 *   <li><b>Tilted Crescent Slash</b>: sweeping arc ribbon (twin counter-tilted X-crescents on
 *       Full Alignment or Equilibrium Collapse!).</li>
 *   <li><b>Radial Shockwave &amp; Sparks</b>: ground-plane ring + directional streaks scaled by
 *       mark count (1–5) and Forge Stage (1–3).</li>
 * </ol>
 * Call {@link #clear()} from {@code RendererManager.onClientLogout}.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EclipseBurstVfxRenderer {

    public static final int MAX_ACTIVE = 16;
    private static final int BASE_LIFE_TICKS = 11;
    private static final int TOTAL_LIFE_TICKS = 14;
    private static final int RING_SEGMENTS = 24;
    private static final int ARC_SEGMENTS = 16;
    private static final int DISC_SEGMENTS = 16;

    private record BurstInstance(double x, double y, double z, float yaw, float pitch,
                                 EclipseVisualState state, int markCount, int stage,
                                 boolean fullAlign, boolean equilibrium,
                                 long bornTick, float rollSign) {}

    private static final Deque<BurstInstance> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

    private EclipseBurstVfxRenderer() {}

    public static void enqueue(double x, double y, double z, float yaw, float pitch,
                               EclipseVisualState state, int markCount, int stage,
                               boolean fullAlign, boolean equilibrium) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        long now = mc.level.getGameTime();
        float rollSign = ((now + ACTIVE.size()) & 1L) == 0L ? 1.0F : -1.0F;
        ACTIVE.addLast(new BurstInstance(
                x, y, z, yaw, pitch,
                state != null ? state : EclipseVisualState.BALANCED,
                Mth.clamp(markCount, 1, 5),
                Mth.clamp(stage, 1, 3),
                fullAlign, equilibrium, now, rollSign));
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
        ACTIVE.removeIf(b -> now - b.bornTick() >= lifeTicksOf(b));
        if (ACTIVE.isEmpty()) return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f pose = poseStack.last().pose();

        // Pass 1: Obsidian eclipse core discs (drawn beneath additive corona rings & slashes).
        VertexConsumer darkConsumer = buffers.getBuffer(EclipseBladeRenderTypes.VFX_DARK_CORE);
        for (BurstInstance b : ACTIVE) {
            float p = progressOf(b, now, partialTick);
            drawDarkCore(pose, darkConsumer, cam, b, p);
        }
        buffers.endBatch(EclipseBladeRenderTypes.VFX_DARK_CORE);

        // Pass 2: True additive corona ring, tilted crescent slash, ground shockwave & sparks.
        VertexConsumer addConsumer = buffers.getBuffer(EclipseBladeRenderTypes.VFX_ADDITIVE);
        for (BurstInstance b : ACTIVE) {
            float p = progressOf(b, now, partialTick);
            drawBurstAdditive(pose, addConsumer, cam, b, p);
        }
        buffers.endBatch(EclipseBladeRenderTypes.VFX_ADDITIVE);
    }

    private static int lifeTicksOf(BurstInstance b) {
        return (b.fullAlign() || b.equilibrium()) ? TOTAL_LIFE_TICKS : BASE_LIFE_TICKS;
    }

    private static float progressOf(BurstInstance b, long now, float partialTick) {
        return Mth.clamp(((now - b.bornTick()) + partialTick) / lifeTicksOf(b), 0.0F, 1.0F);
    }

    private static float scaleOf(BurstInstance b) {
        float markScale = 0.65F + 0.11F * b.markCount();
        float stageScale = 1.0F + 0.10F * (b.stage() - 1);
        float climax = (b.fullAlign() || b.equilibrium()) ? 1.18F : 1.0F;
        return markScale * stageScale * climax;
    }

    private static void drawDarkCore(Matrix4f pose, VertexConsumer vc, Vec3 cam, BurstInstance b, float p) {
        float[] c = cameraOffset(b, cam, 0.72D);
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(b.x(), b.y(), b.z(), cam, right, up);

        float s = scaleOf(b);
        float ease = 1.0F - (1.0F - p) * (1.0F - p);
        // Eclipse disc holds crisp briefly, then shrinks & dissolves cleanly before end of life.
        float radius = (p < 0.35F)
                ? Mth.lerp(p / 0.35F, 0.18F, 0.62F) * s
                : Mth.lerp((p - 0.35F) / 0.65F, 0.62F, 0.24F) * s;
        float alpha = (1.0F - p * p) * 0.90F;

        emitDisc(pose, vc, c[0], c[1], c[2], right, up, radius, 0.03F, 0.015F, 0.05F, alpha);

        // Dark fracture ribbon backing on lunar or equilibrium bursts.
        if (b.state() == EclipseVisualState.LUNAR || b.equilibrium()) {
            float slashAng = (28.0F * b.rollSign()) * Mth.DEG_TO_RAD;
            emitRibbon(pose, vc, c[0], c[1], c[2], right, up, slashAng,
                    1.65F * s * (0.65F + 0.45F * ease), 0.16F * s * (1.0F - p * 0.60F),
                    0.04F, 0.02F, 0.08F, alpha * 0.85F);
        }
    }

    private static void drawBurstAdditive(Matrix4f pose, VertexConsumer vc, Vec3 cam, BurstInstance b, float p) {
        float[] c = cameraOffset(b, cam, 0.74D);
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(b.x(), b.y(), b.z(), cam, right, up);

        float s = scaleOf(b);
        float ease = 1.0F - (1.0F - p) * (1.0F - p);
        float fade = (1.0F - p) * (1.0F - p * 0.30F);

        // Palette selection per EclipseVisualState
        float pr, pg, pb; // Primary ring / crescent
        float sr, sg, sb; // Secondary edge / counter ring
        switch (b.state()) {
            case SOLAR -> {
                pr = 1.00F; pg = 0.74F; pb = 0.18F;
                sr = 1.00F; sg = 0.95F; sb = 0.72F;
            }
            case LUNAR -> {
                pr = 0.64F; pg = 0.22F; pb = 1.00F;
                sr = 0.92F; sg = 0.82F; sb = 1.00F;
            }
            default -> {
                // Balanced / Equilibrium Collapse: solar gold corona + royal violet counter-ring!
                pr = 1.00F; pg = 0.76F; pb = 0.20F;
                sr = 0.68F; sg = 0.26F; sb = 1.00F;
            }
        }

        // 1. Corona ring tight around the obsidian eclipse core, then expanding gently
        float coronaR = (0.42F + 0.82F * ease) * s;
        float coronaW = 0.14F * s * (1.0F - p * 0.68F);
        emitRing(pose, vc, c[0], c[1], c[2], right, up, coronaR, coronaW, pr, pg, pb, fade * 0.80F);
        emitRing(pose, vc, c[0], c[1], c[2], right, up, coronaR * 1.16F, coronaW * 0.52F, sr, sg, sb, fade * 0.62F);

        // 2. Tilted crescent slash arc sweeping across the target
        float tilt = (26.0F * b.rollSign()) * Mth.DEG_TO_RAD;
        float sweep = (b.fullAlign() || b.equilibrium()) ? 78.0F * Mth.DEG_TO_RAD : 62.0F * Mth.DEG_TO_RAD;
        float arcR = (0.92F + 1.25F * ease) * s;
        float arcW = 0.28F * s * (1.0F - p * 0.58F);
        emitArcRibbon(pose, vc, c[0], c[1], c[2], right, up, tilt, -sweep, sweep,
                arcR, arcW, pr, pg, pb, fade * 0.78F);
        emitArcRibbon(pose, vc, c[0], c[1], c[2], right, up, tilt, -sweep * 0.92F, sweep * 0.92F,
                arcR + arcW * 0.28F, arcW * 0.34F, sr, sg, sb, fade * 0.82F);

        // Counter-crescent on Full Alignment (5/0 or 0/5) & Equilibrium Collapse!
        if (b.fullAlign() || b.equilibrium()) {
            float tilt2 = tilt + Mth.PI;
            emitArcRibbon(pose, vc, c[0], c[1], c[2], right, up, tilt2, -sweep * 0.95F, sweep * 0.95F,
                    arcR * 0.94F, arcW * 0.82F, sr, sg, sb, fade * 0.72F);
        }

        // 3. Flat radial shockwave ring expanding along the world ground plane
        float gx = (float) (b.x() - cam.x);
        float gy = (float) (b.y() - 0.80D - cam.y);
        float gz = (float) (b.z() - cam.z);
        Vector3f worldX = new Vector3f(1.0F, 0.0F, 0.0F);
        Vector3f worldZ = new Vector3f(0.0F, 0.0F, 1.0F);
        float shockR = (0.55F + 2.45F * ease) * s;
        float shockW = 0.22F * s * (1.0F - p * 0.72F);
        emitRing(pose, vc, gx, gy, gz, worldX, worldZ, shockR, shockW, pr, pg, pb, fade * 0.56F);
        if (b.equilibrium() || b.stage() >= 3) {
            emitRing(pose, vc, gx, gy + 0.14F, gz, worldX, worldZ, shockR * 0.82F, shockW * 0.65F,
                    sr, sg, sb, fade * 0.50F);
        }

        // 4. Radial sparks scaled by markCount + stage
        int sparks = 6 + b.markCount() + (b.equilibrium() ? 4 : 0);
        for (int i = 0; i < sparks; i++) {
            float ang = tilt + i * (Mth.TWO_PI / sparks);
            float dist0 = (0.28F + 1.48F * ease) * s;
            float sparkLen = (0.34F + 0.12F * b.stage()) * (1.0F - p * 0.52F);
            boolean useAlt = (i & 1) == 0;
            emitSpark(pose, vc, c[0], c[1], c[2], right, up, ang, dist0, sparkLen,
                    0.026F * (1.0F - p * 0.55F),
                    useAlt ? sr : pr, useAlt ? sg : pg, useAlt ? sb : pb, fade * 0.86F);
        }
    }

    private static float[] cameraOffset(BurstInstance b, Vec3 cam, double pull) {
        double dx = cam.x - b.x();
        double dy = cam.y - b.y();
        double dz = cam.z - b.z();
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double shift = dist > 1.0e-4D ? Math.min(pull, dist * 0.45D) : 0.0D;
        double inv = dist > 1.0e-4D ? shift / dist : 0.0D;
        return new float[]{
                (float) (b.x() + dx * inv - cam.x),
                (float) (b.y() + dy * inv - cam.y),
                (float) (b.z() + dz * inv - cam.z)
        };
    }

    private static void billboardBasis(double x, double y, double z, Vec3 cam,
                                       Vector3f right, Vector3f up) {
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

    private static void emitDisc(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 Vector3f right, Vector3f up, float radius,
                                 float r, float g, float b, float a) {
        for (int i = 0; i < DISC_SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / DISC_SEGMENTS;
            float a1 = (i + 1) * Mth.TWO_PI / DISC_SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;
            vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + x0 * radius, cy + y0 * radius, cz + z0 * radius).color(r, g, b, a * 0.85F).endVertex();
            vc.vertex(pose, cx + x1 * radius, cy + y1 * radius, cz + z1 * radius).color(r, g, b, a * 0.85F).endVertex();
            vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
        }
    }

    private static void emitRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 Vector3f right, Vector3f up, float radius, float thickness,
                                 float r, float g, float b, float a) {
        float r0 = Math.max(0.02F, radius - thickness * 0.5F);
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

        vc.vertex(pose, cx - dx * halfLen, cy - dy * halfLen, cz - dz * halfLen).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx + nx * halfW, cy + ny * halfW, cz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx + dx * halfLen, cy + dy * halfLen, cz + dz * halfLen).color(r, g, b, 0.0F).endVertex();
        vc.vertex(pose, cx - nx * halfW, cy - ny * halfW, cz - nz * halfW).color(r, g, b, a).endVertex();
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
