package com.ember.duality.wardendragon.client;

import com.ember.duality.wardendragon.WardenDragonEntity;
import com.ember.duality.wardendragon.client.mesh.WardenDragonPerformanceRecorder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Deliberate 4,998-cube benchmark renderer; never an automatic fallback. */
public final class WardenDragonRollbackRenderer
        extends GeoEntityRenderer<WardenDragonEntity> {
    public WardenDragonRollbackRenderer(EntityRendererProvider.Context context) {
        super(context, new WardenDragonRollbackModel());
        withScale(WardenDragonEntity.RENDER_SCALE, WardenDragonEntity.RENDER_SCALE);
    }

    @Override
    public void render(WardenDragonEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        WardenDragonVfxRenderer.render(entity, partialTicks, poseStack, buffer);
    }

    @Override
    protected void applyRotations(WardenDragonEntity animatable, PoseStack poseStack,
                                  float ageInTicks, float rotationYaw, float partialTick) {
        super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
    }

    @Override
    protected float getDeathMaxRotation(WardenDragonEntity animatable) {
        return 0.0F;
    }

    @Override
    public void actuallyRender(PoseStack poseStack,
            WardenDragonEntity animatable, BakedGeoModel model,
            RenderType renderType, MultiBufferSource bufferSource,
            VertexConsumer buffer, boolean isReRender, float partialTick,
            int packedLight, int packedOverlay, float red, float green,
            float blue, float alpha) {
        WardenDragonPerformanceRecorder recorder =
                WardenDragonPerformanceRecorder.INSTANCE;
        if (!recorder.enabled() || isReRender) {
            super.actuallyRender(poseStack, animatable, model, renderType,
                    bufferSource, buffer, isReRender, partialTick, packedLight,
                    packedOverlay, red, green, blue, alpha);
            return;
        }
        long start = System.nanoTime();
        super.actuallyRender(poseStack, animatable, model, renderType,
                bufferSource, buffer, false, partialTick, packedLight,
                packedOverlay, red, green, blue, alpha);
        recorder.recordRollback(animatable, System.nanoTime() - start);
    }
}
