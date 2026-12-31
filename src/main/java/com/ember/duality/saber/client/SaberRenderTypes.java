package com.ember.duality.saber.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Custom render types for the Zero Sabers' dual-layer energy blades and on-hit slash VFX.
 *
 * <p>Uses {@code POSITION_COLOR_TEX_SHADER} and {@code POSITION_COLOR_SHADER} exclusively so no
 * lightmap ({@code Sampler2}) or overlay ({@code Sampler1}) uniform is ever touched or warned about,
 * while preserving 100% of true blade RGB (white-hot emerald core for Z Saber; pitch-black
 * obsidian core with electric white-violet edge for ZX Saber) and providing true alpha-weighted
 * additive blending ({@code SRC_ALPHA, ONE}).
 */
@OnlyIn(Dist.CLIENT)
public final class SaberRenderTypes extends RenderType {

    private static final TransparencyStateShard SABER_ADDITIVE_ALPHA = new TransparencyStateShard(
            "duality_saber_additive_alpha",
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

    static final RenderType BLADE_CORE_Z = createBladeCore(
            "duality_saber_blade_core_z", SecretSaberItemModel.BLADE_GREEN);
    static final RenderType BLADE_CORE_ZX = createBladeCore(
            "duality_saber_blade_core_zx", SecretSaberItemModel.BLADE_BLACK);

    static final RenderType BLADE_AURA_Z = createBladeAura(
            "duality_saber_blade_aura_z", SecretSaberItemModel.AURA_GREEN);
    static final RenderType BLADE_AURA_ZX = createBladeAura(
            "duality_saber_blade_aura_zx", SecretSaberItemModel.AURA_BLACK);

    static final RenderType VFX_SOLID = RenderType.create(
            "duality_saber_vfx_solid",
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

    static final RenderType VFX_CORE = RenderType.create(
            "duality_saber_vfx_core",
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
            "duality_saber_vfx_additive",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            131_072,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setTransparencyState(SABER_ADDITIVE_ALPHA)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    private static RenderType createBladeCore(String name, ResourceLocation texture) {
        return RenderType.create(
                name,
                DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS,
                65_536,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_TEX_SHADER)
                        .setTextureState(new TextureStateShard(texture, false, false))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(CULL)
                        .setLightmapState(NO_LIGHTMAP)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(false));
    }

    private static RenderType createBladeAura(String name, ResourceLocation texture) {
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
                        .setTransparencyState(SABER_ADDITIVE_ALPHA)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .setLightmapState(NO_LIGHTMAP)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
    }

    private SaberRenderTypes() {
        super("duality_saber_shards", DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        throw new UnsupportedOperationException("Static shard holder; not instantiable");
    }
}
