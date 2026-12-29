package com.ember.duality.wardendragon.client;

import com.ember.duality.wardendragon.WardenDragonEntity;
import com.ember.duality.wardendragon.client.mesh.WeightedMeshEntityRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/**
 * Production renderer for the activated full G1 weighted mesh. Delegates all server-authoritative
 * telegraph overlays and coded-geometry 3D VFX to {@link WardenDragonVfxRenderer} so both this
 * renderer and {@link WardenDragonRollbackRenderer} stay visually identical.
 */
public final class WardenDragonRenderer
        extends WeightedMeshEntityRenderer<WardenDragonEntity> {

    public WardenDragonRenderer(EntityRendererProvider.Context context) {
        super(context, new WardenDragonModel(), true);
        withScale(WardenDragonEntity.RENDER_SCALE, WardenDragonEntity.RENDER_SCALE);
    }

    @Override
    public void render(WardenDragonEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        WardenDragonVfxRenderer.render(entity, partialTicks, poseStack, buffer);
    }

    /**
     * Faces the G1 mesh (+Z forward in model space) along the fight's facing yaw, matching the
     * hitbox and telegraph math. Runs inside {@code super.render}'s pushed pose frame.
     */
    @Override
    protected void applyRotations(WardenDragonEntity animatable, PoseStack poseStack,
                                  float ageInTicks, float rotationYaw, float partialTick) {
        super.applyRotations(animatable, poseStack, ageInTicks, rotationYaw, partialTick);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
    }

    /** Keeps the dragon upright during its authored heavy-hit death sequence (no 90-degree tip). */
    @Override
    protected float getDeathMaxRotation(WardenDragonEntity animatable) {
        return 0.0F;
    }
}
