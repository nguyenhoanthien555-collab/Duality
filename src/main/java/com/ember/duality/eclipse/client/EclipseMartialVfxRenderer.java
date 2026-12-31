package com.ember.duality.eclipse.client;

import com.ember.duality.Duality;
import com.ember.duality.eclipse.EclipseMartialClientState;
import com.ember.duality.eclipse.EclipseMartialVfxPacket;
import com.ember.duality.eclipse.EclipseVisualState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Coded-geometry 3D world-space martial arts VFX renderer for the Eclipse Blade ("Nhật Nguyệt Kiếm Pháp").
 *
 * <p>Renders crisp, restrained additive ribbons and rings during {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES}
 * using {@link EclipseBladeRenderTypes#VFX_ADDITIVE} and {@link EclipseBladeRenderTypes#VFX_DARK_CORE}
 * (zero {@code Sampler2} warnings, zero blinding bloom). Automatically clears both its queue and
 * {@link EclipseMartialClientState} on client logout.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EclipseMartialVfxRenderer {

    public static final int MAX_ACTIVE = 32;
    private static final int RING_SEGMENTS = 24;
    private static final int ARC_SEGMENTS = 18;

    private record VfxCue(
            byte kind,
            double x, double y, double z,
            double tx, double ty, double tz,
            float yaw, float pitch,
            EclipseVisualState state,
            int tierOrStep,
            float scale,
            long bornTick) {}

    private static final Deque<VfxCue> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

    private EclipseMartialVfxRenderer() {}

    public static void enqueue(byte kind,
                               double x, double y, double z,
                               double tx, double ty, double tz,
                               float yaw, float pitch,
                               EclipseVisualState state,
                               int tierOrStep, float scale) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        ACTIVE.addLast(new VfxCue(
                kind, x, y, z, tx, ty, tz, yaw, pitch,
                state != null ? state : EclipseVisualState.BALANCED,
                tierOrStep, Math.max(0.25f, Math.min(4.0f, scale)),
                mc.level.getGameTime()));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ACTIVE.clear();
        EclipseMartialClientState.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE.clear();
            return;
        }

        long now = mc.level.getGameTime();
        ACTIVE.removeIf(c -> now - c.bornTick() >= lifeTicksOf(c));
        if (ACTIVE.isEmpty()) return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f pose = poseStack.last().pose();

        // Pass 1: crisp dark silhouette cores for combo arcs, sheathe slashes, and sonic bisect
        VertexConsumer darkVc = buffers.getBuffer(EclipseBladeRenderTypes.VFX_DARK_CORE);
        for (VfxCue c : ACTIVE) {
            float p = progressOf(c, now, partialTick);
            if (c.kind() == EclipseMartialVfxPacket.KIND_SHEATHE_SLASH
                    || c.kind() == EclipseMartialVfxPacket.KIND_SONIC_BISECT) {
                drawDarkAccent(pose, darkVc, cam, c, p);
            } else if (c.kind() == EclipseMartialVfxPacket.KIND_COMBO_ARC) {
                drawComboArcDark(pose, darkVc, cam, c, p);
            }
        }
        buffers.endBatch(EclipseBladeRenderTypes.VFX_DARK_CORE);

        // Pass 2: additive geometry
        VertexConsumer addVc = buffers.getBuffer(EclipseBladeRenderTypes.VFX_ADDITIVE);
        for (VfxCue c : ACTIVE) {
            float p = progressOf(c, now, partialTick);
            switch (c.kind()) {
                case EclipseMartialVfxPacket.KIND_QI_CHARGE_RING -> drawQiChargeRing(pose, addVc, cam, c, p);
                case EclipseMartialVfxPacket.KIND_PERFECT_STAR -> drawPerfectStar(pose, addVc, cam, c, p);
                case EclipseMartialVfxPacket.KIND_COMBO_ARC -> drawComboArc(pose, addVc, cam, c, p);
                case EclipseMartialVfxPacket.KIND_PARRY_CLASH -> drawParryClash(pose, addVc, cam, c, p);
                case EclipseMartialVfxPacket.KIND_DASH_AFTERIMAGE -> drawDashAfterimage(pose, addVc, cam, c, p);
                case EclipseMartialVfxPacket.KIND_CRESCENT_WAVE -> drawCrescentWave(pose, addVc, cam, c, p);
                case EclipseMartialVfxPacket.KIND_SHEATHE_SLASH -> drawSheatheSlash(pose, addVc, cam, c, p);
                case EclipseMartialVfxPacket.KIND_SONIC_BISECT -> drawSonicBisect(pose, addVc, cam, c, p);
                default -> {}
            }
        }
        buffers.endBatch(EclipseBladeRenderTypes.VFX_ADDITIVE);
    }

    private static int lifeTicksOf(VfxCue c) {
        return switch (c.kind()) {
            case EclipseMartialVfxPacket.KIND_QI_CHARGE_RING -> 8;
            case EclipseMartialVfxPacket.KIND_PERFECT_STAR -> 9;
            case EclipseMartialVfxPacket.KIND_COMBO_ARC -> 7;
            case EclipseMartialVfxPacket.KIND_PARRY_CLASH -> 10;
            case EclipseMartialVfxPacket.KIND_DASH_AFTERIMAGE -> 10;
            case EclipseMartialVfxPacket.KIND_CRESCENT_WAVE -> 11;
            case EclipseMartialVfxPacket.KIND_SHEATHE_SLASH -> 9;
            case EclipseMartialVfxPacket.KIND_SONIC_BISECT -> 13;
            default -> 8;
        };
    }

    private static float progressOf(VfxCue c, long now, float partialTick) {
        return Mth.clamp(((now - c.bornTick()) + partialTick) / lifeTicksOf(c), 0.0f, 1.0f);
    }

    private static float[] palette(EclipseVisualState state) {
        return switch (state) {
            case SOLAR -> new float[]{
                    1.00f, 0.72f, 0.18f,   // primary gold
                    1.00f, 0.90f, 0.48f,   // secondary pale gold
                    1.00f, 0.98f, 0.88f    // hot white-gold
            };
            case LUNAR -> new float[]{
                    0.66f, 0.22f, 1.00f,   // primary cosmic violet
                    0.88f, 0.52f, 1.00f,   // secondary lavender
                    0.96f, 0.92f, 1.00f    // hot pale violet
            };
            default -> new float[]{
                    1.00f, 0.72f, 0.18f,   // gold
                    0.66f, 0.22f, 1.00f,   // violet
                    1.00f, 0.97f, 0.92f    // white-hot
            };
        };
    }

    private static void drawDarkAccent(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float ox = (float) (c.x() - cam.x);
        float oy = (float) (c.y() - cam.y);
        float oz = (float) (c.z() - cam.z);
        float alpha = (1.0f - p * p) * 0.72f;
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(c.x(), c.y(), c.z(), cam, right, up);
        float len = (c.kind() == EclipseMartialVfxPacket.KIND_SONIC_BISECT ? 2.1f : 1.85f) * c.scale();
        float w = 0.085f * c.scale() * (1.0f - p * 0.55f);
        emitDiamondRibbon(pose, vc, ox, oy, oz, right, up, 28.0f * Mth.DEG_TO_RAD, len, w,
                0.04f, 0.01f, 0.10f, alpha);
    }

    /** Contracting Qi convergence ring around the wielder's feet while charging Vận Công. */
    private static void drawQiChargeRing(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float[] col = palette(c.state());
        float ox = (float) (c.x() - cam.x);
        float oy = (float) (c.y() + 0.08 - cam.y);
        float oz = (float) (c.z() - cam.z);

        float tierBoost = 1.0f + 0.22f * Math.min(3, c.tierOrStep());
        float startR = 1.65f * c.scale() * tierBoost;
        float endR = 0.42f * c.scale();
        float radius = Mth.lerp(easeOutCubic(p), startR, endR);
        float thickness = 0.12f * c.scale() * (1.0f - p * 0.4f);
        float alpha = Mth.sin(p * Mth.PI) * 0.62f;

        Vector3f wx = new Vector3f(1.0f, 0.0f, 0.0f);
        Vector3f wz = new Vector3f(0.0f, 0.0f, 1.0f);
        emitRing(pose, vc, ox, oy, oz, wx, wz, Math.max(0.04f, radius - thickness), radius,
                col[0], col[1], col[2], alpha, 0.0f);
        if (c.tierOrStep() >= 2) {
            emitRing(pose, vc, ox, oy + 0.06f, oz, wx, wz,
                    Math.max(0.04f, radius * 0.72f - thickness * 0.5f), radius * 0.72f,
                    col[3], col[4], col[5], alpha * 0.75f, 0.0f);
        }
    }

    /** Crisp 4-point star ring flash when crossing Điểm Hoàn Mỹ (Perfect Timing, tick 26). */
    private static void drawPerfectStar(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float[] col = palette(c.state());
        float ox = (float) (c.x() - cam.x);
        float oy = (float) (c.y() - cam.y);
        float oz = (float) (c.z() - cam.z);
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(c.x(), c.y(), c.z(), cam, right, up);

        float snap = 1.0f - p * p;
        float s = c.scale();
        float r = (0.38f + 0.95f * easeOutCubic(p)) * s;
        emitRing(pose, vc, ox, oy, oz, right, up, Math.max(0.03f, r - 0.055f * s), r + 0.055f * s,
                col[6], col[7], col[8], snap * 0.88f, 0.0f);
        float starLen = (0.95f + 0.35f * p) * s;
        float starW = 0.048f * s * snap;
        emitDiamondRibbon(pose, vc, ox, oy, oz, right, up, 0.0f, starLen, starW,
                col[6], col[7], col[8], snap * 0.92f);
        emitDiamondRibbon(pose, vc, ox, oy, oz, right, up, Mth.HALF_PI, starLen, starW,
                col[6], col[7], col[8], snap * 0.92f);
        emitDiamondRibbon(pose, vc, ox, oy, oz, right, up, Mth.PI * 0.25f, starLen * 0.55f, starW * 0.75f,
                col[0], col[1], col[2], snap * 0.70f);
        emitDiamondRibbon(pose, vc, ox, oy, oz, right, up, Mth.PI * 0.75f, starLen * 0.55f, starW * 0.75f,
                col[3], col[4], col[5], snap * 0.70f);
    }

    /** Bold opaque dark body behind combo slash arcs so melee swings pop sharply in daylight. */
    private static void drawComboArcDark(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float ox = (float) (c.x() - cam.x);
        float oy = (float) (c.y() - cam.y);
        float oz = (float) (c.z() - cam.z);

        Vector3f forward = lookVector(c.yaw(), c.pitch());
        Vector3f right = new Vector3f(-forward.z, 0.0f, forward.x);
        if (right.lengthSquared() < 1.0e-5f) right.set(1.0f, 0.0f, 0.0f);
        else right.normalize();
        Vector3f up = new Vector3f(right).cross(forward).normalize();

        float fade = (1.0f - p) * (1.0f - p * 0.25f) * 0.92f;
        float s = c.scale();
        int step = c.tierOrStep() & 3;
        if (step == 2) {
            float len = (1.6f + 1.1f * easeOutCubic(p)) * s;
            float w = 0.20f * s * (1.0f - p * 0.55f);
            float cx = ox + forward.x * (0.9f + 0.5f * p);
            float cy = oy + forward.y * (0.9f + 0.5f * p);
            float cz = oz + forward.z * (0.9f + 0.5f * p);
            emitDiamondRibbon(pose, vc, cx, cy, cz, forward, right, 0.0f, len * 0.5f, w,
                    0.05f, 0.015f, 0.11f, fade);
            return;
        }
        float tiltRad = switch (step) {
            case 0 -> 8.0f * Mth.DEG_TO_RAD;
            case 1 -> 42.0f * Mth.DEG_TO_RAD;
            default -> 34.0f * Mth.DEG_TO_RAD;
        };
        Vector3f planeU = new Vector3f(right).mul(Mth.cos(tiltRad)).add(new Vector3f(up).mul(Mth.sin(tiltRad)));
        Vector3f planeV = new Vector3f(forward);
        float radius = (1.35f + 0.35f * easeOutCubic(p)) * s;
        float width = (step == 3 ? 0.40f : 0.30f) * s * (1.0f - p * 0.48f);
        float sweep = (step == 3 ? 86.0f : 74.0f) * Mth.DEG_TO_RAD;
        float shift = (p - 0.5f) * 0.45f;
        emitArcRibbon(pose, vc, ox, oy, oz, planeU, planeV, Mth.HALF_PI + shift, -sweep, sweep,
                radius, width, 0.05f, 0.015f, 0.11f, fade);
        if (step == 3) {
            Vector3f planeU2 = new Vector3f(right).mul(Mth.cos(-tiltRad)).add(new Vector3f(up).mul(Mth.sin(-tiltRad)));
            emitArcRibbon(pose, vc, ox, oy, oz, planeU2, planeV, Mth.HALF_PI - shift, -sweep, sweep,
                    radius * 0.96f, width * 0.92f, 0.05f, 0.015f, 0.11f, fade);
        }
    }

    /** 4-step curved martial slash arcs aligned with the wielder's actual facing. */
    private static void drawComboArc(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float[] col = palette(c.state());
        float ox = (float) (c.x() - cam.x);
        float oy = (float) (c.y() - cam.y);
        float oz = (float) (c.z() - cam.z);

        Vector3f forward = lookVector(c.yaw(), c.pitch());
        Vector3f right = new Vector3f(-forward.z, 0.0f, forward.x);
        if (right.lengthSquared() < 1.0e-5f) right.set(1.0f, 0.0f, 0.0f);
        else right.normalize();
        Vector3f up = new Vector3f(right).cross(forward).normalize();

        float fade = (1.0f - p) * (1.0f - p * 0.35f);
        float s = c.scale();
        int step = c.tierOrStep() & 3;

        if (step == 2) {
            // #3 Chuyển: piercing forward sword-qi thrust lance
            float len = (1.6f + 1.1f * easeOutCubic(p)) * s;
            float w = 0.16f * s * (1.0f - p * 0.6f);
            float cx = ox + forward.x * (0.9f + 0.5f * p);
            float cy = oy + forward.y * (0.9f + 0.5f * p);
            float cz = oz + forward.z * (0.9f + 0.5f * p);
            emitDiamondRibbon(pose, vc, cx, cy, cz, forward, right, 0.0f, len * 0.5f, w,
                    col[0], col[1], col[2], fade * 0.78f);
            emitDiamondRibbon(pose, vc, cx, cy, cz, forward, up, 0.0f, len * 0.5f, w * 0.45f,
                    col[6], col[7], col[8], fade * 0.88f);
            return;
        }

        float tiltRad = switch (step) {
            case 0 -> 8.0f * Mth.DEG_TO_RAD;      // #1 Khởi: horizontal sweep
            case 1 -> 42.0f * Mth.DEG_TO_RAD;     // #2 Thừa: rising diagonal
            default -> 34.0f * Mth.DEG_TO_RAD;    // #4 Hợp: twin X-cross
        };

        Vector3f planeU = new Vector3f(right).mul(Mth.cos(tiltRad)).add(new Vector3f(up).mul(Mth.sin(tiltRad)));
        Vector3f planeV = new Vector3f(forward);

        float radius = (1.35f + 0.35f * easeOutCubic(p)) * s;
        float width = (step == 3 ? 0.34f : 0.25f) * s * (1.0f - p * 0.55f);
        float sweep = (step == 3 ? 85.0f : 72.0f) * Mth.DEG_TO_RAD;
        float shift = (p - 0.5f) * 0.45f;

        emitArcRibbon(pose, vc, ox, oy, oz, planeU, planeV, Mth.HALF_PI + shift, -sweep, sweep,
                radius, width, col[0], col[1], col[2], fade * 0.96f);
        emitArcRibbon(pose, vc, ox, oy, oz, planeU, planeV, Mth.HALF_PI + shift, -sweep * 0.92f, sweep * 0.92f,
                radius + width * 0.22f, width * 0.36f, col[6], col[7], col[8], fade * 1.0f);

        if (step == 3) {
            // #4 Hợp counter-tilted X twin arc in opposite accent color
            Vector3f planeU2 = new Vector3f(right).mul(Mth.cos(-tiltRad)).add(new Vector3f(up).mul(Mth.sin(-tiltRad)));
            emitArcRibbon(pose, vc, ox, oy, oz, planeU2, planeV, Mth.HALF_PI - shift, -sweep, sweep,
                    radius * 0.96f, width * 0.94f, col[3], col[4], col[5], fade * 0.94f);
            emitArcRibbon(pose, vc, ox, oy, oz, planeU2, planeV, Mth.HALF_PI - shift, -sweep * 0.92f, sweep * 0.92f,
                    radius * 0.96f + width * 0.20f, width * 0.34f, col[6], col[7], col[8], fade * 1.0f);
        }
    }

    /** Metallic golden-violet spark burst & shock ring on Hóa Kình parry deflect. */
    private static void drawParryClash(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float[] col = palette(c.state());
        float ox = (float) (c.x() - cam.x);
        float oy = (float) (c.y() - cam.y);
        float oz = (float) (c.z() - cam.z);
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(c.x(), c.y(), c.z(), cam, right, up);

        float ease = easeOutCubic(p);
        float fade = (1.0f - p) * (1.0f - p * 0.2f);
        float s = c.scale();

        // Crisp shock ring
        float r = (0.30f + 1.25f * ease) * s;
        emitRing(pose, vc, ox, oy, oz, right, up, Math.max(0.03f, r - 0.08f * s), r + 0.06f * s,
                col[6], col[7], col[8], fade * 0.82f, 0.0f);

        // 8 sharp metallic clash sparks
        for (int i = 0; i < 8; i++) {
            float ang = i * (Mth.TWO_PI / 8.0f) + 0.25f;
            float dist = (0.20f + 1.35f * ease) * s;
            float len = 0.52f * s * (1.0f - p * 0.55f);
            boolean alt = (i & 1) == 1;
            emitSpark(pose, vc, ox, oy, oz, right, up, ang, dist, len, 0.034f * s * fade,
                    alt ? col[3] : col[0], alt ? col[4] : col[1], alt ? col[5] : col[2], fade * 0.90f);
        }
    }

    /** Translucent stance-colored afterimage ribbons left behind during Thân Pháp Đổi Thế. */
    private static void drawDashAfterimage(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float[] col = palette(c.state());
        float ox = (float) (c.x() - cam.x);
        float oy = (float) (c.y() - cam.y);
        float oz = (float) (c.z() - cam.z);

        float fade = (1.0f - p) * (1.0f - p) * 0.62f;
        float s = c.scale();
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(c.x(), c.y(), c.z(), cam, right, up);
        Vector3f worldUp = new Vector3f(0.0f, 1.0f, 0.0f);

        // Vertical tapered ghost silhouette ribbon + ground echo ring
        emitDiamondRibbon(pose, vc, ox, oy + 0.95f * s, oz, worldUp, right, 0.0f, 0.92f * s, 0.26f * s * (1.0f - p * 0.4f),
                col[0], col[1], col[2], fade);
        emitDiamondRibbon(pose, vc, ox, oy + 0.95f * s, oz, worldUp, right, 0.0f, 0.68f * s, 0.11f * s * (1.0f - p * 0.5f),
                col[6], col[7], col[8], fade * 0.85f);
        emitRing(pose, vc, ox, oy + 0.05f, oz, new Vector3f(1, 0, 0), new Vector3f(0, 0, 1),
                0.28f * s, (0.48f + 0.35f * p) * s, col[3], col[4], col[5], fade * 0.7f, 0.0f);
    }

    /** Flying 3D Bán Nguyệt Kiếm Ba crescent wave sweeping from (x,y,z) toward (tx,ty,tz). */
    private static void drawCrescentWave(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float[] col = palette(c.state());
        float ease = easeOutCubic(p);
        double curX = Mth.lerp(ease, c.x(), c.tx());
        double curY = Mth.lerp(ease, c.y(), c.ty());
        double curZ = Mth.lerp(ease, c.z(), c.tz());

        float ox = (float) (curX - cam.x);
        float oy = (float) (curY - cam.y);
        float oz = (float) (curZ - cam.z);

        Vector3f dir = new Vector3f((float) (c.tx() - c.x()), (float) (c.ty() - c.y()), (float) (c.tz() - c.z()));
        if (dir.lengthSquared() < 1.0e-5f) dir.set(lookVector(c.yaw(), c.pitch()));
        else dir.normalize();

        Vector3f right = new Vector3f(-dir.z, 0.0f, dir.x);
        if (right.lengthSquared() < 1.0e-5f) right.set(1.0f, 0.0f, 0.0f);
        else right.normalize();

        float fade = (1.0f - p * p) * 0.86f;
        float s = c.scale();
        float radius = (1.15f + 0.45f * ease) * s;
        float width = 0.42f * s * (1.0f - p * 0.45f);
        float sweep = 78.0f * Mth.DEG_TO_RAD;

        emitArcRibbon(pose, vc, ox - dir.x * radius * 0.65f, oy - dir.y * radius * 0.65f, oz - dir.z * radius * 0.65f,
                right, dir, Mth.HALF_PI, -sweep, sweep, radius, width,
                col[0], col[1], col[2], fade * 0.80f);
        emitArcRibbon(pose, vc, ox - dir.x * radius * 0.65f, oy - dir.y * radius * 0.65f, oz - dir.z * radius * 0.65f,
                right, dir, Mth.HALF_PI, -sweep * 0.92f, sweep * 0.92f, radius + width * 0.22f, width * 0.30f,
                col[6], col[7], col[8], fade * 0.92f);
    }

    /** Hairline dimensional cleave hanging taut during the 0.3s quiet sheathe pause before detonation. */
    private static void drawSheatheSlash(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float[] col = palette(c.state());
        float ox = (float) (c.x() - cam.x);
        float oy = (float) (c.y() - cam.y);
        float oz = (float) (c.z() - cam.z);

        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(c.x(), c.y(), c.z(), cam, right, up);

        // Hold razor-sharp then flash brightly on pop
        float flash = p < 0.65f ? 0.82f : Mth.lerp((p - 0.65f) / 0.35f, 1.0f, 0.0f);
        float s = c.scale();
        float len = (1.65f + 0.55f * p) * s;
        float w = (p > 0.60f ? 0.085f : 0.036f) * s * flash;

        float ang1 = (28.0f + c.tierOrStep() * 37.0f) * Mth.DEG_TO_RAD;
        emitDiamondRibbon(pose, vc, ox, oy, oz, right, up, ang1, len, w,
                col[6], col[7], col[8], flash * 0.95f);
        emitDiamondRibbon(pose, vc, ox, oy, oz, right, up, ang1, len * 1.12f, w * 2.1f,
                col[0], col[1], col[2], flash * 0.58f);
        if (c.tierOrStep() >= 2) {
            emitDiamondRibbon(pose, vc, ox, oy, oz, right, up, ang1 + Mth.HALF_PI * 0.88f, len * 0.92f, w * 0.9f,
                    col[3], col[4], col[5], flash * 0.80f);
        }
    }

    /** Reflected dual-tone crescent slicing sonic roar and flying back toward the dragon's maw. */
    private static void drawSonicBisect(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxCue c, float p) {
        float[] col = palette(EclipseVisualState.BALANCED);
        float ease = easeOutCubic(p);
        float fade = (1.0f - p * p) * 0.92f;
        float s = c.scale();

        // Part 1: bisecting X-cleave at the player's guard point
        float px = (float) (c.x() - cam.x);
        float py = (float) (c.y() - cam.y);
        float pz = (float) (c.z() - cam.z);
        Vector3f right = new Vector3f();
        Vector3f up = new Vector3f();
        billboardBasis(c.x(), c.y(), c.z(), cam, right, up);
        emitRing(pose, vc, px, py, pz, right, up,
                (0.45f + 1.4f * ease) * s, (0.60f + 1.55f * ease) * s,
                col[0], col[1], col[2], fade * 0.75f, 0.0f);
        emitDiamondRibbon(pose, vc, px, py, pz, right, up, 32.0f * Mth.DEG_TO_RAD, 2.2f * s, 0.08f * s * fade,
                col[6], col[7], col[8], fade);

        // Part 2: reflected golden-violet crescent flying from (x,y,z) -> (tx,ty,tz)
        double rx = Mth.lerp(ease, c.x(), c.tx());
        double ry = Mth.lerp(ease, c.y(), c.ty());
        double rz = Mth.lerp(ease, c.z(), c.tz());
        Vector3f dir = new Vector3f((float) (c.tx() - c.x()), (float) (c.ty() - c.y()), (float) (c.tz() - c.z()));
        if (dir.lengthSquared() > 1.0e-4f) {
            dir.normalize();
            Vector3f side = new Vector3f(-dir.z, 0.0f, dir.x);
            if (side.lengthSquared() < 1.0e-5f) side.set(1.0f, 0.0f, 0.0f);
            else side.normalize();
            float fx = (float) (rx - cam.x);
            float fy = (float) (ry - cam.y);
            float fz = (float) (rz - cam.z);
            float arcR = 1.45f * s;
            emitArcRibbon(pose, vc, fx - dir.x * arcR * 0.5f, fy - dir.y * arcR * 0.5f, fz - dir.z * arcR * 0.5f,
                    side, dir, Mth.HALF_PI, -82.0f * Mth.DEG_TO_RAD, 82.0f * Mth.DEG_TO_RAD,
                    arcR, 0.44f * s * fade, col[0], col[1], col[2], fade * 0.85f);
            emitArcRibbon(pose, vc, fx - dir.x * arcR * 0.5f, fy - dir.y * arcR * 0.5f, fz - dir.z * arcR * 0.5f,
                    side, dir, Mth.HALF_PI, -76.0f * Mth.DEG_TO_RAD, 76.0f * Mth.DEG_TO_RAD,
                    arcR * 0.88f, 0.34f * s * fade, col[3], col[4], col[5], fade * 0.80f);
        }
    }

    // ===== Geometry Helpers =====

    private static float easeOutCubic(float t) {
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv;
    }

    private static Vector3f lookVector(float yawDeg, float pitchDeg) {
        float yawRad = -yawDeg * Mth.DEG_TO_RAD - Mth.PI;
        float pitchRad = -pitchDeg * Mth.DEG_TO_RAD;
        float cosP = -Mth.cos(pitchRad);
        return new Vector3f(
                Mth.sin(yawRad) * cosP,
                Mth.sin(pitchRad),
                Mth.cos(yawRad) * cosP).normalize();
    }

    private static void billboardBasis(double x, double y, double z, Vec3 cam,
                                       Vector3f right, Vector3f up) {
        Vector3f toCam = new Vector3f((float) (cam.x - x), (float) (cam.y - y), (float) (cam.z - z));
        if (toCam.lengthSquared() < 1.0e-6f) {
            right.set(1.0f, 0.0f, 0.0f);
            up.set(0.0f, 1.0f, 0.0f);
            return;
        }
        toCam.normalize();
        Vector3f refUp = Math.abs(toCam.y) > 0.94f ? new Vector3f(1.0f, 0.0f, 0.0f) : new Vector3f(0.0f, 1.0f, 0.0f);
        right.set(refUp).cross(toCam).normalize();
        up.set(toCam).cross(right).normalize();
    }

    private static void emitRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 Vector3f right, Vector3f up, float rIn, float rOut,
                                 float r, float g, float b, float aIn, float aOut) {
        float inner = Math.max(0.02f, rIn);
        float outer = Math.max(inner + 0.01f, rOut);
        for (int i = 0; i < RING_SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / RING_SEGMENTS;
            float a1 = (i + 1) * Mth.TWO_PI / RING_SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;
            vc.vertex(pose, cx + x0 * inner, cy + y0 * inner, cz + z0 * inner).color(r, g, b, aIn).endVertex();
            vc.vertex(pose, cx + x0 * outer, cy + y0 * outer, cz + z0 * outer).color(r, g, b, aOut).endVertex();
            vc.vertex(pose, cx + x1 * outer, cy + y1 * outer, cz + z1 * outer).color(r, g, b, aOut).endVertex();
            vc.vertex(pose, cx + x1 * inner, cy + y1 * inner, cz + z1 * inner).color(r, g, b, aIn).endVertex();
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
            float s0p = Mth.sin(t0 * Mth.PI);
            float s1p = Mth.sin(t1 * Mth.PI);
            float w0 = peakWidth * (0.85f * s0p * s0p + 0.15f * s0p);
            float w1 = peakWidth * (0.85f * s1p * s1p + 0.15f * s1p);

            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float x0 = right.x * c0 + up.x * s0, y0 = right.y * c0 + up.y * s0, z0 = right.z * c0 + up.z * s0;
            float x1 = right.x * c1 + up.x * s1, y1 = right.y * c1 + up.y * s1, z1 = right.z * c1 + up.z * s1;

            float rIn0 = Math.max(0.04f, radius - w0 * 0.55f);
            float rOut0 = radius + w0 * 0.45f;
            float rIn1 = Math.max(0.04f, radius - w1 * 0.55f);
            float rOut1 = radius + w1 * 0.45f;

            vc.vertex(pose, cx + x0 * rIn0, cy + y0 * rIn0, cz + z0 * rIn0).color(r, g, b, 0.0f).endVertex();
            vc.vertex(pose, cx + x0 * rOut0, cy + y0 * rOut0, cz + z0 * rOut0).color(r, g, b, a * s0p).endVertex();
            vc.vertex(pose, cx + x1 * rOut1, cy + y1 * rOut1, cz + z1 * rOut1).color(r, g, b, a * s1p).endVertex();
            vc.vertex(pose, cx + x1 * rIn1, cy + y1 * rIn1, cz + z1 * rIn1).color(r, g, b, 0.0f).endVertex();
        }
    }

    private static void emitDiamondRibbon(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          Vector3f right, Vector3f up, float angle, float halfLen, float halfW,
                                          float r, float g, float b, float a) {
        float ca = Mth.cos(angle), sa = Mth.sin(angle);
        float dx = right.x * ca + up.x * sa;
        float dy = right.y * ca + up.y * sa;
        float dz = right.z * ca + up.z * sa;
        float nx = -right.x * sa + up.x * ca;
        float ny = -right.y * sa + up.y * ca;
        float nz = -right.z * sa + up.z * ca;

        vc.vertex(pose, cx - dx * halfLen, cy - dy * halfLen, cz - dz * halfLen).color(r, g, b, 0.0f).endVertex();
        vc.vertex(pose, cx + nx * halfW, cy + ny * halfW, cz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx + dx * halfLen, cy + dy * halfLen, cz + dz * halfLen).color(r, g, b, 0.0f).endVertex();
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
        float mx = cx + dx * (startDist + len * 0.42f), my = cy + dy * (startDist + len * 0.42f), mz = cz + dz * (startDist + len * 0.42f);
        float ex = cx + dx * (startDist + len), ey = cy + dy * (startDist + len), ez = cz + dz * (startDist + len);

        vc.vertex(pose, sx, sy, sz).color(r, g, b, 0.0f).endVertex();
        vc.vertex(pose, mx + nx * halfW, my + ny * halfW, mz + nz * halfW).color(r, g, b, a).endVertex();
        vc.vertex(pose, ex, ey, ez).color(r, g, b, 0.0f).endVertex();
        vc.vertex(pose, mx - nx * halfW, my - ny * halfW, mz - nz * halfW).color(r, g, b, a).endVertex();
    }
}
