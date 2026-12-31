package com.ember.duality.dawnseraph.client;

import com.ember.duality.dawnseraph.SolarPylonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.Set;

/**
 * GeckoLib renderer for Solar Pylon with selective emissive glow restricted to the
 * crystal core and gilded gyroscopic rings (skipping opaque veined marble petals/caps).
 */
public class SolarPylonRenderer extends GeoEntityRenderer<SolarPylonEntity> {

    private static final Set<String> SKIP_GLOW_BONES = Set.of(
            "petal_0", "petal_1", "petal_2", "petal_3", "cap_top"
    );

    private boolean inGlowPass = false;

    public SolarPylonRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SolarPylonGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, SolarPylonEntity animatable, BakedGeoModel bakedModel,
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
        this.shadowRadius = 0.5F;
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
}
