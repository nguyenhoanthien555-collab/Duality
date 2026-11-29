package com.ember.duality.client.spellcircle;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * The single render type spell circles are drawn with.
 *
 * <p>Additive, untextured, depth-tested but not depth-writing, and unculled. Additive blending is what
 * makes the layers read as light rather than as paint: overlapping strokes brighten instead of
 * occluding, and because addition commutes the draw order does not matter — so the type is created with
 * {@code sortOnUpload = false} and the geometry needs no depth sort. Not writing depth keeps a circle
 * from carving a hole in anything drawn after it, and no culling means a ground circle is legible from
 * below and an upright one from behind.
 *
 * <p>Extends {@link RenderType} for one reason: the ready-made state shards
 * ({@code ADDITIVE_TRANSPARENCY}, {@code POSITION_COLOR_SHADER}, and friends) are {@code protected
 * static} on {@code RenderStateShard} and unreachable otherwise. Nothing here is ever instantiated;
 * reusing vanilla's shards is also what keeps this an extension of the existing render pipeline rather
 * than a parallel one.
 */
@OnlyIn(Dist.CLIENT)
public final class SpellCircleRenderTypes extends RenderType {

    /**
     * Vertex budget for one buffered batch, in bytes. A dense circle is on the order of a few thousand
     * vertices across all five layers; the buffer grows if it must, so this only sets the starting size.
     */
    private static final int BUFFER_SIZE = 262_144;

    /** Every circle in a frame shares this type, so the whole frame's geometry is one draw call. */
    public static final RenderType SPELL_CIRCLE = RenderType.create(
            "duality_spell_circle",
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
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    private SpellCircleRenderTypes() {
        super("duality_spell_circle_shards", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        throw new UnsupportedOperationException("Static shard holder; not instantiable");
    }
}
