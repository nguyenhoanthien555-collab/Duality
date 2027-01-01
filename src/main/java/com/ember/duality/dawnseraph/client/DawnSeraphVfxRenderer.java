package com.ember.duality.dawnseraph.client;

import com.ember.duality.Duality;
import com.ember.duality.client.vfx.DualityVfxRenderTypes;
import com.ember.duality.dawnseraph.SolarielVfxPacket;
import com.ember.duality.dawnseraph.SolarielTiming;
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
 * Pure 3D depth-tested Heavenly Judgment VFX renderer for Dawn Seraph (Solariel).
 *
 * <p>Rendered during {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES} (before clouds &amp; water)
 * across three explicit passes:
 * <ol>
 *   <li>{@link DualityVfxRenderTypes#SOLID_STREAK}: Opaque forged pearl-white &amp; burnished-gold
 *       3D angelic lances and crystal shatter shards with directional facet shading.</li>
 *   <li>{@link DualityVfxRenderTypes#DARK_STREAK}: Deep royal-indigo contrast rims &amp; cathedral
 *       seal outlines for razor daylight readability against bright skies.</li>
 *   <li>{@link DualityVfxRenderTypes#ADD_STREAK}: Towering 8-sided volumetric pillars of heaven,
 *       counter-spiraling golden helices, 3-axis Ophanim armillary halo wheels, 14m-tall vertical
 *       cathedral light walls, shockwave rings, and feathered sparks.</li>
 * </ol>
 * Zero wall/cloud bleed-through, zero flat PNG slabs, and zero per-frame heap allocations.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DawnSeraphVfxRenderer {

    private static final int MAX_ACTIVE = 48;
    private static final double CULL_DIST_SQ = 128.0 * 128.0;

    // Heavenly Cathedral Palette: Pearl-Alabaster, Burnished Gold, Molten Amber, Celestial Sanctuary Cyan, Royal Indigo
    private static final float INK_R = 0.08f, INK_G = 0.05f, INK_B = 0.18f;
    private static final float WHITE_R = 1.00f, WHITE_G = 0.99f, WHITE_B = 0.95f;
    private static final float PEARL_R = 0.98f, PEARL_G = 0.97f, PEARL_B = 0.92f;
    private static final float ALABASTER_R = 0.90f, ALABASTER_G = 0.86f, ALABASTER_B = 0.74f;
    private static final float GOLD_R = 0.98f, GOLD_G = 0.84f, GOLD_B = 0.44f;
    private static final float AMBER_R = 1.00f, AMBER_G = 0.66f, AMBER_B = 0.22f;
    private static final float SANCTUARY_R = 0.62f, SANCTUARY_G = 0.95f, SANCTUARY_B = 1.00f;
    private static final float CYAN_R = 0.50f, CYAN_G = 0.86f, CYAN_B = 1.00f;
    private static final float AMETHYST_R = 0.76f, AMETHYST_G = 0.48f, AMETHYST_B = 1.00f;

    private static final float[] SHADE_4 = {1.00f, 0.86f, 0.72f, 0.92f};
    private static final float[] SHADE_6 = {1.00f, 0.92f, 0.78f, 0.70f, 0.80f, 0.94f};

    private static final List<Fx> ACTIVE = new CopyOnWriteArrayList<>();
    private static final List<Fx> VISIBLE_SCRATCH = new ArrayList<>(MAX_ACTIVE);
    private static final List<Fx> EXPIRED_SCRATCH = new ArrayList<>(24);

    private record Fx(int casterId, byte kind, double x, double y, double z, double tx, double ty, double tz,
                      float param, long startTick, int lifeTicks) {}

    private DawnSeraphVfxRenderer() {}

    public static void enqueue(int casterId, byte kind, double x, double y, double z,
                               double tx, double ty, double tz, float param) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        if (kind == SolarielVfxPacket.KIND_CANCEL) {
            ACTIVE.removeIf(fx -> fx.casterId == casterId && switch (fx.kind) {
                case SolarielVfxPacket.KIND_SWEEP, SolarielVfxPacket.KIND_THRUST,
                        SolarielVfxPacket.KIND_HALO_BARRAGE, SolarielVfxPacket.KIND_ZENITH_RAIN,
                        SolarielVfxPacket.KIND_DAWN_JUDGMENT, SolarielVfxPacket.KIND_SKY_MANDALA,
                        SolarielVfxPacket.KIND_PILLAR_RING, SolarielVfxPacket.KIND_CROSS_LANCE,
                        SolarielVfxPacket.KIND_FEATHER_STORM, SolarielVfxPacket.KIND_PRISM_BEAM,
                        SolarielVfxPacket.KIND_DIVE_JUDGMENT -> true;
                default -> false;
            });
            return;
        }
        if (kind == SolarielVfxPacket.KIND_RAIN_FOLLOWUP) {
            kind = SolarielVfxPacket.KIND_ZENITH_RAIN;
            now--; // Follow-up counter is decremented on its spawn tick.
        }
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        int life = switch (kind) {
            case SolarielVfxPacket.KIND_SWEEP -> 2 * SolarielTiming.SWEEP;
            case SolarielVfxPacket.KIND_THRUST -> 2 * SolarielTiming.THRUST;
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> 34;
            case SolarielVfxPacket.KIND_PYLON_BEAM -> SolarielTiming.HEAL_INTERVAL;
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> 38;
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> 64;
            case SolarielVfxPacket.KIND_SKY_MANDALA -> 64;
            case SolarielVfxPacket.KIND_PILLAR_RING -> 44;
            case SolarielVfxPacket.KIND_CROSS_LANCE -> 36;
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> 24;
            case SolarielVfxPacket.KIND_PHASE_PUSH -> 26;
            case SolarielVfxPacket.KIND_AEGIS_DOME -> 24;
            case SolarielVfxPacket.KIND_FEATHER_STORM -> SolarielTiming.FEATHER_TOTAL + 8;
            case SolarielVfxPacket.KIND_PRISM_BEAM -> SolarielTiming.PRISM_TOTAL;
            case SolarielVfxPacket.KIND_DIVE_JUDGMENT -> SolarielTiming.DIVE_TOTAL + 6;
            case SolarielVfxPacket.KIND_PYLON_PULSE -> SolarielTiming.PYLON_PULSE_DURATION;
            case SolarielVfxPacket.KIND_PYLON_BACKLASH -> 22;
            default -> 20;
        };
        ACTIVE.add(new Fx(casterId, kind, x, y, z, tx, ty, tz, param, now, life));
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
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) {
                double tdx = fx.tx - cam.x, tdy = fx.ty - cam.y, tdz = fx.tz - cam.z;
                if (tdx * tdx + tdy * tdy + tdz * tdz > CULL_DIST_SQ) {
                    continue;
                }
            }
            VISIBLE_SCRATCH.add(fx);
        }
        if (!EXPIRED_SCRATCH.isEmpty()) ACTIVE.removeAll(EXPIRED_SCRATCH);
        if (VISIBLE_SCRATCH.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // PASS 1: Opaque sculpted 3D angelic lances & solid gilded details (SOLID_STREAK)
        VertexConsumer solidVc = buffers.getBuffer(DualityVfxRenderTypes.SOLID_STREAK);
        for (int i = 0, n = VISIBLE_SCRATCH.size(); i < n; i++) {
            Fx fx = VISIBLE_SCRATCH.get(i);
            float age = (now - fx.startTick) + partial;
            float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
            renderSolidPass(mat, solidVc, fx, cam, age, t);
        }
        buffers.endBatch(DualityVfxRenderTypes.SOLID_STREAK);

        // PASS 2: Deep royal-indigo contrast rims for razor daylight readability (DARK_STREAK)
        VertexConsumer darkVc = buffers.getBuffer(DualityVfxRenderTypes.DARK_STREAK);
        for (int i = 0, n = VISIBLE_SCRATCH.size(); i < n; i++) {
            Fx fx = VISIBLE_SCRATCH.get(i);
            float age = (now - fx.startTick) + partial;
            float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
            renderDarkPass(mat, darkVc, fx, cam, age, t);
        }
        buffers.endBatch(DualityVfxRenderTypes.DARK_STREAK);

        // PASS 3: Volumetric 8-sided light pillars, spiraling helices, Ophanim halo wheels, vertical light walls (ADD_STREAK)
        VertexConsumer addVc = buffers.getBuffer(DualityVfxRenderTypes.ADD_STREAK);
        for (int i = 0, n = VISIBLE_SCRATCH.size(); i < n; i++) {
            Fx fx = VISIBLE_SCRATCH.get(i);
            float age = (now - fx.startTick) + partial;
            float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
            renderAdditivePass(mat, addVc, fx, cam, age, t);
        }
        buffers.endBatch(DualityVfxRenderTypes.ADD_STREAK);
    }

    // =========================================================================
    // PASS 1 — SOLID_STREAK (Sculpted 3D Pearl-White & Burnished-Gold Lances)
    // =========================================================================

    private static void renderSolidPass(Matrix4f mat, VertexConsumer vc, Fx fx, Vec3 cam, float age, float t) {
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                int count = barrageCount(fx.param);
                float mid = (count - 1) * 0.5F;
                float baseYaw = (float) Math.atan2(dz, dx);
                float pitchY = dy / d;
                float horizScale = Mth.sqrt(Math.max(0.05F, 1.0F - pitchY * pitchY));
                float px = -Mth.sin(baseYaw), pz = Mth.cos(baseYaw);
                float range = Math.max(20.0F, d);

                for (int i = 0; i < count; i++) {
                    float spreadFrac = count <= 1 ? 0.0F : (i - mid) / Math.max(1.0F, mid);
                    float deg = -36.0F + (72.0F * i / Math.max(1, count - 1));
                    float yaw = baseYaw + (float) Math.toRadians(deg);
                    float rx = Mth.cos(yaw) * horizScale;
                    float ry = pitchY;
                    float rz = Mth.sin(yaw) * horizScale;
                    float rl = Mth.sqrt(rx * rx + ry * ry + rz * rz);
                    rx /= rl; ry /= rl; rz /= rl;

                    float lat = spreadFrac * 2.45F;
                    float arcY = (1.0F - spreadFrac * spreadFrac) * 1.45F + 0.30F;
                    float sx = ox + px * lat;
                    float sy = oy + arcY;
                    float sz = oz + pz * lat;

                    float launchStart = (float) SolarielTiming.BARRAGE / fx.lifeTicks;
                    if (t < launchStart) {
                        float appear = easeOut(Mth.clamp(t / 0.16F, 0.0F, 1.0F));
                        float pullBack = Mth.clamp((t - 0.30F) / 0.18F, 0.0F, 1.0F) * 0.60F;
                        float hoverAdvance = 1.65F * appear - pullBack;
                        emitSculptedSeraphLance(mat, vc,
                                sx + rx * hoverAdvance, sy + ry * hoverAdvance, sz + rz * hoverAdvance,
                                rx, ry, rz, 3.45F * appear, 0.062F * appear, 0.22F * appear, 1.0F);
                    } else {
                        float s = Mth.clamp((t - launchStart) / Math.max(0.08F, 1.0F - launchStart), 0.0F, 1.0F);
                        if (s > 0.96F) continue;
                        float shrink = s < 0.78F ? 1.0F : (1.0F - (s - 0.78F) / 0.22F);
                        float hx = ox + rx * range;
                        float hy = oy + ry * range;
                        float hz = oz + rz * range;
                        emitSculptedSeraphLance(mat, vc, hx, hy, hz, rx, ry, rz,
                                3.65F * (0.45F + 0.55F * shrink), 0.064F * shrink, 0.23F * shrink, 1.0F);
                    }
                }
            }
            case SolarielVfxPacket.KIND_THRUST -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float fx0 = dx / d, fy0 = dy / d, fz0 = dz / d;
                if (t < 0.50F) {
                    float appear = easeOut(Mth.clamp(t / 0.18F, 0.0F, 1.0F));
                    float drawBack = Mth.clamp((t - 0.25F) / 0.25F, 0.0F, 1.0F) * 0.85F;
                    float adv = 2.6F * appear - drawBack;
                    emitSculptedSeraphLance(mat, vc,
                            ox + fx0 * adv, oy + fy0 * adv, oz + fz0 * adv,
                            fx0, fy0, fz0, 4.4F * appear, 0.082F * appear, 0.28F * appear, 1.0F);
                } else {
                    float s = (t - 0.50F) / 0.50F;
                    if (s > 0.94F) return;
                    float scale = s < 0.72F ? 1.0F : (1.0F - (s - 0.72F) / 0.28F);
                    float hx = ex, hy = ey, hz = ez;
                    emitSculptedSeraphLance(mat, vc, hx, hy, hz, fx0, fy0, fz0,
                            4.8F * (0.45F + 0.55F * scale), 0.090F * scale, 0.31F * scale, 1.0F);
                }
            }
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                if (age < SolarielTiming.RAIN) {
                    float p = age / SolarielTiming.RAIN;
                    float appear = easeOut(Math.min(1.0F, p * 2.4F));
                    float hoverY = Mth.lerp(plungeProgress(age, SolarielTiming.RAIN), oy + 17.5F - 2.0F * easeOut(p), oy + 0.15F);
                    emitSculptedSeraphLance(mat, vc, ox, hoverY, oz, 0.0F, -1.0F, 0.0F,
                            5.8F * appear, 0.115F * appear, 0.40F * appear, 1.0F);
                } else {
                    float s = (age - SolarielTiming.RAIN) / (fx.lifeTicks - SolarielTiming.RAIN);
                    if (s > 0.92F) return;

                    float scale = s < 0.68F ? 1.0F : (1.0F - (s - 0.68F) / 0.32F);
                    float tipY = oy + 0.15F;
                    emitSculptedSeraphLance(mat, vc, ox, tipY, oz, 0.0F, -1.0F, 0.0F,
                            6.4F * (0.50F + 0.50F * scale), 0.125F * scale, 0.43F * scale, 1.0F);
                }
            }
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                // 6 colossal sculpted Angelic Judgment Lances hovering around r=12m, then plunging into the earth!
                float lanceR = 12.2F;
                if (age < SolarielTiming.JUDGMENT) {
                    float p = age / SolarielTiming.JUDGMENT;
                    float appear = easeOut(Math.min(1.0F, p * 2.0F));
                    float spin = age * 0.018F;
                    float hoverY = Mth.lerp(plungeProgress(age, SolarielTiming.JUDGMENT), oy + 24.5F - 4.2F * easeOut(p), oy + 0.20F);
                    for (int i = 0; i < 6; i++) {
                        float a = spin + i * (Mth.TWO_PI / 6.0F);
                        float lx = ox + Mth.cos(a) * lanceR;
                        float lz = oz + Mth.sin(a) * lanceR;
                        float bob = Mth.sin(age * 0.14F + i * 1.1F) * 0.45F;
                        emitSculptedSeraphLance(mat, vc, lx, hoverY + bob, lz, 0.0F, -1.0F, 0.0F,
                                8.6F * appear, 0.165F * appear, 0.58F * appear, 1.0F);
                    }
                } else {
                    float s = (age - SolarielTiming.JUDGMENT) / (fx.lifeTicks - SolarielTiming.JUDGMENT);
                    if (s > 0.94F) return;

                    float scale = s < 0.72F ? 1.0F : (1.0F - (s - 0.72F) / 0.28F);
                    float frozenSpin = SolarielTiming.JUDGMENT * 0.018F;
                    float tipY = oy + 0.20F;
                    for (int i = 0; i < 6; i++) {
                        float a = frozenSpin + i * (Mth.TWO_PI / 6.0F);
                        float lx = ox + Mth.cos(a) * lanceR;
                        float lz = oz + Mth.sin(a) * lanceR;
                        emitSculptedSeraphLance(mat, vc, lx, tipY, lz, 0.0F, -1.0F, 0.0F,
                                9.6F * (0.45F + 0.55F * scale), 0.18F * scale, 0.64F * scale, 1.0F);
                    }
                }
            }
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> {
                if (t > 0.88F) return;
                float exp = easeOut(t);
                float scale = 1.0F - t / 0.88F;
                for (int i = 0; i < 12; i++) {
                    float az = i * (Mth.TWO_PI / 12.0F) + 0.25F;
                    float el = ((i % 3) - 1) * 0.42F + 0.22F;
                    float dist = 1.1F + exp * 5.6F;
                    float dx = Mth.cos(az) * Mth.cos(el);
                    float dy = Mth.sin(el) - t * 0.45F;
                    float dz = Mth.sin(az) * Mth.cos(el);
                    float px = ox + dx * dist;
                    float py = oy + 1.0F + dy * dist;
                    float pz = oz + dz * dist;
                    boolean goldShard = (i & 1) == 0;
                    emitCrystalShard(mat, vc, px, py, pz, dx, dy, dz,
                            0.72F * scale, 0.16F * scale,
                            goldShard ? GOLD_R : AMETHYST_R,
                            goldShard ? GOLD_G : AMETHYST_G,
                            goldShard ? GOLD_B : AMETHYST_B, 1.0F);
                }
            }
            case SolarielVfxPacket.KIND_FEATHER_STORM -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float baseYaw = (float) Math.atan2(dz, dx);
                float pitchY = dy / d;
                float horizScale = Mth.sqrt(Math.max(0.05F, 1.0F - pitchY * pitchY));
                for (int wave = 0; wave < 2; wave++) {
                    float fireAge = wave == 0 ? SolarielTiming.FEATHER_WAVE1 : SolarielTiming.FEATHER_WAVE2;
                    float local = age - fireAge;
                    if (local < -4.0F || local > 12.0F) continue;
                    float flight = Mth.clamp(local / 10.0F, 0.0F, 1.0F);
                    float dist = 1.6F + flight * 18.5F;
                    float alpha = local < 0 ? Mth.clamp((local + 4.0F) / 4.0F, 0.0F, 1.0F) : (1.0F - flight * 0.65F);
                    for (int i = 0; i < 7; i++) {
                        float deg = (wave == 0 ? -39.0F : -33.0F) + i * 12.0F;
                        float yaw = baseYaw + (float) Math.toRadians(deg);
                        float rx = Mth.cos(yaw) * horizScale, ry = pitchY, rz = Mth.sin(yaw) * horizScale;
                        float px = ox + rx * dist, py = oy + ry * dist, pz = oz + rz * dist;
                        emitCrystalShard(mat, vc, px, py, pz, rx, ry, rz,
                                1.15F, 0.16F,
                                (i & 1) == 0 ? GOLD_R : PEARL_R,
                                (i & 1) == 0 ? GOLD_G : PEARL_G,
                                (i & 1) == 0 ? GOLD_B : PEARL_B, alpha);
                    }
                }
            }
            default -> {}
        }
    }

    // =========================================================================
    // PASS 2 — DARK_STREAK (Deep Royal-Indigo Daylight Contrast Rims)
    // =========================================================================

    private static void renderDarkPass(Matrix4f mat, VertexConsumer vc, Fx fx, Vec3 cam, float age, float t) {
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_SWEEP -> {
                float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                float rad = Math.max(4.5F, fx.param);
                if (t < 0.50F) {
                    float p = t / 0.50F;
                    emitArcHairline(mat, vc, ox, oy + 0.06F, oz, yaw, rad + 0.08F, 156.0F, 0.16F,
                            INK_R, INK_G, INK_B, (0.28F + 0.24F * p));
                } else {
                    float s = (t - 0.50F) / 0.50F;
                    float f = 1.0F - s * s;
                    float r = rad * (0.86F + 0.18F * easeOut(s));
                    emitRazorCrescent(mat, vc, ox, oy + 0.12F, oz, yaw, r + 0.06F, 1.15F, 160.0F, 0.075F,
                            INK_R, INK_G, INK_B, f * 0.62F);
                    emitRazorCrescent(mat, vc, ox, oy + 0.52F, oz, yaw, r * 0.94F + 0.05F, 0.72F, 146.0F, -0.085F,
                            INK_R, INK_G, INK_B, f * 0.44F);
                }
            }
            case SolarielVfxPacket.KIND_THRUST -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                if (t < 0.50F) {
                    emitRibbon(mat, vc, ox, oy, oz, ex, ey, ez, 0.14F, 0.14F, INK_R, INK_G, INK_B, 0.34F, 0.26F);
                } else {
                    float s = (t - 0.50F) / 0.50F;
                    float f = 1.0F - s * s;
                    float hx = ex, hy = ey, hz = ez;
                    emitOrientedCylinder(mat, vc, ox, oy, oz, hx, hy, hz, 0.68F * f, 0.18F * f, 8,
                            INK_R, INK_G, INK_B, f * 0.38F, f * 0.16F);
                }
            }
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                int count = barrageCount(fx.param);
                float mid = (count - 1) * 0.5F;
                float baseYaw = (float) Math.atan2(dz, dx);
                float pitchY = dy / d;
                float horizScale = Mth.sqrt(Math.max(0.05F, 1.0F - pitchY * pitchY));
                float px = -Mth.sin(baseYaw), pz = Mth.cos(baseYaw);
                float range = Math.max(20.0F, d);
                for (int i = 0; i < count; i++) {
                    float spreadFrac = count <= 1 ? 0.0F : (i - mid) / Math.max(1.0F, mid);
                    float deg = -36.0F + (72.0F * i / Math.max(1, count - 1));
                    float yaw = baseYaw + (float) Math.toRadians(deg);
                    float rx = Mth.cos(yaw) * horizScale, ry = pitchY, rz = Mth.sin(yaw) * horizScale;
                    float rl = Mth.sqrt(rx * rx + ry * ry + rz * rz);
                    rx /= rl; ry /= rl; rz /= rl;
                    float sx = ox + px * (spreadFrac * 2.45F);
                    float sy = oy + (1.0F - spreadFrac * spreadFrac) * 1.45F + 0.30F;
                    float sz = oz + pz * (spreadFrac * 2.45F);
                    float launchStart = (float) SolarielTiming.BARRAGE / fx.lifeTicks;
                    if (t >= launchStart) {
                        float s = Mth.clamp((t - launchStart) / Math.max(0.08F, 1.0F - launchStart), 0.0F, 1.0F);
                        float f = 1.0F - s * s;
                        float hx = ox + rx * range;
                        float hy = oy + ry * range;
                        float hz = oz + rz * range;
                        emitRibbon(mat, vc, ox, oy, oz, hx, hy, hz, 0.05F, 0.24F * f,
                                INK_R, INK_G, INK_B, 0.0F, f * 0.42F);
                    }
                }
            }
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                float rad = Math.max(2.0F, fx.param);
                if (age < SolarielTiming.RAIN) {
                    float p = age / SolarielTiming.RAIN;
                    emitThinFlatRing(mat, vc, ox, oy + 0.06F, oz, rad + 0.10F, 0.22F, 36,
                            INK_R, INK_G, INK_B, 0.34F + 0.22F * p);
                } else {
                    float s = (age - SolarielTiming.RAIN) / (fx.lifeTicks - SolarielTiming.RAIN);
                    float f = 1.0F - s * s;
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, oy + 46.0F,
                            1.48F * (0.55F + 0.45F * f), 1.85F * (0.65F + 0.35F * f), 8,
                            INK_R, INK_G, INK_B, f * 0.34F, f * 0.15F);
                }
            }
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                float outerR = Math.max(12.0F, fx.param);
                if (age < SolarielTiming.JUDGMENT) {
                    float p = age / SolarielTiming.JUDGMENT;
                    float a = 0.38F + 0.24F * p;
                    emitThinFlatRing(mat, vc, ox, oy + 0.06F, oz, 5.5F + 0.12F, 0.34F, 48, INK_R, INK_G, INK_B, a);
                    emitThinFlatRing(mat, vc, ox, oy + 0.06F, oz, 9.0F + 0.12F, 0.34F, 48, INK_R, INK_G, INK_B, a);
                    emitThinFlatRing(mat, vc, ox, oy + 0.06F, oz, outerR + 0.15F, 0.46F, 56, INK_R, INK_G, INK_B, a);
                } else {
                    float s = (age - SolarielTiming.JUDGMENT) / (fx.lifeTicks - SolarielTiming.JUDGMENT);
                    float f = 1.0F - s * s;
                    // Lift dense dark backing column above Solariel's crown so her silhouette stays crisp!
                    emitVolumetricBeamCylinder(mat, vc, ox, oy + 4.8F, oz, oy + 54.0F,
                            3.65F * (0.60F + 0.40F * f), 4.65F * (0.70F + 0.30F * f), 8,
                            INK_R, INK_G, INK_B, f * 0.30F, f * 0.14F);
                    emitThinFlatRing(mat, vc, ox, oy + 0.10F, oz, outerR * (0.72F + 0.45F * easeOut(s)), 0.42F, 48,
                            INK_R, INK_G, INK_B, f * 0.38F);
                }
            }
            case SolarielVfxPacket.KIND_SKY_MANDALA -> {
                float env = mandalaEnvelope(t);
                float r = Math.max(8.0F, fx.param) * (0.42F + 0.58F * easeOut(Math.min(1.0F, t * 2.6F)));
                emitOrientedRing(mat, vc, ox, oy - 0.12F, oz, 0.0F, 1.0F, 0.0F, r + 0.25F, 0.58F, 48,
                        INK_R, INK_G, INK_B, env * 0.34F);
                emitOrientedRing(mat, vc, ox, oy - 0.12F, oz, 0.0F, 1.0F, 0.0F, r * 0.68F + 0.16F, 0.36F, 40,
                        INK_R, INK_G, INK_B, env * 0.28F);
            }
            case SolarielVfxPacket.KIND_PILLAR_RING -> {
                float env = pillarRingEnvelope(age, fx.lifeTicks);
                float baseAngle = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                float elapsed = SolarielTiming.ringElapsed(age);
                float expandT = elapsed / SolarielTiming.RING_DURATION;
                float r = Mth.lerp(expandT, 2.5F, Math.max(8.0F, fx.param));
                float rot = baseAngle + elapsed * 0.042F;
                emitThinFlatRing(mat, vc, ox, oy + 0.06F, oz, r + 0.12F, 0.34F, 44, INK_R, INK_G, INK_B, env * 0.36F);
                for (int i = 0; i < 6; i++) {
                    float a = rot + i * (Mth.TWO_PI / 6.0F);
                    float px = ox + Mth.cos(a) * r, pz = oz + Mth.sin(a) * r;
                    emitVolumetricBeamCylinder(mat, vc, px, oy, pz, oy + 28.0F, 0.96F, 1.22F, 8,
                            INK_R, INK_G, INK_B, env * 0.26F, env * 0.12F);
                }
            }
            case SolarielVfxPacket.KIND_CROSS_LANCE -> {
                float halfSpan = Math.max(8.0F, fx.param);
                float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                if (age < SolarielTiming.CROSS) {
                    float p = age / SolarielTiming.CROSS;
                    for (int k = 0; k < 2; k++) {
                        float a = yaw + k * Mth.HALF_PI;
                        float dx = Mth.cos(a) * halfSpan, dz = Mth.sin(a) * halfSpan;
                        emitRibbon(mat, vc, ox - dx, oy + 0.08F, oz - dz, ox + dx, oy + 0.08F, oz + dz,
                                0.36F, 0.36F, INK_R, INK_G, INK_B, 0.30F + 0.22F * p, 0.30F + 0.22F * p);
                    }
                } else {
                    float s = (age - SolarielTiming.CROSS) / (fx.lifeTicks - SolarielTiming.CROSS);
                    float f = 1.0F - s * s;
                    float rise = easeOut(Math.min(1.0F, s * 4.0F));
                    for (int k = 0; k < 2; k++) {
                        float a = yaw + k * Mth.HALF_PI;
                        float dx = Mth.cos(a) * halfSpan, dz = Mth.sin(a) * halfSpan;
                        emitVerticalLightWall(mat, vc, ox - dx, oy, oz - dz, ox + dx, oz + dz,
                                14.0F * rise, 0.68F * (0.45F + 0.55F * f), INK_R, INK_G, INK_B, f * 0.30F);
                    }
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, oy + 38.0F, 2.15F * f, 2.75F * f, 8,
                            INK_R, INK_G, INK_B, f * 0.34F, f * 0.14F);
                }
            }
            case SolarielVfxPacket.KIND_PHASE_PUSH -> {
                float f = 1.0F - t * t;
                emitThinFlatRing(mat, vc, ox, oy + 0.18F, oz, 1.6F + easeOut(t) * 9.8F, 0.36F, 44,
                        INK_R, INK_G, INK_B, f * 0.42F);
            }
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> {
                float f = 1.0F - t * t;
                emitThinFlatRing(mat, vc, ox, oy + 0.45F, oz, 1.1F + easeOut(t) * 5.8F, 0.28F, 36,
                        INK_R, INK_G, INK_B, f * 0.42F);
            }
            case SolarielVfxPacket.KIND_DIVE_JUDGMENT -> {
                if (age >= SolarielTiming.DIVE_IMPACT) {
                    float s = Mth.clamp((age - SolarielTiming.DIVE_IMPACT) / 14.0F, 0.0F, 1.0F);
                    float f = 1.0F - s * s;
                    emitThinFlatRing(mat, vc, ex, ey + 0.06F, ez, 1.4F + easeOut(s) * fx.param, 0.42F, 44,
                            INK_R, INK_G, INK_B, f * 0.48F);
                } else {
                    float p = Mth.clamp(age / SolarielTiming.DIVE_IMPACT, 0.0F, 1.0F);
                    emitThinFlatRing(mat, vc, ex, ey + 0.04F, ez, 3.2F * (1.0F - p * 0.35F), 0.24F, 36,
                            INK_R, INK_G, INK_B, 0.38F);
                }
            }
            case SolarielVfxPacket.KIND_PYLON_PULSE -> {
                float r = Mth.lerp(t, 1.4F, Math.max(4.0F, fx.param));
                emitThinFlatRing(mat, vc, ox, oy + 0.02F, oz, r, 0.36F, 40,
                        INK_R, INK_G, INK_B, (1.0F - t * 0.5F) * 0.45F);
            }
            default -> {}
        }
    }

    // =========================================================================
    // PASS 3 — ADD_STREAK (Volumetric Pillars, Helices, Ophanim Halos, Walls)
    // =========================================================================

    private static void renderAdditivePass(Matrix4f mat, VertexConsumer vc, Fx fx, Vec3 cam, float age, float t) {
        float ox = (float) (fx.x - cam.x), oy = (float) (fx.y - cam.y), oz = (float) (fx.z - cam.z);
        float ex = (float) (fx.tx - cam.x), ey = (float) (fx.ty - cam.y), ez = (float) (fx.tz - cam.z);

        switch (fx.kind) {
            case SolarielVfxPacket.KIND_SWEEP -> {
                float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                float rad = Math.max(4.5F, fx.param);
                if (t < 0.50F) {
                    float p = t / 0.50F;
                    emitArcHairline(mat, vc, ox, oy + 0.10F, oz, yaw, rad, 156.0F, 0.11F,
                            GOLD_R, GOLD_G, GOLD_B, 0.52F + 0.38F * p);
                    emitArcHairline(mat, vc, ox, oy + 0.14F, oz, yaw, Math.max(0.6F, rad * p), 156.0F, 0.075F,
                            p > 0.82F ? WHITE_R : AMBER_R, p > 0.82F ? WHITE_G : AMBER_G, p > 0.82F ? WHITE_B : AMBER_B, 0.78F);
                    // Cathedral telegraph ticks along sweep arc
                    float arc = (float) Math.toRadians(150.0F);
                    for (int i = 0; i < 7; i++) {
                        float ang = yaw - arc * 0.5F + arc * (i / 6.0F);
                        float c = Mth.cos(ang), sn = Mth.sin(ang);
                        emitRibbon(mat, vc, ox + c * (rad * 0.72F), oy + 0.12F, oz + sn * (rad * 0.72F),
                                ox + c * (rad * 1.04F), oy + 0.12F, oz + sn * (rad * 1.04F),
                                0.035F, 0.014F, GOLD_R, GOLD_G, GOLD_B, 0.35F + 0.35F * p, 0.15F);
                    }
                } else {
                    float s = (t - 0.50F) / 0.50F;
                    float f = 1.0F - s * s;
                    float r = rad * (0.86F + 0.18F * easeOut(s));
                    // Double-layered Seraphic Wing-Blade Crescent (molten gold body + white-hot edge)
                    emitRazorCrescent(mat, vc, ox, oy + 0.16F, oz, yaw, r, 1.25F, 162.0F, 0.075F,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.90F);
                    emitRazorCrescent(mat, vc, ox, oy + 0.20F, oz, yaw, r + 0.08F, 0.28F, 152.0F, 0.075F,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.98F);
                    // Upper counter-swept seraphic wing-blade layer
                    emitRazorCrescent(mat, vc, ox, oy + 0.56F, oz, yaw, r * 0.94F, 0.78F, 146.0F, -0.085F,
                            AMBER_R, AMBER_G, AMBER_B, f * 0.74F);
                    emitRazorCrescent(mat, vc, ox, oy + 0.60F, oz, yaw, r * 0.94F + 0.05F, 0.18F, 138.0F, -0.085F,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.88F);
                    // 10 radial golden feather-sparks flying outward
                    float arc = (float) Math.toRadians(156.0F);
                    float fly = easeOut(s);
                    for (int i = 0; i < 10; i++) {
                        float u = (i / 9.0F) * 2.0F - 1.0F;
                        float ang = yaw + u * (arc * 0.5F);
                        float c = Mth.cos(ang), sn = Mth.sin(ang);
                        float r0 = r * (0.58F + 0.52F * fly);
                        float r1 = r0 + 1.55F * f;
                        float yBase = oy + 0.28F + ((i % 3) - 1) * 0.34F + fly * 0.40F;
                        boolean whiteSpark = (i & 1) == 0;
                        emitRibbon(mat, vc, ox + c * r0, yBase, oz + sn * r0,
                                ox + c * r1, yBase + 0.14F, oz + sn * r1,
                                0.095F * f, 0.012F,
                                whiteSpark ? WHITE_R : GOLD_R, whiteSpark ? WHITE_G : GOLD_G, whiteSpark ? WHITE_B : GOLD_B,
                                f * 0.92F, 0.0F);
                    }
                }
            }
            case SolarielVfxPacket.KIND_THRUST -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float fx0 = dx / d, fy0 = dy / d, fz0 = dz / d;
                if (t < 0.50F) {
                    float p = t / 0.50F;
                    float cr = p > 0.82F ? WHITE_R : GOLD_R;
                    float cg = p > 0.82F ? WHITE_G : GOLD_G;
                    float cb = p > 0.82F ? WHITE_B : GOLD_B;
                    emitRibbon(mat, vc, ox, oy, oz, ex, ey, ez, 0.065F, 0.045F, cr, cg, cb, 0.55F + 0.38F * p, 0.42F + 0.35F * p);
                    emitOrientedRing(mat, vc, ox + fx0 * 1.1F, oy + fy0 * 1.1F, oz + fz0 * 1.1F,
                            fx0, fy0, fz0, 1.05F + 0.35F * (1.0F - p), 0.10F, 28,
                            GOLD_R, GOLD_G, GOLD_B, 0.55F + 0.38F * p);
                } else {
                    float s = (t - 0.50F) / 0.50F;
                    float f = 1.0F - s * s;
                    float hx = ex, hy = ey, hz = ez;
                    // 8-sided tapered golden thrust cylinder + blazing white core
                    emitOrientedCylinder(mat, vc, ox, oy, oz, hx, hy, hz, 0.52F * f, 0.12F * f, 8,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.78F, f * 0.44F);
                    emitOrientedCylinder(mat, vc, ox, oy, oz, hx, hy, hz, 0.20F * f, 0.05F * f, 8,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.96F, f * 0.68F);
                    // 3 expanding angelic speed-halo rings left along the 16m lance path
                    for (int k = 0; k < 3; k++) {
                        float station = 0.20F + k * 0.30F;
                        float localS = Mth.clamp((s - k * 0.08F) / Math.max(0.15F, 1.0F - k * 0.08F), 0.0F, 1.0F);
                        float lf = 1.0F - localS * localS;
                        float rx = Mth.lerp(station, ox, ex);
                        float ry = Mth.lerp(station, oy, ey);
                        float rz = Mth.lerp(station, oz, ez);
                        float ringR = 0.55F + easeOut(localS) * (1.85F - k * 0.20F);
                        emitOrientedRing(mat, vc, rx, ry, rz, fx0, fy0, fz0, ringR, 0.12F, 28,
                                GOLD_R, GOLD_G, GOLD_B, lf * 0.88F);
                        emitOrientedRing(mat, vc, rx, ry, rz, fx0, fy0, fz0, ringR * 0.72F, 0.06F, 24,
                                WHITE_R, WHITE_G, WHITE_B, lf * 0.82F);
                    }
                }
            }
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                int count = barrageCount(fx.param);
                float mid = (count - 1) * 0.5F;
                float baseYaw = (float) Math.atan2(dz, dx);
                float pitchY = dy / d;
                float horizScale = Mth.sqrt(Math.max(0.05F, 1.0F - pitchY * pitchY));
                float px = -Mth.sin(baseYaw), pz = Mth.cos(baseYaw);
                float range = Math.max(20.0F, d);

                for (int i = 0; i < count; i++) {
                    float spreadFrac = count <= 1 ? 0.0F : (i - mid) / Math.max(1.0F, mid);
                    float deg = -36.0F + (72.0F * i / Math.max(1, count - 1));
                    float yaw = baseYaw + (float) Math.toRadians(deg);
                    float rx = Mth.cos(yaw) * horizScale, ry = pitchY, rz = Mth.sin(yaw) * horizScale;
                    float rl = Mth.sqrt(rx * rx + ry * ry + rz * rz);
                    rx /= rl; ry /= rl; rz /= rl;

                    float sx = ox + px * (spreadFrac * 2.45F);
                    float sy = oy + (1.0F - spreadFrac * spreadFrac) * 1.45F + 0.30F;
                    float sz = oz + pz * (spreadFrac * 2.45F);

                    float launchStart = (float) SolarielTiming.BARRAGE / fx.lifeTicks;
                    if (t < launchStart) {
                        float p = t / launchStart;
                        // Golden halo spawn ring around each hovering lance + cathedral aim sightline
                        emitOrientedRing(mat, vc, sx, sy, sz, rx, ry, rz, 0.46F + 0.14F * p, 0.065F, 20,
                                GOLD_R, GOLD_G, GOLD_B, 0.58F + 0.35F * p);
                        emitOrientedRing(mat, vc, sx, sy, sz, rx, ry, rz, 0.28F, 0.035F, 16,
                                WHITE_R, WHITE_G, WHITE_B, 0.55F + 0.35F * p);
                        emitRibbon(mat, vc, ox, oy, oz, ox + rx * range, oy + ry * range, oz + rz * range,
                                0.030F, 0.016F, GOLD_R, GOLD_G, GOLD_B, 0.24F + 0.26F * p, 0.10F);
                    } else {
                        float s = Mth.clamp((t - launchStart) / Math.max(0.08F, 1.0F - launchStart), 0.0F, 1.0F);
                        float f = 1.0F - s * s;
                        float hx = ox + rx * range;
                        float hy = oy + ry * range;
                        float hz = oz + rz * range;
                        // Crisp golden & white-hot streak wake behind each lance
                        emitRibbon(mat, vc, ox, oy, oz, hx, hy, hz, 0.025F, 0.16F * f,
                                GOLD_R, GOLD_G, GOLD_B, 0.06F, f * 0.82F);
                        emitRibbon(mat, vc, ox, oy, oz, hx, hy, hz, 0.012F, 0.065F * f,
                                WHITE_R, WHITE_G, WHITE_B, 0.04F, f * 0.96F);
                        // Expanding launch halo ring left at the spawn gate
                        emitOrientedRing(mat, vc, sx, sy, sz, rx, ry, rz, 0.52F + easeOut(s) * 0.85F, 0.075F, 20,
                                GOLD_R, GOLD_G, GOLD_B, f * 0.78F);
                    }
                }
            }
            case SolarielVfxPacket.KIND_PYLON_BEAM -> {
                float f = Mth.sin(t * Mth.PI);
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float fx0 = dx / d, fy0 = dy / d, fz0 = dz / d;
                emitOrientedCylinder(mat, vc, ox, oy, oz, ex, ey, ez, 0.13F, 0.13F, 6,
                        GOLD_R, GOLD_G, GOLD_B, f * 0.62F, f * 0.62F);
                emitRibbon(mat, vc, ox, oy, oz, ex, ey, ez, 0.055F, 0.055F, WHITE_R, WHITE_G, WHITE_B, f * 0.92F, f * 0.92F);
                // Twin braided golden helices along the tether
                emitOrientedHelix(mat, vc, ox, oy, oz, fx0, fy0, fz0, d, 0.28F, 3.0F, age * 0.24F, 0.045F,
                        GOLD_R, GOLD_G, GOLD_B, f * 0.78F);
                emitOrientedHelix(mat, vc, ox, oy, oz, fx0, fy0, fz0, d, 0.22F, -3.0F, -age * 0.24F + Mth.PI, 0.032F,
                        WHITE_R, WHITE_G, WHITE_B, f * 0.72F);
                emitOrientedRing(mat, vc, ox, oy, oz, fx0, fy0, fz0, 0.62F, 0.07F, 20, GOLD_R, GOLD_G, GOLD_B, f * 0.78F);
                emitOrientedRing(mat, vc, ex, ey, ez, fx0, fy0, fz0, 0.72F, 0.07F, 20, WHITE_R, WHITE_G, WHITE_B, f * 0.72F);
            }
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                float rad = Math.max(2.0F, fx.param);
                if (age < SolarielTiming.RAIN) {
                    float p = age / SolarielTiming.RAIN;
                    // Double golden ground seal + crosshairs
                    emitThinFlatRing(mat, vc, ox, oy + 0.09F, oz, rad, 0.14F, 36, GOLD_R, GOLD_G, GOLD_B, 0.58F + 0.34F * p);
                    emitThinFlatRing(mat, vc, ox, oy + 0.11F, oz, rad * 0.72F, 0.075F, 32, WHITE_R, WHITE_G, WHITE_B, 0.45F + 0.35F * p);
                    emitThinFlatRing(mat, vc, ox, oy + 0.12F, oz, Math.max(0.25F, rad * p), 0.09F, 32,
                            p > 0.82F ? WHITE_R : AMBER_R, p > 0.82F ? WHITE_G : AMBER_G, p > 0.82F ? WHITE_B : AMBER_B, 0.80F);
                    for (int k = 0; k < 4; k++) {
                        float a = age * 0.04F + k * Mth.HALF_PI;
                        float cx1 = Mth.cos(a) * rad, cz1 = Mth.sin(a) * rad;
                        emitRibbon(mat, vc, ox + cx1 * 0.20F, oy + 0.11F, oz + cz1 * 0.20F,
                                ox + cx1 * 1.05F, oy + 0.11F, oz + cz1 * 1.05F,
                                0.045F, 0.025F, GOLD_R, GOLD_G, GOLD_B, 0.62F + 0.28F * p, 0.25F);
                    }
                    // Miniature overhead Ophanim halo wheel at y + 18m + slender 46m golden sky-thread
                    emitAngelicHaloWheel(mat, vc, ox, oy + 18.0F, oz, rad * 0.92F, age * 0.09F, 0.55F + 0.38F * p, false);
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, oy + 46.0F, 0.11F + 0.08F * p, 0.18F, 6,
                            GOLD_R, GOLD_G, GOLD_B, 0.34F + 0.36F * p, 0.24F);
                } else {
                    float s = (age - SolarielTiming.RAIN) / (fx.lifeTicks - SolarielTiming.RAIN);
                    float f = 1.0F - s * s;
                    // 46-block tall 8-sided Volumetric Light Pillar (white-hot core + golden sheath)
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, oy + 46.0F,
                            1.28F * (0.55F + 0.45F * f), 1.65F * (0.65F + 0.35F * f), 8,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.76F, f * 0.36F);
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, oy + 46.0F,
                            0.60F * (0.52F + 0.48F * f), 0.82F * (0.62F + 0.38F * f), 8,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.96F, f * 0.50F);
                    // Twin rising golden helices
                    emitHeavenlyHelix(mat, vc, ox, oy, oz, 42.0F, 1.55F + 0.45F * s, 4.0F, age * 0.24F, 0.14F * f,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.86F);
                    emitHeavenlyHelix(mat, vc, ox, oy, oz, 42.0F, 1.35F + 0.35F * s, 4.0F, age * 0.24F + Mth.PI, 0.10F * f,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.80F);
                    // Overhead halo burst + ground shockwave & starburst
                    emitAngelicHaloWheel(mat, vc, ox, oy + 18.0F, oz, rad * (0.95F + 0.35F * easeOut(s)),
                            age * 0.11F, f * 0.85F, false);
                    emitThinFlatRing(mat, vc, ox, oy + 0.14F, oz, rad * (0.85F + 0.60F * easeOut(s)), 0.22F, 36,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.94F);
                    emitThinFlatRing(mat, vc, ox, oy + 0.20F, oz, rad * (0.55F + 0.85F * easeOut(s)), 0.14F, 32,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.82F);
                    emitStarBurst(mat, vc, ox, oy + 0.45F, oz, 12, rad * 1.35F, 0.095F * f, age * 0.10F,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.86F);
                }
            }
            case SolarielVfxPacket.KIND_CROSS_LANCE -> {
                float halfSpan = Math.max(8.0F, fx.param);
                float yaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                if (age < SolarielTiming.CROSS) {
                    float p = age / SolarielTiming.CROSS;
                    float cr = p > 0.84F ? WHITE_R : GOLD_R;
                    float cg = p > 0.84F ? WHITE_G : GOLD_G;
                    float cb = p > 0.84F ? WHITE_B : GOLD_B;
                    for (int k = 0; k < 2; k++) {
                        float a = yaw + k * Mth.HALF_PI;
                        float dx = Mth.cos(a) * halfSpan, dz = Mth.sin(a) * halfSpan;
                        float px = -Mth.sin(a) * 2.0F, pz = Mth.cos(a) * 2.0F;
                        // Central cruciform spine + twin exact-hitbox border rails
                        emitRibbon(mat, vc, ox - dx, oy + 0.14F, oz - dz, ox + dx, oy + 0.14F, oz + dz,
                                0.14F, 0.14F, cr, cg, cb, 0.65F + 0.30F * p, 0.65F + 0.30F * p);
                        emitRibbon(mat, vc, ox - dx + px, oy + 0.11F, oz - dz + pz, ox + dx + px, oy + 0.11F, oz + dz + pz,
                                0.055F, 0.055F, GOLD_R, GOLD_G, GOLD_B, 0.42F + 0.32F * p, 0.42F + 0.32F * p);
                        emitRibbon(mat, vc, ox - dx - px, oy + 0.11F, oz - dz - pz, ox + dx - px, oy + 0.11F, oz + dz - pz,
                                0.055F, 0.055F, GOLD_R, GOLD_G, GOLD_B, 0.42F + 0.32F * p, 0.42F + 0.32F * p);
                    }
                    emitAngelicHaloWheel(mat, vc, ox, oy + 0.35F, oz, 3.2F, age * 0.08F, 0.56F + 0.36F * p, false);
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, oy + 38.0F, 0.18F + 0.16F * p, 0.28F, 6,
                            GOLD_R, GOLD_G, GOLD_B, 0.36F + 0.34F * p, 0.22F);
                } else {
                    float s = (age - SolarielTiming.CROSS) / (fx.lifeTicks - SolarielTiming.CROSS);
                    float f = 1.0F - s * s;
                    float rise = easeOut(Math.min(1.0F, s * 4.0F));
                    // Two 40m-span, 14m-tall Vertical Heavenly Light Walls slicing the sky in an X!
                    for (int k = 0; k < 2; k++) {
                        float a = yaw + k * Mth.HALF_PI;
                        float dx = Mth.cos(a) * halfSpan, dz = Mth.sin(a) * halfSpan;
                        emitVerticalLightWall(mat, vc, ox - dx, oy, oz - dz, ox + dx, oz + dz,
                                14.0F * rise, 0.58F * (0.45F + 0.55F * f), GOLD_R, GOLD_G, GOLD_B, f * 0.80F);
                        emitVerticalLightWall(mat, vc, ox - dx, oy, oz - dz, ox + dx, oz + dz,
                                14.6F * rise, 0.20F * (0.45F + 0.55F * f), WHITE_R, WHITE_G, WHITE_B, f * 0.98F);
                    }
                    // Central 38m towering Volumetric Cross-Pillar
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, oy + 38.0F,
                            1.85F * (0.55F + 0.45F * f), 2.45F * (0.65F + 0.35F * f), 8,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.78F, f * 0.38F);
                    emitVolumetricBeamCylinder(mat, vc, ox, oy, oz, oy + 38.0F,
                            0.85F * (0.52F + 0.48F * f), 1.18F * (0.62F + 0.38F * f), 8,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.96F, f * 0.50F);
                    emitAngelicHaloWheel(mat, vc, ox, oy + 14.5F, oz, 4.6F + 1.4F * easeOut(s),
                            age * 0.10F, f * 0.86F, false);
                    emitThinFlatRing(mat, vc, ox, oy + 0.18F, oz, 3.0F + easeOut(s) * 9.5F, 0.22F, 40,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.90F);
                    emitStarBurst(mat, vc, ox, oy + 0.60F, oz, 12, 8.5F, 0.12F * f, age * 0.08F,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.85F);
                }
            }
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                float outerR = Math.max(12.0F, fx.param);
                float safeIn = 5.5F;
                float safeOut = 9.0F;
                float pulseAge = age - SolarielTiming.FIRST_PULSE;
                if (pulseAge >= 0 && pulseAge < 6) {
                    float flash = 1.0F - pulseAge / 6.0F;
                    emitThinFlatRing(mat, vc, ox, oy + 0.24F, oz, safeIn - 0.45F, 0.75F, 48,
                            WHITE_R, WHITE_G, WHITE_B, flash);
                    emitThinFlatRing(mat, vc, ox, oy + 0.24F, oz, safeOut + 0.45F, 0.75F, 48,
                            WHITE_R, WHITE_G, WHITE_B, flash);
                    emitThinFlatRing(mat, vc, ox, oy + 0.24F, oz, outerR, 0.44F, 48,
                            GOLD_R, GOLD_G, GOLD_B, flash);
                }
                if (age < SolarielTiming.JUDGMENT) {
                    float p = age / SolarielTiming.JUDGMENT;
                    float pulse = 0.72F + 0.28F * Mth.sin(age * 0.38F);

                    // 1) SAFE SANCTUARY RING (5.5m..9.0m) in serene celestial cyan-white!
                    emitThinFlatRing(mat, vc, ox, oy + 0.13F, oz, safeIn, 0.24F, 48,
                            SANCTUARY_R, SANCTUARY_G, SANCTUARY_B, 0.78F + 0.20F * p);
                    emitThinFlatRing(mat, vc, ox, oy + 0.13F, oz, safeOut, 0.24F, 48,
                            SANCTUARY_R, SANCTUARY_G, SANCTUARY_B, 0.78F + 0.20F * p);
                    emitThinFlatRing(mat, vc, ox, oy + 0.11F, oz, (safeIn + safeOut) * 0.5F, 0.14F, 44,
                            WHITE_R, WHITE_G, WHITE_B, 0.42F + 0.22F * p);
                    // Gentle serene sanctuary grace wisps along r=7.25m
                    for (int i = 0; i < 8; i++) {
                        float a = -age * 0.03F + i * (Mth.TWO_PI / 8.0F);
                        float sx = ox + Mth.cos(a) * 7.25F, sz = oz + Mth.sin(a) * 7.25F;
                        emitRibbon(mat, vc, sx, oy + 0.10F, sz, sx, oy + 2.3F, sz,
                                0.10F, 0.02F, SANCTUARY_R, SANCTUARY_G, SANCTUARY_B, 0.44F + 0.22F * p, 0.0F);
                    }

                    // 2) JUDGMENT DANGER ZONES (<5.5m & 9.0..18.5m) in pulsing molten gold-amber!
                    emitThinFlatRing(mat, vc, ox, oy + 0.11F, oz, safeIn - 0.35F, 0.22F, 40,
                            AMBER_R, AMBER_G, AMBER_B, (0.58F + 0.32F * p) * pulse);
                    emitThinFlatRing(mat, vc, ox, oy + 0.14F, oz, Math.max(0.35F, (safeIn - 0.35F) * p), 0.16F, 36,
                            p > 0.85F ? WHITE_R : GOLD_R, p > 0.85F ? WHITE_G : GOLD_G, p > 0.85F ? WHITE_B : GOLD_B, 0.82F);
                    emitThinFlatRing(mat, vc, ox, oy + 0.12F, oz, outerR, 0.36F, 56,
                            GOLD_R, GOLD_G, GOLD_B, (0.64F + 0.32F * p) * pulse);
                    emitThinFlatRing(mat, vc, ox, oy + 0.15F, oz, Mth.lerp(p, safeOut + 0.3F, outerR), 0.22F, 48,
                            p > 0.85F ? WHITE_R : AMBER_R, p > 0.85F ? WHITE_G : AMBER_G, p > 0.85F ? WHITE_B : AMBER_B, 0.84F);

                    // 3) 12 radial cathedral rose-window spokes spanning the danger zones
                    float spokeSpin = age * 0.015F;
                    for (int i = 0; i < 12; i++) {
                        float a = spokeSpin + i * (Mth.TWO_PI / 12.0F);
                        float c = Mth.cos(a), sn = Mth.sin(a);
                        // Inner danger spoke (0.5..5.1m)
                        emitRibbon(mat, vc, ox + c * 0.5F, oy + 0.12F, oz + sn * 0.5F,
                                ox + c * 5.1F, oy + 0.12F, oz + sn * 5.1F,
                                0.065F, 0.095F, AMBER_R, AMBER_G, AMBER_B, 0.55F + 0.30F * p, 0.45F + 0.25F * p);
                        // Outer danger spoke (9.3..outerR)
                        emitRibbon(mat, vc, ox + c * 9.3F, oy + 0.12F, oz + sn * 9.3F,
                                ox + c * outerR, oy + 0.12F, oz + sn * outerR,
                                0.095F, 0.125F, GOLD_R, GOLD_G, GOLD_B, 0.52F + 0.32F * p, 0.65F + 0.25F * p);
                    }

                    // 4) 12 slender golden descending choir light shafts (36m tall) framing the arena!
                    for (int i = 0; i < 12; i++) {
                        float a = -spokeSpin * 0.5F + i * (Mth.TWO_PI / 12.0F);
                        float cx1 = ox + Mth.cos(a) * (outerR * 0.96F);
                        float cz1 = oz + Mth.sin(a) * (outerR * 0.96F);
                        float shaftA = (0.30F + 0.36F * p) * (0.85F + 0.15F * Mth.sin(age * 0.22F + i));
                        emitVolumetricBeamCylinder(mat, vc, cx1, oy, cz1, oy + 36.0F,
                                0.16F + 0.10F * p, 0.28F + 0.14F * p, 6,
                                GOLD_R, GOLD_G, GOLD_B, shaftA, shaftA * 0.46F);
                    }

                    // 5) Central gathering Pillar of Heaven focus thread rising cleanly above Solariel's halo!
                    emitVolumetricBeamCylinder(mat, vc, ox, oy + 4.6F, oz, oy + 54.0F,
                            0.24F + 0.52F * p, 0.45F + 0.42F * p, 8,
                            WHITE_R, WHITE_G, WHITE_B, 0.34F + 0.42F * p, (0.34F + 0.42F * p) * 0.45F);
                } else {
                    float s = (age - SolarielTiming.JUDGMENT) / (fx.lifeTicks - SolarielTiming.JUDGMENT);
                    float f = 1.0F - s * s;

                    // 1) Towering 8-sided Volumetric Pillar of Heaven rising above Solariel's crown + soft aura veil around her!
                    // Molten-gold radiant sheath (r = 3.4m) starting cleanly above her crown
                    emitVolumetricBeamCylinder(mat, vc, ox, oy + 4.6F, oz, oy + 54.0F,
                            3.40F * (0.60F + 0.40F * f), 4.30F * (0.70F + 0.30F * f), 8,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.68F, f * 0.34F);
                    // Pearl-white blazing core (r = 1.95m) starting above her crown so her face & chest stay readable!
                    emitVolumetricBeamCylinder(mat, vc, ox, oy + 4.8F, oz, oy + 54.0F,
                            1.95F * (0.55F + 0.45F * f), 2.55F * (0.65F + 0.35F * f), 8,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.88F, f * 0.46F);
                    // Subtle translucent golden sanctuary veil framing Solariel's lower body
                    emitVolumetricBeamCylinder(mat, vc, ox, oy + 0.1F, oz, oy + 4.6F,
                            3.75F, 3.55F, 12,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.16F, f * 0.08F);

                    // 2) 3 counter-spiraling golden & pearl helices climbing 54m!
                    emitHeavenlyHelix(mat, vc, ox, oy, oz, 54.0F, 4.25F + 0.85F * s, 4.5F, age * 0.22F, 0.28F * f,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.88F);
                    emitHeavenlyHelix(mat, vc, ox, oy, oz, 54.0F, 4.25F + 0.85F * s, 4.5F, age * 0.22F + Mth.PI, 0.24F * f,
                            AMBER_R, AMBER_G, AMBER_B, f * 0.78F);
                    emitHeavenlyHelix(mat, vc, ox, oy, oz, 54.0F, 2.85F + 0.55F * s, -3.5F, -age * 0.28F, 0.20F * f,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.86F);

                    // 3) 6 outer judgment pillar bursts where the colossal sculpted lances plunged (r = 12.2m)!
                    float frozenSpin = SolarielTiming.JUDGMENT * 0.018F;
                    for (int i = 0; i < 6; i++) {
                        float a = frozenSpin + i * (Mth.TWO_PI / 6.0F);
                        float lx = ox + Mth.cos(a) * 12.2F;
                        float lz = oz + Mth.sin(a) * 12.2F;
                        emitVolumetricBeamCylinder(mat, vc, lx, oy, lz, oy + 34.0F,
                                0.72F * f, 1.05F * f, 6, GOLD_R, GOLD_G, GOLD_B, f * 0.66F, f * 0.30F);
                        emitVolumetricBeamCylinder(mat, vc, lx, oy, lz, oy + 34.0F,
                                0.28F * f, 0.42F * f, 6, WHITE_R, WHITE_G, WHITE_B, f * 0.88F, f * 0.42F);
                        emitThinFlatRing(mat, vc, lx, oy + 0.16F, lz, 1.4F + easeOut(s) * 2.8F, 0.14F, 24,
                                GOLD_R, GOLD_G, GOLD_B, f * 0.84F);
                    }

                    // 4) Expanding golden-white cathedral shockwave rings + safe sanctuary ring echo + 16-ray starburst!
                    emitThinFlatRing(mat, vc, ox, oy + 0.18F, oz, outerR * (0.68F + 0.52F * easeOut(s)), 0.38F, 56,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.96F);
                    emitThinFlatRing(mat, vc, ox, oy + 0.32F, oz, outerR * (0.45F + 0.78F * easeOut(s)), 0.26F, 48,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.86F);
                    emitThinFlatRing(mat, vc, ox, oy + 0.12F, oz, safeIn, 0.18F, 44,
                            SANCTUARY_R, SANCTUARY_G, SANCTUARY_B, f * 0.72F);
                    emitThinFlatRing(mat, vc, ox, oy + 0.12F, oz, safeOut, 0.18F, 44,
                            SANCTUARY_R, SANCTUARY_G, SANCTUARY_B, f * 0.72F);
                    emitAngelicHaloWheel(mat, vc, ox, oy + 0.42F, oz, 5.2F + 2.4F * easeOut(s), age * 0.08F, f * 0.82F, false);
                    emitStarBurst(mat, vc, ox, oy + 0.75F, oz, 16, outerR * 1.18F, 0.18F * f, age * 0.09F,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.92F);
                }
            }
            case SolarielVfxPacket.KIND_SKY_MANDALA -> {
                float env = mandalaEnvelope(t);
                float r = Math.max(8.0F, fx.param) * (0.42F + 0.58F * easeOut(Math.min(1.0F, t * 2.6F)));
                float spin = age * 0.048F;
                // Colossal 3-axis rotating Ophanim Armillary Halo Wheel overhead!
                emitAngelicHaloWheel(mat, vc, ox, oy, oz, r, spin, env, true);
                // Counter-rotating upper cathedral crown halo
                emitAngelicHaloWheel(mat, vc, ox, oy + 2.4F, oz, r * 0.60F, -spin * 1.35F, env * 0.78F, false);
                // 12 radiant cathedral sunburst rays descending subtly from the rim
                for (int i = 0; i < 12; i++) {
                    float a = spin + i * (Mth.TWO_PI / 12.0F);
                    float c = Mth.cos(a), sn = Mth.sin(a);
                    float rx = ox + c * r, rz = oz + sn * r;
                    emitRibbon(mat, vc, rx, oy, rz, rx + c * 1.8F, oy - 7.5F, rz + sn * 1.8F,
                            0.14F, 0.025F, GOLD_R, GOLD_G, GOLD_B, env * 0.52F, 0.0F);
                }
            }
            case SolarielVfxPacket.KIND_PILLAR_RING -> {
                float env = pillarRingEnvelope(age, fx.lifeTicks);
                float baseAngle = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
                float elapsed = SolarielTiming.ringElapsed(age);
                float expandT = elapsed / SolarielTiming.RING_DURATION;
                float r = Mth.lerp(expandT, 2.5F, Math.max(8.0F, fx.param));
                float rot = baseAngle + elapsed * 0.042F;

                // Expanding golden ground cathedral ring
                emitThinFlatRing(mat, vc, ox, oy + 0.14F, oz, r, 0.22F, 48, GOLD_R, GOLD_G, GOLD_B, env * 0.88F);
                emitThinFlatRing(mat, vc, ox, oy + 0.16F, oz, Math.max(0.4F, r - 0.16F), 0.08F, 44,
                        WHITE_R, WHITE_G, WHITE_B, env * 0.78F);

                // 6 towering 28-meter tall 8-sided Volumetric Golden Pillars + floating halo crowns!
                for (int i = 0; i < 6; i++) {
                    float a = rot + i * (Mth.TWO_PI / 6.0F);
                    float px = ox + Mth.cos(a) * r;
                    float pz = oz + Mth.sin(a) * r;
                    emitVolumetricBeamCylinder(mat, vc, px, oy, pz, oy + 28.0F, 0.82F, 1.08F, 8,
                            GOLD_R, GOLD_G, GOLD_B, env * 0.74F, env * 0.36F);
                    emitVolumetricBeamCylinder(mat, vc, px, oy, pz, oy + 28.0F, 0.34F, 0.48F, 8,
                            WHITE_R, WHITE_G, WHITE_B, env * 0.94F, env * 0.46F);
                    // Floating halo crown around pillar + ground hitbox indicator ring (1.35m)
                    emitAngelicHaloWheel(mat, vc, px, oy + 6.8F, pz, 1.38F, age * 0.12F + i, env * 0.84F, false);
                    emitOrientedRing(mat, vc, px, oy + 27.6F, pz, 0.0F, 1.0F, 0.0F, 1.55F, 0.12F, 24,
                            GOLD_R, GOLD_G, GOLD_B, env * 0.72F);
                    emitThinFlatRing(mat, vc, px, oy + 0.18F, pz, 1.65F, 0.14F, 24,
                            WHITE_R, WHITE_G, WHITE_B, env * 0.82F);
                }
            }
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> {
                float f = 1.0F - t * t;
                float exp = easeOut(t);
                emitThinFlatRing(mat, vc, ox, oy + 0.50F, oz, 1.0F + exp * 6.4F, 0.18F, 36,
                        AMETHYST_R, AMETHYST_G, AMETHYST_B, f * 0.92F);
                emitThinFlatRing(mat, vc, ox, oy + 0.80F, oz, 0.8F + exp * 4.8F, 0.11F, 32,
                        GOLD_R, GOLD_G, GOLD_B, f * 0.84F);
                emitOrientedRing(mat, vc, ox, oy + 1.4F, oz, 0.55F, 0.80F, 0.22F, 1.5F + exp * 3.8F, 0.10F, 28,
                        WHITE_R, WHITE_G, WHITE_B, f * 0.76F);
                emitStarBurst(mat, vc, ox, oy + 1.1F, oz, 14, 1.6F + exp * 4.8F, 0.095F * f, age * 0.14F,
                        WHITE_R, WHITE_G, WHITE_B, f * 0.92F);
            }
            case SolarielVfxPacket.KIND_PHASE_PUSH -> {
                float f = 1.0F - t * t;
                float exp = easeOut(t);
                // Frame Solariel cleanly with expanding radial shockwaves + skyward crown spire above her head!
                emitThinFlatRing(mat, vc, ox, oy - 0.85F, oz, 2.2F + exp * 9.8F, 0.24F, 44,
                        GOLD_R, GOLD_G, GOLD_B, f * 0.90F);
                emitThinFlatRing(mat, vc, ox, oy - 0.55F, oz, 1.8F + exp * 7.6F, 0.14F, 40,
                        WHITE_R, WHITE_G, WHITE_B, f * 0.82F);
                emitAngelicHaloWheel(mat, vc, ox, oy + 2.85F + exp * 2.2F, oz, 2.8F + exp * 4.2F,
                        age * 0.12F, f * 0.76F, false);
                emitVolumetricBeamCylinder(mat, vc, ox, oy + 3.4F, oz, oy + 24.0F,
                        1.25F * f, 1.95F * f, 8, GOLD_R, GOLD_G, GOLD_B, f * 0.48F, f * 0.20F);
                emitStarBurst(mat, vc, ox, oy - 0.75F, oz, 16, 2.4F + exp * 7.5F, 0.10F * f, age * 0.08F,
                        GOLD_R, GOLD_G, GOLD_B, f * 0.78F);
            }
            case SolarielVfxPacket.KIND_AEGIS_DOME -> {
                // Slender 3-axis rotating Armillary Halo Sphere framing Solariel without obscuring her face/chest!
                float f = Mth.sin(t * Mth.PI);
                float r = Math.max(3.15F, fx.param);
                float cy = oy + 0.15F;
                float a1 = age * 0.095F;
                float a2 = -age * 0.125F;
                // 1) Equatorial golden sanctuary ring
                emitOrientedRing(mat, vc, ox, cy, oz, Mth.sin(a1) * 0.16F, 0.98F, Mth.cos(a1) * 0.16F,
                        r, 0.075F, 36, GOLD_R, GOLD_G, GOLD_B, f * 0.64F);
                // 2) Orthogonal celestial-cyan gyro ring
                emitOrientedRing(mat, vc, ox, cy, oz, Mth.cos(a1), 0.22F, Mth.sin(a1),
                        r * 0.95F, 0.065F, 32, SANCTUARY_R, SANCTUARY_G, SANCTUARY_B, f * 0.56F);
                // 3) Counter-rotating orthogonal pearl-white meridian ring
                emitOrientedRing(mat, vc, ox, cy, oz, -Mth.sin(a2) * 0.86F, 0.50F, Mth.cos(a2) * 0.86F,
                        r * 0.90F, 0.060F, 32, WHITE_R, WHITE_G, WHITE_B, f * 0.50F);
                // Crown ring floating cleanly above her head
                emitOrientedRing(mat, vc, ox, cy + r * 0.64F, oz, 0.0F, 1.0F, 0.0F,
                        r * 0.50F, 0.055F, 24, CYAN_R, CYAN_G, CYAN_B, f * 0.58F);
            }
            case SolarielVfxPacket.KIND_FEATHER_STORM -> {
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 0.05F) return;
                float baseYaw = (float) Math.atan2(dz, dx);
                float pitchY = dy / d;
                float horizScale = Mth.sqrt(Math.max(0.05F, 1.0F - pitchY * pitchY));
                for (int wave = 0; wave < 2; wave++) {
                    float fireAge = wave == 0 ? SolarielTiming.FEATHER_WAVE1 : SolarielTiming.FEATHER_WAVE2;
                    float local = age - fireAge;
                    if (local < 0.0F || local > 11.0F) continue;
                    float flight = Mth.clamp(local / 10.0F, 0.0F, 1.0F);
                    float tail = Math.max(0.0F, flight - 0.35F);
                    float fade = 1.0F - flight * flight;
                    for (int i = 0; i < 7; i++) {
                        float deg = (wave == 0 ? -39.0F : -33.0F) + i * 12.0F;
                        float yaw = baseYaw + (float) Math.toRadians(deg);
                        float rx = Mth.cos(yaw) * horizScale, ry = pitchY, rz = Mth.sin(yaw) * horizScale;
                        emitRibbon(mat, vc,
                                ox + rx * (1.2F + tail * 18.5F), oy + ry * (1.2F + tail * 18.5F), oz + rz * (1.2F + tail * 18.5F),
                                ox + rx * (1.8F + flight * 18.5F), oy + ry * (1.8F + flight * 18.5F), oz + rz * (1.8F + flight * 18.5F),
                                0.06F, 0.16F, GOLD_R, GOLD_G, GOLD_B, fade * 0.25F, fade * 0.88F);
                    }
                }
            }
            case SolarielVfxPacket.KIND_PRISM_BEAM -> {
                double baseYaw = fx.tx;
                double pitchY = fx.ty;
                float len = (float) Math.max(12.0, fx.tz);
                double horizScale = Math.sqrt(Math.max(0.05, 1.0 - pitchY * pitchY));
                if (age < SolarielTiming.PRISM_WINDUP) {
                    float w = age / SolarielTiming.PRISM_WINDUP;
                    double yaw = baseYaw + Math.toRadians(-55.0);
                    float rx = (float) (Math.cos(yaw) * horizScale), ry = (float) pitchY, rz = (float) (Math.sin(yaw) * horizScale);
                    emitOrientedCylinder(mat, vc, ox, oy, oz, ox + rx * len, oy + ry * len, oz + rz * len,
                            0.08F, 0.08F, 8, AMBER_R, AMBER_G, AMBER_B, 0.28F + w * 0.45F, 0.12F);
                    emitStarBurst(mat, vc, ox, oy, oz, 8, 1.8F * (1.2F - w * 0.5F), 0.12F, age * 0.18F,
                            GOLD_R, GOLD_G, GOLD_B, 0.65F);
                } else {
                    float sweepFrac = Mth.clamp((age - SolarielTiming.PRISM_WINDUP) / (float) SolarielTiming.PRISM_SWEEP, 0.0F, 1.0F);
                    float fade = age > (SolarielTiming.PRISM_WINDUP + SolarielTiming.PRISM_SWEEP - 4)
                            ? Mth.clamp((fx.lifeTicks - age) / 4.0F, 0.0F, 1.0F) : 1.0F;
                    double yaw = baseYaw + Math.toRadians(-55.0 + 110.0 * sweepFrac);
                    float rx = (float) (Math.cos(yaw) * horizScale), ry = (float) pitchY, rz = (float) (Math.sin(yaw) * horizScale);
                    float bx = ox + rx * len, by = oy + ry * len, bz = oz + rz * len;
                    emitOrientedCylinder(mat, vc, ox, oy, oz, bx, by, bz, 0.56F, 0.42F, 10,
                            GOLD_R, GOLD_G, GOLD_B, fade * 0.72F, fade * 0.42F);
                    emitOrientedCylinder(mat, vc, ox, oy, oz, bx, by, bz, 0.24F, 0.18F, 8,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.94F, fade * 0.72F);
                    emitOrientedHelix(mat, vc, ox, oy, oz, rx, ry, rz, len, 0.72F, 3.5F, age * 0.35F, 0.09F,
                            SANCTUARY_R, SANCTUARY_G, SANCTUARY_B, fade * 0.74F);
                    emitOrientedHelix(mat, vc, ox, oy, oz, rx, ry, rz, len, 0.64F, 3.5F, -age * 0.35F + Mth.PI, 0.08F,
                            AMETHYST_R, AMETHYST_G, AMETHYST_B, fade * 0.62F);
                }
            }
            case SolarielVfxPacket.KIND_DIVE_JUDGMENT -> {
                if (age < SolarielTiming.DIVE_IMPACT) {
                    float p = Mth.clamp(age / (float) SolarielTiming.DIVE_IMPACT, 0.0F, 1.0F);
                    emitThinFlatRing(mat, vc, ex, ey + 0.08F, ez, 3.2F * (1.0F - p * 0.30F), 0.22F, 36,
                            GOLD_R, GOLD_G, GOLD_B, 0.72F);
                    if (age >= SolarielTiming.DIVE_ASCENT) {
                        float dp = (age - SolarielTiming.DIVE_ASCENT) / (float) (SolarielTiming.DIVE_IMPACT - SolarielTiming.DIVE_ASCENT);
                        float px = Mth.lerp(dp, ox, ex), py = Mth.lerp(dp, oy, ey), pz = Mth.lerp(dp, oz, ez);
                        emitOrientedCylinder(mat, vc, ox, oy, oz, px, py, pz, 0.32F, 0.14F, 8,
                                WHITE_R, WHITE_G, WHITE_B, 0.20F, 0.90F);
                    }
                } else {
                    float s = Mth.clamp((age - SolarielTiming.DIVE_IMPACT) / 14.0F, 0.0F, 1.0F);
                    float f = 1.0F - s * s;
                    float r = 1.4F + easeOut(s) * fx.param;
                    emitThinFlatRing(mat, vc, ex, ey + 0.14F, ez, r, 0.52F, 44, GOLD_R, GOLD_G, GOLD_B, f * 0.90F);
                    emitThinFlatRing(mat, vc, ex, ey + 0.38F, ez, r * 0.96F, 0.24F, 40, WHITE_R, WHITE_G, WHITE_B, f * 0.86F);
                    emitVolumetricBeamCylinder(mat, vc, ex, ey, ez, ey + 14.0F, 1.6F * (1.0F - s * 0.5F), 0.45F, 8,
                            GOLD_R, GOLD_G, GOLD_B, f * 0.78F, f * 0.12F);
                    emitStarBurst(mat, vc, ex, ey + 0.6F, ez, 10, 4.2F * (0.4F + s * 0.8F), 0.18F, age * 0.15F,
                            WHITE_R, WHITE_G, WHITE_B, f * 0.88F);
                }
            }
            case SolarielVfxPacket.KIND_PYLON_PULSE -> {
                float r = Mth.lerp(t, 1.4F, Math.max(4.0F, fx.param));
                float fade = 1.0F - t * 0.45F;
                emitThinFlatRing(mat, vc, ox, oy + 0.08F, oz, r, 0.42F, 40, GOLD_R, GOLD_G, GOLD_B, fade * 0.86F);
                emitThinFlatRing(mat, vc, ox, oy + 0.26F, oz, r * 0.98F, 0.18F, 36, WHITE_R, WHITE_G, WHITE_B, fade * 0.80F);
            }
            case SolarielVfxPacket.KIND_PYLON_BACKLASH -> {
                float fade = 1.0F - t * t;
                float dx = ex - ox, dy = ey - oy, dz = ez - oz;
                float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                if (len > 0.1F) {
                    emitOrientedCylinder(mat, vc, ox, oy, oz, ex, ey, ez, 0.34F * fade, 0.52F * fade, 8,
                            AMETHYST_R, AMETHYST_G, AMETHYST_B, fade * 0.86F, fade * 0.92F);
                    emitOrientedCylinder(mat, vc, ox, oy, oz, ex, ey, ez, 0.14F * fade, 0.22F * fade, 8,
                            WHITE_R, WHITE_G, WHITE_B, fade * 0.95F, fade * 0.95F);
                    emitOrientedHelix(mat, vc, ox, oy, oz, dx / len, dy / len, dz / len, len,
                            0.55F, 3.0F, age * 0.32F, 0.10F, GOLD_R, GOLD_G, GOLD_B, fade * 0.82F);
                    emitStarBurst(mat, vc, ex, ey, ez, 10, 2.8F * easeOut(t), 0.16F, age * 0.22F,
                            AMETHYST_R, AMETHYST_G, AMETHYST_B, fade * 0.92F);
                }
            }
            default -> {}
        }
    }

    // =========================================================================
    // REQUIRED 3D GEOMETRY PRIMITIVES
    // =========================================================================

    /**
     * Closed 3D forged pearl-white &amp; burnished-gold angelic lance rendered in {@code SOLID_STREAK}:
     * <ul>
     *   <li>4-face beveled diamond lancehead (pearl-white upper bevel, warm-gold lower bevel with directional shading + raised golden spine)</li>
     *   <li>6-sided ornate golden winged crossguard + two true-3D swept angel-wing prongs ({@code ±u}, real 3D thickness {@code ±v})</li>
     *   <li>6-sided alabaster-gold fluted shaft with three burnished-gold grip rings</li>
     *   <li>Golden counterweight butt-finial pommel &amp; spike</li>
     * </ul>
     */
    private static void emitSculptedSeraphLance(Matrix4f mat, VertexConsumer vc,
                                                float tipX, float tipY, float tipZ,
                                                float fx, float fy, float fz,
                                                float len, float shaftR, float headW, float alpha) {
        if (alpha <= 0.015F || len < 0.14F || shaftR < 0.004F) return;
        float fLen = Mth.sqrt(fx * fx + fy * fy + fz * fz);
        if (fLen < 1.0e-4F) return;
        fx /= fLen; fy /= fLen; fz /= fLen;

        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F;
        float uy = 0.0F;
        float uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy;
        float vy = fz * ux - fx * uz;
        float vz = fx * uy - fy * ux;

        // 1) 4-face beveled diamond lancehead (0.00 .. 0.28 len)
        float d1 = len * 0.15F;
        float d2 = len * 0.28F;
        float w1 = headW, t1 = shaftR * 1.35F;
        float w2 = shaftR * 1.40F, t2 = shaftR * 1.15F;
        float s1x = tipX - fx * d1, s1y = tipY - fy * d1, s1z = tipZ - fz * d1;
        float s2x = tipX - fx * d2, s2y = tipY - fy * d2, s2z = tipZ - fz * d2;

        float[] cu1 = {w1, 0.0F, -w1, 0.0F};
        float[] cv1 = {0.0F, t1, 0.0F, -t1};
        float[] cu2 = {w2, 0.0F, -w2, 0.0F};
        float[] cv2 = {0.0F, t2, 0.0F, -t2};

        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            float sh = SHADE_4[i];
            // Upper bevel: pearl-white (0.98, 0.97, 0.92) with directional shading
            quad(mat, vc,
                    s1x + ux * cu1[i] + vx * cv1[i], s1y + uy * cu1[i] + vy * cv1[i], s1z + uz * cu1[i] + vz * cv1[i],
                    s1x + ux * cu1[j] + vx * cv1[j], s1y + uy * cu1[j] + vy * cv1[j], s1z + uz * cu1[j] + vz * cv1[j],
                    tipX, tipY, tipZ, tipX, tipY, tipZ,
                    PEARL_R * sh, PEARL_G * sh, PEARL_B * sh, alpha);
            // Lower bevel: warm burnished gold (0.98, 0.84, 0.44) with directional shading
            quad(mat, vc,
                    s2x + ux * cu2[i] + vx * cv2[i], s2y + uy * cu2[i] + vy * cv2[i], s2z + uz * cu2[i] + vz * cv2[i],
                    s2x + ux * cu2[j] + vx * cv2[j], s2y + uy * cu2[j] + vy * cv2[j], s2z + uz * cu2[j] + vz * cv2[j],
                    s1x + ux * cu1[j] + vx * cv1[j], s1y + uy * cu1[j] + vy * cv1[j], s1z + uz * cu1[j] + vz * cv1[j],
                    s1x + ux * cu1[i] + vx * cv1[i], s1y + uy * cu1[i] + vy * cv1[i], s1z + uz * cu1[i] + vz * cv1[i],
                    GOLD_R * sh, GOLD_G * sh, GOLD_B * sh, alpha);
        }

        // Raised gilded central spine ridge on both faces (±v)
        float df0 = len * 0.05F, df1 = len * 0.27F;
        float ridgeW = headW * 0.20F, ridgeT = shaftR * 1.48F;
        for (int side = -1; side <= 1; side += 2) {
            float bx0 = tipX - fx * df0 + vx * (ridgeT * side);
            float by0 = tipY - fy * df0 + vy * (ridgeT * side);
            float bz0 = tipZ - fz * df0 + vz * (ridgeT * side);
            float bx1 = tipX - fx * df1 + vx * (ridgeT * side);
            float by1 = tipY - fy * df1 + vy * (ridgeT * side);
            float bz1 = tipZ - fz * df1 + vz * (ridgeT * side);
            quad(mat, vc,
                    bx0 - ux * (ridgeW * 0.32F), by0 - uy * (ridgeW * 0.32F), bz0 - uz * (ridgeW * 0.32F),
                    bx0 + ux * (ridgeW * 0.32F), by0 + uy * (ridgeW * 0.32F), bz0 + uz * (ridgeW * 0.32F),
                    bx1 + ux * ridgeW, by1 + uy * ridgeW, bz1 + uz * ridgeW,
                    bx1 - ux * ridgeW, by1 - uy * ridgeW, bz1 - uz * ridgeW,
                    GOLD_R, GOLD_G, GOLD_B, alpha);
        }

        // 2) 6-sided ornate golden winged crossguard (0.28 .. 0.36 len)
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                len * 0.28F, len * 0.315F, shaftR * 1.42F, shaftR * 2.05F, GOLD_R, GOLD_G, GOLD_B, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                len * 0.315F, len * 0.36F, shaftR * 2.05F, shaftR * 1.28F, GOLD_R, GOLD_G, GOLD_B, alpha);

        // Two true-3D swept angel-wing prongs (±u, real 3D thickness ±v) + secondary feather tines
        float wingBaseD = len * 0.315F;
        float wingTipD = len * 0.235F;
        float wingF = shaftR * 0.56F;
        float wingThickV = shaftR * 0.72F;
        float[] wf = {wingF, 0.0F, -wingF, 0.0F};
        float[] wv = {0.0F, wingThickV, 0.0F, -wingThickV};
        for (int side = -1; side <= 1; side += 2) {
            // Primary swept-forward golden angel wing prong
            float bX = tipX - fx * wingBaseD + ux * (shaftR * 1.55F * side);
            float bY = tipY - fy * wingBaseD + uy * (shaftR * 1.55F * side);
            float bZ = tipZ - fz * wingBaseD + uz * (shaftR * 1.55F * side);
            float ptX = tipX - fx * wingTipD + ux * (headW * 1.65F * side);
            float ptY = tipY - fy * wingTipD + uy * (headW * 1.65F * side);
            float ptZ = tipZ - fz * wingTipD + uz * (headW * 1.65F * side);
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) & 3;
                float sh = SHADE_4[i];
                quad(mat, vc,
                        bX + fx * wf[i] + vx * wv[i], bY + fy * wf[i] + vy * wv[i], bZ + fz * wf[i] + vz * wv[i],
                        bX + fx * wf[j] + vx * wv[j], bY + fy * wf[j] + vy * wv[j], bZ + fz * wf[j] + vz * wv[j],
                        ptX, ptY, ptZ, ptX, ptY, ptZ,
                        GOLD_R * sh, GOLD_G * sh, GOLD_B * sh, alpha);
            }
            // Secondary swept-back pearl-gold pinion feather prong
            float sbX = tipX - fx * (len * 0.34F) + ux * (shaftR * 1.38F * side);
            float sbY = tipY - fy * (len * 0.34F) + uy * (shaftR * 1.38F * side);
            float sbZ = tipZ - fz * (len * 0.34F) + uz * (shaftR * 1.38F * side);
            float sptX = tipX - fx * (len * 0.385F) + ux * (headW * 1.15F * side);
            float sptY = tipY - fy * (len * 0.385F) + uy * (headW * 1.15F * side);
            float sptZ = tipZ - fz * (len * 0.385F) + uz * (headW * 1.15F * side);
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) & 3;
                float sh = SHADE_4[i];
                quad(mat, vc,
                        sbX + fx * (wf[i] * 0.68F) + vx * (wv[i] * 0.68F),
                        sbY + fy * (wf[i] * 0.68F) + vy * (wv[i] * 0.68F),
                        sbZ + fz * (wf[i] * 0.68F) + vz * (wv[i] * 0.68F),
                        sbX + fx * (wf[j] * 0.68F) + vx * (wv[j] * 0.68F),
                        sbY + fy * (wf[j] * 0.68F) + vy * (wv[j] * 0.68F),
                        sbZ + fz * (wf[j] * 0.68F) + vz * (wv[j] * 0.68F),
                        sptX, sptY, sptZ, sptX, sptY, sptZ,
                        PEARL_R * sh, PEARL_G * sh, PEARL_B * sh, alpha);
            }
        }

        // 3) 6-sided alabaster-gold fluted shaft (0.36 .. 0.91 len) + 3 golden grip rings
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                len * 0.36F, len * 0.91F, shaftR, shaftR * 0.86F, ALABASTER_R, ALABASTER_G, ALABASTER_B, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                len * 0.50F, len * 0.535F, shaftR * 1.18F, shaftR * 1.18F, GOLD_R, GOLD_G, GOLD_B, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                len * 0.66F, len * 0.695F, shaftR * 1.18F, shaftR * 1.18F, GOLD_R, GOLD_G, GOLD_B, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                len * 0.81F, len * 0.845F, shaftR * 1.16F, shaftR * 1.16F, GOLD_R, GOLD_G, GOLD_B, alpha);

        // 4) Golden counterweight butt-finial (0.91 .. 1.00 len)
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                len * 0.91F, len * 0.942F, shaftR * 1.08F, shaftR * 1.36F, GOLD_R, GOLD_G, GOLD_B, alpha);
        emitHexFrustum(mat, vc, tipX, tipY, tipZ, fx, fy, fz, ux, uy, uz, vx, vy, vz,
                len * 0.942F, len * 1.00F, shaftR * 1.36F, 0.0F, GOLD_R, GOLD_G, GOLD_B, alpha);
    }

    /**
     * Closed {@code segs}-sided vertical 3D volumetric light cylinder from {@code y0} to {@code y1}.
     * Never flattens edge-on and keeps luminous alpha all the way into the heavens.
     */
    private static void emitVolumetricBeamCylinder(Matrix4f mat, VertexConsumer vc,
                                                   float cx, float y0, float cz, float y1,
                                                   float rBot, float rTop, int segs,
                                                   float r, float g, float b, float aBot, float aTop) {
        if ((aBot <= 0.012F && aTop <= 0.012F) || y1 <= y0 + 0.05F) return;
        int n = Math.max(6, segs);
        float yMid = y0 + (y1 - y0) * 0.28F;
        float rMid = Mth.lerp(0.28F, rBot, rTop);
        float aMid = Mth.lerp(0.24F, aBot, aTop);

        for (int i = 0; i < n; i++) {
            float ang0 = i * Mth.TWO_PI / n;
            float ang1 = (i + 1) * Mth.TWO_PI / n;
            float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
            float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);
            // Subtle facet radiance variation gives real 3D cylindrical volume
            float mod = 0.88F + 0.12F * Mth.cos(ang0 * 2.0F);
            float ab = clamp01(aBot * mod);
            float am = clamp01(aMid * mod);
            float at = clamp01(aTop * mod);

            // Lower cathedral impact section (y0 -> yMid)
            vc.vertex(mat, cx + c0 * rBot, y0, cz + s0 * rBot).color(r, g, b, ab).endVertex();
            vc.vertex(mat, cx + c1 * rBot, y0, cz + s1 * rBot).color(r, g, b, ab).endVertex();
            vc.vertex(mat, cx + c1 * rMid, yMid, cz + s1 * rMid).color(r, g, b, am).endVertex();
            vc.vertex(mat, cx + c0 * rMid, yMid, cz + s0 * rMid).color(r, g, b, am).endVertex();

            // Upper sky-piercing section (yMid -> y1)
            vc.vertex(mat, cx + c0 * rMid, yMid, cz + s0 * rMid).color(r, g, b, am).endVertex();
            vc.vertex(mat, cx + c1 * rMid, yMid, cz + s1 * rMid).color(r, g, b, am).endVertex();
            vc.vertex(mat, cx + c1 * rTop, y1, cz + s1 * rTop).color(r, g, b, at).endVertex();
            vc.vertex(mat, cx + c0 * rTop, y1, cz + s0 * rTop).color(r, g, b, at).endVertex();
        }
    }

    /**
     * Luminous golden/pearl spiral ribbon coiling upward around a pillar of judgment.
     * Uses continuous stitched dual-plane ribbon quads so there are zero gaps from any angle.
     */
    private static void emitHeavenlyHelix(Matrix4f mat, VertexConsumer vc,
                                          float cx, float y0, float cz,
                                          float height, float radius, float turns,
                                          float phase, float width,
                                          float r, float g, float b, float a) {
        if (a <= 0.015F || height <= 0.1F || width <= 0.004F) return;
        int segs = Math.max(28, (int) (Math.abs(turns) * 14.0F));
        float prevX = 0, prevY = 0, prevZ = 0;
        float prevRx = 0, prevRz = 0, prevA = 0, prevW = 0;

        for (int i = 0; i <= segs; i++) {
            float u = (float) i / segs;
            float ang = phase + u * turns * Mth.TWO_PI;
            float c = Mth.cos(ang), s = Mth.sin(ang);
            float rad = radius * (0.94F + 0.14F * u);
            float x = cx + c * rad;
            float y = y0 + u * height;
            float z = cz + s * rad;
            float segA = clamp01(a * Mth.lerp(u, 1.0F, 0.42F));
            float segW = width * Mth.lerp(u, 1.0F, 0.72F);

            if (i > 0) {
                // Vertical ribbon face (visible from the side)
                vc.vertex(mat, prevX, prevY - prevW, prevZ).color(r, g, b, prevA).endVertex();
                vc.vertex(mat, prevX, prevY + prevW, prevZ).color(r, g, b, prevA).endVertex();
                vc.vertex(mat, x, y + segW, z).color(r, g, b, segA).endVertex();
                vc.vertex(mat, x, y - segW, z).color(r, g, b, segA).endVertex();

                // Radial-horizontal ribbon face (visible from above/below)
                vc.vertex(mat, prevX - prevRx * prevW, prevY, prevZ - prevRz * prevW).color(r, g, b, prevA * 0.85F).endVertex();
                vc.vertex(mat, prevX + prevRx * prevW, prevY, prevZ + prevRz * prevW).color(r, g, b, prevA * 0.85F).endVertex();
                vc.vertex(mat, x + c * segW, y, z + s * segW).color(r, g, b, segA * 0.85F).endVertex();
                vc.vertex(mat, x - c * segW, y, z - s * segW).color(r, g, b, segA * 0.85F).endVertex();
            }
            prevX = x; prevY = y; prevZ = z;
            prevRx = c; prevRz = s; prevA = segA; prevW = segW;
        }
    }

    /**
     * Crisp 3D ring oriented perpendicular to normal {@code (nx, ny, nz)}.
     */
    private static void emitOrientedRing(Matrix4f mat, VertexConsumer vc,
                                         float cx, float cy, float cz,
                                         float nx, float ny, float nz,
                                         float radius, float width, int segs,
                                         float r, float g, float b, float a) {
        if (a <= 0.015F || radius <= 0.05F) return;
        float nLen = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (nLen < 1.0e-4F) {
            nx = 0.0F; ny = 1.0F; nz = 0.0F;
        } else {
            nx /= nLen; ny /= nLen; nz /= nLen;
        }
        float ux = Math.abs(ny) < 0.92F ? -nz : 1.0F;
        float uy = 0.0F;
        float uz = Math.abs(ny) < 0.92F ? nx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = ny * uz - nz * uy;
        float vy = nz * ux - nx * uz;
        float vz = nx * uy - ny * ux;

        int n = Math.max(12, segs);
        float rIn = Math.max(0.03F, radius - width);
        float aIn = clamp01(a * 0.45F);
        float aOut = clamp01(a);
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n;
            float a1 = (i + 1) * Mth.TWO_PI / n;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float d0x = ux * c0 + vx * s0, d0y = uy * c0 + vy * s0, d0z = uz * c0 + vz * s0;
            float d1x = ux * c1 + vx * s1, d1y = uy * c1 + vy * s1, d1z = uz * c1 + vz * s1;

            vc.vertex(mat, cx + d0x * rIn, cy + d0y * rIn, cz + d0z * rIn).color(r, g, b, aIn).endVertex();
            vc.vertex(mat, cx + d0x * radius, cy + d0y * radius, cz + d0z * radius).color(r, g, b, aOut).endVertex();
            vc.vertex(mat, cx + d1x * radius, cy + d1y * radius, cz + d1z * radius).color(r, g, b, aOut).endVertex();
            vc.vertex(mat, cx + d1x * rIn, cy + d1y * rIn, cz + d1z * rIn).color(r, g, b, aIn).endVertex();
        }
    }

    /**
     * True 3D Ophanim / Seraphim Armillary Halo Wheel:
     * outer ornate golden ring + counter-rotating inner pearl-white ring + 8/12 radiant cathedral
     * compass spikes + inscribed sacred star-polygon + optional 2 counter-tilted 3D gyroscopic armillary rings.
     */
    private static void emitAngelicHaloWheel(Matrix4f mat, VertexConsumer vc,
                                             float cx, float cy, float cz,
                                             float radius, float spin, float alpha,
                                             boolean includeTiltedGyros) {
        if (alpha <= 0.015F || radius <= 0.1F) return;
        int ringSegs = radius >= 5.0F ? 48 : 32;
        float band = Math.max(0.08F, radius * 0.036F);

        // 1) Outer ornate golden halo ring + delicate outer hairline rim
        emitOrientedRing(mat, vc, cx, cy, cz, 0.0F, 1.0F, 0.0F,
                radius, band * 1.15F, ringSegs, GOLD_R, GOLD_G, GOLD_B, alpha * 0.92F);
        emitOrientedRing(mat, vc, cx, cy, cz, 0.0F, 1.0F, 0.0F,
                radius * 1.07F, band * 0.42F, ringSegs, WHITE_R, WHITE_G, WHITE_B, alpha * 0.62F);

        // 2) Counter-rotating inner pearl-white ring & innermost golden sanctuary ring
        emitOrientedRing(mat, vc, cx, cy + 0.12F, cz, 0.0F, 1.0F, 0.0F,
                radius * 0.68F, band * 0.85F, ringSegs, WHITE_R, WHITE_G, WHITE_B, alpha * 0.84F);
        emitOrientedRing(mat, vc, cx, cy - 0.08F, cz, 0.0F, 1.0F, 0.0F,
                radius * 0.34F, band * 0.65F, Math.max(20, ringSegs - 12), GOLD_R, GOLD_G, GOLD_B, alpha * 0.78F);

        // 3) 8 or 12 radiant cathedral compass spikes (alternating grand sunburst spikes & needle spokes)
        int spikes = radius >= 5.0F ? 12 : 8;
        for (int i = 0; i < spikes; i++) {
            float a = spin + i * (Mth.TWO_PI / spikes);
            float c = Mth.cos(a), s = Mth.sin(a);
            boolean major = (i & 1) == 0;
            float r0 = major ? radius * 0.32F : radius * 0.64F;
            float r1 = major ? radius * 1.24F : radius * 1.10F;
            float w0 = major ? band * 0.72F : band * 0.40F;
            emitRibbon(mat, vc, cx + c * r0, cy, cz + s * r0, cx + c * r1, cy, cz + s * r1,
                    w0, 0.014F,
                    major ? WHITE_R : GOLD_R, major ? WHITE_G : GOLD_G, major ? WHITE_B : GOLD_B,
                    alpha * (major ? 0.88F : 0.72F), alpha * 0.18F);
        }

        // 4) Inscribed sacred geometric cathedral star-chords (overlapping polygons)
        int polyVerts = spikes / 2; // 6 for colossal mandala (hexagram!), 4 for smaller halo (octagram!)
        for (int layer = 0; layer < 2; layer++) {
            float baseRot = (layer == 0 ? spin : -spin * 1.2F) + layer * (Mth.PI / polyVerts);
            float polyR = radius * (layer == 0 ? 0.96F : 0.68F);
            for (int i = 0; i < polyVerts; i++) {
                float a0 = baseRot + i * (Mth.TWO_PI / polyVerts);
                float a1 = baseRot + ((i + 2) % polyVerts) * (Mth.TWO_PI / polyVerts);
                if (polyVerts == 4) a1 = baseRot + ((i + 1) % polyVerts) * (Mth.TWO_PI / polyVerts);
                emitRibbon(mat, vc,
                        cx + Mth.cos(a0) * polyR, cy + 0.04F, cz + Mth.sin(a0) * polyR,
                        cx + Mth.cos(a1) * polyR, cy + 0.04F, cz + Mth.sin(a1) * polyR,
                        band * 0.30F, band * 0.30F,
                        layer == 0 ? GOLD_R : SANCTUARY_R,
                        layer == 0 ? GOLD_G : SANCTUARY_G,
                        layer == 0 ? GOLD_B : SANCTUARY_B,
                        alpha * 0.62F, alpha * 0.62F);
            }
        }

        // 5) Two counter-tilted 3D gyroscopic armillary rings (Ophanim spheres)
        if (includeTiltedGyros) {
            float g1 = spin * 1.15F;
            float g2 = -spin * 1.45F;
            // Tilted ~38 deg precessing golden-pearl armillary gyro
            emitOrientedRing(mat, vc, cx, cy, cz,
                    Mth.cos(g1) * 0.62F, 0.78F, Mth.sin(g1) * 0.62F,
                    radius * 0.86F, band * 0.95F, ringSegs, GOLD_R, GOLD_G, GOLD_B, alpha * 0.84F);
            // Counter-tilted ~52 deg precessing celestial-cyan armillary gyro
            emitOrientedRing(mat, vc, cx, cy, cz,
                    Mth.cos(g2) * 0.79F, 0.61F, Mth.sin(g2) * 0.79F,
                    radius * 0.74F, band * 0.82F, ringSegs, SANCTUARY_R, SANCTUARY_G, SANCTUARY_B, alpha * 0.78F);
            // 4 radiant Ophanim cardinal eyes on the outer rim
            for (int k = 0; k < 4; k++) {
                float a = -spin * 0.8F + k * Mth.HALF_PI;
                float ex = cx + Mth.cos(a) * radius;
                float ez = cz + Mth.sin(a) * radius;
                emitOrientedRing(mat, vc, ex, cy, ez, 0.0F, 1.0F, 0.0F,
                        radius * 0.095F, band * 0.50F, 16, WHITE_R, WHITE_G, WHITE_B, alpha * 0.90F);
            }
        }
    }

    /**
     * True 3D vertical blazing blade-wall of golden cathedral light from {@code (x0, y, z0)} to {@code (x1, y, z1)}.
     * Constructed as a closed 3D volumetric prism with a glowing crest and razor ground seam.
     */
    private static void emitVerticalLightWall(Matrix4f mat, VertexConsumer vc,
                                              float x0, float y, float z0,
                                              float x1, float z1,
                                              float height, float halfThick,
                                              float r, float g, float b, float a) {
        if (a <= 0.015F || height <= 0.05F) return;
        float dx = x1 - x0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dz * dz);
        if (len < 1.0e-4F) return;
        float px = (-dz / len) * halfThick;
        float pz = (dx / len) * halfThick;

        float yMid = y + height * 0.42F;
        float yTop = y + height;
        float aBot = clamp01(a);
        float aMid = clamp01(a * 0.86F);
        float aTop = clamp01(a * 0.36F);
        float topPx = px * 0.35F, topPz = pz * 0.35F;

        // +perp and -perp vertical prism walls (2 vertical tiers for luminous cathedral gradient)
        for (int side = -1; side <= 1; side += 2) {
            float ox = px * side, oz = pz * side;
            float tx = topPx * side, tz = topPz * side;
            // Lower blazing core tier (y -> yMid)
            vc.vertex(mat, x0 + ox, y, z0 + oz).color(r, g, b, aBot).endVertex();
            vc.vertex(mat, x1 + ox, y, z1 + oz).color(r, g, b, aBot).endVertex();
            vc.vertex(mat, x1 + ox * 0.78F, yMid, z1 + oz * 0.78F).color(r, g, b, aMid).endVertex();
            vc.vertex(mat, x0 + ox * 0.78F, yMid, z0 + oz * 0.78F).color(r, g, b, aMid).endVertex();
            // Upper cathedral spire tier (yMid -> yTop)
            vc.vertex(mat, x0 + ox * 0.78F, yMid, z0 + oz * 0.78F).color(r, g, b, aMid).endVertex();
            vc.vertex(mat, x1 + ox * 0.78F, yMid, z1 + oz * 0.78F).color(r, g, b, aMid).endVertex();
            vc.vertex(mat, x1 + tx, yTop, z1 + tz).color(r, g, b, aTop).endVertex();
            vc.vertex(mat, x0 + tx, yTop, z0 + tz).color(r, g, b, aTop).endVertex();
        }

        // Front & back vertical blade end-caps so wall looks solid even viewed end-on!
        vc.vertex(mat, x0 - px, y, z0 - pz).color(r, g, b, aBot).endVertex();
        vc.vertex(mat, x0 + px, y, z0 + pz).color(r, g, b, aBot).endVertex();
        vc.vertex(mat, x0 + topPx, yTop, z0 + topPz).color(r, g, b, aTop).endVertex();
        vc.vertex(mat, x0 - topPx, yTop, z0 - topPz).color(r, g, b, aTop).endVertex();

        vc.vertex(mat, x1 - px, y, z1 - pz).color(r, g, b, aBot).endVertex();
        vc.vertex(mat, x1 + px, y, z1 + pz).color(r, g, b, aBot).endVertex();
        vc.vertex(mat, x1 + topPx, yTop, z1 + topPz).color(r, g, b, aTop).endVertex();
        vc.vertex(mat, x1 - topPx, yTop, z1 - topPz).color(r, g, b, aTop).endVertex();

        // Ground radiant base strip
        vc.vertex(mat, x0 - px * 1.45F, y + 0.08F, z0 - pz * 1.45F).color(r, g, b, aBot * 0.75F).endVertex();
        vc.vertex(mat, x0 + px * 1.45F, y + 0.08F, z0 + pz * 1.45F).color(r, g, b, aBot * 0.75F).endVertex();
        vc.vertex(mat, x1 + px * 1.45F, y + 0.08F, z1 + pz * 1.45F).color(r, g, b, aBot * 0.75F).endVertex();
        vc.vertex(mat, x1 - px * 1.45F, y + 0.08F, z1 - pz * 1.45F).color(r, g, b, aBot * 0.75F).endVertex();
    }

    // =========================================================================
    // SUPPORTING 3D PRIMITIVES
    // =========================================================================

    private static void emitHexFrustum(Matrix4f mat, VertexConsumer vc,
                                       float tipX, float tipY, float tipZ,
                                       float fx, float fy, float fz,
                                       float ux, float uy, float uz,
                                       float vx, float vy, float vz,
                                       float d0, float d1, float r0, float r1,
                                       float r, float g, float b, float alpha) {
        float c0x = tipX - fx * d0, c0y = tipY - fy * d0, c0z = tipZ - fz * d0;
        float c1x = tipX - fx * d1, c1y = tipY - fy * d1, c1z = tipZ - fz * d1;
        for (int i = 0; i < 6; i++) {
            float a0 = i * (Mth.TWO_PI / 6.0F);
            float a1 = (i + 1) * (Mth.TWO_PI / 6.0F);
            float cs0 = Mth.cos(a0), sn0 = Mth.sin(a0);
            float cs1 = Mth.cos(a1), sn1 = Mth.sin(a1);
            float sh = SHADE_6[i];
            quad(mat, vc,
                    c0x + (ux * cs0 + vx * sn0) * r0, c0y + (uy * cs0 + vy * sn0) * r0, c0z + (uz * cs0 + vz * sn0) * r0,
                    c0x + (ux * cs1 + vx * sn1) * r0, c0y + (uy * cs1 + vy * sn1) * r0, c0z + (uz * cs1 + vz * sn1) * r0,
                    c1x + (ux * cs1 + vx * sn1) * r1, c1y + (uy * cs1 + vy * sn1) * r1, c1z + (uz * cs1 + vz * sn1) * r1,
                    c1x + (ux * cs0 + vx * sn0) * r1, c1y + (uy * cs0 + vy * sn0) * r1, c1z + (uz * cs0 + vz * sn0) * r1,
                    r * sh, g * sh, b * sh, alpha);
        }
    }

    private static void emitCrystalShard(Matrix4f mat, VertexConsumer vc,
                                         float cx, float cy, float cz,
                                         float fx, float fy, float fz,
                                         float len, float rad,
                                         float r, float g, float b, float alpha) {
        if (alpha <= 0.015F || len <= 0.04F) return;
        float fLen = Mth.sqrt(fx * fx + fy * fy + fz * fz);
        if (fLen < 1.0e-4F) {
            fx = 0.0F; fy = 1.0F; fz = 0.0F;
        } else {
            fx /= fLen; fy /= fLen; fz /= fLen;
        }
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        float t0x = cx + fx * (len * 0.55F), t0y = cy + fy * (len * 0.55F), t0z = cz + fz * (len * 0.55F);
        float t1x = cx - fx * (len * 0.45F), t1y = cy - fy * (len * 0.45F), t1z = cz - fz * (len * 0.45F);
        float[] cu = {rad, 0.0F, -rad, 0.0F};
        float[] cv = {0.0F, rad, 0.0F, -rad};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            float sh = SHADE_4[i];
            quad(mat, vc,
                    cx + ux * cu[i] + vx * cv[i], cy + uy * cu[i] + vy * cv[i], cz + uz * cu[i] + vz * cv[i],
                    cx + ux * cu[j] + vx * cv[j], cy + uy * cu[j] + vy * cv[j], cz + uz * cu[j] + vz * cv[j],
                    t0x, t0y, t0z, t0x, t0y, t0z,
                    r * sh, g * sh, b * sh, alpha);
            quad(mat, vc,
                    cx + ux * cu[j] + vx * cv[j], cy + uy * cu[j] + vy * cv[j], cz + uz * cu[j] + vz * cv[j],
                    cx + ux * cu[i] + vx * cv[i], cy + uy * cu[i] + vy * cv[i], cz + uz * cu[i] + vz * cv[i],
                    t1x, t1y, t1z, t1x, t1y, t1z,
                    r * sh * 0.85F, g * sh * 0.85F, b * sh * 0.85F, alpha);
        }
    }

    /** Arbitrary-axis closed 3D volumetric cylinder (used for Gilded Thrust & Pylon Tether). */
    private static void emitOrientedCylinder(Matrix4f mat, VertexConsumer vc,
                                             float x0, float y0, float z0,
                                             float x1, float y1, float z1,
                                             float r0, float r1, int segs,
                                             float r, float g, float b, float a0, float a1) {
        if (a0 <= 0.015F && a1 <= 0.015F) return;
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-4F) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        int n = Math.max(6, segs);
        float ca0 = clamp01(a0), ca1 = clamp01(a1);
        for (int i = 0; i < n; i++) {
            float ang0 = i * Mth.TWO_PI / n;
            float ang1 = (i + 1) * Mth.TWO_PI / n;
            float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
            float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);
            float d0x = ux * c0 + vx * s0, d0y = uy * c0 + vy * s0, d0z = uz * c0 + vz * s0;
            float d1x = ux * c1 + vx * s1, d1y = uy * c1 + vy * s1, d1z = uz * c1 + vz * s1;

            vc.vertex(mat, x0 + d0x * r0, y0 + d0y * r0, z0 + d0z * r0).color(r, g, b, ca0).endVertex();
            vc.vertex(mat, x0 + d1x * r0, y0 + d1y * r0, z0 + d1z * r0).color(r, g, b, ca0).endVertex();
            vc.vertex(mat, x1 + d1x * r1, y1 + d1y * r1, z1 + d1z * r1).color(r, g, b, ca1).endVertex();
            vc.vertex(mat, x1 + d0x * r1, y1 + d0y * r1, z1 + d0z * r1).color(r, g, b, ca1).endVertex();
        }
    }

    /** Arbitrary-axis braided spiral helix (used for Solar Pylon golden tether). */
    private static void emitOrientedHelix(Matrix4f mat, VertexConsumer vc,
                                          float ox, float oy, float oz,
                                          float fx, float fy, float fz,
                                          float len, float radius, float turns,
                                          float phase, float halfW,
                                          float r, float g, float b, float a) {
        if (a <= 0.015F || len < 0.08F) return;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;

        int segs = 24;
        float px = ox, py = oy, pz = oz;
        for (int i = 0; i <= segs; i++) {
            float u = (float) i / segs;
            float env = 0.35F + 0.65F * Mth.sin(u * Mth.PI);
            float rad = radius * env;
            float ang = phase + u * turns * Mth.TWO_PI;
            float c = Mth.cos(ang) * rad, s = Mth.sin(ang) * rad;
            float x = ox + fx * (u * len) + ux * c + vx * s;
            float y = oy + fy * (u * len) + uy * c + vy * s;
            float z = oz + fz * (u * len) + uz * c + vz * s;
            if (i > 0) {
                emitRibbon(mat, vc, px, py, pz, x, y, z, halfW, halfW, r, g, b, a * 0.85F, a);
            }
            px = x; py = y; pz = z;
        }
    }

    private static void emitRazorCrescent(Matrix4f mat, VertexConsumer vc,
                                          float cx, float cy, float cz,
                                          float aimYaw, float radius, float maxBand, float arcDeg,
                                          float tiltRad, float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        int segs = 28;
        float arc = (float) Math.toRadians(arcDeg);
        float start = aimYaw - arc * 0.5F;
        for (int i = 0; i < segs; i++) {
            float f0 = (float) i / segs, f1 = (float) (i + 1) / segs;
            float u0 = f0 * 2.0F - 1.0F, u1 = f1 * 2.0F - 1.0F;
            float w0 = maxBand * (float) Math.pow(Math.max(0.0F, 1.0F - u0 * u0), 1.55);
            float w1 = maxBand * (float) Math.pow(Math.max(0.0F, 1.0F - u1 * u1), 1.55);
            float a0 = start + f0 * arc, a1 = start + f1 * arc;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float y0 = cy + u0 * tiltRad * radius, y1 = cy + u1 * tiltRad * radius;
            float ea0 = clamp01(a * (1.0F - Math.abs(u0) * 0.62F));
            float ea1 = clamp01(a * (1.0F - Math.abs(u1) * 0.62F));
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
        int segs = 28;
        float arc = (float) Math.toRadians(arcDeg);
        float start = aimYaw - arc * 0.5F;
        float rIn = Math.max(0.05F, radius - width);
        float ca = clamp01(a);
        for (int i = 0; i < segs; i++) {
            float a0 = start + arc * i / segs, a1 = start + arc * (i + 1) / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, cx + c0 * rIn, y, cz + s0 * rIn).color(r, g, b, ca * 0.42F).endVertex();
            vc.vertex(mat, cx + c0 * radius, y, cz + s0 * radius).color(r, g, b, ca).endVertex();
            vc.vertex(mat, cx + c1 * radius, y, cz + s1 * radius).color(r, g, b, ca).endVertex();
            vc.vertex(mat, cx + c1 * rIn, y, cz + s1 * rIn).color(r, g, b, ca * 0.42F).endVertex();
        }
    }

    private static void emitThinFlatRing(Matrix4f mat, VertexConsumer vc, float cx, float y, float cz,
                                         float radius, float width, int segs,
                                         float r, float g, float b, float a) {
        if (a <= 0.015F || radius <= 0.05F) return;
        float rIn = Math.max(0.04F, radius - width);
        float ca = clamp01(a);
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, cx + c0 * rIn, y, cz + s0 * rIn).color(r, g, b, ca * 0.45F).endVertex();
            vc.vertex(mat, cx + c0 * radius, y, cz + s0 * radius).color(r, g, b, ca).endVertex();
            vc.vertex(mat, cx + c1 * radius, y, cz + s1 * radius).color(r, g, b, ca).endVertex();
            vc.vertex(mat, cx + c1 * rIn, y, cz + s1 * rIn).color(r, g, b, ca * 0.45F).endVertex();
        }
    }

    private static void emitStarBurst(Matrix4f mat, VertexConsumer vc, float cx, float cy, float cz,
                                      int rays, float len, float halfW, float spin,
                                      float r, float g, float b, float a) {
        if (a <= 0.015F) return;
        for (int i = 0; i < rays; i++) {
            float az = spin + i * (Mth.TWO_PI / rays);
            float el = ((i % 3) - 1) * 0.46F + 0.14F;
            float ce = Mth.cos(el);
            emitRibbon(mat, vc, cx, cy, cz,
                    cx + Mth.cos(az) * ce * len, cy + Mth.sin(el) * len, cz + Mth.sin(az) * ce * len,
                    halfW, 0.010F, r, g, b, a, 0.0F);
        }
    }

    private static void emitRibbon(Matrix4f mat, VertexConsumer vc,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float w0, float w1,
                                   float r, float g, float b, float a0, float a1) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-4F) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F, uy = 0.0F, uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float ul = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        float vx = fy * uz - fz * uy, vy = fz * ux - fx * uz, vz = fx * uy - fy * ux;
        float ca0 = clamp01(a0), ca1 = clamp01(a1);
        vc.vertex(mat, x0 - ux * w0, y0 - uy * w0, z0 - uz * w0).color(r, g, b, ca0).endVertex();
        vc.vertex(mat, x0 + ux * w0, y0 + uy * w0, z0 + uz * w0).color(r, g, b, ca0).endVertex();
        vc.vertex(mat, x1 + ux * w1, y1 + uy * w1, z1 + uz * w1).color(r, g, b, ca1).endVertex();
        vc.vertex(mat, x1 - ux * w1, y1 - uy * w1, z1 - uz * w1).color(r, g, b, ca1).endVertex();
        vc.vertex(mat, x0 - vx * w0, y0 - vy * w0, z0 - vz * w0).color(r, g, b, ca0).endVertex();
        vc.vertex(mat, x0 + vx * w0, y0 + vy * w0, z0 + vz * w0).color(r, g, b, ca0).endVertex();
        vc.vertex(mat, x1 + vx * w1, y1 + vy * w1, z1 + vz * w1).color(r, g, b, ca1).endVertex();
        vc.vertex(mat, x1 - vx * w1, y1 - vy * w1, z1 - vz * w1).color(r, g, b, ca1).endVertex();
    }

    private static void quad(Matrix4f mat, VertexConsumer vc,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float r, float g, float b, float a) {
        float cr = clamp01(r), cg = clamp01(g), cb = clamp01(b), ca = clamp01(a);
        vc.vertex(mat, x0, y0, z0).color(cr, cg, cb, ca).endVertex();
        vc.vertex(mat, x1, y1, z1).color(cr, cg, cb, ca).endVertex();
        vc.vertex(mat, x2, y2, z2).color(cr, cg, cb, ca).endVertex();
        vc.vertex(mat, x3, y3, z3).color(cr, cg, cb, ca).endVertex();
    }

    private static float plungeProgress(float age, int impact) {
        float fall = Mth.clamp((age - impact + 5) / 5.0F, 0, 1);
        return fall * fall;
    }

    private static int barrageCount(float param) {
        if (param <= 0.5F) return 7;
        return Math.max(5, Math.min(9, Math.round(param)));
    }

    private static float mandalaEnvelope(float t) {
        float fadeIn = Math.min(1.0F, t * 5.2F);
        float fadeOut = t < 0.80F ? 1.0F : (1.0F - (t - 0.80F) / 0.20F);
        return clamp01(fadeIn * fadeOut);
    }

    private static float pillarRingEnvelope(float age, int lifeTicks) {
        float fadeIn = Math.min(1.0F, age / 6.0F);
        float fadeOut = Math.min(1.0F, (lifeTicks - age) / 6.0F);
        return clamp01(fadeIn * fadeOut);
    }

    private static float easeOut(float t) {
        float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - u * u * u;
    }

    private static float clamp01(float v) {
        return Mth.clamp(v, 0.0F, 1.0F);
    }
}
