package com.ember.duality.armor.client;

import com.ember.duality.Duality;
import com.ember.duality.alignment.DualityStateResolver;
import com.ember.duality.armor.DualityArmorSets;
import com.ember.duality.armor.DualityArmorTier;
import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Clean, subtle third-person-only Fresnel silhouette-edge rim shimmer for full Duality armor sets
 * starting from {@code REINFORCED_NETHERITE} upwards.
 *
 * <p><b>Zero floating objects, zero front-face glare, zero first-person overlay:</b>
 * <ul>
 *   <li>Strictly skipped in first-person camera mode.</li>
 *   <li>No floating halos, moons, discs, or detached ornaments.</li>
 *   <li>Uses view-dependent Fresnel weighting {@code (1 - |N dot V|)^3.8} so front/back faces
 *       have {@code alpha = 0.0} and only a whisper-thin rim outline hugs outside the armor.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DualityArmorVfxRenderer {

    private static final double MAX_DIST_SQR = 32.0D * 32.0D;

    private DualityArmorVfxRenderer() {}

    /** True for Reinforced Netherite and every Duality tier above it (Tiers 4..11). */
    public static boolean hasAura(DualityArmorTier tier) {
        return tier != null && (tier == DualityArmorTier.REINFORCED_NETHERITE || tier.isAnimated());
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = event.getEntity();
        if (mc.level == null || player == null || player.isSpectator() || player.isInvisible()) {
            return;
        }
        // Strict 1P clean guarantee: never render any armor rim aura in first-person view!
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (mc.player != null && player.distanceToSqr(mc.player) > MAX_DIST_SQR) {
            return;
        }

        DualityArmorTier tier = DualityArmorSets.fullSetTier(player);
        if (!hasAura(tier)) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        float time = player.tickCount + event.getPartialTick();
        boolean crouching = player.isCrouching();
        float bodyYawRad = (float) Math.toRadians(-Mth.lerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot));

        Vec3 camPos = mc.gameRenderer.getMainCamera().getPosition();
        double px = Mth.lerp(event.getPartialTick(), player.xo, player.getX());
        double pz = Mth.lerp(event.getPartialTick(), player.zo, player.getZ());
        double dx = camPos.x - px;
        double dz = camPos.z - pz;
        double horizLen = Math.hypot(dx, dz);
        float wVx = horizLen > 1.0E-4D ? (float) (dx / horizLen) : 0.0F;
        float wVz = horizLen > 1.0E-4D ? (float) (dz / horizLen) : 1.0F;
        float cosY = Mth.cos(-bodyYawRad);
        float sinY = Mth.sin(-bodyYawRad);
        float localVx = wVx * cosY - wVz * sinY;
        float localVz = wVx * sinY + wVz * cosY;

        poseStack.pushPose();
        try {
            poseStack.mulPose(Axis.YP.rotation(bodyYawRad));
            float breathe = 0.025F * Mth.sin(time * 0.09F);
            switch (tier) {
                case REINFORCED_NETHERITE -> renderSilhouetteRimAura(poseStack, buffer, time, crouching, localVx, localVz,
                        0.84F, 0.64F, 0.26F, 0.76F, 0.56F, 0.22F, 0.11F + breathe);
                case CELESTIAL -> renderSilhouetteRimAura(poseStack, buffer, time, crouching, localVx, localVz,
                        1.00F, 0.90F, 0.52F, 0.98F, 0.94F, 0.76F, 0.12F + breathe);
                case HEAVY_CELESTIAL -> renderSilhouetteRimAura(poseStack, buffer, time, crouching, localVx, localVz,
                        1.00F, 0.88F, 0.44F, 0.98F, 0.94F, 0.74F, 0.15F + breathe);
                case EQUILIBRIUM -> renderSilhouetteRimAura(poseStack, buffer, time, crouching, localVx, localVz,
                        0.96F, 0.78F, 0.32F, 0.62F, 0.40F, 0.96F, 0.15F + breathe);
                case HEAVY_EQUILIBRIUM -> renderSilhouetteRimAura(poseStack, buffer, time, crouching, localVx, localVz,
                        0.98F, 0.80F, 0.30F, 0.60F, 0.36F, 0.96F, 0.18F + breathe);
                case UNHOLY -> renderSilhouetteRimAura(poseStack, buffer, time, crouching, localVx, localVz,
                        0.88F, 0.14F, 0.28F, 0.68F, 0.10F, 0.22F, 0.13F + breathe);
                case HEAVY_UNHOLY -> renderSilhouetteRimAura(poseStack, buffer, time, crouching, localVx, localVz,
                        0.94F, 0.16F, 0.32F, 0.72F, 0.12F, 0.26F, 0.16F + breathe);
                case ECLIPSE -> {
                    DualityStateResolver.ResonantState state = DualityStateResolver.resolve(player);
                    float cr = state == DualityStateResolver.ResonantState.DARK ? 0.70F : 0.98F;
                    float cg = state == DualityStateResolver.ResonantState.DARK ? 0.56F : 0.88F;
                    float cb = state == DualityStateResolver.ResonantState.DARK ? 0.98F : 0.52F;
                    renderSilhouetteRimAura(poseStack, buffer, time, crouching, localVx, localVz,
                            cr, cg, cb, 0.46F, 0.44F, 0.68F, 0.16F + breathe);
                }
                default -> {}
            }
        } finally {
            poseStack.popPose();
        }
    }

    /** Whisper-thin Fresnel silhouette-edge-only rim glow hugging outside the armor contour. */
    private static void renderSilhouetteRimAura(PoseStack ps, MultiBufferSource buffer,
                                                float time, boolean crouching,
                                                float vx, float vz,
                                                float leftR, float leftG, float leftB,
                                                float rightR, float rightG, float rightB,
                                                float alpha) {
        VertexConsumer glow = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        Matrix4f m = ps.last().pose();

        float heightScale = crouching ? 0.84F : 1.0F;
        float[][] slices = {
                {0.05F, 0.33F, 0.23F, 0.50F},
                {0.42F, 0.35F, 0.24F, 0.80F},
                {0.82F, 0.39F, 0.26F, 0.95F},
                {1.24F, 0.46F, 0.28F, 1.00F},
                {1.52F, 0.34F, 0.27F, 0.88F},
                {1.85F, 0.31F, 0.29F, 0.68F},
                {1.94F, 0.18F, 0.18F, 0.18F},
        };

        int segs = 24;
        float drift = time * 0.03F;

        for (int s = 0; s < slices.length - 1; s++) {
            float y0 = slices[s][0] * heightScale;
            float y1 = slices[s + 1][0] * heightScale;
            float rx0 = slices[s][1];
            float rz0 = slices[s][2];
            float rx1 = slices[s + 1][1];
            float rz1 = slices[s + 1][2];
            float w0 = slices[s][3];
            float w1 = slices[s + 1][3];

            for (int i = 0; i < segs; i++) {
                double a0 = (2.0 * Math.PI * i) / segs;
                double a1 = (2.0 * Math.PI * (i + 1)) / segs;
                float c0 = (float) Math.cos(a0);
                float s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1);
                float s1 = (float) Math.sin(a1);

                float ndv0 = Math.abs(c0 * vx + s0 * vz);
                float ndv1 = Math.abs(c1 * vx + s1 * vz);
                float f0 = (float) Math.pow(Math.max(0.0F, 1.0F - ndv0), 3.8D);
                float f1 = (float) Math.pow(Math.max(0.0F, 1.0F - ndv1), 3.8D);
                if (f0 < 0.02F && f1 < 0.02F) {
                    continue;
                }

                float blend0 = 0.5F + 0.5F * c0;
                float blend1 = 0.5F + 0.5F * c1;
                float r0 = Mth.lerp(blend0, rightR, leftR);
                float g0 = Mth.lerp(blend0, rightG, leftG);
                float b0 = Mth.lerp(blend0, rightB, leftB);
                float r1 = Mth.lerp(blend1, rightR, leftR);
                float g1 = Mth.lerp(blend1, rightG, leftG);
                float b1 = Mth.lerp(blend1, rightB, leftB);

                float wave0 = 0.88F + 0.12F * Mth.sin(y0 * 4.0F - drift * 2.5F + (float) a0);
                float wave1 = 0.88F + 0.12F * Mth.sin(y1 * 4.0F - drift * 2.5F + (float) a1);
                float al0 = alpha * w0 * wave0 * f0;
                float al1 = alpha * w1 * wave1 * f1;

                emitQuadBothSides(m, glow,
                        c0 * rx0, y0, s0 * rz0, r0, g0, b0, al0,
                        c1 * rx0, y0, s1 * rz0, r1, g1, b1, al0,
                        c1 * rx1, y1, s1 * rz1, r1, g1, b1, al1,
                        c0 * rx1, y1, s0 * rz1, r0, g0, b0, al1);
            }
        }
    }

    private static void emitQuadBothSides(Matrix4f m, VertexConsumer vc,
                                          float x0, float y0, float z0, float r0, float g0, float b0, float a0,
                                          float x1, float y1, float z1, float r1, float g1, float b1, float a1,
                                          float x2, float y2, float z2, float r2, float g2, float b2, float a2,
                                          float x3, float y3, float z3, float r3, float g3, float b3, float a3) {
        vc.vertex(m, x0, y0, z0).color(r0, g0, b0, a0).endVertex();
        vc.vertex(m, x1, y1, z1).color(r1, g1, b1, a1).endVertex();
        vc.vertex(m, x2, y2, z2).color(r2, g2, b2, a2).endVertex();
        vc.vertex(m, x3, y3, z3).color(r3, g3, b3, a3).endVertex();

        vc.vertex(m, x3, y3, z3).color(r3, g3, b3, a3).endVertex();
        vc.vertex(m, x2, y2, z2).color(r2, g2, b2, a2).endVertex();
        vc.vertex(m, x1, y1, z1).color(r1, g1, b1, a1).endVertex();
        vc.vertex(m, x0, y0, z0).color(r0, g0, b0, a0).endVertex();
    }
}
