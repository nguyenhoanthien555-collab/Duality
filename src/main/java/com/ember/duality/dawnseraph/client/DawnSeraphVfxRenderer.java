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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Thread-safe additive VFX renderer for Solariel's golden beams, Dawn Judgment safe-zone &amp; Aegis shatter. */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DawnSeraphVfxRenderer {

    private static final int MAX_ACTIVE = 28;
    private static final List<Fx> ACTIVE = new CopyOnWriteArrayList<>();

    private record Fx(byte kind, double x, double y, double z, double tx, double ty, double tz,
                      float param, long startTick, int lifeTicks) {}

    private DawnSeraphVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, float param) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        int life = switch (kind) {
            case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> 36;
            case SolarielVfxPacket.KIND_ZENITH_RAIN -> 24;
            case SolarielVfxPacket.KIND_PYLON_BEAM -> 18;
            case SolarielVfxPacket.KIND_AEGIS_SHATTER -> 22;
            default -> 14;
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

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        for (Fx fx : ACTIVE) {
            float age = (now - fx.startTick) + partial;
            if (age >= fx.lifeTicks) {
                ACTIVE.remove(fx);
                continue;
            }
            float t = Math.max(0.0F, Math.min(1.0F, age / fx.lifeTicks));
            float a = (1.0F - t * 0.8F) * 0.62F;

            pose.pushPose();
            pose.translate(fx.x - cam.x, fx.y - cam.y, fx.z - cam.z);
            Matrix4f mat = pose.last().pose();
            BufferBuilder buf = Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            switch (fx.kind) {
                case SolarielVfxPacket.KIND_THRUST, SolarielVfxPacket.KIND_PYLON_BEAM ->
                        emitBeam(buf, mat, (float) (fx.tx - fx.x), (float) (fx.ty - fx.y), (float) (fx.tz - fx.z),
                                fx.kind == SolarielVfxPacket.KIND_PYLON_BEAM ? 0.14F : 0.24F, 255, 224, 118, (int) (a * 255));
                case SolarielVfxPacket.KIND_ZENITH_RAIN -> {
                    emitRing(buf, mat, fx.param * 0.85F, fx.param, 0.15F, 255, 214, 96, (int) (a * 255));
                    emitBeam(buf, mat, 0.0F, 22.0F, 0.0F, 0.65F * (1.0F - t * 0.4F), 255, 236, 150, (int) (a * 220));
                }
                case SolarielVfxPacket.KIND_DAWN_JUDGMENT -> {
                    // Inner danger ring, visible safe ring (5.5..9.0m), outer danger ring (9.0..18.0m)
                    emitRing(buf, mat, 0.5F, 5.5F, 0.25F, 255, 168, 60, (int) (a * 170));
                    emitRing(buf, mat, 5.5F, 9.0F, 0.28F, 120, 240, 180, (int) (a * 140));
                    emitRing(buf, mat, 9.0F, 18.0F, 0.25F, 255, 168, 60, (int) (a * 150));
                }
                case SolarielVfxPacket.KIND_AEGIS_SHATTER -> {
                    emitRing(buf, mat, 0.5F + t * fx.param, 0.9F + t * fx.param, 0.0F, 200, 140, 255, (int) (a * 255));
                    emitRing(buf, mat, 0.4F + t * (fx.param * 0.8F), 0.7F + t * (fx.param * 0.8F), 0.4F, 255, 236, 148, (int) (a * 230));
                }
                default -> emitRing(buf, mat, 0.4F + t * Math.max(2.5F, fx.param),
                        0.7F + t * Math.max(2.5F, fx.param), 0.1F, 255, 224, 118, (int) (a * 220));
            }
            Tesselator.getInstance().end();
            pose.popPose();
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void emitBeam(BufferBuilder buf, Matrix4f mat, float dx, float dy, float dz, float hw,
                                 int r, int g, int b, int a) {
        buf.vertex(mat, -hw, 0, -hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, hw, 0, hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, dx + hw, dy, dz + hw).color(r, g, b, 0).endVertex();
        buf.vertex(mat, dx - hw, dy, dz - hw).color(r, g, b, 0).endVertex();
        buf.vertex(mat, 0, -hw, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, 0, hw, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, dx, dy + hw, dz).color(r, g, b, 0).endVertex();
        buf.vertex(mat, dx, dy - hw, dz).color(r, g, b, 0).endVertex();
    }

    private static void emitRing(BufferBuilder buf, Matrix4f mat, float inner, float outer, float y,
                                 int r, int g, int b, int a) {
        int segs = 32;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buf.vertex(mat, c0 * inner, y, s0 * inner).color(r, g, b, a).endVertex();
            buf.vertex(mat, c0 * outer, y, s0 * outer).color(r, g, b, Math.max(0, a / 3)).endVertex();
            buf.vertex(mat, c1 * outer, y, s1 * outer).color(r, g, b, Math.max(0, a / 3)).endVertex();
            buf.vertex(mat, c1 * inner, y, s1 * inner).color(r, g, b, a).endVertex();
        }
    }
}
