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
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Thread-safe bounded textured VFX renderer for Equinox Forge golden/violet converging ritual beams. */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EquinoxForgeVfxRenderer {

    private static final int MAX_ACTIVE = 16;
    private static final List<Effect> ACTIVE = new CopyOnWriteArrayList<>();

    private static final ResourceLocation TEX_MANDALA =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_mandala.png");
    private static final ResourceLocation TEX_BEAM =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_beam.png");
    private static final ResourceLocation TEX_STARFLARE =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_starflare.png");

    private record Effect(double x, double y, double z, byte kind, int colorRgb, long startTick, int lifeTicks) {}

    private EquinoxForgeVfxRenderer() {}

    public static void enqueue(BlockPos pos, byte kind, int colorRgb) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        while (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        int life = kind == EquinoxForgeVfxPacket.KIND_COMPLETE ? 28 : 70;
        ACTIVE.add(new Effect(pos.getX() + 0.5, pos.getY() + 1.25, pos.getZ() + 0.5,
                kind, colorRgb, mc.level.getGameTime(), life));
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
        Vector3f right = new Vector3f(1, 0, 0).rotate(camera.rotation());
        Vector3f up = new Vector3f(0, 1, 0).rotate(camera.rotation());
        PoseStack pose = event.getPoseStack();

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        java.util.List<Effect> expired = new java.util.ArrayList<>();

        try {
            for (Effect fx : ACTIVE) {
                float age = (now - fx.startTick) + partial;
                if (age < 0.0F || age >= fx.lifeTicks) {
                    expired.add(fx);
                    continue;
                }
                float t = Mth.clamp(age / fx.lifeTicks, 0.0F, 1.0F);
                pose.pushPose();
                try {
                    pose.translate(fx.x - cam.x, fx.y - cam.y, fx.z - cam.z);
                    Matrix4f mat = pose.last().pose();
                    int cr = (fx.colorRgb >> 16) & 0xFF;
                    int cg = (fx.colorRgb >> 8) & 0xFF;
                    int cb = fx.colorRgb & 0xFF;

                    if (fx.kind == EquinoxForgeVfxPacket.KIND_COMPLETE) {
                        float fade = 1.0F - t;
                        RenderSystem.setShaderTexture(0, TEX_MANDALA);
                        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                        emitDisc(buf, mat, 0.45F + (1.0F - fade * fade) * 2.4F, age * 0.12F, cr, cg, cb, (int) (fade * 210));
                        tess.end();

                        RenderSystem.setShaderTexture(0, TEX_BEAM);
                        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                        emitBeam(buf, mat, 0.0F, 0.0F, 0.65F * fade, 9.0F, cr, cg, cb, (int) (fade * 195));
                        tess.end();

                        RenderSystem.setShaderTexture(0, TEX_STARFLARE);
                        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                        emitBillboard(buf, mat, right, up, 1.85F * (0.4F + t * 0.6F), age * 0.08F, 255, 248, 224, (int) (fade * 220));
                        tess.end();
                    } else {
                        float spread = (1.0F - t) * 0.72F;
                        float a = Math.min(1.0F, t * 2.0F) * (1.0F - t * 0.2F) * 0.72F;
                        double ang = age * 0.16;
                        float gx = (float) Math.cos(ang) * spread;
                        float gz = (float) Math.sin(ang) * spread;
                        RenderSystem.setShaderTexture(0, TEX_BEAM);
                        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                        emitBeam(buf, mat, gx, gz, 0.34F, 6.5F, 248, 204, 88, (int) (a * 230));
                        emitBeam(buf, mat, -gx, -gz, 0.34F, 6.5F, 182, 108, 255, (int) (a * 230));
                        tess.end();
                    }
                } finally {
                    if (buf.building()) tess.end();
                    pose.popPose();
                }
            }
        } finally {
            if (!expired.isEmpty()) ACTIVE.removeAll(expired);
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void emitDisc(BufferBuilder buf, Matrix4f mat, float r, float rot, int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        float c = Mth.cos(rot) * r, s = Mth.sin(rot) * r;
        buf.vertex(mat, -c - s, 0, -s + c).uv(0, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, c - s, 0, s + c).uv(1, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, c + s, 0, s - c).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, -c + s, 0, -s - c).uv(0, 1).color(cr, cg, cb, ca).endVertex();
    }

    private static void emitBeam(BufferBuilder buf, Matrix4f mat, float cx, float cz, float hw, float h,
                                 int r, int g, int b, int a) {
        if (a <= 1) return;
        buf.vertex(mat, cx - hw, 0, cz).uv(0, 1).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx + hw, 0, cz).uv(1, 1).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx + hw * 0.5F, h, cz).uv(1, 0).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx - hw * 0.5F, h, cz).uv(0, 0).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx, 0, cz - hw).uv(0, 1).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, 0, cz + hw).uv(1, 1).color(r, g, b, a).endVertex();
        buf.vertex(mat, cx, h, cz + hw * 0.5F).uv(1, 0).color(r, g, b, 0).endVertex();
        buf.vertex(mat, cx, h, cz - hw * 0.5F).uv(0, 0).color(r, g, b, 0).endVertex();
    }

    private static void emitBillboard(BufferBuilder buf, Matrix4f mat, Vector3f right, Vector3f up,
                                      float halfSize, float roll, int cr, int cg, int cb, int ca) {
        if (ca <= 1) return;
        float c = Mth.cos(roll) * halfSize, s = Mth.sin(roll) * halfSize;
        float rx = right.x * c + up.x * s, ry = right.y * c + up.y * s, rz = right.z * c + up.z * s;
        float ux = -right.x * s + up.x * c, uy = -right.y * s + up.y * c, uz = -right.z * s + up.z * c;
        buf.vertex(mat, -rx - ux, -ry - uy, -rz - uz).uv(0, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, rx - ux, ry - uy, rz - uz).uv(1, 1).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, rx + ux, ry + uy, rz + uz).uv(1, 0).color(cr, cg, cb, ca).endVertex();
        buf.vertex(mat, -rx + ux, -ry + uy, -rz + uz).uv(0, 0).color(cr, cg, cb, ca).endVertex();
    }
}
