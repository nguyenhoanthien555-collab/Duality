package com.ember.duality.dawnseraph.client;

import com.ember.duality.Duality;
import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.dawnseraph.SolarielVfxPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pure 3D depth-tested volumetric light-streak VFX renderer for Dawn Seraph (Solariel).
 *
 * <p>Rendered during {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES} (before clouds &amp; water)
 * using {@link DualityVfxRenderTypes#DARK_STREAK} and {@link DualityVfxRenderTypes#ADD_STREAK}
 * ({@code LEQUAL_DEPTH_TEST}, zero flat glowing PNG slabs, zero wall/cloud bleed-through).
 * Inspired by Elden Ring (Miquella) &amp; ULTRAKILL (Gabriel): razor-thin golden hairlines,
 * faceted 3D diamond spears, clean armillary wire-rings, and high-contrast crescent sweeps.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DawnSeraphVfxRenderer {

    private static final int MAX_ACTIVE = 32;
    private static final double CULL_DIST_SQ = 96.0 * 96.0;

    private static final float INK_R = 0.06f, INK_G = 0.04f, INK_B = 0.14f;
    private static final float WHITE_R = 1.00f, WHITE_G = 0.99f, WHITE_B = 0.95f;
    private static final float GOLD_R = 0.98f, GOLD_G = 0.82f, GOLD_B = 0.42f;
    private static final float AMBER_R = 1.00f, AMBER_G = 0.64f, AMBER_B = 0.24f;
    private static final float CYAN_R = 0.56f, CYAN_G = 0.88f, CYAN_B = 1.00f;
    private static final float AMETHYST_R = 0.72f, AMETHYST_G = 0.46f, AMETHYST_B = 1.00f;

    private static final List<Fx> ACTIVE = new CopyOnWriteArrayList<>();
    private static final List<Fx> VISIBLE_SCRATCH = new ArrayList<>(MAX_ACTIVE);
    private static final List<Fx> EXPIRED_SCRATCH = new ArrayList<>(16);

    private record Fx(byte kind, double x, double y, double z, double tx, double ty, double tz,
                      float param, long startTick, int lifeTicks) {}

    private DawnSeraphVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, float param) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        int life = switch (kind) {
            case SolarielVfxPacket.KIND_SWEEP -> 20;
            case SolarielVfxPacket.KIND_THRUST -> 22;
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> 24;
            case SolarielVfxPacket.KIND_PYLON_BEAM -> 16;
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> 32;
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> 54;
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> 20;
            case SolarielVfxPacket.KIND_PHASE_PUSH -> 20;
            case SolarielVfxPacket.KIND_CROSS_LANCE -> 32;
            case SolarielVfxPacket.KIND_PILLAR_RING -> 34;
            case SolarielVfxPacket.KIND_AEGIS_DOME -> 20;
            case SolarielVfxPacket.KIND_SKY_MANDALA -> 44;
            default -> 16;
        };
        ACTIVE.add(new Fx(kind, x, y, z, tx, ty, tz, param, now, life));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        Matrix4f mat = event.getPoseStack().last().pose();

        VISIBLE_SCRATCH.clear();
        EXPIRED_SCRATCH.clear();
        for (Fx fx : ACTIVE) {
            float rawAge = (now - fx.startTick) + partial;
            if (now + 2 < fx.startTick || rawAge >= fx.lifeTicks) {
                EXPIRED_SCRATCH.add(fx);
                continue;
            }
            double dx = fx.x - cam.x, dy = fx.y - cam.y, dz = fx.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) continue;
            VISIBLE_SCRATCH.add(fx);
        }
        if (!EXPIRED_SCRATCH.isEmpty()) ACTIVE.removeAll(EXPIRED_SCRATCH);
        if (VISIBLE_SCRATCH.isEmpty()) return;
        List<Fx> visible = VISIBLE_SCRATCH;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // PASS 1: Dark-obsidian inner razor cores for daylight readability
        VertexConsumer darkVc = buffers.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        for (Fx fx : visible) {
            float age = (now - fx.startTick) + partial;
            float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
            float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
            float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);
            switch (fx.kind) {
                case SolarielVfxPacket.KIND_SWEEP -> {
                    if (t >= 0.62F) {
                        float s = (t - 0.62F) / 0.38F;
                        float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                        float rad = Math.max(3.2F, fx.param) * (0.90F + 0.14F * easeOut(s));
                        emitRazorCrescent(mat, darkVc, ox, oy + 0.10F, oz, yaw, rad, 0.62F, 148.0F, 0.06F,
                                INK_R, INK_G, INK_B, (1.0F - s * s) * 0.66F);
                    }
                }
                case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d < 0.05F) break;
                    float ht = t < 0.58F ? 0.0F : easeOut((t - 0.58F) / 0.42F);
                    float hx = Mth.lerp(ht, ox, ex), hy = Mth.lerp(ht, oy, ey), hz = Mth.lerp(ht, oz, ez);
                    emitDiamondSpear(mat, darkVc, hx, hy, hz, dx / d, dy / d, dz / d, 2.55F, 0.14F,
                            INK_R, INK_G, INK_B, (1.0F - t * t) * 0.72F);
                }
                case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                    if (t >= 0.80F) {
                        float s = (t - 0.80F) / 0.20F;
                        emitRibbon(mat, darkVc, ox, oy, oz, ox, oy + 26.0F, oz, 1.35F, 0.65F,
                                INK_R, INK_G, INK_B, (1.0F - s) * 0.42F, 0.0F);
                    }
                }
                default -> {}
            }
        }
        buffers.endBatch(DualityVfxRenderTypes.DARK_STREAK);

        // PASS 2: Crisp additive razor light-streaks, hairline telegraphs & armillary wire-rings
        VertexConsumer addVc = buffers.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        for (Fx fx : visible) {
            float age = (now - fx.startTick) + partial;
            float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
            float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
            float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);

            switch (fx.kind) {
                case SolarielVfxPacket.KIND_SWEEP -> {
                    float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                    float rad = Math.max(3.2F, fx.param);
                    if (t < 0.62F) {
                        float p = t / 0.62F;
                        emitArcHairline(mat, addVc, ox, oy + 0.08F, oz, yaw, rad, 148.0F, 0.065F,
                                GOLD_R, GOLD_G, GOLD_B, 0.48F + 0.36F * p);
                        emitArcHairline(mat, addVc, ox, oy + 0.10F, oz, yaw, Math.max(0.4F, rad * p), 148.0F, 0.045F,
                                p > 0.85F ? WHITE_R : AMBER_R, p > 0.85F ? WHITE_G : AMBER_G, p > 0.85F ? WHITE_B : AMBER_B, 0.72F);
                    } else {
                        float s = (t - 0.62F) / 0.38F;
                        float f = 1.0F - s * s;
                        float r = rad * (0.90F + 0.14F * easeOut(s));
                        emitRazorCrescent(mat, addVc, ox, oy + 0.14F, oz, yaw, r, 0.72F, 152.0F, 0.06F,
                                GOLD_R, GOLD_G, GOLD_B, f * 0.88F);
                        emitRazorCrescent(mat, addVc, ox, oy + 0.18F, oz, yaw, r + 0.06F, 0.14F, 142.0F, 0.06F,
                                WHITE_R, WHITE_G, WHITE_B, f * 0.96F);
                    }
                }
                case SolarielVfxPacket.KIND_THRUST -> {
                    if (t < 0.66F) {
                        float p = t / 0.66F;
                        emitRibbon(mat, addVc, ox, oy, oz, ex, ey, ez, 0.045F, 0.045F,
                                p > 0.84F ? WHITE_R : GOLD_R, p > 0.84F ? WHITE_G : GOLD_G, p > 0.84F ? WHITE_B : GOLD_B,
                                0.55F + 0.35F * p, 0.45F + 0.35F * p);
                    } else {
                        float s = (t - 0.66F) / 0.34F;
                        float f = 1.0F - s * s;
                        float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                        float d = Math.max(0.05F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                        emitRibbon(mat, addVc, ox, oy, oz, ex, ey, ez, 0.34F * f, 0.08F * f, GOLD_R, GOLD_G, GOLD_B, f * 0.78F, f * 0.35F);
                        emitRibbon(mat, addVc, ox, oy, oz, ex, ey, ez, 0.11F * f, 0.03F * f, WHITE_R, WHITE_G, WHITE_B, f * 0.96F, f * 0.60F);
                        emitDiamondSpear(mat, addVc, ex, ey, ez, dx / d, dy / d, dz / d, 2.8F, 0.16F, WHITE_R, WHITE_G, WHITE_B, f * 0.92F);
                    }
                }
                case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                    float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                    float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d < 0.05F) break;
                    float fx0 = dx / d, fy0 = dy / d, fz0 = dz / d;
                    if (t < 0.58F) {
                        float p = t / 0.58F;
                        emitRibbon(mat, addVc, ox, oy, oz, ex, ey, ez, 0.025F, 0.020F, GOLD_R, GOLD_G, GOLD_B, 0.28F + 0.30F * p, 0.18F);
                        emitDiamondSpear(mat, addVc, ox, oy, oz, fx0, fy0, fz0, 2.4F, 0.12F, GOLD_R, GOLD_G, GOLD_B, 0.85F);
                    } else {
                        float s = (t - 0.58F) / 0.42F;
                        float ht = easeOut(s);
                        float hx = Mth.lerp(ht, ox, ex), hy = Mth.lerp(ht, oy, ey), hz = Mth.lerp(ht, oz, ez);
                        float f = 1.0F - s * s;
                        emitRibbon(mat, addVc, ox, oy, oz, hx, hy, hz, 0.015F, 0.075F, GOLD_R, GOLD_G, GOLD_B, 0.0F, f * 0.72F);
                        emitDiamondSpear(mat, addVc, hx, hy, hz, fx0, fy0, fz0, 2.5F, 0.12F, WHITE_R, WHITE_G, WHITE_B, f * 0.96F);
                    }
                }
                case SolarielVfxPacket.KIND_PYLON_BEAM -> {
                    float f = (float) Math.sin(t * Math.PI);
                    emitRibbon(mat, addVc, ox, oy, oz, ex, ey, ez, 0.11F, 0.11F, GOLD_R, GOLD_G, GOLD_B, f * 0.65F, f * 0.65F);
                    emitRibbon(mat, addVc, ox, oy, oz, ex, ey, ez, 0.04F, 0.04F, WHITE_R, WHITE_G, WHITE_B, f * 0.90F, f * 0.90F);
                }
                case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                    float rad = Math.max(1.6F, fx.param);
                    if (t < 0.76F) {
                        float p = t / 0.76F;
                        emitThinFlatRing(mat, addVc, ox, oy + 0.08F, oz, rad, 0.065F, 28, GOLD_R, GOLD_G, GOLD_B, 0.55F + 0.35F * p);
                        emitThinFlatRing(mat, addVc, ox, oy + 0.10F, oz, Math.max(0.2F, rad * p), 0.042F, 24,
                                p > 0.85F ? WHITE_R : AMBER_R, p > 0.85F ? WHITE_G : AMBER_G, p > 0.85F ? WHITE_B : AMBER_B, 0.72F);
                        emitRibbon(mat, addVc, ox, oy + 0.1F, oz, ox, oy + 20.0F, oz, 0.032F, 0.015F, GOLD_R, GOLD_G, GOLD_B, 0.25F + 0.35F * p, 0.0F);
                    } else {
                        float s = (t - 0.76F) / 0.24F;
                        float f = 1.0F - s * s;
                        emitRibbon(mat, addVc, ox, oy, oz, ox, oy + 22.0F, oz, 0.65F * f, 0.18F * f, GOLD_R, GOLD_G, GOLD_B, f * 0.88F, 0.0F);
                        emitRibbon(mat, addVc, ox, oy, oz, ox, oy + 22.0F, oz, 0.22F * f, 0.06F * f, WHITE_R, WHITE_G, WHITE_B, f, 0.0F);
                        emitThinFlatRing(mat, addVc, ox, oy + 0.12F, oz, rad * (0.85F + 0.45F * easeOut(s)), 0.09F, 28, WHITE_R, WHITE_G, WHITE_B, f * 0.90F);
                        emitStarBurst(mat, addVc, ox, oy + 0.35F, oz, 8, rad * 1.15F, 0.055F, age * 0.1F, GOLD_R, GOLD_G, GOLD_B, f * 0.82F);
                    }
                }
                case SolarielVfxPacket.KIND_CROSS_LANCE -> {
                    float rad = Math.max(2.6F, fx.param);
                    if (t < 0.70F) {
                        float p = t / 0.70F;
                        float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                        for (int k = 0; k < 2; k++) {
                            float a = yaw + (k == 0 ? 0.785F : -0.785F);
                            float dx = Mth.cos(a) * rad, dz = Mth.sin(a) * rad;
                            emitRibbon(mat, addVc, ox - dx, oy + 0.15F, oz - dz, ox + dx, oy + 0.15F, oz + dz,
                                    0.055F, 0.055F, p > 0.85F ? WHITE_R : GOLD_R, p > 0.85F ? WHITE_G : GOLD_G, p > 0.85F ? WHITE_B : GOLD_B, 0.72F, 0.72F);
                        }
                    } else {
                        float s = (t - 0.70F) / 0.30F;
                        float f = 1.0F - s * s;
                        float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                        for (int k = 0; k < 2; k++) {
                            float a = yaw + (k == 0 ? 0.785F : -0.785F);
                            float dx = Mth.cos(a) * rad, dz = Mth.sin(a) * rad;
                            emitRibbon(mat, addVc, ox - dx, oy + 0.25F, oz - dz, ox + dx, oy + 0.25F, oz + dz,
                                    0.42F * f, 0.42F * f, GOLD_R, GOLD_G, GOLD_B, f * 0.88F, f * 0.88F);
                            emitRibbon(mat, addVc, ox - dx, oy + 0.28F, oz - dz, ox + dx, oy + 0.28F, oz + dz,
                                    0.13F * f, 0.13F * f, WHITE_R, WHITE_G, WHITE_B, f, f);
                        }
                    }
                }
                case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                    float rad = Math.max(5.5F, fx.param);
                    if (t < 0.80F) {
                        float p = t / 0.80F;
                        emitThinFlatRing(mat, addVc, ox, oy + 0.12F, oz, rad, 0.095F, 40, GOLD_R, GOLD_G, GOLD_B, 0.55F + 0.35F * p);
                        emitThinFlatRing(mat, addVc, ox, oy + 0.15F, oz, Math.max(0.4F, rad * p), 0.065F, 32,
                                p > 0.86F ? WHITE_R : AMBER_R, p > 0.86F ? WHITE_G : AMBER_G, p > 0.86F ? WHITE_B : AMBER_B, 0.80F);
                        // Soaring armillary halo rings overhead (clean airy wire geometry)
                        emitThinFlatRing(mat, addVc, ox, oy + 12.0F, oz, rad * 0.65F, 0.09F, 32, GOLD_R, GOLD_G, GOLD_B, 0.52F + 0.35F * p);
                        emitThinFlatRing(mat, addVc, ox, oy + 12.8F, oz, rad * 0.42F, 0.065F, 24, WHITE_R, WHITE_G, WHITE_B, 0.48F + 0.40F * p);
                        emitRibbon(mat, addVc, ox, oy + 0.1F, oz, ox, oy + 26.0F, oz, 0.08F + 0.10F * p, 0.03F, WHITE_R, WHITE_G, WHITE_B, 0.42F + 0.45F * p, 0.0F);
                    } else {
                        float s = (t - 0.80F) / 0.20F;
                        float f = 1.0F - s * s;
                        emitRibbon(mat, addVc, ox, oy, oz, ox, oy + 26.0F, oz, 1.15F * f, 0.40F * f, GOLD_R, GOLD_G, GOLD_B, f * 0.90F, 0.0F);
                        emitRibbon(mat, addVc, ox, oy, oz, ox, oy + 26.0F, oz, 0.42F * f, 0.14F * f, WHITE_R, WHITE_G, WHITE_B, f, 0.0F);
                        emitThinFlatRing(mat, addVc, ox, oy + 0.18F, oz, rad * (0.9F + 0.55F * easeOut(s)), 0.14F, 40, WHITE_R, WHITE_G, WHITE_B, f * 0.95F);
                        emitStarBurst(mat, addVc, ox, oy + 0.55F, oz, 12, rad * 1.25F, 0.09F, age * 0.09F, GOLD_R, GOLD_G, GOLD_B, f * 0.88F);
                    }
                }
                case SolarielVfxPacket.KIND_SKY_MANDALA -> {
                    float env = Math.min(1.0F, t * 4.5F) * (1.0F - t * t);
                    float r = Math.max(4.5F, fx.param) * (0.45F + 0.55F * easeOut(Math.min(1.0F, t * 2.5F)));
                    float spin = age * 0.06F;
                    emitThinFlatRing(mat, addVc, ox, oy, oz, r, 0.095F, 36, GOLD_R, GOLD_G, GOLD_B, env * 0.86F);
                    emitThinFlatRing(mat, addVc, ox, oy + 0.3F, oz, r * 0.68F, 0.065F, 28, CYAN_R, CYAN_G, CYAN_B, env * 0.72F);
                    for (int i = 0; i < 8; i++) {
                        float a = spin + i * (Mth.TWO_PI / 8.0F);
                        emitRibbon(mat, addVc, ox + Mth.cos(a) * r * 0.35F, oy, oz + Mth.sin(a) * r * 0.35F,
                                ox + Mth.cos(a) * r * 1.08F, oy, oz + Mth.sin(a) * r * 1.08F,
                                0.036F, 0.012F, WHITE_R, WHITE_G, WHITE_B, env * 0.68F, 0.0F);
                    }
                }
                case SolarielVfxPacket.KIND_PILLAR_RING -> {
                    float f = (float) Math.sin(t * Math.PI);
                    float r = Math.max(3.0F, fx.param);
                    emitThinFlatRing(mat, addVc, ox, oy + 0.14F, oz, r, 0.08F, 32, GOLD_R, GOLD_G, GOLD_B, f * 0.80F);
                    for (int i = 0; i < 6; i++) {
                        float a = i * (Mth.TWO_PI / 6.0F) + age * 0.05F;
                        float px = ox + Mth.cos(a) * r, pz = oz + Mth.sin(a) * r;
                        emitRibbon(mat, addVc, px, oy, pz, px, oy + 7.5F, pz, 0.16F, 0.04F, GOLD_R, GOLD_G, GOLD_B, f * 0.72F, 0.0F);
                    }
                }
                case SolarielVfxPacket.KIND_AEGIS_SHATTER -> {
                    float f = 1.0F - t * t;
                    emitThinFlatRing(mat, addVc, ox, oy + 0.5F, oz, 1.0F + easeOut(t) * 5.2F, 0.10F, 32, AMETHYST_R, AMETHYST_G, AMETHYST_B, f * 0.90F);
                    emitStarBurst(mat, addVc, ox, oy + 1.0F, oz, 12, 1.4F + easeOut(t) * 4.0F, 0.075F, age * 0.12F, WHITE_R, WHITE_G, WHITE_B, f * 0.88F);
                }
                case SolarielVfxPacket.KIND_PHASE_PUSH -> {
                    float f = 1.0F - t * t;
                    emitThinFlatRing(mat, addVc, ox, oy + 0.25F, oz, 1.5F + easeOut(t) * 8.5F, 0.14F, 40, GOLD_R, GOLD_G, GOLD_B, f * 0.90F);
                    emitThinFlatRing(mat, addVc, ox, oy + 0.55F, oz, 1.0F + easeOut(t) * 6.5F, 0.08F, 36, WHITE_R, WHITE_G, WHITE_B, f * 0.80F);
                }
                case SolarielVfxPacket.KIND_AEGIS_DOME -> {
                    float f = (float) Math.sin(t * Math.PI);
                    float r = Math.max(2.2F, fx.param);
                    for (int i = 0; i < 3; i++) {
                        emitThinFlatRing(mat, addVc, ox, oy + 0.4F + i * 1.1F, oz, r * (1.0F - i * 0.18F), 0.055F, 28,
                                CYAN_R, CYAN_G, CYAN_B, f * 0.72F);
                    }
                }
                default -> {}
            }
        }
        buffers.endBatch(DualityVfxRenderTypes.ADD_STREAK);
    }

    private static void emitDiamondSpear(Matrix4f mat, VertexConsumer vc,
                                         float tipX, float tipY, float tipZ,
                                         float fx, float fy, float fz,
                                         float len, float hw,
                                         float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;
        float mx = tipX - fx * (len * 0.72F), my = tipY - fy * (len * 0.72F), mz = tipZ - fz * (len * 0.72F);
        float px = tipX - fx * len, py = tipY - fy * len, pz = tipZ - fz * len;
        quad(mat, vc, mx + ux * hw, my + uy * hw, mz + uz * hw, mx + vx * hw, my + vy * hw, mz + vz * hw, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a);
        quad(mat, vc, mx + vx * hw, my + vy * hw, mz + vz * hw, mx - ux * hw, my - uy * hw, mz - uz * hw, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.85F);
        quad(mat, vc, mx - ux * hw, my - uy * hw, mz - uz * hw, mx - vx * hw, my - vy * hw, mz - vz * hw, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.78F);
        quad(mat, vc, mx - vx * hw, my - vy * hw, mz - vz * hw, mx + ux * hw, my + uy * hw, mz + uz * hw, tipX, tipY, tipZ, tipX, tipY, tipZ, r, g, b, a * 0.92F);
        emitRibbon(mat, vc, px, py, pz, mx, my, mz, hw * 0.25F, hw * 0.55F, r, g, b, a * 0.45F, a);
    }

    private static void emitRazorCrescent(Matrix4f mat, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          float aimYaw, float radius, float maxBand, float arcDeg,
                                          float tiltRad, float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        int segs = 26;
        float arc = (float) Math.toRadians(arcDeg);
        float start = aimYaw - arc * 0.5F;
        for (int i = 0; i < segs; i++) {
            float f0 = (float) i / segs, f1 = (float) (i + 1) / segs;
            float u0 = f0 * 2.0F - 1.0F, u1 = f1 * 2.0F - 1.0F;
            float w0 = maxBand * (float) Math.pow(Math.max(0.0F, 1.0F - u0 * u0), 1.65);
            float w1 = maxBand * (float) Math.pow(Math.max(0.0F, 1.0F - u1 * u1), 1.65);
            float a0 = start + f0 * arc, a1 = start + f1 * arc;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float y0 = cy + u0 * tiltRad * radius, y1 = cy + u1 * tiltRad * radius;
            float ea0 = a * (1.0F - Math.abs(u0) * 0.65F), ea1 = a * (1.0F - Math.abs(u1) * 0.65F);
            vc.vertex(mat, cx + c0 * Math.max(0.1F, radius - w0), y0, cz + s0 * Math.max(0.1F, radius - w0)).color(r, g, b, ea0 * 0.14F).endVertex();
            vc.vertex(mat, cx + c0 * radius, y0, cz + s0 * radius).color(r, g, b, ea0).endVertex();
            vc.vertex(mat, cx + c1 * radius, y1, cz + s1 * radius).color(r, g, b, ea1).endVertex();
            vc.vertex(mat, cx + c1 * Math.max(0.1F, radius - w1), y1, cz + s1 * Math.max(0.1F, radius - w1)).color(r, g, b, ea1 * 0.14F).endVertex();
        }
    }

    private static void emitArcHairline(Matrix4f mat, VertexConsumer vc, float cx, float y, float cz,
                                        float aimYaw, float radius, float arcDeg, float width,
                                        float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        int segs = 24;
        float arc = (float) Math.toRadians(arcDeg);
        float start = aimYaw - arc * 0.5F;
        float rIn = Math.max(0.05F, radius - width);
        for (int i = 0; i < segs; i++) {
            float a0 = start + arc * i / segs, a1 = start + arc * (i + 1) / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, cx + c0 * rIn, y, cz + s0 * rIn).color(r, g, b, a * 0.4F).endVertex();
            vc.vertex(mat, cx + c0 * radius, y, cz + s0 * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + c1 * radius, y, cz + s1 * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + c1 * rIn, y, cz + s1 * rIn).color(r, g, b, a * 0.4F).endVertex();
        }
    }

    private static void emitThinFlatRing(Matrix4f mat, VertexConsumer vc, float cx, float y, float cz,
                                         float radius, float width, int segs,
                                         float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        float rIn = Math.max(0.05F, radius - width);
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, cx + c0 * rIn, y, cz + s0 * rIn).color(r, g, b, a * 0.45F).endVertex();
            vc.vertex(mat, cx + c0 * radius, y, cz + s0 * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + c1 * radius, y, cz + s1 * radius).color(r, g, b, a).endVertex();
            vc.vertex(mat, cx + c1 * rIn, y, cz + s1 * rIn).color(r, g, b, a * 0.45F).endVertex();
        }
    }

    private static void emitStarBurst(Matrix4f mat, VertexConsumer vc, float cx, float cy, float cz,
                                      int rays, float len, float halfW, float spin,
                                      float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        for (int i = 0; i < rays; i++) {
            float az = spin + i * (Mth.TWO_PI / rays);
            float el = ((i % 3) - 1) * 0.50F;
            float ce = Mth.cos(el);
            emitRibbon(mat, vc, cx, cy, cz,
                    cx + Mth.cos(az) * ce * len, cy + Mth.sin(el) * len, cz + Mth.sin(az) * ce * len,
                    halfW, 0.008F, r, g, b, a, 0.0F);
        }
    }

    private static void emitRibbon(Matrix4f mat, VertexConsumer vc,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float w0, float w1,
                                   float r, float g, float b, float a0, float a1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4F) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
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
        float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - u * u * u;
    }
}
