package com.ember.duality.trident.client;

import com.ember.duality.Duality;
import com.ember.duality.trident.TridentAspectVfx;
import com.ember.duality.trident.TridentImpactVfxPacket;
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

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Coded-geometry 3D additive impact silhouettes for all 9 Primordial Tridents
 * (plus a dark-core contrast pass for Darkness and a golden outer crown for Awakened Tier 2).
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class TridentImpactVfxRenderer {

    public static final int MAX_ACTIVE = 24;
    private static final int BASE_LIFE_TICKS = 11;
    private static final int AWAKENED_LIFE_TICKS = 15;

    private static final RenderStateShard.TransparencyStateShard ADDITIVE_ALPHA =
            new RenderStateShard.TransparencyStateShard(
                    "duality_trident_impact_additive_alpha",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFuncSeparate(
                                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private static final RenderStateShard.TransparencyStateShard DARK_ALPHA =
            new RenderStateShard.TransparencyStateShard(
                    "duality_trident_dark_alpha",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.defaultBlendFunc();
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private static final RenderType VFX_ADDITIVE = VfxState.create("duality_trident_impact_vfx_additive", ADDITIVE_ALPHA);
    private static final RenderType VFX_DARK = VfxState.create("duality_trident_impact_vfx_dark", DARK_ALPHA);

    private static final class VfxState extends RenderType {
        private VfxState(String name, VertexFormat fmt, VertexFormat.Mode mode, int buf,
                         boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, buf, affectsCrumbling, sortOnUpload, setup, clear);
        }

        static RenderType create(String name, RenderStateShard.TransparencyStateShard transparency) {
            return RenderType.create(
                    name,
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    65_536,
                    false,
                    false,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_SHADER)
                            .setTextureState(NO_TEXTURE)
                            .setTransparencyState(transparency)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setCullState(NO_CULL)
                            .setLightmapState(NO_LIGHTMAP)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }
    }

    private record Burst(double x, double y, double z, int accentColor,
                         byte style, boolean awakened, long bornTick) {}

    private static final Deque<Burst> ACTIVE = new ArrayDeque<>(MAX_ACTIVE);

    private TridentImpactVfxRenderer() {}

    public static void enqueue(double x, double y, double z, int accentColor,
                               byte style, boolean awakened) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.pollFirst();
        }
        ACTIVE.addLast(new Burst(x, y, z, accentColor, style, awakened, mc.level.getGameTime()));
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
        ACTIVE.removeIf(b -> now - b.bornTick() >= lifeTicks(b));
        if (ACTIVE.isEmpty()) return;

        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f pose = poseStack.last().pose();

        // Dark-core pass first for Darkness implosion contrast
        boolean hasDark = ACTIVE.stream().anyMatch(b -> b.style() == TridentImpactVfxPacket.STYLE_DARKNESS);
        if (hasDark) {
            VertexConsumer darkVc = buffers.getBuffer(VFX_DARK);
            for (Burst b : ACTIVE) {
                if (b.style() != TridentImpactVfxPacket.STYLE_DARKNESS) continue;
                float p = Mth.clamp(((now - b.bornTick()) + partialTick) / lifeTicks(b), 0.0F, 1.0F);
                float fade = (1.0F - p) * (1.0F - p * 0.25F);
                float scale = b.awakened() ? 1.35F : 1.0F;
                float cx = (float) (b.x() - cam.x);
                float cy = (float) (b.y() - cam.y);
                float cz = (float) (b.z() - cam.z);
                emitDiamondOcta(pose, darkVc, cx, cy, cz, (0.55F * (1.0F - p * 0.55F) + 0.25F) * scale,
                        0.06F, 0.02F, 0.14F, fade * 0.85F);
            }
            buffers.endBatch(VFX_DARK);
        }

        VertexConsumer vc = buffers.getBuffer(VFX_ADDITIVE);
        for (Burst b : ACTIVE) {
            float p = Mth.clamp(((now - b.bornTick()) + partialTick) / lifeTicks(b), 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
            float fade = (1.0F - p) * (1.0F - p * 0.25F);
            float[] rgb = TridentAspectVfx.rgb(b.accentColor());
            float r = rgb[0], g = rgb[1], bl = rgb[2];
            float cx = (float) (b.x() - cam.x);
            float cy = (float) (b.y() - cam.y);
            float cz = (float) (b.z() - cam.z);
            float scale = b.awakened() ? 1.18F : 0.90F;

            switch (b.style()) {
                case TridentImpactVfxPacket.STYLE_WATER -> {
                    emitRing(pose, vc, cx, cy - 0.25F, cz, (0.28F + 1.25F * ease) * scale,
                            0.13F * (1.0F - p * 0.55F), r, g, bl, fade * 0.52F);
                    emitRing(pose, vc, cx, cy + 0.18F + ease * 0.55F, cz, (0.20F + 0.85F * ease) * scale,
                            0.08F * (1.0F - p * 0.65F), 0.80F, 0.98F, 1.0F, fade * 0.45F);
                    emitSpikes(pose, vc, cx, cy - 0.30F, cz, 8, (0.35F + 0.60F * ease) * scale,
                            0.72F * (1.0F - p * 0.45F) * scale, 0.10F, r, g, bl, fade * 0.46F, p * 0.4F);
                }
                case TridentImpactVfxPacket.STYLE_FIRE, TridentImpactVfxPacket.STYLE_MOLTEN -> {
                    emitRing(pose, vc, cx, cy - 0.30F, cz, (0.30F + 1.45F * ease) * scale,
                            0.17F * (1.0F - p * 0.6F), 1.0F, 0.38F, 0.08F, fade * 0.52F);
                    emitRing(pose, vc, cx, cy - 0.15F, cz, (0.18F + 1.05F * ease) * scale,
                            0.09F * (1.0F - p * 0.65F), 1.0F, 0.86F, 0.32F, fade * 0.55F);
                    emitSpikes(pose, vc, cx, cy - 0.30F, cz, 6, (0.32F + 0.50F * ease) * scale,
                            (1.00F + 0.45F * ease) * scale, 0.13F, 1.0F, 0.56F, 0.14F, fade * 0.48F, p * 0.8F);
                }
                case TridentImpactVfxPacket.STYLE_EARTH -> {
                    emitPolyRing(pose, vc, cx, cy - 0.35F, cz, 6, (0.28F + 1.35F * ease) * scale,
                            0.16F * (1.0F - p * 0.5F), r, g, bl, fade * 0.54F, 0.0F);
                    emitSpikes(pose, vc, cx, cy - 0.40F, cz, 6, (0.45F + 0.38F * ease) * scale,
                            0.95F * (1.0F - p * 0.35F) * scale, 0.16F, 0.86F, 0.68F, 0.42F, fade * 0.55F, 0.0F);
                }
                case TridentImpactVfxPacket.STYLE_LIGHTNING -> {
                    emitJaggedBolt(pose, vc, cx, cy + 3.4F * scale, cz, cx, cy - 0.30F, cz,
                            0.10F * scale, (now + b.bornTick()) >> 1, 0.55F, 0.92F, 1.0F, fade * 0.58F);
                    emitJaggedBolt(pose, vc, cx, cy + 3.4F * scale, cz, cx, cy - 0.30F, cz,
                            0.045F * scale, (now + b.bornTick()) >> 1, 1.0F, 1.0F, 0.88F, fade * 0.62F);
                    emitRing(pose, vc, cx, cy - 0.30F, cz, (0.22F + 1.30F * ease) * scale,
                            0.09F * (1.0F - p * 0.65F), r, g, bl, fade * 0.50F);
                }
                case TridentImpactVfxPacket.STYLE_ICE -> {
                    emitPolyRing(pose, vc, cx, cy, cz, 6, (0.28F + 1.05F * ease) * scale,
                            0.10F * (1.0F - p * 0.55F), r, g, bl, fade * 0.55F, p * 0.9F);
                    emitPolyRing(pose, vc, cx, cy + 0.04F, cz, 3, (0.20F + 0.90F * ease) * scale,
                            0.08F * (1.0F - p * 0.6F), 0.96F, 1.0F, 1.0F, fade * 0.54F, -p * 1.1F);
                    emitSpikes(pose, vc, cx, cy - 0.20F, cz, 6, (0.32F + 0.55F * ease) * scale,
                            0.82F * scale, 0.10F, 0.78F, 0.95F, 1.0F, fade * 0.48F, p * 0.6F);
                }
                case TridentImpactVfxPacket.STYLE_NATURE -> {
                    emitRing(pose, vc, cx, cy - 0.25F, cz, (0.25F + 1.15F * ease) * scale,
                            0.12F * (1.0F - p * 0.6F), r, g, bl, fade * 0.50F);
                    emitSpikes(pose, vc, cx, cy - 0.25F, cz, 8, (0.30F + 0.60F * ease) * scale,
                            (0.58F + 0.38F * ease) * scale, 0.09F, 0.70F, 1.0F, 0.45F, fade * 0.45F, p * 1.2F);
                }
                case TridentImpactVfxPacket.STYLE_LIGHT, TridentImpactVfxPacket.STYLE_PILLAR -> {
                    emitPillar(pose, vc, cx, cy - 0.5F, cz, 0.20F * scale * (1.0F - p * 0.65F),
                            3.3F * scale, r, g, bl, fade * 0.46F);
                    emitPillar(pose, vc, cx, cy - 0.5F, cz, 0.09F * scale * (1.0F - p * 0.70F),
                            3.5F * scale, 1.0F, 0.99F, 0.90F, fade * 0.55F);
                    emitRing(pose, vc, cx, cy - 0.30F, cz, (0.25F + 1.25F * ease) * scale,
                            0.10F * (1.0F - p * 0.65F), r, g, bl, fade * 0.50F);
                    emitRing(pose, vc, cx, cy + 0.95F * scale, cz, (0.32F + 0.62F * ease) * scale,
                            0.06F * (1.0F - p * 0.6F), 1.0F, 0.96F, 0.72F, fade * 0.46F);
                }
                case TridentImpactVfxPacket.STYLE_DARKNESS -> {
                    float rIn = (1.15F - 0.78F * ease) * scale;
                    emitRing(pose, vc, cx, cy, cz, rIn, 0.12F, r, g, bl, fade * 0.54F);
                    emitRing(pose, vc, cx, cy + 0.20F, cz, (0.20F + 1.28F * ease) * scale,
                            0.08F * (1.0F - p * 0.6F), 0.76F, 0.36F, 1.0F, fade * 0.46F);
                }
                case TridentImpactVfxPacket.STYLE_WIND, TridentImpactVfxPacket.STYLE_UPDRAFT -> {
                    for (int i = 0; i < 3; i++) {
                        float ry = cy - 0.35F + i * 0.38F + ease * 0.75F;
                        float rad = (0.34F + 0.72F * ease) * (1.0F - i * 0.16F) * scale;
                        emitRing(pose, vc, cx, ry, cz, rad, 0.08F * (1.0F - p * 0.65F),
                                r, g, bl, fade * (0.50F - i * 0.12F));
                    }
                }
                default -> {
                    emitRing(pose, vc, cx, cy, cz, (0.20F + 1.15F * ease) * scale,
                            0.12F * (1.0F - p * 0.65F), r, g, bl, fade * 0.50F);
                    emitRing(pose, vc, cx, cy + 0.05F, cz, (0.12F + 0.80F * ease) * scale,
                            0.06F * (1.0F - p * 0.7F), 1.0F, 1.0F, 1.0F, fade * 0.40F);
                }
            }

            if (b.awakened()) {
                emitRing(pose, vc, cx, cy + 0.06F, cz, (0.38F + 1.55F * ease),
                        0.09F * (1.0F - p * 0.7F), 1.0F, 0.86F, 0.36F, fade * 0.46F);
            }
        }
        buffers.endBatch(VFX_ADDITIVE);
    }

    private static int lifeTicks(Burst b) {
        return b.awakened() ? AWAKENED_LIFE_TICKS : BASE_LIFE_TICKS;
    }

    private static void emitRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 float radius, float thickness, float r, float g, float b, float a) {
        emitPolyRing(pose, vc, cx, cy, cz, 24, radius, thickness, r, g, b, a, 0.0F);
    }

    private static void emitPolyRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                     int segs, float radius, float thickness,
                                     float r, float g, float b, float a, float rotOffset) {
        if (a <= 0.01F || radius <= 0.02F) return;
        float rIn = Math.max(0.01F, radius - thickness * 0.5F);
        float rOut = radius + thickness * 0.5F;
        for (int i = 0; i < segs; i++) {
            float a0 = rotOffset + (i / (float) segs) * Mth.TWO_PI;
            float a1 = rotOffset + ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(pose, cx + c0 * rIn, cy, cz + s0 * rIn).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx + c0 * rOut, cy, cz + s0 * rOut).color(r, g, b, a * 0.2F).endVertex();
            vc.vertex(pose, cx + c1 * rOut, cy, cz + s1 * rOut).color(r, g, b, a * 0.2F).endVertex();
            vc.vertex(pose, cx + c1 * rIn, cy, cz + s1 * rIn).color(r, g, b, a).endVertex();
        }
    }

    private static void emitSpikes(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                   int count, float ringRadius, float height, float baseHalfW,
                                   float r, float g, float b, float a, float rotOffset) {
        if (a <= 0.01F || height <= 0.02F) return;
        for (int i = 0; i < count; i++) {
            float ang = rotOffset + (i / (float) count) * Mth.TWO_PI;
            float c = Mth.cos(ang), s = Mth.sin(ang);
            float bx = cx + c * ringRadius;
            float bz = cz + s * ringRadius;
            float tx = -s * baseHalfW, tz = c * baseHalfW;
            float tipX = bx + c * (height * 0.28F);
            float tipZ = bz + s * (height * 0.28F);
            vc.vertex(pose, bx - tx, cy, bz - tz).color(r, g, b, a).endVertex();
            vc.vertex(pose, bx + tx, cy, bz + tz).color(r, g, b, a).endVertex();
            vc.vertex(pose, tipX, cy + height, tipZ).color(r, g, b, a * 0.08F).endVertex();
            vc.vertex(pose, tipX, cy + height, tipZ).color(r, g, b, a * 0.08F).endVertex();
        }
    }

    private static void emitJaggedBolt(Matrix4f pose, VertexConsumer vc,
                                       float x0, float y0, float z0, float x1, float y1, float z1,
                                       float halfW, long seed, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        int segs = 9;
        float px = x0, py = y0, pz = z0;
        for (int i = 1; i <= segs; i++) {
            float t = i / (float) segs;
            float jitter = (i == segs) ? 0.0F : 0.42F * (1.0F - Math.abs(t - 0.5F));
            long h = seed * 31L + i * 173L;
            float jx = (((h * 1103515245L + 12345L) & 0x7FF) / 1024.0F - 1.0F) * jitter;
            float jz = (((h * 214013L + 2531011L) & 0x7FF) / 1024.0F - 1.0F) * jitter;
            float nx = Mth.lerp(t, x0, x1) + jx;
            float ny = Mth.lerp(t, y0, y1);
            float nz = Mth.lerp(t, z0, z1) + jz;
            vc.vertex(pose, px - halfW, py, pz).color(r, g, b, a).endVertex();
            vc.vertex(pose, px + halfW, py, pz).color(r, g, b, a).endVertex();
            vc.vertex(pose, nx + halfW, ny, nz).color(r, g, b, a).endVertex();
            vc.vertex(pose, nx - halfW, ny, nz).color(r, g, b, a).endVertex();
            vc.vertex(pose, px, py, pz - halfW).color(r, g, b, a).endVertex();
            vc.vertex(pose, px, py, pz + halfW).color(r, g, b, a).endVertex();
            vc.vertex(pose, nx, ny, nz + halfW).color(r, g, b, a).endVertex();
            vc.vertex(pose, nx, ny, nz - halfW).color(r, g, b, a).endVertex();
            px = nx;
            py = ny;
            pz = nz;
        }
    }

    private static void emitDiamondOcta(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                        float rad, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        for (int i = 0; i < 8; i++) {
            float a0 = (i / 8.0F) * Mth.TWO_PI;
            float a1 = ((i + 1) / 8.0F) * Mth.TWO_PI;
            float x0 = cx + Mth.cos(a0) * rad, z0 = cz + Mth.sin(a0) * rad;
            float x1 = cx + Mth.cos(a1) * rad, z1 = cz + Mth.sin(a1) * rad;
            vc.vertex(pose, x0, cy, z0).color(r, g, b, a * 0.7F).endVertex();
            vc.vertex(pose, x1, cy, z1).color(r, g, b, a * 0.7F).endVertex();
            vc.vertex(pose, cx, cy + rad, cz).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx, cy + rad, cz).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy, z1).color(r, g, b, a * 0.7F).endVertex();
            vc.vertex(pose, x0, cy, z0).color(r, g, b, a * 0.7F).endVertex();
            vc.vertex(pose, cx, cy - rad, cz).color(r, g, b, a).endVertex();
            vc.vertex(pose, cx, cy - rad, cz).color(r, g, b, a).endVertex();
        }
    }

    private static void emitPillar(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                   float radius, float height, float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.01F) return;
        int segs = 10;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float x0 = cx + Mth.cos(a0) * radius;
            float z0 = cz + Mth.sin(a0) * radius;
            float x1 = cx + Mth.cos(a1) * radius;
            float z1 = cz + Mth.sin(a1) * radius;
            vc.vertex(pose, x0, cy, z0).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy, z1).color(r, g, b, a).endVertex();
            vc.vertex(pose, x1, cy + height, z1).color(r, g, b, a * 0.12F).endVertex();
            vc.vertex(pose, x0, cy + height, z0).color(r, g, b, a * 0.12F).endVertex();
        }
    }
}
