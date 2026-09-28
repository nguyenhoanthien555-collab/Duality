package com.ember.duality.saber.client;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/**
 * The saber's one custom render type — the BLACK tier's trail body.
 *
 * <p>Extending {@link RenderStateShard} is the access key, not an inheritance statement: the
 * shard constants a {@link RenderType} composite needs (the translucent blend, the no-cull, the
 * no-lightmap, the position-color shader) are protected members of {@code RenderStateShard}, and
 * a subclass body is the only place outside vanilla's own {@code RenderType} that may name them.
 * Every mod that builds a composite render type does this; the alternative — shipping hand-built
 * shard instances — duplicates state objects the game already owns.
 *
 * <p>Why the BLACK trail needs its own type at all: the GREEN trail renders through
 * {@link RenderType#lightning()}, the house language for energy — but that type blends additively
 * ({@code SRC_ALPHA, ONE}), and additive black is invisible by arithmetic: it adds nothing. The
 * black tier's body must <em>darken</em> what is behind it, which takes standard alpha blending,
 * so it gets exactly one type: translucent, untextured, full-bright, culled on nothing. One
 * ribbon builder in the trail renderer feeds both materials.
 */
/* package-private: an implementation detail of SaberTrailRenderer, not part of any API */
final class SaberRenderTypes extends RenderStateShard {

    private SaberRenderTypes() {
        // No instances: this class exists to hold the one static type.
        super("duality_saber_render_types", () -> {}, () -> {});
    }

    static final RenderType SABER_TRAIL = RenderType.create(
            "duality:saber_trail",
            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
            com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
            1024,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .createCompositeState(false));
}
