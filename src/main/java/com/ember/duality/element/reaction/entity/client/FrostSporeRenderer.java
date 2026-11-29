package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.reaction.entity.FrostSpore;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import javax.annotation.Nonnull;

/**
 * Renderer for {@link FrostSpore}: the coded ice-flower patch - a pale mint crust ring with a
 * faint frozen floor inside it and a cold mist shell breathing above, drawn as additive geometry
 * through {@link ReactionRenderTypes#REACTION_GLOW} - depth-tested against the real world, so it
 * no longer reads through blocks - rather than particles so the patch reads at every particle
 * setting. The 2026-09-15 motif split gave the frost patch its own silhouette: a bright crust
 * with a mist, where the magma puddle is a filled hot pool - the two floor hazards no longer
 * read as recolours of one another - and the radii came down with the global tone-down to a
 * scaled echo of the seeding radius. The patch pulses on the one-per-second cadence, so the
 * chill's heartbeat is visible from a distance. The forced snowflake and spore accents in the
 * patch's client tick supply the flora on top.
 */
public class FrostSporeRenderer extends EntityRenderer<FrostSpore> {

    /** Never sampled - there is no model to texture. Present only to satisfy the contract. */
    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/block/powder_snow.png");

    public FrostSporeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull FrostSpore entity,
            float yaw,
            float partialTicks,
            @Nonnull PoseStack poseStack,
            @Nonnull MultiBufferSource buffer,
            int packedLight
    ) {
        super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);

        VertexConsumer consumer = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        PoseStack.Pose pose = poseStack.last();
        float time = entity.tickCount + partialTicks;

        // The pulse rides the patch's one-per-second cadence: one breath per chill.
        float cadence = 0.5f + 0.5f * Mth.sin(time * 0.12f);

        // The frozen floor: a faint wash inside the crust, a scaled echo of the seeding radius.
        double crust = FrostSpore.SPORE_RADIUS * FrostSpore.VISUAL_RADIUS_SCALE;
        ReactionShapes.disc(pose, consumer, 0.04, crust, 22,
                0.65f, 0.95f, 0.85f, 0.05f + 0.03f * cadence);
        // The crust itself: the patch's bright edge - a frozen ring, not a glowing plate.
        ReactionShapes.ring(pose, consumer, 0.05, crust - 0.16, crust, 22,
                0.75f, 1.00f, 0.92f, 0.10f + 0.10f * cadence);
        // The cold mist breathing above the patch, so it reads as flora that happens to be frozen.
        ReactionShapes.sphereShell(pose, consumer, 0.3, 0.5, 6, 12,
                0.70f, 0.95f, 0.90f, 0.05f + 0.03f * cadence);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull FrostSpore entity) {
        return DEFAULT_TEXTURE;
    }
}
