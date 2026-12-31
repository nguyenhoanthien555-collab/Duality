package com.ember.duality.staffscythe.client;

import com.ember.duality.client.v4.V4FastCubeRenderer;
import com.ember.duality.client.v4.V4SelectiveGlowLayer;
import com.ember.duality.staffscythe.EquinoxStaffScytheItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * High-performance renderer for the 6,198-triangle Equinox Staff–Scythe: uses per-quad selective
 * emissive glow (cuts held-item double pass dramatically) and zero-allocation fast triangle transforms.
 */
public class EquinoxStaffScytheRenderer extends GeoItemRenderer<EquinoxStaffScytheItem> {
    private final V4SelectiveGlowLayer<EquinoxStaffScytheItem> glowLayer;

    public EquinoxStaffScytheRenderer() {
        super(new EquinoxStaffScytheGeoModel());
        this.glowLayer = new V4SelectiveGlowLayer<>(this, 24.0);
        addRenderLayer(this.glowLayer);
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
