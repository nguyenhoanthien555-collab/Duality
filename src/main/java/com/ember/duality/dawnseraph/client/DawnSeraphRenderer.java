package com.ember.duality.dawnseraph.client;

import com.ember.duality.client.v4.V4SelectiveGlowLayer;
import com.ember.duality.dawnseraph.DawnSeraphEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * GeckoLib renderer for Dawn Seraph (Solariel) with per-quad selective emissive glow and
 * 36-block glow distance culling to cut CPU vertex overhead while preserving every highlight.
 */
public class DawnSeraphRenderer extends GeoEntityRenderer<DawnSeraphEntity> {
    private final V4SelectiveGlowLayer<DawnSeraphEntity> glowLayer;

    public DawnSeraphRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DawnSeraphGeoModel());
        this.glowLayer = new V4SelectiveGlowLayer<>(this, 36.0);
        addRenderLayer(this.glowLayer);
        this.shadowRadius = 1.2F;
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
