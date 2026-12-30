package com.ember.duality.trident.client;

import com.ember.duality.Duality;
import com.ember.duality.trident.TridentAspect;
import com.ember.duality.trident.TridentStrikeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * The ONE renderer behind all nine thrown Primordial Tridents. Renders the redesigned sculpted
 * silhouette, bespoke elemental material atlas, and a live additive emissive glow pass tracking
 * every animated bone ({@code DETACH}, {@code IMPACT}, {@code RETURN}) along rigid tip-forward
 * vanilla flight.
 */
public final class TridentStrikeRenderer
        extends GeoEntityRenderer<TridentStrikeEntity> {

    private static final ResourceLocation NEUTRAL = ResourceLocation.fromNamespaceAndPath(
            Duality.MOD_ID, "textures/entity/primordial_trident.png");

    public TridentStrikeRenderer(EntityRendererProvider.Context context) {
        super(context, new TridentStrikeModel());
        this.shadowRadius = 0.35f;
    }

    @Override
    public ResourceLocation getTextureLocation(TridentStrikeEntity entity) {
        TridentAspect aspect = entity.getAspect();
        if (aspect != null && aspect.implemented()) {
            return ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID,
                    "textures/entity/primordial_trident_" + aspect.id().getPath() + ".png");
        }
        return NEUTRAL;
    }

    @Override
    public void actuallyRender(PoseStack poseStack, TridentStrikeEntity animatable, BakedGeoModel model,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
        if (isReRender) {
            return;
        }
        if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
            immediate.endBatch(renderType);
        }
        float time = TridentRenderTypes.animationTime(partialTick);
        float pulse = animatable.getState() == TridentStrikeEntity.State.RETURNING
                ? 0.30F + 0.08F * Mth.sin(time * 0.65F)
                : 0.24F + 0.08F * Mth.sin(time * 0.40F);
        TridentRenderTypes.emitModelGlow(poseStack, model, bufferSource,
                animatable.getAspect(), 1.0F, 1.0F, 1.0F, Mth.clamp(pulse, 0.0F, 0.42F));
    }

    @Override
    protected void applyRotations(TridentStrikeEntity animatable, PoseStack poseStack,
                                  float ageInTicks, float rotationYaw, float partialTick) {
        float yaw = Mth.lerp(partialTick, animatable.yRotO, animatable.getYRot());
        float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
        // primordial_trident.geo.json aligns shaft->tips along +Y, while AbstractArrow velocity is
        // (sin(yaw)*cos(pitch), sin(pitch), cos(yaw)*cos(pitch)). YP(yaw) * XP(90 - pitch) maps
        // +Y onto velocity with dot = +1.000 across the full sphere and horizontal prong spread.
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F - pitch));
    }
}
