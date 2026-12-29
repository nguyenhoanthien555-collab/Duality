package com.ember.duality.element.reaction.entity.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.reaction.entity.SporeBattery;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import javax.annotation.Nonnull;

/**
 * Renderer for {@link SporeBattery}: a small jittering faceted chartreuse crystal core with
 * crisp snapping micro-bolts. Strictly honors the owner's mandate: no outer ground ring.
 */
public class SporeBatteryRenderer extends EntityRenderer<SporeBattery> {

    private static final ResourceLocation DEFAULT_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/block/moss_block.png");

    private static final float SEED_MIN = 0.075f;
    private static final float SEED_MAX = 0.155f;
    /** Raised above typical mob torsos so the core stays visible instead of clipping inside chests. */
    private static final double ORBIT_HEIGHT = 0.95;
    private static final double ORBIT_RADIUS = 0.28;

    public SporeBatteryRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull SporeBattery entity,
            float yaw,
            float partialTicks,
            @Nonnull PoseStack poseStack,
            @Nonnull MultiBufferSource buffer,
            int packedLight
    ) {
        super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);

        VertexConsumer consumer = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        Quaternionf camRot = this.entityRenderDispatcher.cameraOrientation();
        float time = entity.tickCount + partialTicks;

        int remaining = entity.getRemainingTicks();
        float charge = 1.0f - Mth.clamp((float) remaining / SporeBattery.LIFETIME_TICKS, 0.0f, 1.0f);
        boolean priming = remaining <= SporeBattery.PRIME_TICKS;
        float primeT = priming
                ? 1.0f - Mth.clamp((float) remaining / SporeBattery.PRIME_TICKS, 0.0f, 1.0f)
                : 0.0f;

        float jitter = priming
                ? Mth.sin(time * 1.4f) * 0.022f
                : Mth.sin(time * 0.6f) * 0.010f;
        float radius = (priming
                ? SEED_MAX + 0.03f * primeT
                : SEED_MIN + (SEED_MAX - SEED_MIN) * charge) + jitter;
        float alpha = priming
                ? 0.36f + 0.12f * primeT
                : 0.24f + 0.14f * charge;

        // Gentle raised orbit (opposite phase to BloomCore) keeps the battery outside mob chests.
        double orbitAngle = -time * 0.09 + entity.getId() * 1.7;
        double ox = Math.cos(orbitAngle) * ORBIT_RADIUS;
        double oz = Math.sin(orbitAngle) * ORBIT_RADIUS;
        double oy = ORBIT_HEIGHT + 0.07 * Mth.sin(time * 0.18f);

        poseStack.pushPose();
        poseStack.translate(ox, oy, oz);
        PoseStack.Pose pose = poseStack.last();

        // Faceted chartreuse crystal body.
        ReactionShapes.bipyramid(pose, consumer, 0.0, 0.0, 0.0,
                radius * 0.72, radius * 1.15, 4, time * 0.18,
                0.88f, 1.00f, 0.38f, alpha);

        // Two brief snapping micro-bolts crackling around the crystal.
        int boltSeed = entity.getId() * 31 + (int) time * 13;
        int boltCount = priming ? 3 : 2;
        double arcReach = radius * 1.65 + (priming ? 0.10 : 0.04);
        for (int i = 0; i < boltCount; i++) {
            double a = time * 0.35 + Math.PI * 2 * i / boltCount;
            ReactionShapes.lightningBolt(pose, consumer,
                    0.0, 0.0, 0.0,
                    Math.cos(a) * arcReach, Math.sin(a * 1.3) * arcReach * 0.65, Math.sin(a) * arcReach,
                    0.028, 3, 0.055, boltSeed + i * 29,
                    0.95f, 1.00f, 0.52f, priming ? 0.40f : 0.28f);
        }

        // Camera-facing subtle electric buzz core.
        float flicker = 0.5f + 0.5f * Mth.sin(time * 2.3f);
        ReactionShapes.billboard(pose, consumer, camRot, 0.0, 0.055f + 0.028f * flicker,
                1.00f, 1.00f, 0.65f, (priming ? 0.34f : 0.22f) * (0.45f + 0.55f * flicker));
        poseStack.popPose();
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull SporeBattery entity) {
        return DEFAULT_TEXTURE;
    }
}
