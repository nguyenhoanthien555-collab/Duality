package com.ember.duality.client.spellcircle;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * The single render type spell circles are drawn with.
 *
 * <p>Uses true alpha-weighted additive blending ({@code SRC_ALPHA, ONE} for RGB; {@code ONE,
 * ONE_MINUS_SRC_ALPHA} for alpha) rather than {@code ADDITIVE_TRANSPARENCY} ({@code ONE, ONE}),
 * which ignores vertex alpha and caused fade-ins, fade-outs, chord lattice subtlety, and Ritual
 * progressive layer reveals to snap straight to blinding white. Unculled and depth-tested without
 * depth writes so every layer reads crisply from above, below, and behind while occluding cleanly
 * against terrain.
 */
@OnlyIn(Dist.CLIENT)
public final class SpellCircleRenderTypes extends RenderType {

    private static final int BUFFER_SIZE = 524_288;

    private static final TransparencyStateShard SPELL_CIRCLE_ALPHA_ADD = new TransparencyStateShard(
            "duality_spell_circle_alpha_add",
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
                    .setTransparencyState(SPELL_CIRCLE_ALPHA_ADD)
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
