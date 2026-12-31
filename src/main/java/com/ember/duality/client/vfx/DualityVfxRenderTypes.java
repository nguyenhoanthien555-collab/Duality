package com.ember.duality.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Shared depth-tested, cloud-safe, non-bleeding volumetric light-streak render types for Duality v4.6+
 * (Equinox Staff-Scythe, Dawn Seraph, and custom mobs).
 *
 * <p>Uses explicit {@code LEQUAL_DEPTH_TEST}, {@code NO_LIGHTMAP}, and {@code NO_TEXTURE}
 * {@code POSITION_COLOR} geometry rendered during {@code AFTER_ENTITIES} (before translucent water
 * and clouds) so skills NEVER pierce walls, blocks, or clouds and render as razor-sharp light
 * streaks matching {@code EclipseSwordQiRenderer} instead of flat glowing PNG slabs.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class DualityVfxRenderTypes extends RenderType {

    private static final TransparencyStateShard ADDITIVE_ALPHA = new TransparencyStateShard(
            "duality_v46_additive_alpha",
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

    public static final RenderType DARK_STREAK = RenderType.create(
            "duality_v46_dark_streak",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            131_072,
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

    public static final RenderType SOLID_STREAK = RenderType.create(
            "duality_v46_solid_streak",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            131_072,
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

    public static final RenderType ADD_STREAK = RenderType.create(
            "duality_v46_add_streak",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            262_144,
            false,
            false,
            RenderType.CompositeState.builder()
                .setShaderState(POSITION_COLOR_SHADER)
                .setTextureState(NO_TEXTURE)
                .setTransparencyState(ADDITIVE_ALPHA)
                .setDepthTestState(LEQUAL_DEPTH_TEST)
                .setCullState(NO_CULL)
                .setLightmapState(NO_LIGHTMAP)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false));

    private DualityVfxRenderTypes() {
        super("duality_v46_vfx", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        throw new UnsupportedOperationException("Static shard holder");
    }
}
