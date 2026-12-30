package com.ember.duality.eclipse.client;

import com.ember.duality.eclipse.EclipseVisualState;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Custom render types for the Eclipse Blade's dual-layer solar/lunar/balanced blade, eclipsed
 * crown halo ring, and world-space burst VFX.
 *
 * <p>Uses {@code POSITION_COLOR_TEX_SHADER} and {@code POSITION_COLOR_SHADER} exclusively so zero
 * lightmap ({@code Sampler2}) or overlay ({@code Sampler1}) warnings are ever emitted, while keeping
 * true unlit blade RGB and true alpha-weighted additive blending ({@code SRC_ALPHA, ONE}).
 */
@OnlyIn(Dist.CLIENT)
public final class EclipseBladeRenderTypes extends RenderType {

    private static final TransparencyStateShard ECLIPSE_ADDITIVE_ALPHA = new TransparencyStateShard(
            "duality_eclipse_additive_alpha",
            () -> {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            },
            () -> {
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
            });

    private static final RenderType BLADE_CORE_SOLAR = createBladeCore(
            "duality_eclipse_core_solar", EclipseBladeItemModel.BLADE_SOLAR);
    private static final RenderType BLADE_CORE_LUNAR = createBladeCore(
            "duality_eclipse_core_lunar", EclipseBladeItemModel.BLADE_LUNAR);
    private static final RenderType BLADE_CORE_BALANCED = createBladeCore(
            "duality_eclipse_core_balanced", EclipseBladeItemModel.BLADE_BALANCED);

    private static final RenderType BLADE_AURA_SOLAR = createAdditiveTex(
            "duality_eclipse_aura_solar", EclipseBladeItemModel.AURA_SOLAR);
    private static final RenderType BLADE_AURA_LUNAR = createAdditiveTex(
            "duality_eclipse_aura_lunar", EclipseBladeItemModel.AURA_LUNAR);
    private static final RenderType BLADE_AURA_BALANCED = createAdditiveTex(
            "duality_eclipse_aura_balanced", EclipseBladeItemModel.AURA_BALANCED);

    private static final RenderType CROWN_SOLAR = createAdditiveTex(
            "duality_eclipse_crown_solar", EclipseBladeItemModel.CROWN_SOLAR);
    private static final RenderType CROWN_LUNAR = createAdditiveTex(
            "duality_eclipse_crown_lunar", EclipseBladeItemModel.CROWN_LUNAR);
    private static final RenderType CROWN_BALANCED = createAdditiveTex(
            "duality_eclipse_crown_balanced", EclipseBladeItemModel.CROWN_BALANCED);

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

    static RenderType coreFor(EclipseVisualState state) {
        return switch (state) {
            case SOLAR -> BLADE_CORE_SOLAR;
            case LUNAR -> BLADE_CORE_LUNAR;
            case BALANCED -> BLADE_CORE_BALANCED;
        };
    }

    static RenderType auraFor(EclipseVisualState state) {
        return switch (state) {
            case SOLAR -> BLADE_AURA_SOLAR;
            case LUNAR -> BLADE_AURA_LUNAR;
            case BALANCED -> BLADE_AURA_BALANCED;
        };
    }

    static RenderType crownFor(EclipseVisualState state) {
        return switch (state) {
            case SOLAR -> CROWN_SOLAR;
            case LUNAR -> CROWN_LUNAR;
            case BALANCED -> CROWN_BALANCED;
        };
    }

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

    private static RenderType createAdditiveTex(String name, ResourceLocation texture) {
        return RenderType.create(
                name,
                DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS,
                65_536,
                false,
                true,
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
