package com.ember.duality.dawnseraph.client;

import com.ember.duality.dawnseraph.DawnSeraphEntity;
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
 * GeckoLib renderer for Dawn Seraph (Solariel) with selective emissive glow skipping
 * opaque marble/robe/wing-base bones during the glow pass to cut CPU vertex overhead
 * without losing a single visible emissive highlight.
 */
public class DawnSeraphRenderer extends GeoEntityRenderer<DawnSeraphEntity> {

    private static final Set<String> SKIP_GLOW_BONES = Set.of(
            "robe_front", "robe_back_l", "robe_back_r",
            "spine", "neck", "upper_arm_l", "upper_arm_r",
            "wing_l1_base", "wing_r1_base",
            "wing_l2_base", "wing_r2_base",
            "wing_l3_base", "wing_r3_base"
    );

    private boolean inGlowPass = false;

    public DawnSeraphRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DawnSeraphGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, DawnSeraphEntity animatable, BakedGeoModel bakedModel,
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
        this.shadowRadius = 1.2F;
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
