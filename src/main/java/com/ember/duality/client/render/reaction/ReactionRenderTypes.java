package com.ember.duality.client.render.reaction;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Shared render types for all coded-geometry elemental, reaction, hazard, aura, and projectile VFX.
 *
 * <p>Uses true alpha-weighted additive blending ({@code SRC_ALPHA, ONE} for RGB; {@code ONE,
 * ONE_MINUS_SRC_ALPHA} for framebuffer alpha) instead of {@code ADDITIVE_TRANSPARENCY}
 * ({@code ONE, ONE}), which ignores vertex alpha and blows overlapping shells out to blinding
 * white. Depth-tested against the main render target so geometry occludes behind terrain in every
 * graphics mode, unculled ({@code NO_CULL}) so single-winding quads remain solid from every angle
 * at half the vertex cost.
 *
 * <p>{@link #REACTION_DARK_CORE} provides true translucent darkening for obsidian/ink cores
 * (Darkness, Eclipse, Void Current, Umbral Maw, Ashen Blight, basalt crusts) so dark elements read
 * as crisp silhouettes rimmed with glow rather than washing out gray or white.
 */
@OnlyIn(Dist.CLIENT)
public final class ReactionRenderTypes extends RenderType {

    private static final int BUFFER_SIZE = 262_144;

    private static final TransparencyStateShard REACTION_ALPHA_ADD = new TransparencyStateShard(
            "duality_reaction_alpha_add",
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

    /** True alpha-weighted additive glow, depth-tested against terrain, unculled. */
    public static final RenderType REACTION_GLOW = RenderType.create(
            "duality_reaction_glow",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            BUFFER_SIZE,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setTransparencyState(REACTION_ALPHA_ADD)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    /** Translucent dark-core pass for void, shadow, eclipse, ash, and basalt silhouettes. */
    public static final RenderType REACTION_DARK_CORE = RenderType.create(
            "duality_reaction_dark_core",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            BUFFER_SIZE / 2,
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

    private ReactionRenderTypes() {
        super("duality_reaction_glow_shards", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        throw new UnsupportedOperationException("Static shard holder; not instantiable");
    }
}
