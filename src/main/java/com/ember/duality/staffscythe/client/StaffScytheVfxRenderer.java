package com.ember.duality.staffscythe.client;

import com.ember.duality.Duality;
import com.ember.duality.staffscythe.StaffScytheVfxPacket;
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

/** Thread-safe additive VFX renderer for Equinox Staff-Scythe transforms, bolts, reap arcs &amp; surge. */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class StaffScytheVfxRenderer {

    private static final int MAX_ACTIVE = 24;
    private static final List<Vfx> ACTIVE = new CopyOnWriteArrayList<>();

    private record Vfx(byte kind, double x, double y, double z, double tx, double ty, double tz,
                       boolean awakened, long startTick, int lifeTicks) {}

    private StaffScytheVfxRenderer() {}

    public static void enqueue(byte kind, double x, double y, double z,
                               double tx, double ty, double tz, boolean awakened) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        int life = switch (kind) {
            case StaffScytheVfxPacket.KIND_ASTRAL_BOLT -> 9;
            case StaffScytheVfxPacket.KIND_ECLIPSE_REAP -> 12;
            case StaffScytheVfxPacket.KIND_HARMONIC_SURGE -> 24;
            default -> 14;
        };
        ACTIVE.add(new Vfx(kind, x, y, z, tx, ty, tz, awakened, mc.level.getGameTime(), life));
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

        for (Vfx v : ACTIVE) {
            float age = (now - v.startTick) + partial;
            if (age >= v.lifeTicks) {
                ACTIVE.remove(v);
                continue;
            }
            float t = Math.max(0.0F, Math.min(1.0F, age / v.lifeTicks));
            float a = (1.0F - t) * (v.awakened ? 0.85F : 0.68F);

            pose.pushPose();
            pose.translate(v.x - cam.x, v.y - cam.y, v.z - cam.z);
            Matrix4f mat = pose.last().pose();
            BufferBuilder buf = Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            switch (v.kind) {
                case StaffScytheVfxPacket.KIND_ASTRAL_BOLT ->
                        emitBeam(buf, mat, (float) (v.tx - v.x), (float) (v.ty - v.y), (float) (v.tz - v.z),
                                0.08F * (1.0F - t * 0.5F), 255, 224, 128, (int) (a * 255));
                case StaffScytheVfxPacket.KIND_ECLIPSE_REAP -> {
                    float yaw = (float) Math.atan2(v.tz - v.z, v.tx - v.x);
                    emitCrescentArc(buf, mat, yaw, 3.2F + t * 2.2F, 160.0F, 0.25F, 176, 98, 255, (int) (a * 255));
                    emitCrescentArc(buf, mat, yaw, 2.7F + t * 2.0F, 140.0F, 0.05F, 245, 200, 92, (int) (a * 200));
                }
                case StaffScytheVfxPacket.KIND_HARMONIC_SURGE -> {
                    emitRing(buf, mat, 0.6F + t * 1.9F, 0.8F + t * 1.9F, 0.1F, 248, 210, 96, (int) (a * 230));
                    emitRing(buf, mat, 0.4F + t * 1.5F, 0.58F + t * 1.5F, 0.55F, 176, 98, 255, (int) (a * 210));
                }
                case StaffScytheVfxPacket.KIND_TRANSFORM_STAFF ->
                        emitRing(buf, mat, 0.4F + t * 1.4F, 0.56F + t * 1.4F, 0.0F, 255, 216, 98, (int) (a * 230));
                default ->
                        emitRing(buf, mat, 0.4F + t * 1.4F, 0.56F + t * 1.4F, 0.0F, 172, 92, 255, (int) (a * 230));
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
        buf.vertex(mat, dx + hw * 0.4F, dy, dz + hw * 0.4F).color(255, 255, 240, 0).endVertex();
        buf.vertex(mat, dx - hw * 0.4F, dy, dz - hw * 0.4F).color(255, 255, 240, 0).endVertex();

        buf.vertex(mat, 0, -hw, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, 0, hw, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, dx, dy + hw * 0.4F, dz).color(255, 255, 240, 0).endVertex();
        buf.vertex(mat, dx, dy - hw * 0.4F, dz).color(255, 255, 240, 0).endVertex();
    }

    private static void emitCrescentArc(BufferBuilder buf, Matrix4f mat, float centerYaw, float radius,
                                        float degSpan, float y, int r, int g, int b, int a) {
        int segs = 20;
        double half = Math.toRadians(degSpan * 0.5F);
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            double a0 = centerYaw - half + u0 * half * 2.0;
            double a1 = centerYaw - half + u1 * half * 2.0;
            float w0 = (float) Math.sin(u0 * Math.PI) * 0.58F;
            float w1 = (float) Math.sin(u1 * Math.PI) * 0.58F;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buf.vertex(mat, c0 * (radius - w0), y, s0 * (radius - w0)).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c0 * (radius + w0), y, s0 * (radius + w0)).color(r, g, b, a).endVertex();
            buf.vertex(mat, c1 * (radius + w1), y, s1 * (radius + w1)).color(r, g, b, a).endVertex();
            buf.vertex(mat, c1 * (radius - w1), y, s1 * (radius - w1)).color(r, g, b, 0).endVertex();
        }
    }

    private static void emitRing(BufferBuilder buf, Matrix4f mat, float inner, float outer, float y,
                                 int r, int g, int b, int a) {
        int segs = 24;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buf.vertex(mat, c0 * inner, y, s0 * inner).color(r, g, b, a).endVertex();
            buf.vertex(mat, c0 * outer, y, s0 * outer).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c1 * outer, y, s1 * outer).color(r, g, b, 0).endVertex();
            buf.vertex(mat, c1 * inner, y, s1 * inner).color(r, g, b, a).endVertex();
        }
    }
}
