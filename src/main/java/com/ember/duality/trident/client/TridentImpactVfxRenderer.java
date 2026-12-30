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
                    "duality_trident_additive_alpha",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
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
            float scale = b.awakened() ? 1.35F : 1.0F;

            switch (b.style()) {
                case TridentImpactVfxPacket.STYLE_WATER -> {
                    // Double tidal crest rings + upward aqua crown petals
                    emitRing(pose, vc, cx, cy - 0.25F, cz, (0.35F + 1.9F * ease) * scale,
                            0.18F * (1.0F - p * 0.55F), r, g, bl, fade * 0.80F);
                    emitRing(pose, vc, cx, cy + 0.25F + ease * 0.85F, cz, (0.25F + 1.25F * ease) * scale,
                            0.10F * (1.0F - p * 0.65F), 0.80F, 0.98F, 1.0F, fade * 0.72F);
                    emitSpikes(pose, vc, cx, cy - 0.35F, cz, 8, (0.5F + 0.9F * ease) * scale,
                            1.1F * (1.0F - p * 0.45F) * scale, 0.14F, r, g, bl, fade * 0.68F, p * 0.4F);
                }
                case TridentImpactVfxPacket.STYLE_FIRE, TridentImpactVfxPacket.STYLE_MOLTEN -> {
                    // Molten caldera ring + soaring ember tongues
                    emitRing(pose, vc, cx, cy - 0.35F, cz, (0.4F + 2.35F * ease) * scale,
                            0.25F * (1.0F - p * 0.6F), 1.0F, 0.38F, 0.08F, fade * 0.82F);
                    emitRing(pose, vc, cx, cy - 0.18F, cz, (0.22F + 1.65F * ease) * scale,
                            0.12F * (1.0F - p * 0.65F), 1.0F, 0.86F, 0.32F, fade * 0.86F);
                    emitSpikes(pose, vc, cx, cy - 0.35F, cz, 6, (0.45F + 0.7F * ease) * scale,
                            (1.6F + 0.8F * ease) * scale, 0.18F, 1.0F, 0.56F, 0.14F, fade * 0.75F, p * 0.8F);
                }
                case TridentImpactVfxPacket.STYLE_EARTH -> {
                    // Heavy hexagonal shockwave + 6 stone monolith shards
                    emitPolyRing(pose, vc, cx, cy - 0.40F, cz, 6, (0.35F + 2.05F * ease) * scale,
                            0.24F * (1.0F - p * 0.5F), r, g, bl, fade * 0.82F, 0.0F);
                    emitSpikes(pose, vc, cx, cy - 0.45F, cz, 6, (0.65F + 0.55F * ease) * scale,
                            1.45F * (1.0F - p * 0.35F) * scale, 0.24F, 0.86F, 0.68F, 0.42F, fade * 0.84F, 0.0F);
                }
                case TridentImpactVfxPacket.STYLE_LIGHTNING -> {
                    // Jagged sky-to-target bolt + electric ground arc ring
                    emitJaggedBolt(pose, vc, cx, cy + 5.6F * scale, cz, cx, cy - 0.35F, cz,
                            0.14F * scale, (now + b.bornTick()) >> 1, 0.55F, 0.92F, 1.0F, fade * 0.90F);
                    emitJaggedBolt(pose, vc, cx, cy + 5.6F * scale, cz, cx, cy - 0.35F, cz,
                            0.06F * scale, (now + b.bornTick()) >> 1, 1.0F, 1.0F, 0.88F, fade * 0.95F);
                    emitRing(pose, vc, cx, cy - 0.35F, cz, (0.25F + 2.0F * ease) * scale,
                            0.12F * (1.0F - p * 0.65F), r, g, bl, fade * 0.80F);
                }
                case TridentImpactVfxPacket.STYLE_ICE -> {
                    // 6-point rotating frost star + shatter crystal blades
                    emitPolyRing(pose, vc, cx, cy, cz, 6, (0.35F + 1.55F * ease) * scale,
                            0.14F * (1.0F - p * 0.55F), r, g, bl, fade * 0.85F, p * 0.9F);
                    emitPolyRing(pose, vc, cx, cy + 0.04F, cz, 3, (0.25F + 1.35F * ease) * scale,
                            0.10F * (1.0F - p * 0.6F), 0.96F, 1.0F, 1.0F, fade * 0.85F, -p * 1.1F);
                    emitSpikes(pose, vc, cx, cy - 0.25F, cz, 6, (0.45F + 0.85F * ease) * scale,
                            1.25F * scale, 0.14F, 0.78F, 0.95F, 1.0F, fade * 0.72F, p * 0.6F);
                }
                case TridentImpactVfxPacket.STYLE_NATURE -> {
                    // Blooming lotus ring + gentle emerald life wisps
                    emitRing(pose, vc, cx, cy - 0.30F, cz, (0.3F + 1.75F * ease) * scale,
                            0.16F * (1.0F - p * 0.6F), r, g, bl, fade * 0.76F);
                    emitSpikes(pose, vc, cx, cy - 0.30F, cz, 8, (0.4F + 0.9F * ease) * scale,
                            (0.85F + 0.6F * ease) * scale, 0.13F, 0.70F, 1.0F, 0.45F, fade * 0.68F, p * 1.2F);
                }
                case TridentImpactVfxPacket.STYLE_LIGHT, TridentImpactVfxPacket.STYLE_PILLAR -> {
                    // Twin-halo celestial pillar + dawn flare cross
                    emitPillar(pose, vc, cx, cy - 0.6F, cz, 0.30F * scale * (1.0F - p * 0.65F),
                            5.4F * scale, r, g, bl, fade * 0.72F);
                    emitPillar(pose, vc, cx, cy - 0.6F, cz, 0.13F * scale * (1.0F - p * 0.70F),
                            5.8F * scale, 1.0F, 0.99F, 0.90F, fade * 0.88F);
                    emitRing(pose, vc, cx, cy - 0.35F, cz, (0.3F + 1.9F * ease) * scale,
                            0.13F * (1.0F - p * 0.65F), r, g, bl, fade * 0.78F);
                    emitRing(pose, vc, cx, cy + 1.4F * scale, cz, (0.45F + 0.9F * ease) * scale,
                            0.08F * (1.0F - p * 0.6F), 1.0F, 0.96F, 0.72F, fade * 0.72F);
                }
                case TridentImpactVfxPacket.STYLE_DARKNESS -> {
                    // Imploding void vortex rings around dark core
                    float rIn = (1.65F - 1.15F * ease) * scale;
                    emitRing(pose, vc, cx, cy, cz, rIn, 0.16F, r, g, bl, fade * 0.84F);
                    emitRing(pose, vc, cx, cy + 0.25F, cz, (0.25F + 1.95F * ease) * scale,
                            0.10F * (1.0F - p * 0.6F), 0.76F, 0.36F, 1.0F, fade * 0.72F);
                }
                case TridentImpactVfxPacket.STYLE_WIND, TridentImpactVfxPacket.STYLE_UPDRAFT -> {
                    // Triple helical updraft wind rings
                    for (int i = 0; i < 3; i++) {
                        float ry = cy - 0.4F + i * 0.52F + ease * 1.15F;
                        float rad = (0.45F + 1.0F * ease) * (1.0F - i * 0.16F) * scale;
                        emitRing(pose, vc, cx, ry, cz, rad, 0.10F * (1.0F - p * 0.65F),
                                r, g, bl, fade * (0.76F - i * 0.15F));
                    }
                }
                default -> {
                    emitRing(pose, vc, cx, cy, cz, (0.25F + 1.65F * ease) * scale,
                            0.16F * (1.0F - p * 0.65F), r, g, bl, fade * 0.78F);
                    emitRing(pose, vc, cx, cy + 0.05F, cz, (0.15F + 1.15F * ease) * scale,
                            0.08F * (1.0F - p * 0.7F), 1.0F, 1.0F, 1.0F, fade * 0.60F);
                }
            }

            if (b.awakened()) {
                // Awakened Tier 2 golden outer crown shockwave.
                emitRing(pose, vc, cx, cy + 0.08F, cz, (0.5F + 2.45F * ease),
                        0.13F * (1.0F - p * 0.7F), 1.0F, 0.86F, 0.36F, fade * 0.72F);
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
