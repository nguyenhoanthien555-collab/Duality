package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.reaction.entity.StormCell;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import javax.annotation.Nonnull;

/**
 * Renderer for {@link StormCell}: the coded storm column - a slim translucent wall of pale
 * storm-blue with three arc bands rotating around it and a charged heart at its centre, all
 * drawn as additive geometry through {@link ReactionRenderTypes#REACTION_GLOW} - depth-tested
 * against the real world, so the column no longer reads through blocks when standing inside the
 * vortex (the 2026-09-15 owner report) - rather than particles so the hazard reads at every
 * particle setting.
 *
 * <p>The 2026-09-15 tone-down slimmed the column to a whisker of the old wall and shortened it,
 * because the storm is the one hazard whose zap reaches far past its visible body: the ground
 * ring keeps marking the zap's <em>true</em> radius - it is the only honest reach telegraph left
 * in the family, so it stays at {@link StormCell#ZAP_RADIUS} while everything else shrank.
 */
public class StormCellRenderer extends EntityRenderer<StormCell> {

    /** Never sampled - there is no model to texture. Present only to satisfy the contract. */
    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/item/lightning_rod.png");

    public StormCellRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull StormCell entity,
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

        float breathe = 0.55f + 0.20f * Mth.sin(time * 0.15f);
        double columnRadius = StormCell.ZAP_RADIUS * 0.28;

        // The storm wall: slim, short, translucent, breathing.
        ReactionShapes.cylinderWall(pose, consumer, 0.05, 1.25, columnRadius, 18,
                0.45f, 0.70f, 1.00f, 0.05f + 0.03f * breathe);

        // Three rotating arc bands, stacked up the column - the storm's restless motion.
        for (int i = 0; i < 3; i++) {
            double start = time * 0.6 + Math.PI * 2 * i / 3.0;
            ReactionShapes.arc(pose, consumer, 0.3 + i * 0.3, columnRadius, 0.14, start, Math.PI * 0.5, 7,
                    0.55f, 0.80f, 1.00f, 0.15f + 0.10f * breathe);
        }

        // The charged heart, riding up and down the column.
        ReactionShapes.sphereShell(pose, consumer, 0.45 + 0.04f * Mth.sin(time * 0.3f), 0.15, 5, 8,
                0.75f, 0.90f, 1.00f, 0.28f);

        // The telegraph: the zap's own true reach, marked flat on the ground - thin, dim,
        // honest, and the last radius ring in the family.
        ReactionShapes.ring(pose, consumer, 0.05, StormCell.ZAP_RADIUS - 0.10, StormCell.ZAP_RADIUS, 22,
                0.45f, 0.70f, 1.00f, 0.08f + 0.05f * breathe);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull StormCell entity) {
        return DEFAULT_TEXTURE;
    }
}
