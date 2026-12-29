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
 * Renderer for {@link MagmaPuddle}: a dark basalt crust rimmed over a softly breathing amber
 * fissure core that genuinely cools and fades as {@link MagmaPuddle#getRemainingTicks()} runs out.
 */
public class MagmaPuddleRenderer extends EntityRenderer<MagmaPuddle> {

    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/block/magma.png");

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

        PoseStack.Pose pose = poseStack.last();
        float time = entity.tickCount + partialTicks;

        float fadeIn = Mth.clamp(time / 5.0f, 0.0f, 1.0f);
        float coolFade = Mth.clamp(entity.getRemainingTicks() / 25.0f, 0.0f, 1.0f);
        float fade = fadeIn * coolFade;
        float breathe = 0.55f + 0.20f * Mth.sin(time * 0.16f);

        double pool = MagmaPuddle.PUDDLE_RADIUS * MagmaPuddle.VISUAL_RADIUS_SCALE;

        // Pass 1: dark basalt crust underneath the molten core.
        VertexConsumer dark = buffer.getBuffer(ReactionRenderTypes.REACTION_DARK_CORE);
        ReactionShapes.softHaloDisc(pose, dark, 0.03, pool * 1.08, 20,
                0.08f, 0.05f, 0.05f, 0.78f * fade);
        ReactionShapes.softHaloRing(pose, dark, 0.035, pool * 0.72, pool * 1.12, 20,
                0.05f, 0.03f, 0.03f, 0.62f * fade);

        // Pass 2: cooling amber-orange molten core and crisp fissures.
        VertexConsumer glow = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        ReactionShapes.softHaloDisc(pose, glow, 0.045, pool * 0.88, 18,
                0.98f, 0.30f * (0.5f + 0.5f * coolFade), 0.04f, (0.34f + 0.10f * breathe) * fade);
        ReactionShapes.softHaloDisc(pose, glow, 0.055, pool * 0.40, 14,
                1.00f, 0.62f, 0.16f, (0.30f + 0.14f * breathe) * fade);

        int seed = entity.getId() * 97;
        for (int i = 0; i < 3; i++) {
            double a = Math.PI * 2 * i / 3.0 + 0.4;
            ReactionShapes.jaggedArc(pose, glow,
                    Math.cos(a) * pool * 0.10, 0.06, Math.sin(a) * pool * 0.10,
                    Math.cos(a) * pool * 0.82, 0.05, Math.sin(a) * pool * 0.82,
                    0.055, 3, 0.10, seed + i * 19,
                    1.00f, 0.54f, 0.10f, (0.32f + 0.12f * breathe) * fade);
        }
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull MagmaPuddle entity) {
        return DEFAULT_TEXTURE;
    }
}
