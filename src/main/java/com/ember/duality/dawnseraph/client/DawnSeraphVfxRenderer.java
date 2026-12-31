package com.ember.duality.dawnseraph.client;

import com.ember.duality.Duality;
import com.ember.duality.dawnseraph.SolarielVfxPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Bespoke two-pass 3D geometric VFX renderer for all 12 Solariel (Dawn Seraph) attack kinds.
 *
 * <p>Uses a translucent dark-amber / obsidian-violet core pass followed by a disciplined additive
 * golden-ivory / emerald halo pass to deliver crisp high-contrast silhouettes with zero full-screen
 * whiteout.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DawnSeraphVfxRenderer {

    private static final int MAX_ACTIVE = 36;
    private static final double CULL_DIST_SQ = 96.0 * 96.0;
    private static final List<Fx> ACTIVE = new CopyOnWriteArrayList<>();

    // Palette — high-contrast golden-ivory + dark-amber/crimson + obsidian-violet shatter + emerald safe zone
    private static final int DARK_AMBER_R = 148, DARK_AMBER_G = 58, DARK_AMBER_B = 14;
    private static final int CRIMSON_R = 176, CRIMSON_G = 38, CRIMSON_B = 26;
    private static final int OBSIDIAN_R = 62, OBSIDIAN_G = 22, OBSIDIAN_B = 98;
    private static final int GOLD_R = 255, GOLD_G = 210, GOLD_B = 92;
    private static final int IVORY_R = 255, IVORY_G = 242, IVORY_B = 196;
    private static final int VIOLET_R = 196, VIOLET_G = 128, VIOLET_B = 255;
    private static final int EMERALD_R = 92, EMERALD_G = 236, EMERALD_B = 168;
    private static final int EMERALD_DARK_R = 24, EMERALD_DARK_G = 112, EMERALD_DARK_B = 78;

    private record Fx(byte kind, double x, double y, double z, double tx, double ty, double tz,
                      float param, long startTick, int lifeTicks) {}

    private DawnSeraphVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, float param) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        int life = switch (kind) {
            case SolarielVfxPacket.KIND_THRUST -> 16;
            case SolarielVfxPacket.KIND_SWEEP -> 14;
            case SolarielVfxPacket.KIND_HALO_BARRAGE -> 24;
            case SolarielVfxPacket.KIND_PYLON_BEAM -> 20;
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> 28;
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> 42;
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> 24;
            case SolarielVfxPacket.KIND_PHASE_PUSH -> 20;
            case SolarielVfxPacket.KIND_CROSS_LANCE -> 28;
            case SolarielVfxPacket.KIND_PILLAR_RING -> 34;
            case SolarielVfxPacket.KIND_AEGIS_DOME -> 24;
            case SolarielVfxPacket.KIND_SKY_MANDALA -> 28;
            default -> 16;
        };
        ACTIVE.add(new Fx(kind, x, y, z, tx, ty, tz, param, mc.level.getGameTime(), life));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float partial = event.getPartialTick();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        List<Fx> visible = new ArrayList<>(ACTIVE.size());
        for (Fx fx : ACTIVE) {
            float age = (now - fx.startTick) + partial;
            if (age < 0.0F || age >= fx.lifeTicks) {
                ACTIVE.remove(fx);
                continue;
            }
            double dx = fx.x - cam.x;
            double dy = fx.y - cam.y;
            double dz = fx.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > CULL_DIST_SQ) {
                continue;
            }
            visible.add(fx);
        }
        if (visible.isEmpty()) return;

        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        try {
            // Pass 1: Translucent dark-amber / crimson / obsidian-violet core contrast layer
            RenderSystem.defaultBlendFunc();
            renderPass(visible, pose, cam, now, partial, false);

            // Pass 2: Disciplined additive golden-ivory / emerald / violet halo layer
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            renderPass(visible, pose, cam, now, partial, true);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void renderPass(List<Fx> visible, PoseStack pose, Vec3 cam, long now, float partial, boolean additive) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        for (Fx fx : visible) {
            float age = (now - fx.startTick) + partial;
            float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
            float fadeOut = 1.0F - t * t;

            pose.pushPose();
            try {
                pose.translate(fx.x - cam.x, fx.y - cam.y, fx.z - cam.z);
                Matrix4f mat = pose.last().pose();
                buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

                switch (fx.kind) {
                    case SolarielVfxPacket.KIND_THRUST -> renderThrust(buf, mat, fx, t, fadeOut, additive);
                    case SolarielVfxPacket.KIND_SWEEP -> renderSweep(buf, mat, fx, t, fadeOut, additive);
                    case SolarielVfxPacket.KIND_HALO_BARRAGE -> renderHaloBarrage(buf, mat, fx, t, fadeOut, additive);
                    case SolarielVfxPacket.KIND_PYLON_BEAM -> renderPylonBeam(buf, mat, fx, t, age, additive);
                    case SolarielVfxPacket.KIND_ZENITH_RAIN -> renderZenithRain(buf, mat, fx, t, age, additive);
                    case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> renderDawnJudgment(buf, mat, fx, t, age, additive);
                    case SolarielVfxPacket.KIND_AEGIS_SHATTER -> renderAegisShatter(buf, mat, fx, t, fadeOut, additive);
                    case SolarielVfxPacket.KIND_PHASE_PUSH -> renderPhasePush(buf, mat, fx, t, fadeOut, additive);
                    case SolarielVfxPacket.KIND_CROSS_LANCE -> renderCrossLance(buf, mat, fx, t, age, additive);
                    case SolarielVfxPacket.KIND_PILLAR_RING -> renderPillarRing(buf, mat, fx, t, age, additive);
                    case SolarielVfxPacket.KIND_AEGIS_DOME -> renderAegisDome(buf, mat, fx, t, age, additive);
                    case SolarielVfxPacket.KIND_SKY_MANDALA -> renderSkyMandala(buf, mat, fx, t, age, additive);
                    default -> {
                        float rad = 0.5F + t * Math.max(2.5F, fx.param);
                        if (additive) {
                            emitFlatRing(buf, mat, rad, rad + 0.35F, 0.1F, 28, GOLD_R, GOLD_G, GOLD_B, alpha(fadeOut * 0.48F));
                        } else {
                            emitFlatRing(buf, mat, rad - 0.15F, rad + 0.45F, 0.08F, 28, DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fadeOut * 0.42F));
                        }
                    }
                }
            } finally {
                if (buf.building()) {
                    tess.end();
                }
                pose.popPose();
            }
        }
    }

    // ---- 0. KIND_THRUST: 3D piercing lance prism + launch ring ----
    private static void renderThrust(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float fade, boolean additive) {
        float dx = (float) (fx.tx - fx.x);
        float dy = (float) (fx.ty - fx.y);
        float dz = (float) (fx.tz - fx.z);
        boolean burst = t >= 0.60F;
        float widthScale = burst ? (1.45F - (t - 0.60F) * 2.2F) : (0.55F + t * 0.65F);
        widthScale = Math.max(0.18F, widthScale);

        if (!additive) {
            emitOrientedPrism(buf, mat, 0, 0, 0, dx, dy, dz, 0.28F * widthScale, 0.08F * widthScale, 6,
                    DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.58F), alpha(fade * 0.18F));
            emitOrientedRing(buf, mat, dx, dy, dz, 0.75F, 1.15F, 0.0F, 18,
                    CRIMSON_R, CRIMSON_G, CRIMSON_B, alpha(fade * 0.50F));
        } else {
            emitOrientedPrism(buf, mat, 0, 0, 0, dx, dy, dz, 0.46F * widthScale, 0.14F * widthScale, 6,
                    GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.52F), alpha(fade * 0.12F));
            emitOrientedPrism(buf, mat, 0, 0, 0, dx, dy, dz, 0.16F * widthScale, 0.04F * widthScale, 4,
                    IVORY_R, IVORY_G, IVORY_B, alpha(fade * 0.55F), alpha(fade * 0.20F));
            emitOrientedRing(buf, mat, dx, dy, dz, 0.55F + t * 1.1F, 0.85F + t * 1.3F, 0.0F, 18,
                    GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.48F));
        }
    }

    // ---- 1. KIND_SWEEP: Razor 3D crescent blade arc ----
    private static void renderSweep(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float fade, boolean additive) {
        float aimYaw = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
        float radius = Math.max(3.5F, fx.param);
        float sweepArc = (float) Math.toRadians(165.0);
        float startAng = aimYaw - sweepArc * 0.5F + t * 0.35F;
        int segs = 24;
        float tilt = 0.18F;

        for (int i = 0; i < segs; i++) {
            float u0 = (float) i / segs;
            float u1 = (float) (i + 1) / segs;
            float a0 = startAng + u0 * sweepArc;
            float a1 = startAng + u1 * sweepArc;
            float taper0 = (float) Math.sin(u0 * Math.PI);
            float taper1 = (float) Math.sin(u1 * Math.PI);
            float band0 = (0.35F + 1.35F * taper0);
            float band1 = (0.35F + 1.35F * taper1);

            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float y0 = (u0 - 0.5F) * tilt * radius;
            float y1 = (u1 - 0.5F) * tilt * radius;

            if (!additive) {
                float rIn0 = radius - band0 * 1.15F;
                float rIn1 = radius - band1 * 1.15F;
                int aCore = alpha(fade * 0.55F * Math.max(taper0, taper1));
                buf.vertex(mat, c0 * rIn0, y0 - 0.12F, s0 * rIn0).color(DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, 0).endVertex();
                buf.vertex(mat, c0 * radius, y0 + 0.05F, s0 * radius).color(CRIMSON_R, CRIMSON_G, CRIMSON_B, aCore).endVertex();
                buf.vertex(mat, c1 * radius, y1 + 0.05F, s1 * radius).color(CRIMSON_R, CRIMSON_G, CRIMSON_B, aCore).endVertex();
                buf.vertex(mat, c1 * rIn1, y1 - 0.12F, s1 * rIn1).color(DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, 0).endVertex();
            } else {
                float rIn0 = radius - band0 * 0.85F;
                float rIn1 = radius - band1 * 0.85F;
                float rOut = radius + 0.25F;
                int aGold = alpha(fade * 0.52F * Math.max(taper0, taper1));
                int aEdge = alpha(fade * 0.58F * Math.max(taper0, taper1));
                // Horizontal blade plane
                buf.vertex(mat, c0 * rIn0, y0, s0 * rIn0).color(GOLD_R, GOLD_G, GOLD_B, 0).endVertex();
                buf.vertex(mat, c0 * rOut, y0 + 0.08F, s0 * rOut).color(IVORY_R, IVORY_G, IVORY_B, aEdge).endVertex();
                buf.vertex(mat, c1 * rOut, y1 + 0.08F, s1 * rOut).color(IVORY_R, IVORY_G, IVORY_B, aEdge).endVertex();
                buf.vertex(mat, c1 * rIn1, y1, s1 * rIn1).color(GOLD_R, GOLD_G, GOLD_B, 0).endVertex();
                // Vertical razor fin along outer edge
                buf.vertex(mat, c0 * radius, y0 - 0.28F * taper0, s0 * radius).color(GOLD_R, GOLD_G, GOLD_B, 0).endVertex();
                buf.vertex(mat, c0 * rOut, y0 + 0.36F * taper0, s0 * rOut).color(GOLD_R, GOLD_G, GOLD_B, aGold).endVertex();
                buf.vertex(mat, c1 * rOut, y1 + 0.36F * taper1, s1 * rOut).color(GOLD_R, GOLD_G, GOLD_B, aGold).endVertex();
                buf.vertex(mat, c1 * radius, y1 - 0.28F * taper1, s1 * radius).color(GOLD_R, GOLD_G, GOLD_B, 0).endVertex();
            }
        }
    }

    // ---- 2. KIND_HALO_BARRAGE: 5-lance fan volley ----
    private static void renderHaloBarrage(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float fade, boolean additive) {
        Vec3 aim = new Vec3(fx.tx - fx.x, fx.ty - fx.y, fx.tz - fx.z);
        double len = Math.max(8.0, aim.length());
        Vec3 norm = len > 1e-4 ? aim.scale(1.0 / len) : new Vec3(0, 0, 1);
        double baseYaw = Math.atan2(norm.z, norm.x);
        double pitchY = norm.y;
        double horizScale = Math.sqrt(Math.max(0.05, 1.0 - pitchY * pitchY));
        double[] spreadDeg = {-32.0, -16.0, 0.0, 16.0, 32.0};

        boolean firing = t >= 0.80F;
        float fireProg = firing ? (t - 0.80F) / 0.20F : 0.0F;
        float beamLen = firing ? (float) len : (float) (len * (0.35F + 0.65F * (t / 0.80F)));
        float radius = firing ? (0.28F * (1.0F - fireProg * 0.45F)) : 0.14F;

        for (double deg : spreadDeg) {
            double yaw = baseYaw + Math.toRadians(deg);
            float rx = (float) (Math.cos(yaw) * horizScale);
            float ry = (float) pitchY;
            float rz = (float) (Math.sin(yaw) * horizScale);
            // Offset each lance slightly along a halo arc around boss
            float offX = rx * 1.4F;
            float offY = 0.4F;
            float offZ = rz * 1.4F;
            float ex = offX + rx * beamLen;
            float ey = offY + ry * beamLen;
            float ez = offZ + rz * beamLen;

            if (!additive) {
                emitOrientedPrism(buf, mat, offX, offY, offZ, ex, ey, ez, radius * 1.15F, radius * 0.35F, 5,
                        DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.52F), alpha(fade * 0.15F));
            } else {
                emitOrientedPrism(buf, mat, offX, offY, offZ, ex, ey, ez, radius * 1.5F, radius * 0.5F, 5,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * (firing ? 0.54F : 0.34F)), alpha(fade * 0.10F));
                emitOrientedPrism(buf, mat, offX, offY, offZ, ex, ey, ez, radius * 0.48F, radius * 0.15F, 4,
                        IVORY_R, IVORY_G, IVORY_B, alpha(fade * (firing ? 0.58F : 0.38F)), alpha(fade * 0.15F));
            }
        }
    }

    // ---- 3. KIND_PYLON_BEAM: Clean pulsing 3D hexagonal tether prism ----
    private static void renderPylonBeam(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float age, boolean additive) {
        float dx = (float) (fx.tx - fx.x);
        float dy = (float) (fx.ty - fx.y);
        float dz = (float) (fx.tz - fx.z);
        float env = (float) Math.sin(t * Math.PI);
        float pulse = 0.85F + 0.15F * Mth.sin(age * 0.65F);

        if (!additive) {
            emitOrientedPrism(buf, mat, 0, 0, 0, dx, dy, dz, 0.14F * pulse, 0.10F * pulse, 6,
                    DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(env * 0.46F), alpha(env * 0.36F));
        } else {
            emitOrientedPrism(buf, mat, 0, 0, 0, dx, dy, dz, 0.22F * pulse, 0.16F * pulse, 6,
                    GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.42F), alpha(env * 0.32F));
            emitOrientedPrism(buf, mat, 0, 0, 0, dx, dy, dz, 0.08F * pulse, 0.06F * pulse, 4,
                    IVORY_R, IVORY_G, IVORY_B, alpha(env * 0.48F), alpha(env * 0.38F));
        }
    }

    // ---- 4. KIND_ZENITH_RAIN: Concentric ground sigils + plummeting 3D sky-lance ----
    private static void renderZenithRain(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float age, boolean additive) {
        float radius = Math.max(2.5F, fx.param);
        float chargeT = Mth.clamp(t / 0.82F, 0.0F, 1.0F);
        boolean slamming = t >= 0.72F;
        float slamT = slamming ? Mth.clamp((t - 0.72F) / 0.28F, 0.0F, 1.0F) : 0.0F;
        float fade = 1.0F - slamT * slamT;

        if (!additive) {
            // Outer dark-amber boundary ring + shrinking inner lock-on ring
            emitFlatRing(buf, mat, radius - 0.32F, radius + 0.15F, 0.07F, 32,
                    CRIMSON_R, CRIMSON_G, CRIMSON_B, alpha(fade * 0.62F));
            float innerR = radius * (1.0F - chargeT * 0.75F);
            emitFlatRing(buf, mat, Math.max(0.2F, innerR - 0.22F), innerR + 0.08F, 0.09F, 28,
                    DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.55F));
            if (slamming) {
                float lanceBotY = Math.max(0.0F, (1.0F - slamT * 2.4F) * 22.0F);
                emitVerticalPrism(buf, mat, 0, lanceBotY, 0, 22.0F - lanceBotY,
                        0.72F * (1.0F - slamT * 0.35F), 0.32F, 8,
                        DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.58F));
            }
        } else {
            // Golden sigil ring + 4 cardinal spokes
            emitFlatRing(buf, mat, radius - 0.18F, radius + 0.05F, 0.11F, 32,
                    GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.52F));
            float innerR = radius * (0.25F + 0.75F * chargeT);
            emitFlatRing(buf, mat, Math.max(0.15F, innerR - 0.14F), innerR, 0.13F, 24,
                    IVORY_R, IVORY_G, IVORY_B, alpha(fade * 0.44F));
            // Subtle descending guidance thread during telegraph
            emitVerticalPrism(buf, mat, 0, 0.1F, 0, 22.0F, 0.12F, 0.06F, 6,
                    GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.24F));
            if (slamming) {
                float lanceBotY = Math.max(0.0F, (1.0F - slamT * 2.4F) * 22.0F);
                float w = 1.05F * (1.0F - slamT * 0.35F);
                emitVerticalPrism(buf, mat, 0, lanceBotY, 0, 22.0F - lanceBotY, w, w * 0.45F, 8,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.52F));
                emitVerticalPrism(buf, mat, 0, lanceBotY, 0, 22.0F - lanceBotY, w * 0.38F, w * 0.18F, 6,
                        IVORY_R, IVORY_G, IVORY_B, alpha(fade * 0.55F));
                if (lanceBotY <= 0.5F) {
                    float shock = radius * (0.4F + slamT * 0.75F);
                    emitFlatRing(buf, mat, shock, shock + 0.55F, 0.22F, 28,
                            GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.52F));
                }
            }
        }
    }

    // ---- 5. KIND_DAWN_JUDGMENT: Grand safe-zone (5.5..9.0m emerald-gold) + danger zones ----
    private static void renderDawnJudgment(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float age, boolean additive) {
        boolean erupting = t >= 0.85F;
        float eruptT = erupting ? (t - 0.85F) / 0.15F : 0.0F;
        float fade = 1.0F - eruptT * eruptT;
        float pulse = 0.82F + 0.18F * Mth.sin(age * 0.55F);

        if (!additive) {
            // Inner danger (<5.5m) & outer danger (9.0..18.0m) dark crimson-amber ground markers
            emitFlatRing(buf, mat, 0.5F, 5.45F, 0.08F, 36, CRIMSON_R, CRIMSON_G, CRIMSON_B, alpha(fade * 0.36F * pulse));
            emitFlatRing(buf, mat, 9.05F, 18.0F, 0.08F, 44, CRIMSON_R, CRIMSON_G, CRIMSON_B, alpha(fade * 0.30F * pulse));
            // Safe sanctuary ring (5.5..9.0m) crisp emerald-dark floor base
            emitFlatRing(buf, mat, 5.5F, 9.0F, 0.10F, 40, EMERALD_DARK_R, EMERALD_DARK_G, EMERALD_DARK_B, alpha(fade * 0.38F));
            if (erupting) {
                emitVerticalCylinderWall(buf, mat, 0, 0, 0, 5.4F, 14.0F, 28,
                        DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.44F), 0);
            }
        } else {
            // Crisp sanctuary boundaries at 5.5m and 9.0m (emerald-gold sanctuary curtains)
            emitVerticalCylinderWall(buf, mat, 0, 0, 0, 5.5F, 1.35F, 36,
                    EMERALD_R, EMERALD_G, EMERALD_B, alpha(fade * 0.42F), 0);
            emitVerticalCylinderWall(buf, mat, 0, 0, 0, 9.0F, 1.35F, 40,
                    EMERALD_R, EMERALD_G, EMERALD_B, alpha(fade * 0.42F), 0);
            emitFlatRing(buf, mat, 5.5F, 9.0F, 0.14F, 40, EMERALD_R, EMERALD_G, EMERALD_B, alpha(fade * 0.24F));

            // Danger outer perimeter rim + inner warning ring
            emitFlatRing(buf, mat, 17.4F, 18.0F, 0.15F, 44, GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.48F * pulse));
            emitFlatRing(buf, mat, 4.9F, 5.45F, 0.15F, 36, GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.46F * pulse));

            if (erupting) {
                // Controlled vertical light-pillars in danger zones (bounded alpha: zero whiteout)
                emitVerticalCylinderWall(buf, mat, 0, 0, 0, 5.3F, 16.0F, 28,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.42F), 0);
                emitVerticalCylinderWall(buf, mat, 0, 0, 0, 13.5F, 14.0F, 36,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.34F), 0);
            }
        }
    }

    // ---- 6. KIND_AEGIS_SHATTER: Outward spinning obsidian-violet + gold shards ----
    private static void renderAegisShatter(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float fade, boolean additive) {
        float maxR = Math.max(2.5F, fx.param);
        float expand = 0.6F + t * maxR;
        int shardCount = 12;

        if (!additive) {
            emitFlatRing(buf, mat, expand * 0.85F, expand + 0.45F, 0.0F, 28,
                    OBSIDIAN_R, OBSIDIAN_G, OBSIDIAN_B, alpha(fade * 0.62F));
            for (int i = 0; i < shardCount; i++) {
                double baseAng = i * (Math.PI * 2.0 / shardCount) + t * 1.4;
                double elev = ((i % 3) - 1) * 0.55;
                float dist = expand * (0.75F + 0.25F * (i % 2));
                float sx = (float) (Math.cos(baseAng) * Math.cos(elev) * dist);
                float sy = (float) (Math.sin(elev) * dist + 0.4F * t);
                float sz = (float) (Math.sin(baseAng) * Math.cos(elev) * dist);
                emitDiamondShard(buf, mat, sx, sy, sz, 0.45F * (1.0F - t * 0.4F), (float) (baseAng + t * 5.0),
                        OBSIDIAN_R, OBSIDIAN_G, OBSIDIAN_B, alpha(fade * 0.68F));
            }
        } else {
            emitFlatRing(buf, mat, expand, expand + 0.35F, 0.08F, 28,
                    VIOLET_R, VIOLET_G, VIOLET_B, alpha(fade * 0.52F));
            emitFlatRing(buf, mat, expand * 0.78F, expand * 0.78F + 0.28F, 0.42F, 28,
                    GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.48F));
            for (int i = 0; i < shardCount; i++) {
                double baseAng = i * (Math.PI * 2.0 / shardCount) + t * 1.4;
                double elev = ((i % 3) - 1) * 0.55;
                float dist = expand * (0.75F + 0.25F * (i % 2));
                float sx = (float) (Math.cos(baseAng) * Math.cos(elev) * dist);
                float sy = (float) (Math.sin(elev) * dist + 0.4F * t);
                float sz = (float) (Math.sin(baseAng) * Math.cos(elev) * dist);
                int cr = (i % 2 == 0) ? VIOLET_R : GOLD_R;
                int cg = (i % 2 == 0) ? VIOLET_G : GOLD_G;
                int cb = (i % 2 == 0) ? VIOLET_B : GOLD_B;
                emitDiamondShard(buf, mat, sx, sy, sz, 0.34F * (1.0F - t * 0.4F), (float) (baseAng + t * 5.0),
                        cr, cg, cb, alpha(fade * 0.54F));
            }
        }
    }

    // ---- 7. KIND_PHASE_PUSH: Expanding 3D shockwave cylinder + ground ripple ----
    private static void renderPhasePush(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float fade, boolean additive) {
        float radius = 1.0F + t * Math.max(6.0F, fx.param);
        float wallH = 2.4F * (1.0F - t * 0.45F);
        if (!additive) {
            emitVerticalCylinderWall(buf, mat, 0, -0.5F, 0, radius - 0.12F, wallH, 32,
                    DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.50F), 0);
            emitFlatRing(buf, mat, radius - 0.55F, radius + 0.15F, -0.45F, 32,
                    CRIMSON_R, CRIMSON_G, CRIMSON_B, alpha(fade * 0.48F));
        } else {
            emitVerticalCylinderWall(buf, mat, 0, -0.5F, 0, radius, wallH + 0.3F, 32,
                    GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.48F), 0);
            emitFlatRing(buf, mat, radius - 0.25F, radius + 0.35F, -0.40F, 32,
                    IVORY_R, IVORY_G, IVORY_B, alpha(fade * 0.52F));
        }
    }

    // ---- 8. KIND_CROSS_LANCE: X-crossed floor telegraphs + towering eruption ribbons ----
    private static void renderCrossLance(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float age, boolean additive) {
        float halfLen = Math.max(10.0F, fx.param);
        float yaw1 = (float) Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
        float yaw2 = yaw1 + (float) (Math.PI * 0.5);
        boolean erupting = t >= 0.64F;
        float chargeT = Mth.clamp(t / 0.64F, 0.0F, 1.0F);
        float eruptT = erupting ? Mth.clamp((t - 0.64F) / 0.36F, 0.0F, 1.0F) : 0.0F;
        float fade = 1.0F - eruptT * eruptT;
        float[] yaws = {yaw1, yaw2};

        for (float yaw : yaws) {
            float cx = Mth.cos(yaw), sz = Mth.sin(yaw);
            float px = -sz, pz = cx; // perpendicular vector

            if (!additive) {
                float hw = 1.65F;
                emitFloorStrip(buf, mat, cx, sz, px, pz, halfLen, hw, 0.08F,
                        CRIMSON_R, CRIMSON_G, CRIMSON_B, alpha(fade * (erupting ? 0.52F : 0.42F)));
                if (erupting) {
                    emitVerticalRibbon(buf, mat, cx, sz, halfLen, 0.08F, 5.2F * (1.0F - eruptT * 0.35F),
                            DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.50F));
                }
            } else {
                float innerHw = erupting ? (1.35F * (1.0F - eruptT * 0.3F)) : (0.25F + 1.25F * chargeT);
                emitFloorStrip(buf, mat, cx, sz, px, pz, halfLen, innerHw, 0.12F,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * (erupting ? 0.52F : 0.34F)));
                emitFloorStrip(buf, mat, cx, sz, px, pz, halfLen, 0.22F, 0.15F,
                        IVORY_R, IVORY_G, IVORY_B, alpha(fade * 0.54F));
                if (erupting) {
                    float h = 6.2F * (1.0F - eruptT * 0.35F);
                    emitVerticalRibbon(buf, mat, cx, sz, halfLen, 0.12F, h,
                            GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.48F));
                    emitOrientedPrism(buf, mat, -cx * halfLen, 1.4F, -sz * halfLen,
                            cx * halfLen, 1.4F, sz * halfLen,
                            0.38F * (1.0F - eruptT * 0.4F), 0.38F * (1.0F - eruptT * 0.4F), 6,
                            IVORY_R, IVORY_G, IVORY_B, alpha(fade * 0.50F), alpha(fade * 0.50F));
                }
            }
        }
    }

    // ---- 9. KIND_PILLAR_RING: 6 orbiting vertical golden spear-pillars ----
    private static void renderPillarRing(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float age, boolean additive) {
        float maxRadius = Math.max(8.0F, fx.param);
        float radius = 2.5F + (maxRadius - 2.5F) * t;
        double baseAngle = Math.atan2(fx.tz - fx.z, fx.tx - fx.x);
        double rot = baseAngle + age * 0.045;
        float fade = t < 0.12F ? (t / 0.12F) : (1.0F - ((t - 0.12F) / 0.88F) * 0.65F);
        float height = 7.2F * (0.7F + 0.3F * Mth.sin(t * (float) Math.PI));

        if (!additive) {
            emitFlatRing(buf, mat, radius - 0.18F, radius + 0.18F, 0.06F, 36,
                    DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.38F));
        } else {
            emitFlatRing(buf, mat, radius - 0.08F, radius + 0.08F, 0.10F, 36,
                    GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.34F));
        }

        for (int i = 0; i < 6; i++) {
            double ang = rot + i * (Math.PI * 2.0 / 6.0);
            float px = (float) (Math.cos(ang) * radius);
            float pz = (float) (Math.sin(ang) * radius);

            if (!additive) {
                emitVerticalPrism(buf, mat, px, 0.0F, pz, height, 0.52F, 0.08F, 6,
                        DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(fade * 0.58F));
                emitFlatRingAt(buf, mat, px, 0.08F, pz, 0.85F, 1.35F, 16,
                        CRIMSON_R, CRIMSON_G, CRIMSON_B, alpha(fade * 0.48F));
            } else {
                emitVerticalPrism(buf, mat, px, 0.0F, pz, height + 0.6F, 0.78F, 0.12F, 6,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.50F));
                emitVerticalPrism(buf, mat, px, 0.0F, pz, height + 0.9F, 0.26F, 0.04F, 4,
                        IVORY_R, IVORY_G, IVORY_B, alpha(fade * 0.56F));
                emitFlatRingAt(buf, mat, px, 0.12F, pz, 0.95F, 1.40F, 16,
                        GOLD_R, GOLD_G, GOLD_B, alpha(fade * 0.45F));
            }
        }
    }

    // ---- 10. KIND_AEGIS_DOME: Hemispherical geodesic Radiant Aegis dome ----
    private static void renderAegisDome(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float age, boolean additive) {
        float radius = Math.max(2.2F, fx.param) * (0.85F + 0.15F * Mth.sin(t * (float) Math.PI));
        float env = (float) Math.sin(t * Math.PI);
        float spin = age * 0.08F;
        int latRings = 4;
        int lonRibs = 8;

        // Latitude bands across upper hemisphere
        for (int r = 0; r < latRings; r++) {
            float phi = (float) ((r + 0.5) / latRings * (Math.PI * 0.46));
            float ringR = radius * Mth.cos(phi);
            float y = radius * Mth.sin(phi) - 0.6F;
            if (!additive) {
                emitFlatRing(buf, mat, ringR - 0.14F, ringR + 0.14F, y, 28,
                        DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(env * 0.42F));
            } else {
                emitFlatRing(buf, mat, ringR - 0.08F, ringR + 0.08F, y + 0.02F, 28,
                        GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.46F));
            }
        }

        // Meridian geodesic ribs
        int arcSteps = 8;
        for (int i = 0; i < lonRibs; i++) {
            float theta = spin + (float) (i * Math.PI * 2.0 / lonRibs);
            float ct = Mth.cos(theta), st = Mth.sin(theta);
            float px = -st * 0.09F, pz = ct * 0.09F;
            for (int s = 0; s < arcSteps; s++) {
                float p0 = (float) (s * (Math.PI * 0.5) / arcSteps);
                float p1 = (float) ((s + 1) * (Math.PI * 0.5) / arcSteps);
                float r0 = radius * Mth.cos(p0), y0 = radius * Mth.sin(p0) - 0.6F;
                float r1 = radius * Mth.cos(p1), y1 = radius * Mth.sin(p1) - 0.6F;
                int cr = additive ? IVORY_R : DARK_AMBER_R;
                int cg = additive ? IVORY_G : DARK_AMBER_G;
                int cb = additive ? IVORY_B : DARK_AMBER_B;
                int ca = alpha(env * (additive ? 0.44F : 0.40F));
                buf.vertex(mat, ct * r0 - px, y0, st * r0 - pz).color(cr, cg, cb, ca).endVertex();
                buf.vertex(mat, ct * r0 + px, y0, st * r0 + pz).color(cr, cg, cb, ca).endVertex();
                buf.vertex(mat, ct * r1 + px, y1, st * r1 + pz).color(cr, cg, cb, ca).endVertex();
                buf.vertex(mat, ct * r1 - px, y1, st * r1 - pz).color(cr, cg, cb, ca).endVertex();
            }
        }
    }

    // ---- 11. KIND_SKY_MANDALA: Overhead spinning armillary sky mandala rings ----
    private static void renderSkyMandala(BufferBuilder buf, Matrix4f mat, Fx fx, float t, float age, boolean additive) {
        float radius = Math.max(3.5F, fx.param);
        float env = t < 0.15F ? (t / 0.15F) : (1.0F - ((t - 0.15F) / 0.85F) * 0.85F);
        float spin1 = age * 0.06F;
        float spin2 = -age * 0.09F;

        if (!additive) {
            emitFlatRing(buf, mat, radius * 0.88F, radius, 0.0F, 36,
                    DARK_AMBER_R, DARK_AMBER_G, DARK_AMBER_B, alpha(env * 0.54F));
            emitFlatRing(buf, mat, radius * 0.48F, radius * 0.58F, 0.12F, 28,
                    CRIMSON_R, CRIMSON_G, CRIMSON_B, alpha(env * 0.48F));
        } else {
            emitFlatRing(buf, mat, radius * 0.92F, radius + 0.12F, 0.04F, 36,
                    GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.50F));
            emitFlatRing(buf, mat, radius * 0.50F, radius * 0.56F, 0.16F, 28,
                    IVORY_R, IVORY_G, IVORY_B, alpha(env * 0.52F));
            // 6-pointed geometric star spokes spinning in opposite directions
            emitStarSpokes(buf, mat, radius * 0.92F, 0.06F, spin1, 6, 0.14F, GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.44F));
            emitStarSpokes(buf, mat, radius * 0.54F, 0.18F, spin2, 6, 0.10F, IVORY_R, IVORY_G, IVORY_B, alpha(env * 0.46F));
            // Tilted armillary ring
            emitTiltedRing(buf, mat, radius * 0.72F, 0.18F, 0.42F, spin1 * 1.3F, 28,
                    GOLD_R, GOLD_G, GOLD_B, alpha(env * 0.42F));
        }
    }

    // =========================================================================
    // Low-level 3D geometry primitives
    // =========================================================================

    private static int alpha(float a) {
        return Mth.clamp((int) (a * 255.0F), 0, 255);
    }

    private static void emitFlatRing(BufferBuilder buf, Matrix4f mat, float inner, float outer, float y, int segs,
                                     int r, int g, int b, int a) {
        emitFlatRingAt(buf, mat, 0.0F, y, 0.0F, inner, outer, segs, r, g, b, a);
    }

    private static void emitFlatRingAt(BufferBuilder buf, Matrix4f mat, float cx, float y, float cz,
                                       float inner, float outer, int segs, int r, int g, int b, int a) {
        int outerA = Math.max(0, a / 2);
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buf.vertex(mat, cx + c0 * inner, y, cz + s0 * inner).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx + c0 * outer, y, cz + s0 * outer).color(r, g, b, outerA).endVertex();
            buf.vertex(mat, cx + c1 * outer, y, cz + s1 * outer).color(r, g, b, outerA).endVertex();
            buf.vertex(mat, cx + c1 * inner, y, cz + s1 * inner).color(r, g, b, a).endVertex();
        }
    }

    private static void emitVerticalCylinderWall(BufferBuilder buf, Matrix4f mat, float cx, float yBot, float cz,
                                                 float radius, float height, int segs,
                                                 int r, int g, int b, int aBot, int aTop) {
        float yTop = yBot + height;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0) * radius, s0 = (float) Math.sin(a0) * radius;
            float c1 = (float) Math.cos(a1) * radius, s1 = (float) Math.sin(a1) * radius;
            buf.vertex(mat, cx + c0, yBot, cz + s0).color(r, g, b, aBot).endVertex();
            buf.vertex(mat, cx + c1, yBot, cz + s1).color(r, g, b, aBot).endVertex();
            buf.vertex(mat, cx + c1, yTop, cz + s1).color(r, g, b, aTop).endVertex();
            buf.vertex(mat, cx + c0, yTop, cz + s0).color(r, g, b, aTop).endVertex();
        }
    }

    private static void emitVerticalPrism(BufferBuilder buf, Matrix4f mat, float cx, float yBot, float cz,
                                          float height, float rBot, float rTop, int sides,
                                          int r, int g, int b, int a) {
        float yTop = yBot + height;
        int aTop = Math.max(0, a / 3);
        for (int i = 0; i < sides; i++) {
            double a0 = i * Math.PI * 2.0 / sides;
            double a1 = (i + 1) * Math.PI * 2.0 / sides;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buf.vertex(mat, cx + c0 * rBot, yBot, cz + s0 * rBot).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx + c1 * rBot, yBot, cz + s1 * rBot).color(r, g, b, a).endVertex();
            buf.vertex(mat, cx + c1 * rTop, yTop, cz + s1 * rTop).color(r, g, b, aTop).endVertex();
            buf.vertex(mat, cx + c0 * rTop, yTop, cz + s0 * rTop).color(r, g, b, aTop).endVertex();
        }
    }

    private static void emitOrientedPrism(BufferBuilder buf, Matrix4f mat,
                                          float x0, float y0, float z0,
                                          float x1, float y1, float z1,
                                          float rStart, float rEnd, int sides,
                                          int r, int g, int b, int aStart, int aEnd) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4F) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;

        // Orthonormal basis (u, v) perpendicular to forward vector f
        float ux, uy, uz;
        if (Math.abs(fy) < 0.92F) {
            ux = -fz; uy = 0.0F; uz = fx;
        } else {
            ux = 1.0F; uy = 0.0F; uz = 0.0F;
        }
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy;
        float vy = fz * ux - fx * uz;
        float vz = fx * uy - fy * ux;

        for (int i = 0; i < sides; i++) {
            double a0 = i * Math.PI * 2.0 / sides;
            double a1 = (i + 1) * Math.PI * 2.0 / sides;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);

            float nx0 = ux * c0 + vx * s0, ny0 = uy * c0 + vy * s0, nz0 = uz * c0 + vz * s0;
            float nx1 = ux * c1 + vx * s1, ny1 = uy * c1 + vy * s1, nz1 = uz * c1 + vz * s1;

            buf.vertex(mat, x0 + nx0 * rStart, y0 + ny0 * rStart, z0 + nz0 * rStart).color(r, g, b, aStart).endVertex();
            buf.vertex(mat, x0 + nx1 * rStart, y0 + ny1 * rStart, z0 + nz1 * rStart).color(r, g, b, aStart).endVertex();
            buf.vertex(mat, x1 + nx1 * rEnd, y1 + ny1 * rEnd, z1 + nz1 * rEnd).color(r, g, b, aEnd).endVertex();
            buf.vertex(mat, x1 + nx0 * rEnd, y1 + ny0 * rEnd, z1 + nz0 * rEnd).color(r, g, b, aEnd).endVertex();
        }
    }

    private static void emitOrientedRing(BufferBuilder buf, Matrix4f mat, float dx, float dy, float dz,
                                         float rIn, float rOut, float offsetAlong, int segs,
                                         int r, int g, int b, int a) {
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4F) return;
        float fx = dx / len, fy = dy / len, fz = dz / len;
        float ux = Math.abs(fy) < 0.92F ? -fz : 1.0F;
        float uy = 0.0F;
        float uz = Math.abs(fy) < 0.92F ? fx : 0.0F;
        float uLen = Mth.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= uLen; uy /= uLen; uz /= uLen;
        float vx = fy * uz - fz * uy;
        float vy = fz * ux - fx * uz;
        float vz = fx * uy - fy * ux;

        float ox = fx * offsetAlong, oy = fy * offsetAlong, oz = fz * offsetAlong;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float nx0 = ux * c0 + vx * s0, ny0 = uy * c0 + vy * s0, nz0 = uz * c0 + vz * s0;
            float nx1 = ux * c1 + vx * s1, ny1 = uy * c1 + vy * s1, nz1 = uz * c1 + vz * s1;
            buf.vertex(mat, ox + nx0 * rIn, oy + ny0 * rIn, oz + nz0 * rIn).color(r, g, b, a).endVertex();
            buf.vertex(mat, ox + nx0 * rOut, oy + ny0 * rOut, oz + nz0 * rOut).color(r, g, b, 0).endVertex();
            buf.vertex(mat, ox + nx1 * rOut, oy + ny1 * rOut, oz + nz1 * rOut).color(r, g, b, 0).endVertex();
            buf.vertex(mat, ox + nx1 * rIn, oy + ny1 * rIn, oz + nz1 * rIn).color(r, g, b, a).endVertex();
        }
    }

    private static void emitDiamondShard(BufferBuilder buf, Matrix4f mat, float cx, float cy, float cz,
                                         float size, float spin, int r, int g, int b, int a) {
        float c = Mth.cos(spin) * size, s = Mth.sin(spin) * size;
        float h = size * 1.4F;
        buf.vertex(mat, cx - c, cy, cz - s).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, cy + h, cz).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx + c, cy, cz + s).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, cy - h, cz).color(r, g, b, Math.max(0, a / 2)).endVertex();
    }

    private static void emitFloorStrip(BufferBuilder buf, Matrix4f mat, float cx, float sz,
                                       float px, float pz, float halfLen, float halfWidth, float y,
                                       int r, int g, int b, int a) {
        float x0 = -cx * halfLen, z0 = -sz * halfLen;
        float x1 = cx * halfLen, z1 = sz * halfLen;
        buf.vertex(mat, x0 - px * halfWidth, y, z0 - pz * halfWidth).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0 + px * halfWidth, y, z0 + pz * halfWidth).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1 + px * halfWidth, y, z1 + pz * halfWidth).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1 - px * halfWidth, y, z1 - pz * halfWidth).color(r, g, b, a).endVertex();
    }

    private static void emitVerticalRibbon(BufferBuilder buf, Matrix4f mat, float cx, float sz,
                                           float halfLen, float yBot, float height,
                                           int r, int g, int b, int a) {
        float x0 = -cx * halfLen, z0 = -sz * halfLen;
        float x1 = cx * halfLen, z1 = sz * halfLen;
        buf.vertex(mat, x0, yBot, z0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, yBot, z1).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, yBot + height, z1).color(r, g, b, 0).endVertex();
        buf.vertex(mat, x0, yBot + height, z0).color(r, g, b, 0).endVertex();
    }

    private static void emitStarSpokes(BufferBuilder buf, Matrix4f mat, float radius, float y, float spin,
                                       int points, float halfW, int r, int g, int b, int a) {
        for (int i = 0; i < points; i++) {
            float a0 = spin + (float) (i * Math.PI * 2.0 / points);
            float a1 = spin + (float) ((i + 2) * Math.PI * 2.0 / points);
            float x0 = Mth.cos(a0) * radius, z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius, z1 = Mth.sin(a1) * radius;
            float dx = x1 - x0, dz = z1 - z0;
            float len = Mth.sqrt(dx * dx + dz * dz);
            if (len < 1e-4F) continue;
            float px = (-dz / len) * halfW;
            float pz = (dx / len) * halfW;
            buf.vertex(mat, x0 - px, y, z0 - pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, x0 + px, y, z0 + pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, x1 + px, y, z1 + pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, x1 - px, y, z1 - pz).color(r, g, b, a).endVertex();
        }
    }

    private static void emitTiltedRing(BufferBuilder buf, Matrix4f mat, float radius, float width,
                                       float tiltRad, float spin, int segs, int r, int g, int b, int a) {
        float cosT = Mth.cos(tiltRad), sinT = Mth.sin(tiltRad);
        float cosS = Mth.cos(spin), sinS = Mth.sin(spin);
        float rIn = radius - width * 0.5F;
        float rOut = radius + width * 0.5F;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);

            float lx0i = c0 * rIn, ly0i = s0 * rIn * sinT, lz0i = s0 * rIn * cosT;
            float lx0o = c0 * rOut, ly0o = s0 * rOut * sinT, lz0o = s0 * rOut * cosT;
            float lx1o = c1 * rOut, ly1o = s1 * rOut * sinT, lz1o = s1 * rOut * cosT;
            float lx1i = c1 * rIn, ly1i = s1 * rIn * sinT, lz1i = s1 * rIn * cosT;

            buf.vertex(mat, lx0i * cosS - lz0i * sinS, ly0i, lx0i * sinS + lz0i * cosS).color(r, g, b, a).endVertex();
            buf.vertex(mat, lx0o * cosS - lz0o * sinS, ly0o, lx0o * sinS + lz0o * cosS).color(r, g, b, Math.max(0, a / 2)).endVertex();
            buf.vertex(mat, lx1o * cosS - lz1o * sinS, ly1o, lx1o * sinS + lz1o * cosS).color(r, g, b, Math.max(0, a / 2)).endVertex();
            buf.vertex(mat, lx1i * cosS - lz1i * sinS, ly1i, lx1i * sinS + lz1i * cosS).color(r, g, b, a).endVertex();
        }
    }
}
