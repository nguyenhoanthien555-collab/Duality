package com.ember.duality.wardendragon.client;

import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.wardendragon.WardenDragonAttack;
import com.ember.duality.wardendragon.WardenDragonEntity;
import com.ember.duality.wardendragon.WardenDragonHitVolume;
import com.ember.duality.wardendragon.WardenDragonPartZone;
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
 * <p>Uses two depth-tested ({@code LEQUAL_DEPTH_TEST}, zero wall/cloud bleed-through) render types:
 * <ul>
 *   <li>{@link WdRenderTypes#WD_GLOW}: alpha-weighted additive ({@code SRC_ALPHA, ONE}) for
 *       telegraphs, sonic compression rings, razor claw crescents, core beacons, and helices.</li>
 *   <li>{@link WdRenderTypes#WD_DARK_CORE}: standard translucent ({@code SRC_ALPHA, ONE_MINUS_SRC_ALPHA})
 *       for dark-abyssal contrast sheaths, closed 3D sculk crystal spires, and the abyssal core of
 *       the 45m World Break sky pillar.</li>
 * </ul>
 *
 * <p>Single yaw authority: all headings use interpolated {@code yBodyRot}, mouth-emitted attacks
 * ({@code SONIC_ROAR}, {@code ELEMENTAL_BREATH}) originate at {@link WardenDragonHitVolume#mouthOrigin},
 * and anchored eruptions ({@code CRYSTAL_ERUPTION}, {@code SCULK_TENDRIL_CAST}) render at the
 * server-published {@link WardenDragonEntity#vfxEventAnchor()}.
 */
public final class WardenDragonVfxRenderer {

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

        static final RenderType WD_DARK_CORE = RenderType.create(
                "duality_warden_dragon_dark_core",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                131_072,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTextureState(NO_TEXTURE)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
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

    private static final float TEAL_R = 0.16F;
    private static final float TEAL_G = 0.96F;
    private static final float TEAL_B = 0.86F;

    private static final float DEEP_R = 0.06F;
    private static final float DEEP_G = 0.42F;
    private static final float DEEP_B = 0.70F;

    private static final float CORE_R = 0.90F;
    private static final float CORE_G = 1.00F;
    private static final float CORE_B = 0.98F;

    private static final float VOID_R = 0.34F;
    private static final float VOID_G = 0.16F;
    private static final float VOID_B = 0.86F;

    private static final float ABYSS_R = 0.03F;
    private static final float ABYSS_G = 0.06F;
    private static final float ABYSS_B = 0.12F;

    private static final float CRYSTAL_DARK_R = 0.04F;
    private static final float CRYSTAL_DARK_G = 0.14F;
    private static final float CRYSTAL_DARK_B = 0.22F;

    private static final double GROUND_LIFT = 0.08D;

    private WardenDragonVfxRenderer() {
    }

    public static void render(WardenDragonEntity entity, float partialTicks,
                              PoseStack poseStack, MultiBufferSource buffer) {
        WardenDragonAttack telegraph = entity.telegraphAttack();
        int eventType = entity.vfxEventType();
        boolean hasTelegraph = telegraph != null;
        float age = ImpactClock.age(entity.level().getGameTime(), entity.vfxEventStartTick(), partialTicks);
        WardenDragonAttack eventAttack = eventType == WardenDragonEntity.VFX_NONE ? null : entity.vfxEventAttack();
        boolean hasEvent = age < ImpactClock.lifetime(eventType, eventAttack);
        boolean isShattered = entity.isResonanceShattered();
        boolean coreVentActive = entity.isCoreVentActive();
        if (!hasTelegraph && !hasEvent && !isShattered && !coreVentActive) {
            return;
        }

        VertexConsumer darkConsumer = buffer.getBuffer(WdRenderTypes.WD_DARK_CORE);
        VertexConsumer consumer = buffer.getBuffer(WdRenderTypes.WD_GLOW);
        float bodyYaw = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        float time = entity.tickCount + partialTicks;
        double entityX = Mth.lerp(partialTicks, entity.xOld, entity.getX());
        double entityY = Mth.lerp(partialTicks, entity.yOld, entity.getY());
        double entityZ = Mth.lerp(partialTicks, entity.zOld, entity.getZ());

        if (isShattered) {
            drawResonanceShatterAura(consumer, poseStack, entity.getBbWidth(), time);
        }

        if (coreVentActive) {
            drawCoreVentHeartBeacon(darkConsumer, consumer, poseStack, entity.getBbWidth(), bodyYaw, time);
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
            drawActiveEvent(darkConsumer, consumer, poseStack, entity, eventType,
                    eventAttack, entity.vfxEventAnchor(), entityX, entityY, entityZ, bodyYaw, age, time);
        }
    }

    private static void drawTelegraph(VertexConsumer consumer, PoseStack poseStack,
                                      WardenDragonEntity entity, WardenDragonAttack attack,
                                      @Nullable Vec3 anchor, double entityX, double entityY,
                                      double entityZ, float bodyYaw, float progress, float time) {
        double reach = attack.horizontalReach(entity.getBbWidth());
        float breathe = 0.72F + 0.20F * Mth.sin(time * 0.40F);

        poseStack.pushPose();
        try {
            if (anchor != null) {
                poseStack.translate(anchor.x - entityX, anchor.y - entityY, anchor.z - entityZ);
            } else if (attack.emitsFromMouth()) {
                Vec3 mouth = WardenDragonHitVolume.mouthOrigin(
                        Vec3.ZERO, entity.getBbHeight(), bodyYaw);
                poseStack.translate(mouth.x, 0.0D, mouth.z);
            }
            PoseStack.Pose pose = poseStack.last();

            if (attack.isRadial()) {
                drawRadialTelegraph(consumer, pose, attack, reach, progress, breathe, time,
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
                                            float progress, float breathe, float time,
                                            boolean worldBreak) {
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
                TEAL_R, TEAL_G, TEAL_B, 0.54F * breathe);
        // Expanding charge-progress ring (0 -> 1 synced to TELEGRAPH -> IMPACT).
        double chargeRadius = Math.max(0.25D, reach * Mth.clamp(progress, 0.05F, 1.0F));
        double chargeWidth = Math.max(0.22D, reach * 0.04D);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.03D,
                Math.max(0.05D, chargeRadius - chargeWidth), chargeRadius, 44,
                CORE_R, CORE_G, CORE_B, 0.66F);

        if (attack.secondaryReachScale() > 1.0D) {
            double outer = reach * attack.secondaryReachScale();
            ReactionShapes.ring(pose, consumer, GROUND_LIFT,
                    outer - rimThickness * 0.65D, outer, 48,
                    TEAL_R, TEAL_G, TEAL_B, 0.36F * breathe);
        }

        // WORLD_BREAK converging gravity implosion + rising sky-warning fissure column.
        if (worldBreak) {
            double baseY = 1.6D;
            for (int i = 0; i < 4; i++) {
                float phase = (progress + i * 0.25F) % 1.0F;
                double r = reach * (1.55D - phase * 1.45D);
                double w = 0.28D + 0.22D * (1.0F - phase);
                float a = 0.72F * Mth.sin(phase * Mth.PI);
                ReactionShapes.ring(pose, consumer, baseY + i * 0.9D,
                        Math.max(0.1D, r - w), r, 40, CORE_R, CORE_G, CORE_B, a);
            }
            for (int h = 0; h < 2; h++) {
                double startAng = time * 0.14D + h * Math.PI;
                ReactionShapes.helixRibbon(pose, consumer, 0.5D, 16.0D + 16.0D * progress,
                        reach * 0.95D * (1.0D - 0.55D * progress), 0.7D, 2.2D, 0.35D, startAng, 28,
                        VOID_R, VOID_G, VOID_B, 0.38F * (0.35F + 0.65F * progress));
            }
            double warnH = 12.0D + 28.0D * progress;
            ReactionShapes.cylinderWall(pose, consumer, 0.2D, warnH, 0.45D + 0.65D * progress, 16,
                    TEAL_R, TEAL_G, TEAL_B, 0.12F + 0.20F * progress);
            double coreR = 0.9D + 2.1D * progress;
            ReactionShapes.sphereShell(pose, consumer, 2.8D, coreR, 8, 12,
                    TEAL_R, TEAL_G, TEAL_B, 0.16F + 0.20F * progress);
        }
    }

    private static void drawDirectionalTelegraph(VertexConsumer consumer, PoseStack.Pose pose,
                                                 WardenDragonAttack attack, double reach,
                                                 float bodyYaw, float progress, float breathe) {
        double y = GROUND_LIFT;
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
                start, sweep, 24, TEAL_R, TEAL_G, TEAL_B, 0.74F * breathe);
        // Expanding charge-progress arc (0 -> 1 synced to TELEGRAPH -> IMPACT).
        double chargeOuter = Math.max(0.4D, reach * Mth.clamp(progress, 0.06F, 1.0F));
        ReactionShapes.arc(pose, consumer, y + 0.03D, chargeOuter, Math.max(0.25D, reach * 0.045D),
                start, sweep, 24, CORE_R, CORE_G, CORE_B, 0.88F * breathe);
    }

    static final class ImpactClock {
        private ImpactClock() {}

        static float age(long now, int start, float partialTicks) {
            // Compare the low 32 bits before converting to float, even across signed overflow.
            return Math.max(0.0F, ((int) now - start) + partialTicks);
        }

        static int lifetime(int type, @Nullable WardenDragonAttack attack) {
            return switch (type) {
                case WardenDragonEntity.VFX_PHASE_TRANSITION -> 36;
                case WardenDragonEntity.VFX_DEATH -> 32;
                case WardenDragonEntity.VFX_RESONANCE_SHATTER -> 24;
                case WardenDragonEntity.VFX_ATTACK_IMPACT, WardenDragonEntity.VFX_ATTACK_SECONDARY -> {
                    if (attack == null) yield 0;
                    var clip = attack.clip();
                    int start = type == WardenDragonEntity.VFX_ATTACK_SECONDARY
                            ? clip.secondaryImpact() : clip.impact();
                    yield start < 0 ? 0 : clip.recovery() - start;
                }
                default -> 0;
            };
        }

        static float pulseAge(WardenDragonAttack attack, float age) {
            int interval = attack.sustainIntervalTicks();
            return interval > 0 ? age % interval : age;
        }
    }

    /** A short contact flash at the exact damaging boundary, including repeated channel pulses. */
    private static void drawContact(VertexConsumer consumer, PoseStack stack, WardenDragonAttack attack,
                                    double reach, double height, float yaw, float age,
                                    @Nullable Vec3 anchor, double x, double y, double z) {
        float pulse = ImpactClock.pulseAge(attack, age);
        if (pulse >= 3.0F) return;
        float alpha = 0.76F * (1.0F - pulse / 3.0F);
        stack.pushPose();
        try {
            if (anchor != null && attack.isAnchoredVolume()) {
                stack.translate(anchor.x - x, anchor.y - y, anchor.z - z);
            } else if (attack.emitsFromMouth()) {
                Vec3 mouth = WardenDragonHitVolume.mouthOrigin(Vec3.ZERO, height, yaw);
                stack.translate(mouth.x, 0.0, mouth.z);
            }
            if (attack.isRadial()) {
                ReactionShapes.ring(stack.last(), consumer, GROUND_LIFT + 0.06D,
                        Math.max(0.0D, reach - 0.48D), reach, 36, CORE_R, CORE_G, CORE_B, alpha);
            } else {
                drawDirectionalTelegraph(consumer, stack.last(), attack, reach, yaw, 1.0F, alpha);
            }
        } finally {
            stack.popPose();
        }
    }

    private static void drawActiveEvent(VertexConsumer darkConsumer, VertexConsumer consumer,
                                        PoseStack poseStack, WardenDragonEntity entity,
                                        int eventType, @Nullable WardenDragonAttack attack,
                                        @Nullable Vec3 eventAnchor,
                                        double entityX, double entityY, double entityZ,
                                        float bodyYaw, float age, float time) {
        if (eventType == WardenDragonEntity.VFX_PHASE_TRANSITION) {
            drawPhaseTransition(darkConsumer, consumer, poseStack, entity.getBbWidth(), age, time);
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
        boolean secondary = eventType == WardenDragonEntity.VFX_ATTACK_SECONDARY;
        if ((!secondary && eventType != WardenDragonEntity.VFX_ATTACK_IMPACT) || attack == null) {
            return;
        }

        double reach = attack.horizontalReach(entity.getBbWidth());
        double scale = secondary ? attack.secondaryReachScale() : 1.0D;
        drawContact(consumer, poseStack, attack, reach * scale, entity.getBbHeight(), bodyYaw,
                age, eventAnchor, entityX, entityY, entityZ);
        if (attack == WardenDragonAttack.SONIC_ROAR) {
            drawSonicBeam(darkConsumer, consumer, poseStack, entity, entityX, entityY, entityZ, bodyYaw, reach, age, time);
            return;
        }
        if (attack == WardenDragonAttack.ELEMENTAL_BREATH) {
            drawElementalBreathCone(darkConsumer, consumer, poseStack, entity, entityX, entityY, entityZ, bodyYaw, reach, age, time);
            return;
        }
        if (attack == WardenDragonAttack.WORLD_BREAK) {
            // Keep the pillar continuous across the second shock, while the contact ring expands.
            float pillarAge = secondary ? age + attack.clip().secondaryImpact() - attack.clip().impact() : age;
            drawWorldBreakImpact(darkConsumer, consumer, poseStack, entity, entityX, entityY, entityZ, reach * scale, pillarAge, time);
            return;
        }
        if (attack == WardenDragonAttack.CRYSTAL_ERUPTION
                || attack == WardenDragonAttack.SCULK_TENDRIL_CAST
                || attack == WardenDragonAttack.ELEMENTAL_POUND
                || attack == WardenDragonAttack.SCULK_BURST) {
            drawSculkCrystalEruption(darkConsumer, consumer, poseStack, attack, reach, scale,
                    eventAnchor, entityX, entityY, entityZ, age, time);
            return;
        }
        if (attack.isRadial()) {
            drawRadialShockwave(consumer, poseStack, attack, reach, scale,
                    ImpactClock.pulseAge(attack, age), time);
            return;
        }
        drawMeleeSweepRibbon(darkConsumer, consumer, poseStack, attack, entity.getBbHeight(), bodyYaw, reach, age);
    }

    /**
     * Exposed Sculk Ribcage Heart Beacon during {@code CORE_VENT}: pulses cyan-teal rings,
     * swirling suction ribbons, and a vertical core beam directly over {@link WardenDragonPartZone#BELLY}
     * so players immediately read the 1.35x belly weakpoint x 3x vulnerability punish window.
     */
    private static void drawCoreVentHeartBeacon(VertexConsumer darkConsumer, VertexConsumer consumer,
                                                PoseStack poseStack, double bbWidth,
                                                float bodyYaw, float time) {
        Vec3 belly = WardenDragonPartZone.BELLY.worldPosition(Vec3.ZERO, bodyYaw);
        float pulse = 0.80F + 0.20F * Mth.sin(time * 0.65F);

        poseStack.pushPose();
        try {
            poseStack.translate(belly.x, belly.y + 1.3D, belly.z);
            PoseStack.Pose pose = poseStack.last();

            // Dark abyssal heart core + radiant cyan-teal outer heart shell.
            ReactionShapes.sphereShellSingle(pose, darkConsumer, 0.0D, 0.85D * pulse, 8, 12,
                    ABYSS_R, ABYSS_G, ABYSS_B, 0.62F);
            ReactionShapes.sphereShellSingle(pose, consumer, 0.0D, 1.35D * pulse, 10, 14,
                    TEAL_R, TEAL_G, TEAL_B, 0.42F * pulse);
            ReactionShapes.sphereShellSingle(pose, consumer, 0.0D, 0.95D * pulse, 8, 12,
                    CORE_R, CORE_G, CORE_B, 0.52F * pulse);

            // Vertical exposed-heart vent beam.
            ReactionShapes.cylinderWall(pose, consumer, -1.6D, 12.5D, 0.55D * pulse, 14,
                    CORE_R, CORE_G, CORE_B, 0.34F * pulse);
            ReactionShapes.cylinderWall(pose, consumer, -1.6D, 14.0D, 1.15D * pulse, 16,
                    TEAL_R, TEAL_G, TEAL_B, 0.16F * pulse);

            // 3 tilted counter-rotating ribcage core rings.
            for (int i = 0; i < 3; i++) {
                double r = 1.8D + i * 0.75D;
                double tilt = 0.35D * (i - 1) + 0.18D * Math.sin(time * 0.12D + i);
                double start = time * (i % 2 == 0 ? 0.16D : -0.14D) + i * 2.1D;
                ReactionShapes.curvedRibbon(pose, consumer, 0.0D, r, 0.34D,
                        start, Math.PI * 1.45D, tilt, 18,
                        i == 1 ? CORE_R : TEAL_R, i == 1 ? CORE_G : TEAL_G, i == 1 ? CORE_B : TEAL_B,
                        0.68F * pulse);
            }

            // Swirling abyssal suction ribbons feeding the exposed heart.
            double ventReach = bbWidth * 0.5D + 6.0D;
            for (int h = 0; h < 3; h++) {
                double ang = time * 0.15D + h * (Math.PI * 2.0D / 3.0D);
                ReactionShapes.helixRibbon(pose, consumer, -1.5D, 5.5D,
                        ventReach * 0.85D, 1.1D, 1.5D, 0.28D, ang, 22,
                        h == 0 ? VOID_R : TEAL_R, h == 0 ? VOID_G : TEAL_G, h == 0 ? VOID_B : TEAL_B,
                        0.36F);
            }

            // Ground aura boundary ring.
            ReactionShapes.softHaloRing(pose, consumer, -1.8D, ventReach - 1.1D, ventReach + 0.3D, 36,
                    TEAL_R, TEAL_G, TEAL_B, 0.44F * pulse);
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Closed 3D sculpted sculk crystal spires erupting from the ground for {@code CRYSTAL_ERUPTION},
     * {@code SCULK_TENDRIL_CAST}, {@code ELEMENTAL_POUND}, and {@code SCULK_BURST}.
     */
    private static void drawSculkCrystalEruption(VertexConsumer darkConsumer, VertexConsumer consumer,
                                                 PoseStack poseStack, WardenDragonAttack attack,
                                                 double reach, double scale, @Nullable Vec3 eventAnchor,
                                                 double entityX, double entityY, double entityZ,
                                                 float age, float time) {
        float life = attack.clip().recovery() - (scale > 1.0D ? attack.clip().secondaryImpact() : attack.clip().impact());
        if (age > life) {
            return;
        }
        float t = age / life;
        // Rapid burst upward in first 22% of lifetime, menacing hold, smooth shatter fade.
        float grow = t < 0.22F ? 0.30F + 0.70F * Mth.sin((t / 0.22F) * Mth.HALF_PI) : 1.0F;
        float fade = t > 0.65F ? 1.0F - (t - 0.65F) / 0.35F : 1.0F;
        boolean anchored = attack.isAnchoredVolume() && eventAnchor != null;
        boolean tendrilCage = attack == WardenDragonAttack.SCULK_TENDRIL_CAST;
        boolean crystalCenter = attack == WardenDragonAttack.CRYSTAL_ERUPTION;

        poseStack.pushPose();
        try {
            if (anchored) {
                poseStack.translate(eventAnchor.x - entityX, eventAnchor.y - entityY, eventAnchor.z - entityZ);
            }
            PoseStack.Pose pose = poseStack.last();

            // Ground fissure shockwave rings + soft sculk glow.
            double maxR = reach * scale;
            double ringR = Math.max(0.5D, maxR * (0.28D + 0.78D * Math.min(1.0F, t * 1.4F)));
            ReactionShapes.softHaloRing(pose, consumer, GROUND_LIFT + 0.02D,
                    Math.max(0.1D, ringR - 1.2D), ringR + 0.4D, 40,
                    TEAL_R, TEAL_G, TEAL_B, 0.56F * fade);
            ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.04D,
                    Math.max(0.1D, ringR - 0.35D), ringR, 40,
                    CORE_R, CORE_G, CORE_B, 0.64F * fade);

            // Central colossal crystal spire for CRYSTAL_ERUPTION.
            if (crystalCenter) {
                drawClosedCrystalSpire(darkConsumer, consumer, pose,
                        0.0D, 0.0D, 0.0D, 0.0D, 1.0D, 0.0D,
                        6.8D * grow, 1.05D * (0.5D + 0.5D * grow), 6, fade);
            }

            // Perimeter ring of closed 3D sculpted sculk crystal spires.
            int spireCount = tendrilCage ? 8 : (crystalCenter ? 10 : 12);
            double spireRingR = tendrilCage ? reach * 0.72D
                    : (crystalCenter ? reach * 0.85D : reach * 0.78D);
            for (int i = 0; i < spireCount; i++) {
                double ang = (Math.PI * 2.0D * i / spireCount) + (attack.ordinal() * 0.37D);
                double cos = Math.cos(ang);
                double sin = Math.sin(ang);
                double radialJitter = 0.82D + 0.32D * Math.sin(i * 2.7D);
                double bx = cos * spireRingR * radialJitter;
                double bz = sin * spireRingR * radialJitter;

                // Tendril casts curve menacingly inward like a snare cage; crystal/burst fan outward.
                double tilt = tendrilCage ? -0.34D : 0.32D + 0.14D * (i % 3 == 0 ? 1.0D : 0.0D);
                double heightBase = tendrilCage ? 4.4D : (crystalCenter ? 4.8D : 4.2D);
                double h = heightBase * (0.78D + 0.38D * ((i % 3) * 0.5D)) * grow;
                double rad = (tendrilCage ? 0.42D : 0.62D) * (0.6D + 0.4D * grow);

                drawClosedCrystalSpire(darkConsumer, consumer, pose,
                        bx, 0.0D, bz, cos * tilt, 1.0D, sin * tilt,
                        h, rad, 6, fade);
            }

            // Secondary outer ring of shorter crystal shards for expanding-ring eruptions.
            if (scale > 1.0D) {
                float outerGrow = Math.min(1.0F, 0.30F + age * 0.33F);
                double outerR = reach * scale * 0.88D;
                for (int i = 0; i < 8; i++) {
                    double ang = (Math.PI * 2.0D * i / 8.0D) + 0.39D;
                    double cos = Math.cos(ang);
                    double sin = Math.sin(ang);
                    drawClosedCrystalSpire(darkConsumer, consumer, pose,
                            cos * outerR, 0.0D, sin * outerR,
                            cos * 0.45D, 1.0D, sin * 0.45D,
                            3.4D * outerGrow, 0.52D * outerGrow, 5, fade * 0.90F);
                }
            }

            // Crisp shard burst & crackling sculk arcs during eruption peak.
            if (t < 0.60F) {
                float burstFade = 1.0F - (t / 0.60F);
                ReactionShapes.shardBurst(pose, consumer, 1.4D, reach * (0.35D + 0.55D * t),
                        1.15D, 0.22D, 10, attack.ordinal() * 31 + 7,
                        CORE_R, CORE_G, CORE_B, 0.72F * burstFade);
                int seed = (int) (time * 0.5F) + attack.ordinal() * 17;
                for (int b = 0; b < 4; b++) {
                    double a = b * Math.PI * 0.5D + time * 0.08D;
                    ReactionShapes.lightningBolt(pose, consumer,
                            0.0D, 0.6D, 0.0D,
                            Math.cos(a) * reach * 0.85D, 2.2D * grow, Math.sin(a) * reach * 0.85D,
                            0.18D, 6, 0.45D, seed + b * 13,
                            TEAL_R, TEAL_G, TEAL_B, 0.62F * burstFade);
                }
            }
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Renders one closed 3D faceted sculk crystal spire (base cap + tapered hexagonal body +
     * sharp apex pyramid) in dark abyssal obsidian wrapped with a luminous sculk-teal edge shell.
     */
    private static void drawClosedCrystalSpire(VertexConsumer darkConsumer, VertexConsumer glowConsumer,
                                               PoseStack.Pose pose,
                                               double baseX, double baseY, double baseZ,
                                               double dirX, double dirY, double dirZ,
                                               double length, double radius, int sides, float alpha) {
        if (length <= 0.08D || radius <= 0.03D || alpha <= 0.01F) {
            return;
        }
        double dLen = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        if (dLen < 1.0e-5) {
            return;
        }
        double nx = dirX / dLen;
        double ny = dirY / dLen;
        double nz = dirZ / dLen;

        double refX = Math.abs(ny) > 0.9D ? 1.0D : 0.0D;
        double refY = Math.abs(ny) > 0.9D ? 0.0D : 1.0D;
        double rx = -nz * refY;
        double ry = nz * refX;
        double rz = nx * refY - ny * refX;
        double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx /= rLen;
        ry /= rLen;
        rz /= rLen;

        double ux = ny * rz - nz * ry;
        double uy = nz * rx - nx * rz;
        double uz = nx * ry - ny * rx;

        double shoulderFrac = 0.62D;
        double shoulderR = radius * 0.68D;
        double shX = baseX + nx * (length * shoulderFrac);
        double shY = baseY + ny * (length * shoulderFrac);
        double shZ = baseZ + nz * (length * shoulderFrac);
        double tipX = baseX + nx * length;
        double tipY = baseY + ny * length;
        double tipZ = baseZ + nz * length;

        for (int i = 0; i < sides; i++) {
            double a0 = Math.PI * 2.0D * i / sides;
            double a1 = Math.PI * 2.0D * (i + 1) / sides;
            double c0 = Math.cos(a0);
            double s0 = Math.sin(a0);
            double c1 = Math.cos(a1);
            double s1 = Math.sin(a1);

            double b0x = baseX + (rx * c0 + ux * s0) * radius;
            double b0y = baseY + (ry * c0 + uy * s0) * radius;
            double b0z = baseZ + (rz * c0 + uz * s0) * radius;
            double b1x = baseX + (rx * c1 + ux * s1) * radius;
            double b1y = baseY + (ry * c1 + uy * s1) * radius;
            double b1z = baseZ + (rz * c1 + uz * s1) * radius;

            double m0x = shX + (rx * c0 + ux * s0) * shoulderR;
            double m0y = shY + (ry * c0 + uy * s0) * shoulderR;
            double m0z = shZ + (rz * c0 + uz * s0) * shoulderR;
            double m1x = shX + (rx * c1 + ux * s1) * shoulderR;
            double m1y = shY + (ry * c1 + uy * s1) * shoulderR;
            double m1z = shZ + (rz * c1 + uz * s1) * shoulderR;

            float shade = 0.72F + 0.28F * (float) (0.5D + 0.5D * Math.cos(a0 + 0.7D));
            // 1) Closed dark obsidian-sculk crystal core (shaft + apex + base cap).
            ReactionShapes.quadSingle(pose, darkConsumer,
                    b0x, b0y, b0z, b1x, b1y, b1z, m1x, m1y, m1z, m0x, m0y, m0z,
                    CRYSTAL_DARK_R * shade, CRYSTAL_DARK_G * shade, CRYSTAL_DARK_B * shade, 0.88F * alpha);
            ReactionShapes.quadSingle(pose, darkConsumer,
                    m0x, m0y, m0z, m1x, m1y, m1z, tipX, tipY, tipZ, tipX, tipY, tipZ,
                    CRYSTAL_DARK_R * shade * 1.25F, CRYSTAL_DARK_G * shade * 1.35F,
                    CRYSTAL_DARK_B * shade * 1.45F, 0.88F * alpha);
            ReactionShapes.quadSingle(pose, darkConsumer,
                    baseX, baseY, baseZ, b1x, b1y, b1z, b0x, b0y, b0z, baseX, baseY, baseZ,
                    ABYSS_R, ABYSS_G, ABYSS_B, 0.85F * alpha);

            // 2) Luminous outer sculk-teal crystalline sheen & bright apex highlight.
            double gRad = radius * 1.08D;
            double gShR = shoulderR * 1.08D;
            double gb0x = baseX + (rx * c0 + ux * s0) * gRad;
            double gb0y = baseY + (ry * c0 + uy * s0) * gRad;
            double gb0z = baseZ + (rz * c0 + uz * s0) * gRad;
            double gb1x = baseX + (rx * c1 + ux * s1) * gRad;
            double gb1y = baseY + (ry * c1 + uy * s1) * gRad;
            double gb1z = baseZ + (rz * c1 + uz * s1) * gRad;
            double gm0x = shX + (rx * c0 + ux * s0) * gShR;
            double gm0y = shY + (ry * c0 + uy * s0) * gShR;
            double gm0z = shZ + (rz * c0 + uz * s0) * gShR;
            double gm1x = shX + (rx * c1 + ux * s1) * gShR;
            double gm1y = shY + (ry * c1 + uy * s1) * gShR;
            double gm1z = shZ + (rz * c1 + uz * s1) * gShR;

            ReactionShapes.quadSingleAlpha(pose, glowConsumer,
                    gb0x, gb0y, gb0z, 0.16F * alpha * shade,
                    gb1x, gb1y, gb1z, 0.16F * alpha * shade,
                    gm1x, gm1y, gm1z, 0.42F * alpha * shade,
                    gm0x, gm0y, gm0z, 0.42F * alpha * shade,
                    TEAL_R, TEAL_G, TEAL_B);
            ReactionShapes.quadSingleAlpha(pose, glowConsumer,
                    gm0x, gm0y, gm0z, 0.42F * alpha * shade,
                    gm1x, gm1y, gm1z, 0.42F * alpha * shade,
                    tipX + nx * 0.08D, tipY + ny * 0.08D, tipZ + nz * 0.08D, 0.85F * alpha,
                    tipX + nx * 0.08D, tipY + ny * 0.08D, tipZ + nz * 0.08D, 0.85F * alpha,
                    CORE_R, CORE_G, CORE_B);
        }
    }

    private static void drawResonanceShatterAura(VertexConsumer consumer, PoseStack poseStack,
                                                 double bbWidth, float time) {
        PoseStack.Pose pose = poseStack.last();
        double baseR = bbWidth * 0.62D;
        float pulse = 0.65F + 0.25F * Mth.sin(time * 0.55F);
        // Golden-violet Eclipse shatter ring indicating cracked outer armor (0.62F vulnerability).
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

    private static void drawSonicBeam(VertexConsumer darkConsumer, VertexConsumer consumer,
                                      PoseStack poseStack, WardenDragonEntity entity,
                                      double entityX, double entityY, double entityZ,
                                      float bodyYaw, double reach, float age, float time) {
        float life = 28.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = (1.0F - t) * (1.0F - t * 0.35F);

        Vec3 mouth = WardenDragonHitVolume.mouthOrigin(Vec3.ZERO, entity.getBbHeight(), bodyYaw);
        Vec3 forward = Vec3.directionFromRotation(0.0F, bodyYaw);
        Vec3 right = new Vec3(forward.z, 0.0D, -forward.x);
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);

        // Strictly clip sonic beam against solid terrain walls (ZERO wall bleed-through!)
        Vec3 worldMouth = new Vec3(entityX + mouth.x, entityY + mouth.y, entityZ + mouth.z);
        Vec3 clippedEnd = com.ember.duality.wardendragon.VfxRayClip.clipRay(
                entity.level(), worldMouth, worldMouth.add(forward.scale(reach)),
                com.ember.duality.wardendragon.VfxRayClip.DEFAULT_WALL_PULLBACK);
        double clippedReach = Math.max(0.4D, worldMouth.distanceTo(clippedEnd));

        poseStack.pushPose();
        try {
            poseStack.translate(mouth.x, mouth.y, mouth.z);
            PoseStack.Pose pose = poseStack.last();

            // Dark abyssal contrast outer sheath so the bright core pops sharply in bright/dark arenas.
            taperedBeam(pose, darkConsumer, forward, right, up, clippedReach,
                    0.46D * fade + 0.16D, 0.68D * fade + 0.18D, 12,
                    ABYSS_R, ABYSS_G, ABYSS_B, 0.46F * fade);
            // Outer sculk-teal plasma sheath.
            taperedBeam(pose, consumer, forward, right, up, clippedReach,
                    0.38D * fade + 0.12D, 0.56D * fade + 0.14D, 12,
                    TEAL_R, TEAL_G, TEAL_B, 0.28F * fade);
            // Inner white-hot tapered core.
            taperedBeam(pose, consumer, forward, right, up, clippedReach,
                    0.18D * fade + 0.06D, 0.28D * fade + 0.08D, 12,
                    CORE_R, CORE_G, CORE_B, 0.72F * fade);

            // Twin counter-twisting bright teal-white core helices along the beam axis.
            for (int h = 0; h < 2; h++) {
                double phaseOff = h * Math.PI + time * (h == 0 ? 0.55D : -0.55D);
                beamHelix(pose, consumer, forward, right, up, clippedReach,
                        0.28D + 0.10D * fade, 0.54D * fade + 0.16D, 3.2D, 0.14D * fade + 0.04D,
                        phaseOff, 28,
                        h == 0 ? CORE_R : TEAL_R, h == 0 ? CORE_G : TEAL_G, h == 0 ? CORE_B : TEAL_B,
                        0.66F * fade);
            }

            // 7 crisp travelling sonic compression rings along the beam axis.
            for (int i = 0; i < 7; i++) {
                float ringPhase = (t * 1.65F + i / 7.0F) % 1.0F;
                double dist = 0.5D + ringPhase * Math.max(0.2D, clippedReach - 0.6D);
                double r = 0.52D + ringPhase * 0.95D;
                float alpha = 0.54F * fade * Mth.sin(ringPhase * Mth.PI);
                axisRing(pose, consumer, forward, right, up, dist, r, r + 0.16D, 20,
                        i % 2 == 0 ? CORE_R : TEAL_R, i % 2 == 0 ? CORE_G : TEAL_G,
                        i % 2 == 0 ? CORE_B : TEAL_B, alpha);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawElementalBreathCone(VertexConsumer darkConsumer, VertexConsumer consumer,
                                                PoseStack poseStack, WardenDragonEntity entity,
                                                double entityX, double entityY, double entityZ,
                                                float bodyYaw, double reach, float age, float time) {
        WardenDragonAttack breath = WardenDragonAttack.ELEMENTAL_BREATH;
        float life = breath.clip().recovery() - breath.clip().impact();
        float phase = ImpactClock.pulseAge(breath, age) / breath.sustainIntervalTicks();
        float fade = (0.78F + 0.22F * Mth.cos(phase * Mth.TWO_PI)) * Mth.clamp(life - age, 0.0F, 1.0F);

        Vec3 mouth = WardenDragonHitVolume.mouthOrigin(Vec3.ZERO, entity.getBbHeight(), bodyYaw);
        Vec3 forward = Vec3.directionFromRotation(0.0F, bodyYaw);
        Vec3 right = new Vec3(forward.z, 0.0D, -forward.x);
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);

        Vec3 worldMouth = new Vec3(entityX + mouth.x, entityY + mouth.y, entityZ + mouth.z);
        Vec3 clippedEnd = com.ember.duality.wardendragon.VfxRayClip.clipRay(
                entity.level(), worldMouth, worldMouth.add(forward.scale(reach)),
                com.ember.duality.wardendragon.VfxRayClip.DEFAULT_WALL_PULLBACK);
        double clippedReach = Math.max(0.5D, worldMouth.distanceTo(clippedEnd));
        double reachFrac = Mth.clamp(clippedReach / Math.max(0.1D, reach), 0.15D, 1.0D);

        poseStack.pushPose();
        try {
            poseStack.translate(mouth.x, mouth.y, mouth.z);
            PoseStack.Pose pose = poseStack.last();

            taperedBeam(pose, darkConsumer, forward, right, up, clippedReach,
                    0.72D, 3.20D * reachFrac, 16, ABYSS_R, ABYSS_G, ABYSS_B, 0.44F * fade);
            taperedBeam(pose, consumer, forward, right, up, clippedReach,
                    0.24D, 1.25D * reachFrac, 14, CORE_R, CORE_G, CORE_B, 0.40F * fade);
            taperedBeam(pose, consumer, forward, right, up, clippedReach,
                    0.46D, 2.25D * reachFrac, 16, TEAL_R, TEAL_G, TEAL_B, 0.22F * fade);
            taperedBeam(pose, consumer, forward, right, up, clippedReach,
                    0.70D, 3.05D * reachFrac, 16, VOID_R, VOID_G, VOID_B, 0.16F * fade);

            for (int h = 0; h < 2; h++) {
                beamHelix(pose, consumer, forward, right, up, clippedReach,
                        0.40D, 2.45D * reachFrac, 2.4D, 0.28D, time * 0.28D + h * Math.PI, 26,
                        h == 0 ? TEAL_R : VOID_R, h == 0 ? TEAL_G : VOID_G, h == 0 ? TEAL_B : VOID_B,
                        0.44F * fade);
            }

            for (int i = 0; i < 6; i++) {
                float p = (age * 0.085F + i / 6.0F) % 1.0F;
                double d = p * clippedReach;
                double r = 0.42D + p * 2.5D * reachFrac;
                axisRing(pose, consumer, forward, right, up, d, r, r + 0.18D, 18,
                        i % 2 == 0 ? TEAL_R : DEEP_R, i % 2 == 0 ? TEAL_G : DEEP_G,
                        i % 2 == 0 ? TEAL_B : DEEP_B, 0.42F * fade * (1.0F - p * 0.45F));
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void drawMeleeSweepRibbon(VertexConsumer darkConsumer, VertexConsumer consumer,
                                             PoseStack poseStack, WardenDragonAttack attack,
                                             double bbHeight, float bodyYaw, double reach, float age) {
        float life = Math.min(16, attack.clip().recovery() - attack.clip().impact());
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
        double y = Math.max(0.85D, bbHeight * attack.originHeightFraction());

        PoseStack.Pose pose = poseStack.last();

        if (attack == WardenDragonAttack.BITE || attack == WardenDragonAttack.STONE_GRAB) {
            // Twin converging upper/lower sculk jaw-snap crescents.
            double jawSpread = (1.0D - t) * 1.15D;
            ReactionShapes.curvedRibbon(pose, consumer, y + jawSpread, reach * 0.92D, 0.95D,
                    start, sweep, 0.26D, 18, TEAL_R, TEAL_G, TEAL_B, 0.65F * fade);
            ReactionShapes.curvedRibbon(pose, consumer, Math.max(0.3D, y - jawSpread * 0.6D),
                    reach * 0.95D, 0.70D, start, sweep, -0.22D, 18, CORE_R, CORE_G, CORE_B, 0.84F * fade);
            return;
        }

        // Double-layered razor crescent slash: dark abyssal shadow trail + sculk-teal crescent +
        // blazing white-hot outer edge, contained inside the authored attack radius.
        double tilt = sweepSign * 0.22D;
        double waveReach = reach * (0.94D + 0.06D * t);
        ReactionShapes.curvedRibbon(pose, darkConsumer, y - 0.10D, reach * 0.94D,
                Math.max(1.1D, reach * 0.26D), start, sweep, tilt, 22,
                ABYSS_R, ABYSS_G, ABYSS_B, 0.50F * fade);
        ReactionShapes.curvedRibbon(pose, consumer, y, waveReach * 0.96D,
                Math.max(1.0D, reach * 0.28D), start, sweep, tilt, 22,
                TEAL_R, TEAL_G, TEAL_B, 0.64F * fade);
        ReactionShapes.arc(pose, consumer, y + 0.08D, waveReach, Math.max(0.7D, reach * 0.22D),
                start, sweep, 22, TEAL_R, TEAL_G, TEAL_B, 0.44F * fade);

        double leadStart = sweepSign > 0.0D
                ? start + sweep * Mth.clamp(t * 0.65F, 0.0F, 0.55F)
                : start;
        double leadSweep = sweep * 0.55D;
        ReactionShapes.curvedRibbon(pose, consumer, y + 0.22D, waveReach, 0.55D,
                leadStart, leadSweep, tilt * 1.15D, 16, CORE_R, CORE_G, CORE_B, 0.92F * fade);
    }

    /**
     * Enraged Ultimate {@code WORLD_BREAK}: colossal 45m Sculk-Void Sky Pillar + 3 spiraling
     * abyssal helices + twin expanding seismic fissure rings + crackling sculk shock arcs +
     * cataclysmic shockwave dome.
     */
    private static void drawWorldBreakImpact(VertexConsumer darkConsumer, VertexConsumer consumer,
                                             PoseStack poseStack, WardenDragonEntity entity,
                                             double entityX, double entityY, double entityZ,
                                             double reach, float age, float time) {
        var clip = WardenDragonAttack.WORLD_BREAK.clip();
        float life = clip.recovery() - clip.impact();
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = 1.0F - t * t;
        float pillarGrow = Math.min(1.0F, age / 6.0F);
        PoseStack.Pose pose = poseStack.last();

        // 1) Ceiling-clipped Sculk-Void Sky Pillar (stops cleanly at dungeon ceilings/roofs!)
        double maxCeilH = com.ember.duality.wardendragon.VfxRayClip.clipVerticalHeight(
                entity.level(), entityX, entityY, entityZ, 45.0D);
        double pillarH = maxCeilH * pillarGrow;
        double coreR = (1.6D + 1.4D * (1.0D - t)) * (0.4D + 0.6D * pillarGrow);
        double midR = coreR * 1.75D;
        double outerR = coreR * 2.65D;

        ReactionShapes.cylinderWall(pose, darkConsumer, 0.0D, pillarH, midR * 0.92D, 20,
                ABYSS_R, ABYSS_G, ABYSS_B, 0.56F * fade);
        ReactionShapes.cylinderWall(pose, consumer, 0.0D, pillarH, coreR, 20,
                CORE_R, CORE_G, CORE_B, 0.66F * fade);
        ReactionShapes.cylinderWall(pose, consumer, 0.0D, pillarH * 0.96D, midR, 22,
                TEAL_R, TEAL_G, TEAL_B, 0.30F * fade);
        ReactionShapes.cylinderWall(pose, consumer, 0.0D, pillarH * 0.90D, outerR, 24,
                VOID_R, VOID_G, VOID_B, 0.18F * fade);

        // 2) 3 Spiraling Abyssal Helices winding up the 45m pillar.
        for (int h = 0; h < 3; h++) {
            double startAng = time * (h == 1 ? -0.18D : 0.22D) + h * (Math.PI * 2.0D / 3.0D);
            ReactionShapes.helixRibbon(pose, consumer, 0.5D, pillarH * 0.94D,
                    outerR * (1.15D + 0.25D * h), outerR * 1.85D,
                    3.5D, 0.58D * fade + 0.18D, startAng, 36,
                    h == 0 ? CORE_R : (h == 1 ? TEAL_R : VOID_R),
                    h == 0 ? CORE_G : (h == 1 ? TEAL_G : VOID_G),
                    h == 0 ? CORE_B : (h == 1 ? TEAL_B : VOID_B),
                    0.56F * fade);
        }

        // 3) Cataclysmic expanding dome.
        double domeR = reach * Math.min(1.0D, 0.32D + 1.8D * t);
        hemisphere(pose, consumer, domeR, 10, 20, TEAL_R, TEAL_G, TEAL_B, 0.14F * fade);
        hemisphere(pose, consumer, domeR * 0.78D, 8, 16, VOID_R, VOID_G, VOID_B, 0.10F * fade);

        // 4) Twin expanding seismic fissure rings + feathered ground halo.
        double r1 = reach * Math.min(0.94D, 0.22D + 1.10D * t);
        double r2 = reach * Math.min(1.0D, 0.38D + 1.85D * t);
        ReactionShapes.softHaloRing(pose, consumer, GROUND_LIFT + 0.01D,
                Math.max(0.1D, r1 - 1.5D), r1 + 0.7D, 48, TEAL_R, TEAL_G, TEAL_B, 0.62F * fade);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.04D,
                Math.max(0.1D, r1 - 0.65D), r1, 48, CORE_R, CORE_G, CORE_B, 0.74F * fade);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.02D,
                Math.max(0.1D, r2 - 0.55D), r2, 52, VOID_R, VOID_G, VOID_B, 0.52F * fade);

        // 5) 6 Lightning-like sculk shock arcs snapping from the sky pillar to the fissure ring.
        int boltSeed = (int) (time * 0.5F) * 19;
        for (int b = 0; b < 6; b++) {
            double ang = (Math.PI * 2.0D * b / 6.0D) + time * 0.05D;
            double boltH = 8.0D + (b % 3) * 6.5D;
            ReactionShapes.lightningBolt(pose, consumer,
                    Math.cos(ang) * coreR, boltH, Math.sin(ang) * coreR,
                    Math.cos(ang) * r1 * 0.95D, GROUND_LIFT + 0.4D, Math.sin(ang) * r1 * 0.95D,
                    0.32D * fade + 0.08D, 8, 1.1D, boltSeed + b * 23,
                    TEAL_R, TEAL_G, TEAL_B, 0.78F * fade);
        }
    }

    private static void drawRadialShockwave(VertexConsumer consumer, PoseStack poseStack,
                                            WardenDragonAttack attack, double reach,
                                            double secondaryReachScale, float age, float time) {
        float life = 24.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = 1.0F - t;
        PoseStack.Pose pose = poseStack.last();

        double maxR = reach * Math.max(1.0D, secondaryReachScale);
        double r = Math.max(0.4D, maxR * (0.20D + 0.88D * t));
        ReactionShapes.softHaloRing(pose, consumer, GROUND_LIFT + 0.02D,
                Math.max(0.05D, r - 1.1D), r + 0.35D, 40, TEAL_R, TEAL_G, TEAL_B, 0.50F * fade);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.04D,
                Math.max(0.05D, r - 0.48D), r, 40, CORE_R, CORE_G, CORE_B, 0.62F * fade);
        hemisphere(pose, consumer, r * 0.72D, 7, 16, TEAL_R, TEAL_G, TEAL_B, 0.10F * fade);

        if (attack == WardenDragonAttack.DIVE_IMPACT
                || attack == WardenDragonAttack.GROUND_POUND
                || attack == WardenDragonAttack.PUNISHMENT_SWEEP) {
            ReactionShapes.shardBurst(pose, consumer, 1.0D, r * 0.82D, 1.1D, 0.22D, 10,
                    attack.ordinal() * 17 + 5, CORE_R, CORE_G, CORE_B, 0.58F * fade);
            int seed = (int) (time * 0.5F) + attack.ordinal() * 11;
            for (int b = 0; b < 4; b++) {
                double a = b * Math.PI * 0.5D + 0.4D;
                ReactionShapes.lightningBolt(pose, consumer,
                        0.0D, 0.8D, 0.0D,
                        Math.cos(a) * r * 0.9D, 0.4D, Math.sin(a) * r * 0.9D,
                        0.20D, 6, 0.55D, seed + b * 7,
                        TEAL_R, TEAL_G, TEAL_B, 0.55F * fade);
            }
        }
    }

    private static void drawPhaseTransition(VertexConsumer darkConsumer, VertexConsumer consumer,
                                            PoseStack poseStack, double bbWidth,
                                            float age, float time) {
        float life = 36.0F;
        if (age > life) {
            return;
        }
        float t = age / life;
        float fade = 1.0F - t;
        PoseStack.Pose pose = poseStack.last();

        double innerR = bbWidth * 0.22D * (1.0D - t * 0.50D);
        double outerR = bbWidth * 0.50D * (1.0D - t * 0.30D);
        double pillarH = 28.0D * Math.min(1.0D, 0.35D + t * 1.4D);
        ReactionShapes.cylinderWall(pose, darkConsumer, 0.0D, pillarH * 0.95D, outerR * 0.72D, 18,
                ABYSS_R, ABYSS_G, ABYSS_B, 0.38F * fade);
        ReactionShapes.cylinderWall(pose, consumer, 0.0D, pillarH, innerR, 18,
                CORE_R, CORE_G, CORE_B, 0.42F * fade);
        ReactionShapes.cylinderWall(pose, consumer, 0.0D, pillarH * 0.92D, outerR, 20,
                TEAL_R, TEAL_G, TEAL_B, 0.20F * fade);
        ReactionShapes.helixRibbon(pose, consumer, 0.4D, pillarH * 0.88D,
                outerR * 1.1D, outerR * 1.6D, 2.5D, 0.42D, time * 0.22D, 28,
                VOID_R, VOID_G, VOID_B, 0.46F * fade);

        double ring1 = bbWidth * (0.6D + 1.9D * t);
        double ring2 = bbWidth * (0.4D + 2.7D * t);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.04D,
                Math.max(0.1D, ring1 - 0.45D), ring1, 40, CORE_R, CORE_G, CORE_B, 0.58F * fade);
        ReactionShapes.ring(pose, consumer, GROUND_LIFT + 0.02D,
                Math.max(0.1D, ring2 - 0.38D), ring2, 44, TEAL_R, TEAL_G, TEAL_B, 0.40F * fade);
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

    /** Spiraling ribbon winding along a directional beam/breath axis. */
    private static void beamHelix(PoseStack.Pose pose, VertexConsumer consumer,
                                  Vec3 forward, Vec3 right, Vec3 up,
                                  double length, double r0, double r1,
                                  double turns, double width, double phaseOffset, int segments,
                                  float red, float green, float blue, float alpha) {
        double halfW = width * 0.5D;
        for (int i = 0; i < segments; i++) {
            double u0 = (double) i / segments;
            double u1 = (double) (i + 1) / segments;
            double ang0 = phaseOffset + Math.PI * 2.0D * turns * u0;
            double ang1 = phaseOffset + Math.PI * 2.0D * turns * u1;
            double rad0 = r0 + (r1 - r0) * u0;
            double rad1 = r0 + (r1 - r0) * u1;
            double d0 = length * u0;
            double d1 = length * u1;

            double c0 = Math.cos(ang0);
            double s0 = Math.sin(ang0);
            double c1 = Math.cos(ang1);
            double s1 = Math.sin(ang1);

            double px0 = forward.x * d0 + (right.x * c0 + up.x * s0) * rad0;
            double py0 = forward.y * d0 + (right.y * c0 + up.y * s0) * rad0;
            double pz0 = forward.z * d0 + (right.z * c0 + up.z * s0) * rad0;

            double px1 = forward.x * d1 + (right.x * c1 + up.x * s1) * rad1;
            double py1 = forward.y * d1 + (right.y * c1 + up.y * s1) * rad1;
            double pz1 = forward.z * d1 + (right.z * c1 + up.z * s1) * rad1;

            double ox0 = (right.x * c0 + up.x * s0) * halfW;
            double oy0 = (right.y * c0 + up.y * s0) * halfW;
            double oz0 = (right.z * c0 + up.z * s0) * halfW;

            double ox1 = (right.x * c1 + up.x * s1) * halfW;
            double oy1 = (right.y * c1 + up.y * s1) * halfW;
            double oz1 = (right.z * c1 + up.z * s1) * halfW;

            float a0 = alpha * (float) Math.sin(Math.PI * u0);
            float a1 = alpha * (float) Math.sin(Math.PI * u1);

            ReactionShapes.quadSingleAlpha(pose, consumer,
                    px0 - ox0, py0 - oy0, pz0 - oz0, a0,
                    px0 + ox0, py0 + oy0, pz0 + oz0, a0,
                    px1 + ox1, py1 + oy1, pz1 + oz1, a1,
                    px1 - ox1, py1 - oy1, pz1 - oz1, a1,
                    red, green, blue);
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
