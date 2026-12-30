package com.ember.duality.forge.client;

import com.ember.duality.forge.EquinoxForgeBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Renders the floating 3D showcase weapon and up to 4 orbiting reagents above {@link EquinoxForgeBlockEntity}.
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

        ItemStack center = be.getCenterItem();
        if (!center.isEmpty()) {
            pose.pushPose();
            double bob = Math.sin(time * 0.08) * 0.06 + progress * 0.25;
            pose.translate(0.5, 1.50 + bob, 0.5);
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
                    1.38 + Math.sin(time * 0.1 + idx) * 0.05 + progress * 0.22,
                    0.5 + Math.sin(angle) * radius);
            pose.mulPose(Axis.YP.rotationDegrees(time * 3.0F + idx * 90.0F));
            pose.scale(0.32F, 0.32F, 0.32F);
            itemRenderer.renderStatic(s, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    pose, buffers, be.getLevel(), idx + 1);
            pose.popPose();
            idx++;
        }
    }
}
