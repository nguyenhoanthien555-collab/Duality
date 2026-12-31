package com.ember.duality.entity.mob.client;

import com.ember.duality.client.v4.V4FastCubeRenderer;
import com.ember.duality.client.v4.V4SelectiveGlowLayer;
import com.ember.duality.entity.mob.ElementalWispEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class ElementalWispRenderer extends GeoEntityRenderer<ElementalWispEntity> {
    private final V4SelectiveGlowLayer<ElementalWispEntity> glowLayer;

    public ElementalWispRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ElementalWispGeoModel());
        this.glowLayer = new V4SelectiveGlowLayer<>(this, 20.0);
        addRenderLayer(this.glowLayer);
        this.shadowRadius = 0.25F;
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                  int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        if (this.glowLayer.renderFilteredIfActive(this, poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha)) {
            return;
        }
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    @Override
    public void renderCube(PoseStack poseStack, GeoCube cube, VertexConsumer buffer,
                           int packedLight, int packedOverlay,
                           float red, float green, float blue, float alpha) {
        V4FastCubeRenderer.renderCube(poseStack, cube, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
