package com.ember.duality.wardendragon.client;

import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.wardendragon.WardenDragonAttack;
import com.ember.duality.wardendragon.WardenDragonEntity;
import com.ember.duality.wardendragon.WardenDragonHitVolume;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Shared coded-geometry 3D VFX renderer for the Warden Dragon, invoked by both
 * {@link WardenDragonRenderer} and {@link WardenDragonRollbackRenderer}.
 *
 * <p>Uses a dedicated alpha-weighted additive render type ({@code SRC_ALPHA, ONE}, depth-tested
 * against terrain and arena piers, main render target) rather than {@code ADDITIVE_TRANSPARENCY}
 * ({@code ONE, ONE}, which ignores vertex alpha and blows overlapping shells out to solid white).
 * Every telegraph, beam, breath cone, sweep ribbon and shockwave dome reads crisply even when
 * {@code particles: Minimal} without washing out the dragon's face or arena sky.
 *
 * <p>Single yaw authority: all headings use interpolated {@code yBodyRot}, and mouth-emitted
 * attacks ({@code SONIC_ROAR}, {@code ELEMENTAL_BREATH}) translate both their telegraph and active
 * volumetric beam/cone origin to {@link WardenDragonHitVolume#mouthOrigin}.
 */
public final class WardenDragonVfxRenderer {

    /**
     * Private {@link RenderType} holder extending it solely to access {@code RenderStateShard}'s
     * protected constants — exact pattern used by {@code ReactionRenderTypes} and
     * {@code SaberRenderTypes}. Uses {@code SRC_ALPHA, ONE} so vertex alpha actually controls glow
     * intensity on overlapping shells and rings.
     */
    private static final class WdRenderTypes extends RenderType {
        private static final TransparencyStateShard ALPHA_ADDITIVE = new TransparencyStateShard(
                "duality_wd_alpha_additive",
                () -> {
                    RenderSystem.enableBlend();
                    RenderSystem.blendFuncSeparate(
                            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                },
                () -> {
                    RenderSystem.disableBlend();
                    RenderSystem.defaultBlendFunc();
                });

        static final RenderType WD_GLOW = RenderType.create(
                "duality_warden_dragon_glow",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                262_144,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTextureState(NO_TEXTURE)
                        .setTransparencyState(ALPHA_ADDITIVE)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .setLightmapState(NO_LIGHTMAP)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private WdRenderTypes() {
            super("duality_wd_shards", DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    private static final float TEAL_R = 0.20F;
    private static final float TEAL_G = 0.95F;
    private static final float TEAL_B = 0.85F;

    private static final float DEEP_R = 0.08F;
    private static final float DEEP_G = 0.45F;
    private static final float DEEP_B = 0.72F;

    private static final float CORE_R = 0.88F;
    private static final float CORE_G = 1.00F;
    private static final float CORE_B = 0.98F;

    private static final float VOID_R = 0.35F;
    private static final float VOID_G = 0.20F;
    private static final float VOID_B = 0.88F;

    private static final double GROUND_LIFT = 0.08D;

    private WardenDragonVfxRenderer() {
    }

    public static void render(WardenDragonEntity entity, float partialTicks,
                              PoseStack poseStack, MultiBufferSource buffer) {
        WardenDragonAttack telegraph = entity.telegraphAttack();
        int eventType = entity.vfxEventType();
        boolean hasTelegraph = telegraph != null;
        boolean hasEvent = eventType != WardenDragonEntity.VFX_NONE;
        boolean isShattered = entity.isResonanceShattered();
        if (!hasTelegraph && !hasEvent && !isShattered) {
            return;
        }

        VertexConsumer consumer = buffer.getBuffer(WdRenderTypes.WD_GLOW);
        float bodyYaw = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        float time = entity.tickCount + partialTicks;
        double entityX = Mth.lerp(partialTicks, entity.xOld, entity.getX());
        double entityY = Mth.lerp(partialTicks, entity.yOld, entity.getY());
        double entityZ = Mth.lerp(partialTicks, entity.zOld, entity.getZ());

        if (isShattered) {
            drawResonanceShatterAura(consumer, poseStack, entity.getBbWidth(), time);
        }

        if (hasTelegraph) {
            WardenDragonAttack shape = telegraph;
            if (telegraph.followUpClip() != null) {
                WardenDragonAttack partner = WardenDragonAttack.byClip(telegraph.followUpClip());
                if (partner != null) {
                    shape = partner;
                }
            }
            float progress = entity.telegraphProgress();
            drawTelegraph(consumer, poseStack, entity, shape, entity.telegraphAnchor(),
                    entityX, entityY, entityZ, bodyYaw, progress, time);
        }

        if (hasEvent) {
            float age = (entity.tickCount - entity.vfxEventStartTick()) + partialTicks;
            if (age >= 0.0F) {
                drawActiveEvent(consumer, poseStack, entity, eventType,
                        entity.vfxEventAttack(), bodyYaw, age, time);
            }
        }
    }

    private static void drawTelegraph(VertexConsumer consumer, PoseStack poseStack,
                                      WardenDragonEntity entity, WardenDragonAttack attack,
                                      @Nullable Vec3 anchor, double entityX, double entityY,
                                      double entityZ, float bodyYaw, float progress, float time) {
        double reach = attack.horizontalReach(entity.getBbWidth());
        float breathe = 0.70F + 0.20F * Mth.sin(time * 0.40F);

        poseStack.pushPose();
        try {
            if (anchor != null) {
                poseStack.translate(anchor.x - entityX, anchor.y - entityY, anchor.z - entityZ);
            } else if (attack.emitsFromMouth()) {
                Vec3 mouth = WardenDragonHitVolume.mouthOrigin(
                        Vec3.ZERO, entity.getBbHeight(), bodyYaw);
                poseStack.translate(mouth.x, mouth.y, mouth.z);
            }
            PoseStack.Pose pose = poseStack.last();

            if (attack.isRadial()) {
                drawRadialTelegraph(consumer, pose, attack, reach, progress, breathe,
                        attack == WardenDragonAttack.WORLD_BREAK);
            } else {
                drawDirectionalTelegraph(consumer, pose, attack, reach, bodyYaw, progress, breathe);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawRadialTelegraph(VertexConsumer consumer, PoseStack.Pose pose,
                                            WardenDragonAttack attack, double reach,
                                            float progress, float breathe, boolean worldBreak) {
        double rimThickness = Math.max(0.28D, reach * 0.045D);
        float fillR = worldBreak ? VOID_R : TEAL_R;
        float fillG = worldBreak ? VOID_G : TEAL_G;
        float fillB = worldBreak ? VOID_B : TEAL_B;

        // Layer 1: translucent danger fill.
        ReactionShapes.disc(pose, consumer, GROUND_LIFT, Math.max(0.1D, reach - rimThickness), 40,
                fillR, fillG, fillB, (0.08F + 0.09F * progress) * breathe);
        // Layer 2: crisp outer rim.
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.01D,
                Math.max(0.05D, reach - rimThickness), reach, 44,
                TEAL_R, TEAL_G, TEAL_B, 0.50F * breathe);
        // Expanding charge-progress ring (0 -> 1 synced to TELEGRAPH -> IMPACT).
        double chargeRadius = Math.max(0.25D, reach * Mth.clamp(progress, 0.05F, 1.0F));
        double chargeWidth = Math.max(0.22D, reach * 0.04D);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.03D,
                Math.max(0.05D, chargeRadius - chargeWidth), chargeRadius, 44,
                CORE_R, CORE_G, CORE_B, 0.62F);

        if (attack.secondaryReachScale() > 1.0D) {
            double outer = reach * attack.secondaryReachScale();
            ReactionShapes.ring(pose, consumer, GROUND_LIFT,
                    outer - rimThickness * 0.65D, outer, 48,
                    TEAL_R, TEAL_G, TEAL_B, 0.34F * breathe);
        }

        // WORLD_BREAK converging inward charge rings.
        if (worldBreak) {
            double baseY = 1.6D;
            for (int i = 0; i < 3; i++) {
                float phase = (progress + i * 0.33F) % 1.0F;
                double r = reach * (1.25D - phase * 1.15D);
                double w = 0.25D + 0.20D * (1.0F - phase);
                float a = 0.75F * Mth.sin(phase * Mth.PI);
                ReactionShapes.ring(pose, consumer, baseY + i * 0.8D,
                        Math.max(0.1D, r - w), r, 40, CORE_R, CORE_G, CORE_B, a);
            }
            double coreR = 0.8D + 1.8D * progress;
            ReactionShapes.sphereShell(pose, consumer, 2.8D, coreR, 8, 12,
                    TEAL_R, TEAL_G, TEAL_B, 0.14F + 0.18F * progress);
        }
    }

    private static void drawDirectionalTelegraph(VertexConsumer consumer, PoseStack.Pose pose,
                                                 WardenDragonAttack attack, double reach,
                                                 float bodyYaw, float progress, float breathe) {
        double y = attack.emitsFromMouth() ? 0.0D : GROUND_LIFT;
        // directionFromRotation lays (x, z) as (-sin(yaw), cos(yaw)); ReactionShapes lays (cos(a), sin(a)).
        double axisAngle = Math.toRadians(bodyYaw + attack.axisOffsetDegrees() + 90.0D);
        double halfWidth = Math.acos(Math.min(1.0D, attack.arcDot()));
        double start = axisAngle - halfWidth;
        double sweep = 2.0D * halfWidth;

        // Layer 1: translucent filled lane.
        ReactionShapes.arc(pose, consumer, y, reach, Math.max(0.5D, reach * 0.92D),
                start, sweep, 24, TEAL_R, TEAL_G, TEAL_B, (0.14F + 0.12F * progress) * breathe);
        // Layer 2: crisp outer rim.
        double rim = Math.max(0.28D, reach * 0.05D);
        ReactionShapes.arc(pose, consumer, y + 0.01D, reach, rim,
                start, sweep, 24, TEAL_R, TEAL_G, TEAL_B, 0.72F * breathe);
        // Expanding charge-progress arc (0 -> 1 synced to TELEGRAPH -> IMPACT).
        double chargeOuter = Math.max(0.4D, reach * Mth.clamp(progress, 0.06F, 1.0F));
        ReactionShapes.arc(pose, consumer, y + 0.03D, chargeOuter, Math.max(0.25D, reach * 0.045D),
                start, sweep, 24, CORE_R, CORE_G, CORE_B, 0.88F);
    }

    private static void drawActiveEvent(VertexConsumer consumer, PoseStack poseStack,
                                        WardenDragonEntity entity, int eventType,
                                        @Nullable WardenDragonAttack attack,
                                        float bodyYaw, float age, float time) {
        if (eventType == WardenDragonEntity.VFX_PHASE_TRANSITION) {
            drawPhaseTransition(consumer, poseStack, entity.getBbWidth(), age);
            return;
        }
        if (eventType == WardenDragonEntity.VFX_DEATH) {
            drawDeathOverload(consumer, poseStack, entity.getBbHeight(), age, time);
            return;
        }
        if (eventType == WardenDragonEntity.VFX_RESONANCE_SHATTER) {
            drawResonanceShatterBurst(consumer, poseStack, entity.getBbWidth(), age);
            return;
        }
        if (eventType != WardenDragonEntity.VFX_ATTACK_IMPACT || attack == null) {
            return;
        }

        double reach = attack.horizontalReach(entity.getBbWidth());
        if (attack == WardenDragonAttack.SONIC_ROAR) {
            drawSonicBeam(consumer, poseStack, entity.getBbHeight(), bodyYaw, reach, age);
            return;
        }
        if (attack == WardenDragonAttack.ELEMENTAL_BREATH) {
            drawElementalBreathCone(consumer, poseStack, entity.getBbHeight(), bodyYaw, reach, age);
            return;
        }
        if (attack == WardenDragonAttack.WORLD_BREAK) {
            drawWorldBreakImpact(consumer, poseStack, reach, age);
            return;
        }
        if (attack.isRadial()) {
            drawRadialShockwave(consumer, poseStack, reach, attack.secondaryReachScale(), age);
            return;
        }
        drawMeleeSweepRibbon(consumer, poseStack, attack, entity.getBbHeight(), bodyYaw, reach, age);
    }

    private static void drawResonanceShatterAura(VertexConsumer consumer, PoseStack poseStack,
                                                 double bbWidth, float time) {
        PoseStack.Pose pose = poseStack.last();
        double baseR = bbWidth * 0.62D;
        float pulse = 0.65F + 0.25F * Mth.sin(time * 0.55F);
        // Golden-violet Eclipse shatter ring indicating cracked outer armor (0.65F vulnerability).
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.05D, baseR - 0.18D, baseR + 0.18D, 36,
                0.98F, 0.82F, 0.28F, 0.48F * pulse);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.28D, baseR * 0.85D, baseR * 0.96D, 32,
                VOID_R, VOID_G, VOID_B, 0.36F * pulse);
    }

    private static void drawResonanceShatterBurst(VertexConsumer consumer, PoseStack poseStack,
                                                  double bbWidth, float age) {
        float life = 24.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = 1.0F - t;
        PoseStack.Pose pose = poseStack.last();
        double radius = bbWidth * (0.55D + t * 1.45D);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.10D, Math.max(0.2D, radius - 0.45D),
                radius, 40, 0.98F, 0.82F, 0.28F, 0.72F * fade);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.35D, Math.max(0.2D, radius * 0.75D - 0.3D),
                radius * 0.75D, 36, VOID_R, VOID_G, VOID_B, 0.55F * fade);
    }

    private static void drawSonicBeam(VertexConsumer consumer, PoseStack poseStack,
                                      double bbHeight, float bodyYaw, double reach, float age) {
        float life = 24.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = (1.0F - t) * (1.0F - t * 0.4F);

        Vec3 mouth = WardenDragonHitVolume.mouthOrigin(Vec3.ZERO, bbHeight, bodyYaw);
        Vec3 forward = Vec3.directionFromRotation(0.0F, bodyYaw);
        Vec3 right = new Vec3(forward.z, 0.0D, -forward.x);
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);

        poseStack.pushPose();
        try {
            poseStack.translate(mouth.x, mouth.y, mouth.z);
            PoseStack.Pose pose = poseStack.last();

            // Inner white-hot tapered core.
            taperedBeam(pose, consumer, forward, right, up, reach,
                    0.22D * fade + 0.08D, 0.55D * fade + 0.12D, 12,
                    CORE_R, CORE_G, CORE_B, 0.58F * fade);
            // Outer sculk-teal sheath.
            taperedBeam(pose, consumer, forward, right, up, reach,
                    0.48D * fade + 0.16D, 1.15D * fade + 0.25D, 12,
                    TEAL_R, TEAL_G, TEAL_B, 0.20F * fade);

            // 5 travelling concentric shockwave rings along the beam axis.
            for (int i = 0; i < 5; i++) {
                float ringPhase = (t * 1.4F + i * 0.20F) % 1.0F;
                double dist = 0.8D + ringPhase * (reach - 0.8D);
                double r = 0.65D + ringPhase * 1.35D;
                float alpha = 0.44F * fade * Mth.sin(ringPhase * Mth.PI);
                axisRing(pose, consumer, forward, right, up, dist, r, r + 0.14D, 18,
                        CORE_R, CORE_G, CORE_B, alpha);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawElementalBreathCone(VertexConsumer consumer, PoseStack poseStack,
                                                double bbHeight, float bodyYaw,
                                                double reach, float age) {
        float life = 40.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float envelope = t < 0.12F ? (t / 0.12F) : (1.0F - (t - 0.12F) / 0.88F);
        float fade = Mth.clamp(envelope, 0.0F, 1.0F);

        Vec3 mouth = WardenDragonHitVolume.mouthOrigin(Vec3.ZERO, bbHeight, bodyYaw);
        Vec3 forward = Vec3.directionFromRotation(0.0F, bodyYaw);
        Vec3 right = new Vec3(forward.z, 0.0D, -forward.x);
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);

        poseStack.pushPose();
        try {
            poseStack.translate(mouth.x, mouth.y, mouth.z);
            PoseStack.Pose pose = poseStack.last();

            // Multi-layer plasma cone (tight incandescent core + sculk-teal mid + abyssal outer sheath).
            taperedBeam(pose, consumer, forward, right, up, reach,
                    0.26D, 1.5D, 14, CORE_R, CORE_G, CORE_B, 0.34F * fade);
            taperedBeam(pose, consumer, forward, right, up, reach,
                    0.50D, 2.9D, 16, TEAL_R, TEAL_G, TEAL_B, 0.18F * fade);
            taperedBeam(pose, consumer, forward, right, up, reach,
                    0.78D, 4.1D, 16, VOID_R, VOID_G, VOID_B, 0.13F * fade);

            for (int i = 0; i < 4; i++) {
                float p = (age * 0.09F + i * 0.25F) % 1.0F;
                double d = p * reach;
                double r = 0.45D + p * 3.4D;
                axisRing(pose, consumer, forward, right, up, d, r, r + 0.18D, 18,
                        DEEP_R, DEEP_G, DEEP_B, 0.36F * fade * (1.0F - p * 0.5F));
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawMeleeSweepRibbon(VertexConsumer consumer, PoseStack poseStack,
                                             WardenDragonAttack attack, double bbHeight,
                                             float bodyYaw, double reach, float age) {
        float life = 14.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = (1.0F - t) * (1.0F - t);

        double axisAngle = Math.toRadians(bodyYaw + attack.axisOffsetDegrees() + 90.0D);
        double halfWidth = Math.acos(Math.min(1.0D, attack.arcDot()));
        double sweepSign = attack.axisOffsetDegrees() < 0.0F ? -1.0D : 1.0D;
        double start = axisAngle - halfWidth;
        double sweep = 2.0D * halfWidth;
        double y = Math.max(0.8D, bbHeight * attack.originHeightFraction());

        PoseStack.Pose pose = poseStack.last();
        // Sweeping outer ribbon + brighter leading slash edge.
        ReactionShapes.arc(pose, consumer, y, reach, Math.max(0.9D, reach * 0.28D),
                start, sweep, 22, TEAL_R, TEAL_G, TEAL_B, 0.52F * fade);
        double leadStart = sweepSign > 0.0D
                ? start + sweep * Mth.clamp(t * 0.75F, 0.0F, 0.70F)
                : start;
        double leadSweep = sweep * 0.45D;
        ReactionShapes.arc(pose, consumer, y + 0.18D, reach + 0.2D, 0.45D,
                leadStart, leadSweep, 14, CORE_R, CORE_G, CORE_B, 0.88F * fade);
    }

    private static void drawWorldBreakImpact(VertexConsumer consumer, PoseStack poseStack,
                                             double reach, float age) {
        float life = 36.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = 1.0F - t;
        PoseStack.Pose pose = poseStack.last();

        double domeR = Math.max(0.5D, reach * (0.25D + 1.45D * t));
        hemisphere(pose, consumer, domeR, 10, 20, TEAL_R, TEAL_G, TEAL_B, 0.13F * fade);
        hemisphere(pose, consumer, domeR * 0.78D, 8, 16, VOID_R, VOID_G, VOID_B, 0.09F * fade);

        double r1 = reach * (0.20D + 1.00D * t);
        double r2 = reach * (0.35D + 1.65D * t);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.04D,
                Math.max(0.1D, r1 - 0.60D), r1, 44, CORE_R, CORE_G, CORE_B, 0.58F * fade);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.02D,
                Math.max(0.1D, r2 - 0.48D), r2, 48, TEAL_R, TEAL_G, TEAL_B, 0.42F * fade);
    }

    private static void drawRadialShockwave(VertexConsumer consumer, PoseStack poseStack,
                                            double reach, double secondaryReachScale, float age) {
        float life = 20.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = 1.0F - t;
        PoseStack.Pose pose = poseStack.last();

        double maxR = reach * Math.max(1.0D, secondaryReachScale);
        double r = Math.max(0.4D, maxR * (0.20D + 0.85D * t));
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.04D,
                Math.max(0.05D, r - 0.45D), r, 36, CORE_R, CORE_G, CORE_B, 0.52F * fade);
        hemisphere(pose, consumer, r * 0.75D, 7, 16, TEAL_R, TEAL_G, TEAL_B, 0.09F * fade);
    }

    private static void drawPhaseTransition(VertexConsumer consumer, PoseStack poseStack,
                                            double bbWidth, float age) {
        float life = 32.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = 1.0F - t;
        PoseStack.Pose pose = poseStack.last();

        double innerR = bbWidth * 0.22D * (1.0D - t * 0.55D);
        double outerR = bbWidth * 0.48D * (1.0D - t * 0.35D);
        double pillarH = 22.0D * Math.min(1.0D, 0.35D + t * 1.4D);
        ReactionShapes.cylinderWall(pose, consumer, 0.0D, pillarH, innerR, 18,
                CORE_R, CORE_G, CORE_B, 0.34F * fade);
        ReactionShapes.cylinderWall(pose, consumer, 0.0D, pillarH * 0.92D, outerR, 20,
                TEAL_R, TEAL_G, TEAL_B, 0.16F * fade);

        double ring1 = bbWidth * (0.6D + 1.8D * t);
        double ring2 = bbWidth * (0.4D + 2.5D * t);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.04D,
                Math.max(0.1D, ring1 - 0.42D), ring1, 40, CORE_R, CORE_G, CORE_B, 0.52F * fade);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.02D,
                Math.max(0.1D, ring2 - 0.36D), ring2, 44, TEAL_R, TEAL_G, TEAL_B, 0.35F * fade);
    }

    private static void drawDeathOverload(VertexConsumer consumer, PoseStack poseStack,
                                          double bbHeight, float age, float time) {
        float life = 32.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = 1.0F - t * 0.90F;
        float pulse = 0.85F + 0.15F * Mth.sin(time * 0.9F);
        PoseStack.Pose pose = poseStack.last();
        double cy = bbHeight * 0.45D;

        ReactionShapes.sphereShell(pose, consumer, cy, (1.2D + 3.2D * t) * pulse, 8, 14,
                CORE_R, CORE_G, CORE_B, 0.24F * fade);
        ReactionShapes.sphereShell(pose, consumer, cy, (1.9D + 5.0D * t) * pulse, 8, 14,
                TEAL_R, TEAL_G, TEAL_B, 0.12F * fade);

        for (int i = 0; i < 3; i++) {
            float rp = Mth.clamp(t - i * 0.18F, 0.0F, 1.0F);
            if (rp <= 0.0F) {
                continue;
            }
            double r = 1.5D + rp * 11.0D;
            ReactionShapes.ring(pose, consumer, 0.35D + rp * 4.5D,
                    Math.max(0.1D, r - 0.35D), r, 36,
                    TEAL_R, TEAL_G, TEAL_B, 0.44F * (1.0F - rp));
        }
    }

    private static void taperedBeam(PoseStack.Pose pose, VertexConsumer consumer,
                                    Vec3 forward, Vec3 right, Vec3 up,
                                    double length, double r0, double r1, int segments,
                                    float red, float green, float blue, float alpha) {
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            double c0 = Math.cos(a0);
            double s0 = Math.sin(a0);
            double c1 = Math.cos(a1);
            double s1 = Math.sin(a1);

            double x1 = (right.x * c0 + up.x * s0) * r0;
            double y1 = (right.y * c0 + up.y * s0) * r0;
            double z1 = (right.z * c0 + up.z * s0) * r0;
            double x2 = (right.x * c1 + up.x * s1) * r0;
            double y2 = (right.y * c1 + up.y * s1) * r0;
            double z2 = (right.z * c1 + up.z * s1) * r0;

            double x3 = forward.x * length + (right.x * c1 + up.x * s1) * r1;
            double y3 = forward.y * length + (right.y * c1 + up.y * s1) * r1;
            double z3 = forward.z * length + (right.z * c1 + up.z * s1) * r1;
            double x4 = forward.x * length + (right.x * c0 + up.x * s0) * r1;
            double y4 = forward.y * length + (right.y * c0 + up.y * s0) * r1;
            double z4 = forward.z * length + (right.z * c0 + up.z * s0) * r1;

            ReactionShapes.quad(pose, consumer,
                    x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4,
                    red, green, blue, alpha);
        }
    }

    private static void axisRing(PoseStack.Pose pose, VertexConsumer consumer,
                                 Vec3 forward, Vec3 right, Vec3 up,
                                 double dist, double innerR, double outerR, int segments,
                                 float red, float green, float blue, float alpha) {
        double cx = forward.x * dist;
        double cy = forward.y * dist;
        double cz = forward.z * dist;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            double c0 = Math.cos(a0);
            double s0 = Math.sin(a0);
            double c1 = Math.cos(a1);
            double s1 = Math.sin(a1);

            ReactionShapes.quad(pose, consumer,
                    cx + (right.x * c0 + up.x * s0) * innerR,
                    cy + (right.y * c0 + up.y * s0) * innerR,
                    cz + (right.z * c0 + up.z * s0) * innerR,
                    cx + (right.x * c0 + up.x * s0) * outerR,
                    cy + (right.y * c0 + up.y * s0) * outerR,
                    cz + (right.z * c0 + up.z * s0) * outerR,
                    cx + (right.x * c1 + up.x * s1) * outerR,
                    cy + (right.y * c1 + up.y * s1) * outerR,
                    cz + (right.z * c1 + up.z * s1) * outerR,
                    cx + (right.x * c1 + up.x * s1) * innerR,
                    cy + (right.y * c1 + up.y * s1) * innerR,
                    cz + (right.z * c1 + up.z * s1) * innerR,
                    red, green, blue, alpha);
        }
    }

    private static void hemisphere(PoseStack.Pose pose, VertexConsumer consumer,
                                   double radius, int latBands, int lonBands,
                                   float red, float green, float blue, float alpha) {
        for (int lat = 0; lat < latBands; lat++) {
            double theta0 = (Math.PI * 0.5D) * lat / latBands;
            double theta1 = (Math.PI * 0.5D) * (lat + 1) / latBands;
            double y0 = Math.cos(theta0) * radius;
            double y1 = Math.cos(theta1) * radius;
            double r0 = Math.sin(theta0) * radius;
            double r1 = Math.sin(theta1) * radius;
            // Fade smoothly toward the apex so the dome rim reads crisp and never washes out the sky.
            float a0 = alpha * (float) (0.35D + 0.65D * Math.sin(theta0));
            for (int lon = 0; lon < lonBands; lon++) {
                double phi0 = Math.PI * 2.0D * lon / lonBands;
                double phi1 = Math.PI * 2.0D * (lon + 1) / lonBands;
                ReactionShapes.quad(pose, consumer,
                        Math.cos(phi0) * r0, y0, Math.sin(phi0) * r0,
                        Math.cos(phi1) * r0, y0, Math.sin(phi1) * r0,
                        Math.cos(phi1) * r1, y1, Math.sin(phi1) * r1,
                        Math.cos(phi0) * r1, y1, Math.sin(phi0) * r1,
                        red, green, blue, a0);
            }
        }
    }
}
