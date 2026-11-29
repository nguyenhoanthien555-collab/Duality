package com.ember.duality.client.render.reaction;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * The single render type every reaction visual draws with: the catalog's instant flashes and all
 * six hazard renderers' geometry.
 *
 * <p><b>Why not {@link RenderType#lightning()}.</b> The reaction visuals were first built on the
 * lightning type, and the owner kept seeing them <em>through blocks</em> - a frost patch glowing
 * through a hill, the storm column visible through the terrain behind it. The cause is the
 * lightning type's output state: it flushes into the weather render target, whose depth buffer is
 * not the level's depth at the moment these batches draw, so every quad passes the depth test
 * against nothing. This type is the same vertex path - untextured, full-bright, additive
 * {@code POSITION_COLOR} quads - bound to the <em>main</em> render target with a real depth test,
 * the recipe {@code SpellCircleRenderTypes} already proved in this mod: reaction geometry now
 * occludes behind terrain in every graphics mode.
 *
 * <p>Additive, depth-tested but not depth-writing, and culled exactly like the lightning type was:
 * {@code ReactionShapes} emits every quad with both windings, so culling costs nothing and keeps
 * the brightness of a quad at one pass rather than doubling it. Extends {@link RenderType} for one
 * reason: the ready-made state shards ({@code ADDITIVE_TRANSPARENCY}, {@code CULL}, and friends)
 * are {@code protected static} on {@code RenderStateShard} and unreachable otherwise - the same
 * reason {@code SpellCircleRenderTypes} extends it. Nothing here is ever instantiated.
 */
@OnlyIn(Dist.CLIENT)
public final class ReactionRenderTypes extends RenderType {

    /**
     * Vertex budget for one buffered batch, in bytes. A frame's worth of reaction geometry is on
     * the order of a few thousand vertices; the buffer grows if it must, so this only sets the
     * starting size.
     */
    private static final int BUFFER_SIZE = 262_144;

    /** Every reaction visual in a frame shares this type, so the whole frame's geometry is one draw call. */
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
                    .setTransparencyState(ADDITIVE_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    private ReactionRenderTypes() {
        super("duality_reaction_glow_shards", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        throw new UnsupportedOperationException("Static shard holder; not instantiable");
    }
}
