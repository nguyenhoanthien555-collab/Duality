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
 * Renderer for {@link VaporCloud}: three silky low-alpha layered mist shells that breathe and
 * dissipate softly — never a solid white sphere.
 */
public class VaporCloudRenderer extends EntityRenderer<VaporCloud> {

    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/block/white_wool.png");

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

        float fadeIn = Mth.clamp(time / 8.0f, 0.0f, 1.0f);
        float fadeOut = Mth.clamp(entity.getRemainingTicks() / 22.0f, 0.0f, 1.0f);
        float fade = fadeIn * fadeOut;

        float breathe = Mth.sin(time * 0.10f);
        double outer = VaporCloud.CLOUD_RADIUS * VaporCloud.VISUAL_RADIUS_SCALE * (0.86 + 0.06 * breathe);

        // Soft layered translucent mist puffs (0.16..0.20 alpha — readable in daylight, never solid white).
        ReactionShapes.sphereShellSingle(pose, consumer, 0.75, outer, 7, 12,
                0.86f, 0.96f, 1.00f, (0.16f + 0.04f * breathe) * fade);
        ReactionShapes.sphereShellSingle(pose, consumer, 0.95, outer * 0.62, 6, 10,
                0.90f, 0.98f, 1.00f, (0.18f - 0.03f * breathe) * fade);
        ReactionShapes.sphereShellSingle(pose, consumer, 0.50, outer * 0.46, 5, 8,
                0.82f, 0.94f, 0.98f, 0.14f * fade);
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull VaporCloud entity) {
        return DEFAULT_TEXTURE;
    }
}
