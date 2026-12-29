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
 * Renderer for {@link StormCell}: a muted translucent storm-cloud puff with a subtle dark shadow
 * cap, swirling wind ribbons, snappy micro-lightning forks, and a faint honest ground telegraph
 * marking {@link StormCell#ZAP_RADIUS}.
 */
public class StormCellRenderer extends EntityRenderer<StormCell> {

    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/item/lightning_rod.png");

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

        PoseStack.Pose pose = poseStack.last();
        float time = entity.tickCount + partialTicks;
        float fadeIn = Mth.clamp(time / 6.0f, 0.0f, 1.0f);
        float fadeOut = Mth.clamp(entity.getRemainingTicks() / 18.0f, 0.0f, 1.0f);
        float fade = fadeIn * fadeOut;
        float breathe = 0.5f + 0.5f * Mth.sin(time * 0.16f);

        double coreRadius = StormCell.ZAP_RADIUS * 0.24;

        // Pass 1: subtle muted storm-cloud shadow cap.
        VertexConsumer dark = buffer.getBuffer(ReactionRenderTypes.REACTION_DARK_CORE);
        ReactionShapes.sphereShellSingle(pose, dark, 1.25, coreRadius * 0.92, 5, 10,
                0.08f, 0.12f, 0.22f, 0.48f * fade);

        // Pass 2: soft cloud shell, wind ribbons, micro-lightning forks, and faint ground reach rim.
        VertexConsumer glow = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        ReactionShapes.sphereShellSingle(pose, glow, 1.18, coreRadius * (0.98 + 0.06 * breathe), 6, 10,
                0.42f, 0.68f, 0.96f, (0.20f + 0.06f * breathe) * fade);

        // Twin slanted swirling wind ribbons orbiting inside the vortex.
        for (int i = 0; i < 2; i++) {
            double start = time * 0.24 + Math.PI * i;
            ReactionShapes.curvedRibbon(pose, glow, 0.60 + i * 0.34, coreRadius * (0.95 + 0.14 * i),
                    0.13, start, Math.PI * 0.85, i == 0 ? 0.24 : -0.22, 12,
                    0.50f, 0.80f, 1.00f, (0.32f + 0.08f * breathe) * fade);
        }

        // Occasional snappy micro-lightning fork inside the cell column.
        int phaseSlot = (int) (time * 0.65);
        boolean forkActive = ((entity.getId() + phaseSlot) % 3) != 0;
        if (forkActive) {
            ReactionShapes.lightningBolt(pose, glow,
                    0.0, 1.15, 0.0,
                    Mth.sin(phaseSlot * 2.1f) * 0.34, 0.12, Mth.cos(phaseSlot * 1.7f) * 0.34,
                    0.048, 4, 0.12, entity.getId() * 17 + phaseSlot * 43,
                    0.75f, 0.92f, 1.00f, 0.48f * fade);
        }

        // Faint honest ground telegraph at ZAP_RADIUS.
        ReactionShapes.softHaloRing(pose, glow, 0.05,
                StormCell.ZAP_RADIUS - 0.18, StormCell.ZAP_RADIUS + 0.06, 26,
                0.42f, 0.72f, 1.00f, (0.14f + 0.06f * breathe) * fade);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull StormCell entity) {
        return DEFAULT_TEXTURE;
    }
}
