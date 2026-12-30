package com.ember.duality.forge.client;

import com.ember.duality.Duality;
import com.ember.duality.forge.EquinoxForgeVfxPacket;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Thread-safe additive renderer for Equinox Forge golden/violet converging ritual beams. */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EquinoxForgeVfxRenderer {

    private static final int MAX_ACTIVE = 16;
    private static final List<Effect> ACTIVE = new CopyOnWriteArrayList<>();

    private record Effect(double x, double y, double z, byte kind, int colorRgb, long startTick, int lifeTicks) {}

    private EquinoxForgeVfxRenderer() {}

    public static void enqueue(BlockPos pos, byte kind, int colorRgb) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) {
            ACTIVE.remove(0);
        }
        int life = kind == EquinoxForgeVfxPacket.KIND_COMPLETE ? 28 : 70;
        ACTIVE.add(new Effect(pos.getX() + 0.5, pos.getY() + 1.25, pos.getZ() + 0.5,
                kind, colorRgb, mc.level.getGameTime(), life));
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

        for (Effect fx : ACTIVE) {
            float age = (now - fx.startTick) + partial;
            if (age >= fx.lifeTicks) {
                ACTIVE.remove(fx);
                continue;
            }
            float t = Math.max(0.0F, Math.min(1.0F, age / fx.lifeTicks));
            pose.pushPose();
            pose.translate(fx.x - cam.x, fx.y - cam.y, fx.z - cam.z);
            Matrix4f mat = pose.last().pose();
            BufferBuilder buf = Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            if (fx.kind == EquinoxForgeVfxPacket.KIND_COMPLETE) {
                float r = 0.35F + t * 2.8F;
                float a = (1.0F - t) * 0.65F;
                int cr = (fx.colorRgb >> 16) & 0xFF;
                int cg = (fx.colorRgb >> 8) & 0xFF;
                int cb = fx.colorRgb & 0xFF;
                emitRing(buf, mat, r, r + 0.14F, 0.0F, cr, cg, cb, (int) (a * 255));
                emitBeam(buf, mat, 0.0F, 0.0F, 0.12F * (1.0F - t), 9.0F, cr, cg, cb, (int) (a * 190));
            } else {
                float spread = (1.0F - t) * 0.72F;
                float alpha = Math.min(1.0F, t * 2.0F) * (1.0F - t * 0.25F) * 0.55F;
                double ang = age * 0.14;
                float gx = (float) Math.cos(ang) * spread;
                float gz = (float) Math.sin(ang) * spread;
                emitBeam(buf, mat, gx, gz, 0.09F, 6.5F, 248, 204, 88, (int) (alpha * 255));
                emitBeam(buf, mat, -gx, -gz, 0.09F, 6.5F, 178, 108, 255, (int) (alpha * 255));
                emitRing(buf, mat, 0.85F - t * 0.45F, 0.96F - t * 0.45F, -0.15F, 232, 192, 112, (int) (alpha * 180));
            }
            Tesselator.getInstance().end();
            pose.popPose();
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void emitBeam(BufferBuilder buf, Matrix4f mat, float cx, float cz, float hw, float h,
                                 int r, int g, int b, int a) {
        buf.vertex(mat, cx - hw, 0, cz).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx + hw, 0, cz).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx + hw * 0.5F, h, cz).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx - hw * 0.5F, h, cz).color(r, g, b, 0).endVertex();

        buf.vertex(mat, cx, 0, cz - hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, 0, cz + hw).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, h, cz + hw * 0.5F).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx, h, cz - hw * 0.5F).color(r, g, b, 0).endVertex();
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
