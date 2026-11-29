package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.reaction.entity.MagmaPuddle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import javax.annotation.Nonnull;

/**
 * Renderer for {@link MagmaPuddle}: a coded magma pool, drawn as additive geometry through
 * {@link ReactionRenderTypes#REACTION_GLOW} - depth-tested against the real world, so it no longer
 * reads through blocks - rather than particles, so it renders at every particle setting.
 *
 * <p>Two layers, each reading at a glance: the molten pool itself and a hotter heart where the
 * reaction landed. The 2026-09-15 owner order shrank the pool to a visual echo of the hazard's
 * radius ("cho cái vũng magma nhỏ lại tí" plus the global tone-down) and dropped the rim ring -
 * the filled pool with its bright heart is this hazard's own motif now, where the frost patch is
 * a crust ring and the vapor cloud is bare shells. The pool breathes on a sine and dims through
 * its final second as it cools. The particle palette in the puddle's client tick survives as
 * forced accents on top of this geometry.
 */
public class MagmaPuddleRenderer extends EntityRenderer<MagmaPuddle> {

    /** Never sampled - there is no model to texture. Present only to satisfy the contract. */
    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/block/magma.png");

    public MagmaPuddleRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull MagmaPuddle entity,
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

        // Breathing heat, dimming through the final second as the pool cools to its last pulse.
        float fade = Mth.clamp(entity.getRemainingTicks() / 25.0f, 0.0f, 1.0f);
        float breathe = 0.55f + 0.18f * Mth.sin(time * 0.18f);

        // The pool itself, a scaled echo of the hazard's own radius.
        double pool = MagmaPuddle.PUDDLE_RADIUS * MagmaPuddle.VISUAL_RADIUS_SCALE;
        ReactionShapes.disc(pose, consumer, 0.04, pool, 22,
                1.00f, 0.30f, 0.05f, (0.16f * breathe + 0.08f) * fade);
        // The hotter heart where the reaction landed.
        ReactionShapes.disc(pose, consumer, 0.06, pool * 0.38, 14,
                1.00f, 0.62f, 0.16f, (0.14f + 0.16f * breathe) * fade);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull MagmaPuddle entity) {
        return DEFAULT_TEXTURE;
    }
}
