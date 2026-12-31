package com.ember.duality.trident.client;

import com.ember.duality.Duality;
import com.ember.duality.trident.TridentAspect;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.util.RenderUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * True alpha-weighted additive emissive RenderTypes ({@code SRC_ALPHA, ONE}, {@code NO_LIGHTMAP},
 * {@code NO_CULL}) for all Primordial Tridents. Uses {@code POSITION_COLOR_TEX_SHADER} exclusively
 * so zero {@code Sampler2} warnings ever appear while keeping runes, cores, and cutting tips bright
 * in both daylight and deep caves.
 */
@OnlyIn(Dist.CLIENT)
public final class TridentRenderTypes extends RenderType {

    private static final TransparencyStateShard TRIDENT_ADDITIVE_ALPHA = new TransparencyStateShard(
            "duality_trident_additive_alpha",
            () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(
                        GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            },
            () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    private static final Map<ResourceLocation, RenderType> GLOW_CACHE = new ConcurrentHashMap<>();

    private static final ResourceLocation NEUTRAL_GLOW = ResourceLocation.fromNamespaceAndPath(
            Duality.MOD_ID, "textures/entity/primordial_trident_glow.png");

    public static ResourceLocation glowTextureFor(TridentAspect aspect) {
        if (aspect != null && aspect.implemented()) {
            return ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID,
                    "textures/entity/primordial_trident_" + aspect.id().getPath() + "_glow.png");
        }
        return NEUTRAL_GLOW;
    }

    public static RenderType additiveGlow(ResourceLocation texture) {
        return GLOW_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                "duality_trident_glow_" + tex.getPath().replace('/', '_').replace('.', '_'),
                DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS,
                65_536,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_TEX_SHADER)
                        .setTextureState(new TextureStateShard(tex, true, false))
                        .setTransparencyState(TRIDENT_ADDITIVE_ALPHA)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(CULL)
                        .setLightmapState(NO_LIGHTMAP)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)));
    }

    public static void emitModelGlow(PoseStack poseStack, BakedGeoModel model, MultiBufferSource bufferSource,
                                     TridentAspect aspect, float r, float g, float b, float a) {
        if (model == null || a <= 0.01F) {
            return;
        }
        RenderType glowType = additiveGlow(glowTextureFor(aspect));
        VertexConsumer consumer = bufferSource.getBuffer(glowType);
        for (GeoBone top : model.topLevelBones()) {
            emitBoneTree(poseStack, top, consumer, r, g, b, a);
        }
        if (bufferSource instanceof MultiBufferSource.BufferSource immediate) {
            immediate.endBatch(glowType);
        }
    }

    private static void emitBoneTree(PoseStack poseStack, GeoBone bone, VertexConsumer consumer,
                                     float r, float g, float b, float a) {
        if (bone.isHidden()) {
            return;
        }
        poseStack.pushPose();
        RenderUtils.prepMatrixForBone(poseStack, bone);
        if (!bone.isHidingChildren()) {
            Matrix4f pose = poseStack.last().pose();
            for (GeoCube cube : bone.getCubes()) {
                GeoQuad[] quads = cube.quads();
                if (quads == null) {
                    continue;
                }
                for (GeoQuad quad : quads) {
                    if (quad == null) {
                        continue;
                    }
                    GeoVertex[] vertices = quad.vertices();
                    if (vertices == null || vertices.length != 4) {
                        continue;
                    }
                    for (int i = 0; i < 4; i++) {
                        GeoVertex v = vertices[i];
                        consumer.vertex(pose, v.position().x(), v.position().y(), v.position().z())
                                .color(r, g, b, a)
                                .uv(v.texU(), v.texV())
                                .endVertex();
                    }
                }
            }
            for (GeoBone child : bone.getChildBones()) {
                emitBoneTree(poseStack, child, consumer, r, g, b, a);
            }
        }
        poseStack.popPose();
    }

    public static float animationTime(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            return (mc.level.getGameTime() % 100_000L) + partialTick;
        }
        return (System.currentTimeMillis() % 100_000L) * 0.02F;
    }

    private TridentRenderTypes() {
        super("duality_trident_shards", DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        throw new UnsupportedOperationException("Static shard holder; not instantiable");
    }
}
