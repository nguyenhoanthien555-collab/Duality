package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.reaction.entity.VaporCloud;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import javax.annotation.Nonnull;

/**
 * Renderer for {@link VaporCloud}: the coded steam bank - two nested translucent shells that
 * breathe slowly, drawn as additive geometry through {@link ReactionRenderTypes#REACTION_GLOW} -
 * depth-tested against the real world, so the bank no longer reads through blocks (the
 * 2026-09-15 owner report) - rather than particles so the cloud reads at every particle setting.
 *
 * <p>The 2026-09-15 motif split left the cloud as bare shells on purpose - its silhouette is a
 * soft billowing bank, distinct from the magma pool's filled disc and the frost patch's crust -
 * and shrank it with the global tone-down to a scaled echo of the scald radius; the old ground
 * ring is gone. The alphas are deliberately low: an additive shell at these strengths glows
 * rather than walls. The forced CLOUD accents in the cloud's client tick supply the billow on
 * top.
 */
public class VaporCloudRenderer extends EntityRenderer<VaporCloud> {

    /** Never sampled - there is no model to texture. Present only to satisfy the contract. */
    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/block/white_wool.png");

    public VaporCloudRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull VaporCloud entity,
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

        float breathe = Mth.sin(time * 0.10f);
        double outer = VaporCloud.CLOUD_RADIUS * VaporCloud.VISUAL_RADIUS_SCALE * (0.85 + 0.08 * breathe);

        // The bank: a wide outer shell and a denser inner one, breathing together - steam glows,
        // it does not wall.
        ReactionShapes.sphereShell(pose, consumer, 0.7, outer, 7, 12,
                0.90f, 0.97f, 1.00f, 0.06f + 0.03f * breathe);
        ReactionShapes.sphereShell(pose, consumer, 0.7, outer * 0.55, 5, 9,
                0.85f, 0.95f, 1.00f, 0.08f);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull VaporCloud entity) {
        return DEFAULT_TEXTURE;
    }
}
