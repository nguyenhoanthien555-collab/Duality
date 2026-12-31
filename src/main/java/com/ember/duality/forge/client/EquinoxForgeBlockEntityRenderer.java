package com.ember.duality.forge.client;

import com.ember.duality.Duality;
import com.ember.duality.forge.EquinoxForgeBlockEntity;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.Set;

/**
 * Sculpted 3D GeckoLib renderer for {@link EquinoxForgeBlockEntity} with selective emissive glow,
 * floating showcase weapon, orbiting reagents, and textured {@code blur:true} ritual floor mandala.
 */
public class EquinoxForgeBlockEntityRenderer extends GeoBlockRenderer<EquinoxForgeBlockEntity> {

    private static final double MAX_RENDER_DIST_SQ = 36.0 * 36.0;
    private static final Set<String> SKIP_GLOW_BONES = Set.of("base_plinth", "arches");
    private static final ResourceLocation TEX_MANDALA =
            new ResourceLocation(Duality.MOD_ID, "textures/vfx/seraph_mandala.png");

    private boolean inGlowPass = false;

    public EquinoxForgeBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {
        super(new EquinoxForgeGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, EquinoxForgeBlockEntity animatable, BakedGeoModel bakedModel,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               float partialTick, int packedLight, int packedOverlay) {
                inGlowPass = true;
                try {
                    super.render(poseStack, animatable, bakedModel, renderType, bufferSource, buffer,
                            partialTick, packedLight, packedOverlay);
                } finally {
                    inGlowPass = false;
                }
            }
        });
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                  int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        if (inGlowPass && SKIP_GLOW_BONES.contains(bone.getName())) {
            return;
        }
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    @Override
    public void defaultRender(PoseStack pose, EquinoxForgeBlockEntity be, MultiBufferSource buffers,
                              RenderType renderType, VertexConsumer buffer, float yaw,
                              float partialTick, int packedLight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (cam.distanceToSqr(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 1.0,
                be.getBlockPos().getZ() + 0.5) > MAX_RENDER_DIST_SQ) {
            return;
        }

        // 1) Sculpted 3D GeckoLib Altar (with rotating beveled armillary rings & glowing Eclipse core)
        super.defaultRender(pose, be, buffers, renderType, buffer, yaw, partialTick, packedLight);
        int packedOverlay = OverlayTexture.NO_OVERLAY;

        ItemRenderer itemRenderer = mc.getItemRenderer();
        float time = (mc.level.getGameTime() + partialTick);
        float progress = be.isRitualActive()
                ? Math.min(1.0F, (be.getRitualTicks() + partialTick) / EquinoxForgeBlockEntity.RITUAL_DURATION_TICKS)
                : 0.0F;

        // 2) Textured blur:true sacred floor seal (soft ambient halo when idle, grand mandala during ritual)
        renderRitualFloorSeal(pose, time, progress, be.isRitualActive());

        // 3) Floating center weapon inside the sculpted 3D armillary cradle
        ItemStack center = be.getCenterItem();
        if (!center.isEmpty()) {
            pose.pushPose();
            double bob = Math.sin(time * 0.08) * 0.06 + progress * 0.24;
            pose.translate(0.5, 1.38 + bob, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(time * (1.8F + progress * 14.0F)));
            pose.scale(0.68F, 0.68F, 0.68F);
            itemRenderer.renderStatic(center, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    pose, buffers, be.getLevel(), 0);
            pose.popPose();
        }

        // 4) Up to 4 orbiting reagents converging inward during active forge ritual
        var reagents = be.getReagents();
        int nonEmpty = 0;
        for (ItemStack s : reagents) if (!s.isEmpty()) nonEmpty++;
        if (nonEmpty == 0) return;

        float radius = 0.72F * (1.0F - progress * 0.85F);
        float speed = 0.045F + progress * 0.24F;
        int idx = 0;
        for (ItemStack s : reagents) {
            if (s.isEmpty()) continue;
            double angle = time * speed + (idx * Math.PI * 2.0 / nonEmpty);
            pose.pushPose();
            pose.translate(0.5 + Math.cos(angle) * radius,
                    1.32 + Math.sin(time * 0.1 + idx) * 0.05 + progress * 0.20,
                    0.5 + Math.sin(angle) * radius);
            pose.mulPose(Axis.YP.rotationDegrees(time * 3.0F + idx * 90.0F));
            pose.scale(0.32F, 0.32F, 0.32F);
            itemRenderer.renderStatic(s, ItemDisplayContext.FIXED, packedLight, packedOverlay,
                    pose, buffers, be.getLevel(), idx + 1);
            pose.popPose();
            idx++;
        }
    }

    private static void renderRitualFloorSeal(PoseStack pose, float time, float progress, boolean active) {
        float r = active ? (1.15F + progress * 0.45F) : 0.88F;
        int a = active ? (int) (130 + progress * 85) : 72;
        float rot = time * (active ? 0.09F : 0.018F);

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEX_MANDALA);

        pose.pushPose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        try {
            pose.translate(0.5, 0.045, 0.5);
            Matrix4f mat = pose.last().pose();
            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float c = Mth.cos(rot) * r, s = Mth.sin(rot) * r;
            buf.vertex(mat, -c - s, 0, -s + c).uv(0, 0).color(248, 212, 118, a).endVertex();
            buf.vertex(mat, c - s, 0, s + c).uv(1, 0).color(248, 212, 118, a).endVertex();
            buf.vertex(mat, c + s, 0, s - c).uv(1, 1).color(192, 118, 255, a).endVertex();
            buf.vertex(mat, -c + s, 0, -s - c).uv(0, 1).color(192, 118, 255, a).endVertex();
        } finally {
            if (buf.building()) tess.end();
            pose.popPose();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    @Override
    public void renderCube(PoseStack poseStack, software.bernie.geckolib.cache.object.GeoCube cube,
                           VertexConsumer buffer, int packedLight, int packedOverlay,
                           float red, float green, float blue, float alpha) {
        com.ember.duality.client.v4.V4FastCubeRenderer.renderCube(
                poseStack, cube, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
