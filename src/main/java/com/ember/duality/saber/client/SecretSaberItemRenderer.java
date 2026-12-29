package com.ember.duality.saber.client;

import com.ember.duality.saber.SaberTier;
import com.ember.duality.saber.SecretSaberItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Dual-layer plasma renderer for the Zero Sabers (Z Saber &amp; ZX Saber).
 *
 * <p>Replaces GeckoLib's {@code AutoGlowingGeoLayer} (which overwrote 100% of glowmask RGB and
 * caused {@code Sampler2} shader warnings) with three explicit bone passes:
 * <ol>
 *   <li><b>HILT</b>: standard entity cutout lighting ({@code z_saber_hilt.png} /
 *       {@code zx_saber_hilt.png}), preserving normal shading, shadows, and enchant foil.</li>
 *   <li><b>BLADE_CORE</b>: fullbright unlit {@code POSITION_COLOR_TEX} pass preserving true core
 *       RGB 100% (white-hot emerald plasma for Z; abyssal obsidian-black core with electric
 *       white-violet edge for ZX).</li>
 *   <li><b>BLADE_AURA</b>: true additive ({@code SRC_ALPHA, ONE}, {@code NO_CULL}, no depth write)
 *       plasma sheath with a gentle breathing pulse alpha.</li>
 * </ol>
 */
public final class SecretSaberItemRenderer extends GeoItemRenderer<SecretSaberItem> {

    private static final String BONE_HILT = "HILT";
    private static final String BONE_BLADE_CORE = "BLADE_CORE";
    private static final String BONE_BLADE_AURA = "BLADE_AURA";

    private GeoBone cachedCoreBone;
    private GeoBone cachedAuraBone;
    private SaberTier activeTier = SaberTier.GREEN;

    public SecretSaberItemRenderer() {
        super(new SecretSaberItemModel());
    }

    @Override
    public ResourceLocation getTextureLocation(SecretSaberItem animatable) {
        ItemStack stack = getCurrentItemStack();
        if (stack == null || stack.isEmpty()) {
            return SecretSaberItemModel.HILT_GREEN;
        }
        return SaberTier.of(stack) == SaberTier.BLACK
                ? SecretSaberItemModel.HILT_BLACK
                : SecretSaberItemModel.HILT_GREEN;
    }

    @Override
    public RenderType getRenderType(SecretSaberItem animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public void actuallyRender(PoseStack poseStack, SecretSaberItem animatable, BakedGeoModel model,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        ItemStack stack = getCurrentItemStack();
        this.activeTier = (stack == null || stack.isEmpty()) ? SaberTier.GREEN : SaberTier.of(stack);
        this.cachedCoreBone = null;
        this.cachedAuraBone = null;

        // Pass 1: HILT through stock GeckoLib lit pipeline (BLADE_CORE/BLADE_AURA captured below).
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);

        if (isReRender || (this.cachedCoreBone == null && this.cachedAuraBone == null)) {
            return;
        }

        // Guarantee HILT writes depth/color before additive plasma sheath blends over it.
        if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
            immediate.endBatch(renderType);
        }

        Matrix4f pose = poseStack.last().pose();

        // Pass 2: BLADE_CORE — fullbright unlit true RGB (zero diffuse darkening, zero Sampler2).
        if (this.cachedCoreBone != null) {
            RenderType coreType = this.activeTier == SaberTier.BLACK
                    ? SaberRenderTypes.BLADE_CORE_ZX
                    : SaberRenderTypes.BLADE_CORE_Z;
            VertexConsumer coreConsumer = bufferSource.getBuffer(coreType);
            emitBoneRaw(pose, this.cachedCoreBone, coreConsumer, 1.0F, 1.0F, 1.0F, 1.0F);
            if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(coreType);
            }
        }

        // Pass 3: BLADE_AURA — true additive SRC_ALPHA, ONE plasma sheath with gentle breathing pulse.
        if (this.cachedAuraBone != null) {
            float time = animationTime(partialTick);
            float pulse = 0.80F + 0.14F * Mth.sin(time * 0.24F);
            RenderType auraType = this.activeTier == SaberTier.BLACK
                    ? SaberRenderTypes.BLADE_AURA_ZX
                    : SaberRenderTypes.BLADE_AURA_Z;
            VertexConsumer auraConsumer = bufferSource.getBuffer(auraType);
            emitBoneRaw(pose, this.cachedAuraBone, auraConsumer, 1.0F, 1.0F, 1.0F, pulse);
            if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
                immediate.endBatch(auraType);
            }
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, SecretSaberItem animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        String name = bone.getName();
        if (BONE_BLADE_CORE.equals(name)) {
            this.cachedCoreBone = bone;
            return;
        }
        if (BONE_BLADE_AURA.equals(name)) {
            this.cachedAuraBone = bone;
            return;
        }
        if (BONE_HILT.equals(name)) {
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
    }

    private static void emitBoneRaw(Matrix4f pose, GeoBone bone, VertexConsumer consumer,
                                    float r, float g, float b, float a) {
        for (GeoCube cube : bone.getCubes()) {
            GeoQuad[] quads = cube.quads();
            if (quads == null) continue;
            for (GeoQuad quad : quads) {
                if (quad == null) continue;
                GeoVertex[] vertices = quad.vertices();
                if (vertices == null || vertices.length != 4) continue;
                for (int i = 0; i < 4; i++) {
                    GeoVertex v = vertices[i];
                    consumer.vertex(pose, v.position().x(), v.position().y(), v.position().z())
                            .color(r, g, b, a)
                            .uv(v.texU(), v.texV())
                            .endVertex();
                }
            }
        }
    }

    private static float animationTime(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            return (mc.level.getGameTime() % 100_000L) + partialTick;
        }
        return (System.currentTimeMillis() % 100_000L) * 0.02F;
    }
}
