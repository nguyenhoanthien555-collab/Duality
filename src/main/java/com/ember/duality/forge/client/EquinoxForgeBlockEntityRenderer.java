package com.ember.duality.forge.client;

import com.ember.duality.forge.EquinoxForgeBlockEntity;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Renders the floating 3D showcase weapon, up to 4 orbiting reagents, and dual counter-rotating
 * celestial astrolabe halo rings (Solar gold + tilted Lunar violet) above {@link EquinoxForgeBlockEntity}.
 * Culled cleanly beyond 32 blocks so decorative display pedestals cost near-zero frame time.
 */
public class EquinoxForgeBlockEntityRenderer implements BlockEntityRenderer<EquinoxForgeBlockEntity> {

    private static final double MAX_RENDER_DIST_SQ = 32.0 * 32.0;

    public EquinoxForgeBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(EquinoxForgeBlockEntity be, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (cam.distanceToSqr(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 1.0,
                be.getBlockPos().getZ() + 0.5) > MAX_RENDER_DIST_SQ) {
            return;
        }

        ItemRenderer itemRenderer = mc.getItemRenderer();
        float time = (mc.level.getGameTime() + partialTick);
        float progress = be.isRitualActive()
                ? Math.min(1.0F, (be.getRitualTicks() + partialTick) / EquinoxForgeBlockEntity.RITUAL_DURATION_TICKS)
                : 0.0F;

        // Dual rotating celestial astrolabe rings around pedestal crown
        renderAstrolabeRings(pose, time, progress);

        ItemStack center = be.getCenterItem();
        if (!center.isEmpty()) {
            pose.pushPose();
            double bob = Math.sin(time * 0.08) * 0.06 + progress * 0.25;
            pose.translate(0.5, 1.56 + bob, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(time * (1.8F + progress * 14.0F)));
            pose.scale(0.68F, 0.68F, 0.68F);
            itemRenderer.renderStatic(center, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    pose, buffers, be.getLevel(), 0);
            pose.popPose();
        }

        var reagents = be.getReagents();
        int nonEmpty = 0;
        for (ItemStack s : reagents) if (!s.isEmpty()) nonEmpty++;
        if (nonEmpty == 0) return;

        float radius = 0.72F * (1.0F - progress * 0.88F);
        float speed = 0.045F + progress * 0.22F;
        int idx = 0;
        for (ItemStack s : reagents) {
            if (s.isEmpty()) continue;
            double angle = time * speed + (idx * Math.PI * 2.0 / nonEmpty);
            pose.pushPose();
            pose.translate(0.5 + Math.cos(angle) * radius,
                    1.40 + Math.sin(time * 0.1 + idx) * 0.05 + progress * 0.22,
                    0.5 + Math.sin(angle) * radius);
            pose.mulPose(Axis.YP.rotationDegrees(time * 3.0F + idx * 90.0F));
            pose.scale(0.32F, 0.32F, 0.32F);
            itemRenderer.renderStatic(s, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    pose, buffers, be.getLevel(), idx + 1);
            pose.popPose();
            idx++;
        }
    }

    private static void renderAstrolabeRings(PoseStack pose, float time, float progress) {
        int alphaSolar = (int) (135 + progress * 95);
        int alphaLunar = (int) (115 + progress * 105);
        float spin = time * (1.4F + progress * 12.0F);

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        // Outer horizontal gilded Solar ring
        pose.pushPose();
        pose.translate(0.5, 1.07 + progress * 0.16, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        Matrix4f m1 = pose.last().pose();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        emitRing(buf, m1, 0.56F, 0.64F, 0.0F, 255, 214, 96, alphaSolar);
        emitTicks(buf, m1, 0.64F, 0.74F, 0.0F, 8, 0.025F, 255, 238, 152, alphaSolar);
        tess.end();
        pose.popPose();

        // Inner tilted counter-rotating violet Lunar ring
        pose.pushPose();
        pose.translate(0.5, 1.38 + progress * 0.18, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-spin * 1.35F));
        pose.mulPose(Axis.XP.rotationDegrees(22.0F));
        Matrix4f m2 = pose.last().pose();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        emitRing(buf, m2, 0.44F + progress * 0.06F, 0.49F + progress * 0.06F, 0.0F, 186, 108, 255, alphaLunar);
        tess.end();
        pose.popPose();

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void emitRing(BufferBuilder buf, Matrix4f mat, float inner, float outer, float y,
                                 int r, int g, int b, int a) {
        int segs = 28;
        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            buf.vertex(mat, c0 * inner, y, s0 * inner).color(r, g, b, a).endVertex();
            buf.vertex(mat, c0 * outer, y, s0 * outer).color(r, g, b, a / 3).endVertex();
            buf.vertex(mat, c1 * outer, y, s1 * outer).color(r, g, b, a / 3).endVertex();
            buf.vertex(mat, c1 * inner, y, s1 * inner).color(r, g, b, a).endVertex();
        }
    }

    private static void emitTicks(BufferBuilder buf, Matrix4f mat, float inner, float outer, float y,
                                  int count, float hw, int r, int g, int b, int a) {
        for (int i = 0; i < count; i++) {
            double ang = i * Math.PI * 2.0 / count;
            float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
            float px = -sa * hw, pz = ca * hw;
            buf.vertex(mat, ca * inner - px, y, sa * inner - pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, ca * inner + px, y, sa * inner + pz).color(r, g, b, a).endVertex();
            buf.vertex(mat, ca * outer + px * 0.4F, y, sa * outer + pz * 0.4F).color(r, g, b, a / 2).endVertex();
            buf.vertex(mat, ca * outer - px * 0.4F, y, sa * outer - pz * 0.4F).color(r, g, b, a / 2).endVertex();
        }
    }
}
