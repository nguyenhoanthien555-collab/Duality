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
 * Coded-geometry 3D additive impact rings and elemental pillars for all 9 Primordial Tridents,
 * colored from each Aspect's accent palette and amplified with a golden halo when Awakened Tier 2.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class TridentImpactVfxRenderer {

    public static final int MAX_ACTIVE = 24;
    private static final int BASE_LIFE_TICKS = 11;
    private static final int AWAKENED_LIFE_TICKS = 14;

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

    private static final RenderType VFX_ADDITIVE = AdditiveState.create();

    private static final class AdditiveState extends RenderType {
        private AdditiveState(String name, VertexFormat fmt, VertexFormat.Mode mode, int buf,
                              boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, buf, affectsCrumbling, sortOnUpload, setup, clear);
        }

        static RenderType create() {
            return RenderType.create(
                    "duality_trident_impact_vfx_additive",
                    DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS,
                    65_536,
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
                case TridentImpactVfxPacket.STYLE_PILLAR -> {
                    emitPillar(pose, vc, cx, cy - 0.6F, cz, 0.32F * scale * (1.0F - p * 0.65F),
                            5.2F * scale, r, g, bl, fade * 0.72F);
                    emitPillar(pose, vc, cx, cy - 0.6F, cz, 0.14F * scale * (1.0F - p * 0.70F),
                            5.5F * scale, 1.0F, 0.98F, 0.88F, fade * 0.84F);
                    emitRing(pose, vc, cx, cy - 0.45F, cz, (0.3F + 1.9F * ease) * scale,
                            0.14F * (1.0F - p * 0.65F), r, g, bl, fade * 0.76F);
                }
                case TridentImpactVfxPacket.STYLE_MOLTEN -> {
                    emitRing(pose, vc, cx, cy - 0.35F, cz, (0.4F + 2.3F * ease) * scale,
                            0.24F * (1.0F - p * 0.6F), 1.0F, 0.38F, 0.08F, fade * 0.80F);
                    emitRing(pose, vc, cx, cy - 0.20F, cz, (0.2F + 1.6F * ease) * scale,
                            0.12F * (1.0F - p * 0.65F), 1.0F, 0.85F, 0.30F, fade * 0.85F);
                }
                case TridentImpactVfxPacket.STYLE_UPDRAFT -> {
                    for (int i = 0; i < 3; i++) {
                        float ry = cy - 0.4F + i * 0.55F + ease * 1.1F;
                        float rad = (0.45F + 0.95F * ease) * (1.0F - i * 0.16F) * scale;
                        emitRing(pose, vc, cx, ry, cz, rad, 0.10F * (1.0F - p * 0.65F),
                                r, g, bl, fade * (0.72F - i * 0.15F));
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
                        0.12F * (1.0F - p * 0.7F), 1.0F, 0.86F, 0.36F, fade * 0.68F);
            }
        }
        buffers.endBatch(VFX_ADDITIVE);
    }

    private static int lifeTicks(Burst b) {
        return b.awakened() ? AWAKENED_LIFE_TICKS : BASE_LIFE_TICKS;
    }

    private static void emitRing(Matrix4f pose, VertexConsumer vc, float cx, float cy, float cz,
                                 float radius, float thickness, float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.02F) return;
        int segs = 24;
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
