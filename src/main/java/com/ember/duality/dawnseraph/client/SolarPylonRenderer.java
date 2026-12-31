package com.ember.duality.dawnseraph.client;

import com.ember.duality.client.v4.V4SelectiveGlowLayer;
import com.ember.duality.dawnseraph.SolarPylonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * GeckoLib renderer for Solar Pylon with per-quad selective emissive glow and 36-block
 * distance culling restricted strictly to the crystal core and gilded gyroscopic rings.
 */
public class SolarPylonRenderer extends GeoEntityRenderer<SolarPylonEntity> {
    private final V4SelectiveGlowLayer<SolarPylonEntity> glowLayer;

    public SolarPylonRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SolarPylonGeoModel());
        this.glowLayer = new V4SelectiveGlowLayer<>(this, 36.0);
        addRenderLayer(this.glowLayer);
        this.shadowRadius = 0.5F;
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
}
