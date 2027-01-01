package com.ember.duality.wardendragon.client.mesh;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderType;

/**
 * The weighted G1 mesh's own entity-solid render type, in triangles mode.
 *
 * <p>WHY A SECOND RENDER TYPE EXISTS AT ALL. Vanilla's {@code RenderType.entitySolid} is quads
 * mode, and quads mode draws every quad as a triangle pair through the shared quad index pattern
 * {@code 0,1,2, 2,3,0}. A mesh whose geometry is already triangles therefore had to close every
 * triangle into a degenerate fourth vertex just to satisfy the format - one full vertex chain in
 * four, per frame, at every visible distance, rasterizing nothing. Triangles mode draws each
 * consecutive vertex triple as one triangle through the identity sequential index buffer, so the
 * same geometry costs three vertex chains where quads mode cost four.
 *
 * <p>THE APPEARANCE IS THE APPEARANCE VANILLA ALREADY PRODUCED. The composite state is entity
 * solid's own - entity solid shader, the atlas unblurred and unmipmapped, no transparency,
 * lightmap, overlay, back-face culling - and the degenerate triangle the quad format drew on top of
 * each real one covered zero pixels, so removing it changes nothing on screen: same winding, same
 * vertex data, one drawn triangle where there was one visible triangle.
 *
 * <p>WHY THIS EXTENDS {@link RenderType}. The ready-made state shards ({@code
 * RENDERTYPE_ENTITY_SOLID_SHADER}, {@code NO_TRANSPARENCY}, {@code LIGHTMAP}, {@code OVERLAY},
 * {@code CULL}) are {@code protected static} on {@code RenderStateShard} and unreachable otherwise.
 * Nothing here is ever instantiated; reusing vanilla's shards is what keeps this an extension of
 * the existing render pipeline rather than a parallel one - the same arrangement as
 * {@code SpellCircleRenderTypes}.
 */
public final class WeightedMeshRenderTypes extends RenderType {

    /**
     * Every weighted-mesh frame shares this type, so each bounded batch in
     * {@code WeightedMeshEntityRenderer} is one buffered draw. The buffer size is entity solid's
     * own 256; the renderer's batch cap keeps a batch's vertex count well under the short-index
     * limit exactly as before.
     */
    static final RenderType G1_ENTITY_SOLID_TRIANGLES = RenderType.create(
            "duality_g1_entity_solid_tris",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.TRIANGLES,
            256,
            true,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_ENTITY_SOLID_SHADER)
                    .setTextureState(new TextureStateShard(
                            WeightedMeshReloadListener.ATLAS, false, false))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setCullState(CULL)
                    .createCompositeState(true));

    /**
     * Fullbright additive emissive overlay for soul-teal sculk veins, crystals, and the chest core.
     * Writes color only with LEQUAL depth test so it layers seamlessly on top of the solid pass
     * without z-fighting, and uses {@code RENDERTYPE_EYES_SHADER} so Oculus/Complementary bloom it.
     */
    static final RenderType G1_ENTITY_GLOW_TRIANGLES = RenderType.create(
            "duality_g1_entity_glow_tris",
            DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.TRIANGLES,
            256,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(new TextureStateShard(
                            WeightedMeshReloadListener.GLOW_ATLAS, false, false))
                    .setTransparencyState(ADDITIVE_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(CULL)
                    .createCompositeState(false));

    private WeightedMeshRenderTypes() {
        super("duality_g1_entity_solid_shards", DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.TRIANGLES, 0, false, false, () -> {}, () -> {});
        throw new UnsupportedOperationException("Static shard holder; not instantiable");
    }
}
