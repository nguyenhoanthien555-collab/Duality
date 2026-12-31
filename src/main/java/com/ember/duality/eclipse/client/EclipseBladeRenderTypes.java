package com.ember.duality.eclipse.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Custom render types for Eclipse Blade v3.0 selective emissive glowmasks and world-space burst VFX.
 *
 * <p>Uses {@code POSITION_COLOR_TEX_SHADER} and {@code POSITION_COLOR_SHADER} exclusively so zero
 * lightmap ({@code Sampler2}) or overlay ({@code Sampler1}) warnings are ever emitted, while keeping
 * true alpha-weighted additive blending ({@code SRC_ALPHA, ONE}).
 */
@OnlyIn(Dist.CLIENT)
public final class EclipseBladeRenderTypes extends RenderType {

    private static final TransparencyStateShard ECLIPSE_ADDITIVE_ALPHA = new TransparencyStateShard(
            "duality_eclipse_additive_alpha",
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

    private static final RenderType EMISSIVE_BASE = createAdditiveTex(
            "duality_eclipse_v3_emis_base", EclipseBladeItemModel.EMIS_BASE);
    private static final RenderType EMISSIVE_SOLAR = createAdditiveTex(
            "duality_eclipse_v3_emis_solar", EclipseBladeItemModel.EMIS_SOLAR);
    private static final RenderType EMISSIVE_LUNAR = createAdditiveTex(
            "duality_eclipse_v3_emis_lunar", EclipseBladeItemModel.EMIS_LUNAR);
    private static final RenderType EMISSIVE_ABSOLUTE = createAdditiveTex(
            "duality_eclipse_v3_emis_absolute", EclipseBladeItemModel.EMIS_ABSOLUTE);

    static final RenderType VFX_SOLID_BLADE = RenderType.create(
            "duality_eclipse_vfx_solid_blade",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            65_536,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false));

    static final RenderType VFX_DARK_CORE = RenderType.create(
            "duality_eclipse_vfx_dark_core",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            65_536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    static final RenderType VFX_ADDITIVE = RenderType.create(
            "duality_eclipse_vfx_additive",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            131_072,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setTransparencyState(ECLIPSE_ADDITIVE_ALPHA)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    static RenderType emissiveFor(EclipseBladeItemModel.Form form) {
        return switch (form) {
            case SOLAR -> EMISSIVE_SOLAR;
            case LUNAR -> EMISSIVE_LUNAR;
            case ABSOLUTE -> EMISSIVE_ABSOLUTE;
            case BASE -> EMISSIVE_BASE;
        };
    }

    private static RenderType createAdditiveTex(String name, ResourceLocation texture) {
        return RenderType.create(
                name,
                DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS,
                65_536,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_TEX_SHADER)
                        .setTextureState(new TextureStateShard(texture, true, false))
                        .setTransparencyState(ECLIPSE_ADDITIVE_ALPHA)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .setLightmapState(NO_LIGHTMAP)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
    }

    private EclipseBladeRenderTypes() {
        super("duality_eclipse_shards", DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        throw new UnsupportedOperationException("Static shard holder; not instantiable");
    }
}
