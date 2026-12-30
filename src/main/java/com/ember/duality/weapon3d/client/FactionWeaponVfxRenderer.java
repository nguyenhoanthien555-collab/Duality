package com.ember.duality.weapon3d.client;

import com.ember.duality.Duality;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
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
 * Crisp coded-geometry 3D world-space additive VFX renderer for all 11 Faction Weapons' active
 * skills. Uses {@code POSITION_COLOR} with alpha-weighted additive blending ({@code SRC_ALPHA, ONE})
 * and zero lightmap uniforms so effects read cleanly in daylight and on Minimal particles without
 * blinding the player.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class FactionWeaponVfxRenderer {

    public static final int MAX_ACTIVE = 32;

    private static final RenderStateShard.TransparencyStateShard ADDITIVE_ALPHA =
            new RenderStateShard.TransparencyStateShard(
                    "duality_faction_weapon_additive_alpha",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private static final RenderType VFX_ADDITIVE = AdditiveState.create();

    private static final class AdditiveState extends RenderType {
        private AdditiveState(String name, VertexFormat fmt, VertexFormat.Mode mode, int buf,
                              boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, buf, affectsCrumbling, sortOnUpload, setup, clear);
        }

        static RenderType create() {
            return RenderType.create(
                    "duality_faction_weapon_vfx_additive",
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    131_072,
                    false,
                    false,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_SHADER)
                            .setTextureState(NO_TEXTURE)
                            .setTransparencyState(ADDITIVE_ALPHA)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }

    private record VfxInstance(byte kind, double x, double y, double z,
                               double tx, double ty, double tz,
                               float yaw, float scale, int intensity, long bornTick) {}

    private static final Deque<VfxInstance> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

    private FactionWeaponVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz,
                               float yaw, float scale, int intensity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        ACTIVE.addLast(new VfxInstance(kind, x, y, z, tx, ty, tz, yaw,
                Mth.clamp(scale, 0.4F, 3.0F), Math.max(1, intensity), mc.level.getGameTime()));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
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
        ACTIVE.removeIf(v -> now - v.bornTick() >= lifeTicks(v.kind()));
        if (ACTIVE.isEmpty()) return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f pose = poseStack.last().pose();
        VertexConsumer vc = buffers.getBuffer(VFX_ADDITIVE);

        for (VfxInstance v : ACTIVE) {
            float p = Mth.clamp(((now - v.bornTick()) + partialTick) / lifeTicks(v.kind()), 0.0F, 1.0F);
            switch (v.kind()) {
                case FactionWeaponVfxPacket.KIND_GODSLAYER_CLEAVE -> drawGodslayerCleave(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_AEGIS_SLAM -> drawAegisDome(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_THUNDERHEART_SLAM -> drawLightningPillar(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_BLOODFIRE_OVERDRIVE -> drawBloodfireOverdrive(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_STORMCHAIN_TETHER -> drawChainArc(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_ASTRAL_LUNGE -> drawAstralLunge(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_LEVIATHAN_RIPTIDE -> drawWaterVortex(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_UMBRAL_BLINK -> drawShadowBlink(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_SOULREAPER_ARC -> drawScytheArc(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_ABYSSAL_SUNDER -> drawAbyssalSunder(pose, vc, cam, v, p);
                case FactionWeaponVfxPacket.KIND_EVERGUARD_RALLY -> drawBastionRally(pose, vc, cam, v, p);
                default -> {}
            }
        }
        buffers.endBatch(VFX_ADDITIVE);
    }

    private static int lifeTicks(byte kind) {
        return switch (kind) {
            case FactionWeaponVfxPacket.KIND_GODSLAYER_CLEAVE -> 14;
            case FactionWeaponVfxPacket.KIND_AEGIS_SLAM -> 16;
            case FactionWeaponVfxPacket.KIND_THUNDERHEART_SLAM -> 14;
            case FactionWeaponVfxPacket.KIND_BLOODFIRE_OVERDRIVE -> 14;
            case FactionWeaponVfxPacket.KIND_STORMCHAIN_TETHER -> 10;
            case FactionWeaponVfxPacket.KIND_ASTRAL_LUNGE -> 11;
            case FactionWeaponVfxPacket.KIND_LEVIATHAN_RIPTIDE -> 16;
            case FactionWeaponVfxPacket.KIND_UMBRAL_BLINK -> 10;
            case FactionWeaponVfxPacket.KIND_SOULREAPER_ARC -> 12;
            case FactionWeaponVfxPacket.KIND_ABYSSAL_SUNDER -> 16;
            case FactionWeaponVfxPacket.KIND_EVERGUARD_RALLY -> 16;
            default -> 12;
        };
    }

    private static float easeOut(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static void drawGodslayerCleave(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        float yawRad = v.yaw() * Mth.DEG_TO_RAD;
        float fx = -Mth.sin(yawRad);
        float fz = Mth.cos(yawRad);
        double dist = 0.8D + 8.2D * ease;
        float cx = (float) (v.x() + fx * dist - cam.x);
        float cy = (float) (v.y() - cam.y);
        float cz = (float) (v.z() + fz * dist - cam.z);

        float radius = (1.75F + 1.15F * ease) * v.scale();
        // Crimson-gold advancing crescent wave.
        emitHorizontalArc(pose, vc, cx, cy, cz, yawRad, -1.05F, 1.05F, radius, 0.42F * (1.0F - p * 0.55F),
                0.92F, 0.14F, 0.18F, fade * 0.72F);
        emitHorizontalArc(pose, vc, cx, cy + 0.04F, cz, yawRad, -0.95F, 0.95F, radius + 0.16F, 0.15F * (1.0F - p * 0.50F),
                1.00F, 0.84F, 0.36F, fade * 0.86F);
        // Subtle vertical golden crest.
        emitGroundRing(pose, vc, (float) (v.x() - cam.x), (float) (v.y() - 0.85D - cam.y), (float) (v.z() - cam.z),
                0.8F + 2.4F * ease, 0.10F * (1.0F - p * 0.6F), 0.98F, 0.72F, 0.24F, fade * 0.42F);
    }

    private static void drawAegisDome(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.3F);
        float cx = (float) (v.x() - cam.x);
        float cy = (float) (v.y() - cam.y);
        float cz = (float) (v.z() - cam.z);
        float maxR = 5.0F * v.scale();
        // Expanding purple gravity dome rings at 3 elevation bands.
        for (int band = 0; band < 3; band++) {
            float elev = (band * 0.32F);
            float r = maxR * (0.28F + 0.72F * ease) * Mth.cos(elev * 1.15F);
            float y = cy + 0.12F + band * 0.85F * ease;
            emitGroundRing(pose, vc, cx, y, cz, r, 0.14F * (1.0F - p * 0.55F),
                    0.56F, 0.20F, 0.96F, fade * (0.68F - band * 0.14F));
        }
        // Bright inner violet pulse ring.
        emitGroundRing(pose, vc, cx, cy + 0.08F, cz, maxR * (0.15F + 0.85F * ease), 0.24F * (1.0F - p * 0.65F),
                0.86F, 0.64F, 1.00F, fade * 0.56F);
    }

    private static void drawLightningPillar(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.2F);
        float cx = (float) (v.x() - cam.x);
        float cy = (float) (v.y() - cam.y);
        float cz = (float) (v.z() - cam.z);

        // Tall 3D skybreaker pillar synchronized at tick 0.
        float height = 11.0F * v.scale();
        float coreRadius = (0.42F * (1.0F - p * 0.72F)) * v.scale();
        float outerRadius = (0.95F * (1.0F - p * 0.58F)) * v.scale();
        emitVerticalCylinder(pose, vc, cx, cy, cz, outerRadius, height, 0.34F, 0.84F, 1.00F, fade * 0.44F);
        emitVerticalCylinder(pose, vc, cx, cy, cz, coreRadius, height, 1.00F, 0.96F, 0.72F, fade * 0.82F);

        // Double shockwave rings at impact base.
        emitGroundRing(pose, vc, cx, cy + 0.10F, cz, 0.5F + 3.4F * ease, 0.22F * (1.0F - p * 0.65F),
                1.00F, 0.90F, 0.45F, fade * 0.74F);
        emitGroundRing(pose, vc, cx, cy + 0.22F, cz, 0.3F + 2.4F * ease, 0.12F * (1.0F - p * 0.7F),
                0.45F, 0.90F, 1.00F, fade * 0.62F);
    }

    private static void drawBloodfireOverdrive(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        float cx = (float) (v.x() - cam.x);
        float cy = (float) (v.y() - cam.y);
        float cz = (float) (v.z() - cam.z);

        // Twin tilted crimson phantom rings spiraling upward around the wielder.
        float r = (0.9F + 1.5F * ease) * v.scale();
        emitGroundRing(pose, vc, cx, cy + 0.3F + 1.4F * ease, cz, r, 0.16F * (1.0F - p * 0.6F),
                0.95F, 0.14F, 0.16F, fade * 0.72F);
        emitGroundRing(pose, vc, cx, cy + 1.5F - 1.0F * ease, cz, r * 0.82F, 0.10F * (1.0F - p * 0.6F),
                1.00F, 0.54F, 0.18F, fade * 0.68F);
        // Phantom cross-slash.
        emitHorizontalArc(pose, vc, cx, cy + 0.9F, cz, v.yaw() * Mth.DEG_TO_RAD, -1.35F, 1.35F,
                1.4F + 1.2F * ease, 0.24F * (1.0F - p * 0.55F), 1.00F, 0.20F, 0.22F, fade * 0.78F);
    }

    private static void drawChainArc(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float fade = (1.0F - p) * (1.0F - p * 0.2F);
        emitJaggedBeam(pose, vc,
                (float) (v.x() - cam.x), (float) (v.y() - cam.y), (float) (v.z() - cam.z),
                (float) (v.tx() - cam.x), (float) (v.ty() - cam.y), (float) (v.tz() - cam.z),
                0.11F * (1.0F - p * 0.55F), 0.32F, 0.86F, 1.00F, fade * 0.74F, v.bornTick() + v.intensity());
        emitJaggedBeam(pose, vc,
                (float) (v.x() - cam.x), (float) (v.y() - cam.y), (float) (v.z() - cam.z),
                (float) (v.tx() - cam.x), (float) (v.ty() - cam.y), (float) (v.tz() - cam.z),
                0.045F * (1.0F - p * 0.55F), 0.94F, 0.99F, 1.00F, fade * 0.90F, v.bornTick() + v.intensity());
    }

    private static void drawAstralLunge(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        emitStraightBeam(pose, vc,
                (float) (v.x() - cam.x), (float) (v.y() - cam.y), (float) (v.z() - cam.z),
                (float) (v.tx() - cam.x), (float) (v.ty() - cam.y), (float) (v.tz() - cam.z),
                0.18F * (1.0F - p * 0.65F), 0.98F, 0.96F, 0.78F, fade * 0.78F);
        // Star burst ring at endpoint.
        float ex = (float) (v.tx() - cam.x);
        float ey = (float) (v.ty() - cam.y);
        float ez = (float) (v.tz() - cam.z);
        emitGroundRing(pose, vc, ex, ey, ez, 0.35F + 1.9F * ease, 0.14F * (1.0F - p * 0.7F),
                0.76F, 0.94F, 1.00F, fade * 0.72F);
    }

    private static void drawWaterVortex(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.3F);
        float cx = (float) (v.x() - cam.x);
        float cy = (float) (v.y() - cam.y);
        float cz = (float) (v.z() - cam.z);
        // Contracting maelstrom vortex rings pulling inward.
        for (int i = 0; i < 3; i++) {
            float r = (5.6F - 3.6F * ease) * (1.0F - i * 0.22F) * v.scale();
            float y = cy + 0.15F + i * 0.55F + 0.4F * ease;
            emitGroundRing(pose, vc, cx, y, cz, Math.max(0.45F, r), 0.16F * (1.0F - p * 0.5F),
                    0.16F, 0.76F, 0.96F, fade * (0.68F - i * 0.12F));
        }
        emitVerticalCylinder(pose, vc, cx, cy, cz, 0.55F * (1.0F - p * 0.5F), 2.8F * ease,
                0.55F, 0.94F, 1.00F, fade * 0.52F);
    }

    private static void drawShadowBlink(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        emitStraightBeam(pose, vc,
                (float) (v.x() - cam.x), (float) (v.y() - cam.y), (float) (v.z() - cam.z),
                (float) (v.tx() - cam.x), (float) (v.ty() - cam.y), (float) (v.tz() - cam.z),
                0.22F * (1.0F - p * 0.6F), 0.46F, 0.14F, 0.82F, fade * 0.76F);
        emitGroundRing(pose, vc, (float) (v.tx() - cam.x), (float) (v.ty() - 0.8D - cam.y), (float) (v.tz() - cam.z),
                0.35F + 1.25F * easeOut(p), 0.12F * (1.0F - p * 0.7F), 0.74F, 0.36F, 1.00F, fade * 0.72F);
    }

    private static void drawScytheArc(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        float cx = (float) (v.x() - cam.x);
        float cy = (float) (v.y() - cam.y);
        float cz = (float) (v.z() - cam.z);
        float yawRad = v.yaw() * Mth.DEG_TO_RAD;
        float radius = (2.6F + 2.4F * ease) * v.scale();
        // Wide 5-block soul-emerald & violet scythe sweep.
        emitHorizontalArc(pose, vc, cx, cy, cz, yawRad, -1.75F, 1.75F, radius, 0.48F * (1.0F - p * 0.6F),
                0.36F, 0.16F, 0.74F, fade * 0.70F);
        emitHorizontalArc(pose, vc, cx, cy + 0.05F, cz, yawRad, -1.60F, 1.60F, radius + 0.18F, 0.14F * (1.0F - p * 0.55F),
                0.28F, 0.96F, 0.76F, fade * 0.84F);
    }

    private static void drawAbyssalSunder(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.25F);
        float yawRad = v.yaw() * Mth.DEG_TO_RAD;
        // Three diverging ground-fracture beams forming a 7-block cone.
        for (int ray = -1; ray <= 1; ray++) {
            float ang = yawRad + ray * 0.38F;
            float dx = -Mth.sin(ang);
            float dz = Mth.cos(ang);
            float len = 7.0F * ease * v.scale();
            emitStraightBeam(pose, vc,
                    (float) (v.x() - cam.x), (float) (v.y() + 0.12D - cam.y), (float) (v.z() - cam.z),
                    (float) (v.x() + dx * len - cam.x), (float) (v.y() + 0.12D - cam.y), (float) (v.z() + dz * len - cam.z),
                    (ray == 0 ? 0.24F : 0.16F) * (1.0F - p * 0.55F),
                    0.78F, 0.14F, 0.52F, fade * 0.78F);
        }
        emitHorizontalArc(pose, vc, (float) (v.x() - cam.x), (float) (v.y() + 0.15D - cam.y), (float) (v.z() - cam.z),
                yawRad, -0.58F, 0.58F, 1.4F + 5.6F * ease, 0.28F * (1.0F - p * 0.6F),
                0.56F, 0.10F, 0.76F, fade * 0.64F);
    }

    private static void drawBastionRally(Matrix4f pose, VertexConsumer vc, Vec3 cam, VfxInstance v, float p) {
        float ease = easeOut(p);
        float fade = (1.0F - p) * (1.0F - p * 0.28F);
        float cx = (float) (v.x() - cam.x);
        float cy = (float) (v.y() - cam.y);
        float cz = (float) (v.z() - cam.z);
        float r = (1.0F + 5.0F * ease) * v.scale();
        // Expanding jade-gold shockwave ring + rising aura ring.
        emitGroundRing(pose, vc, cx, cy + 0.12F, cz, r, 0.28F * (1.0F - p * 0.65F),
                0.24F, 0.90F, 0.64F, fade * 0.70F);
        emitGroundRing(pose, vc, cx, cy + 0.35F + 0.9F * ease, cz, r * 0.86F, 0.14F * (1.0F - p * 0.65F),
                0.98F, 0.84F, 0.34F, fade * 0.78F);
    }

    // ---- Low-level geometry emitters ----

    private static void emitGroundRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                       float radius, float thickness, float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.02F) return;
        int segs = 28;
        float rIn = Math.max(0.01F, radius - thickness * 0.5F);
        float rOut = radius + thickness * 0.5F;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(pose, cx + c0 * rIn, cy, cz + s0 * rIn).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + c0 * rOut, cy, cz + s0 * rOut).color(r, g, b, a * 0.2F).endVertex();
            vc.vertex(pose, cx + c1 * rOut, cy, cz + s1 * rOut).color(r, g, b, a * 0.2F).endVertex();
            vc.vertex(pose, cx + c1 * rIn, cy, cz + s1 * rIn).color(r, g, b, a).endVertex();
        }
    }

    private static void emitHorizontalArc(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                          float yawRad, float startOff, float endOff,
                                          float radius, float width, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int segs = 18;
        float baseAngle = yawRad + Mth.HALF_PI;
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float ang0 = baseAngle + Mth.lerp(t0, startOff, endOff);
            float ang1 = baseAngle + Mth.lerp(t1, startOff, endOff);
            float taper0 = Mth.sin(t0 * Mth.PI);
            float taper1 = Mth.sin(t1 * Mth.PI);
            float w0 = width * taper0;
            float w1 = width * taper1;
            float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
            float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);
            vc.vertex(pose, cx + c0 * (radius - w0), cy, cz + s0 * (radius - w0)).color(r, g, b, a * taper0 * 0.25F).endVertex();
            vc.vertex(pose, cx + c0 * (radius + w0), cy, cz + s0 * (radius + w0)).color(r, g, b, a * taper0).endVertex();
            vc.vertex(pose, cx + c1 * (radius + w1), cy, cz + s1 * (radius + w1)).color(r, g, b, a * taper1).endVertex();
            vc.vertex(pose, cx + c1 * (radius - w1), cy, cz + s1 * (radius - w1)).color(r, g, b, a * taper1 * 0.25F).endVertex();
        }
    }

    private static void emitVerticalCylinder(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                             float radius, float height, float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.01F) return;
        int segs = 12;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float x0 = cx + Mth.cos(a0) * radius;
            float z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius;
            float z1 = cz + Mth.sin(a1) * radius;
            vc.vertex(pose, x0, cy, z0).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy, z1).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy + height, z1).color(r, g, b, a * 0.15F).endVertex();
            vc.vertex(pose, x0, cy + height, z0).color(r, g, b, a * 0.15F).endVertex();
        }
    }

    private static void emitStraightBeam(Matrix4f pose, VertexConsumer vc,
                                         float x0, float y0, float z0, float x1, float y1, float z1,
                                         float halfW, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        Vector3f dir = new Vector3f(x1 - x0, y1 - y0, z1 - z0);
        if (dir.lengthSquared() < 1.0e-5F) return;
        dir.normalize();
        Vector3f side = new Vector3f(-dir.z, 0.0F, dir.x);
        if (side.lengthSquared() < 1.0e-4F) side.set(1.0F, 0.0F, 0.0F);
        side.normalize().mul(halfW);
        Vector3f up = new Vector3f(dir).cross(side).normalize().mul(halfW);

        // Two crossed quads so the beam is readable from every angle.
        emitQuad(pose, vc, x0 - side.x, y0 - side.y, z0 - side.z,
                x0 + side.x, y0 + side.y, z0 + side.z,
                x1 + side.x, y1 + side.y, z1 + side.z,
                x1 - side.x, y1 - side.y, z1 - side.z, r, g, b, a);
        emitQuad(pose, vc, x0 - up.x, y0 - up.y, z0 - up.z,
                x0 + up.x, y0 + up.y, z0 + up.z,
                x1 + up.x, y1 + up.y, z1 + up.z,
                x1 - up.x, y1 - up.y, z1 - up.z, r, g, b, a);
    }

    private static void emitJaggedBeam(Matrix4f pose, VertexConsumer vc,
                                       float x0, float y0, float z0, float x1, float y1, float z1,
                                       float halfW, float r, float g, float b, float a, long seed) {
        int segs = 6;
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= segs; i++) {
            float t = i / (float) segs;
            float nx = Mth.lerp(t, x0, x1);
            float ny = Mth.lerp(t, y0, y1);
            float nz = Mth.lerp(t, z0, z1);
            if (i < segs) {
                float h1 = Mth.sin((seed * 13.7F) + i * 2.9F);
                float h2 = Mth.cos((seed * 7.3F) + i * 4.1F);
                nx += h1 * 0.28F;
                ny += h2 * 0.22F;
                nz -= h1 * 0.24F;
            }
            emitStraightBeam(pose, vc, px, py, pz, nx, ny, nz, halfW, r, g, b, a);
            px = nx;
            py = ny;
            pz = nz;
        }
    }

    private static void emitQuad(Matrix4f pose, VertexConsumer vc,
                                 float ax, float ay, float az,
                                 float bx, float by, float bz,
                                 float cx, float cy, float cz,
                                 float dx, float dy, float dz,
                                 float r, float g, float b, float a) {
        vc.vertex(pose, ax, ay, az).color(r, g, b, a).endVertex();
        vc.vertex(pose, bx, by, bz).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx, cy, cz).color(r, g, b, a).endVertex();
        vc.vertex(pose, dx, dy, dz).color(r, g, b, a).endVertex();
    }
}
