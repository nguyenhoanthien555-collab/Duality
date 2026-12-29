package com.ember.duality.element.projectile.client;

import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.projectile.ProjectileDefinition;
import com.ember.duality.element.projectile.SkillProjectile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import javax.annotation.Nonnull;

/**
 * Coded-geometry 3D renderer giving all 14 Duality projectiles bespoke silhouettes aligned to
 * flight direction, paired with smooth tapered ribbon trails via {@link ProjectileTrailRenderer}.
 * Works identically at {@code Particles: Minimal} and stays crisp and non-blinding.
 */
public class ProjectileRenderer extends EntityRenderer<SkillProjectile> {

    private static final ResourceLocation DEFAULT_TEXTURE =
            new ResourceLocation("minecraft", "textures/item/fire_charge.png");

    public ProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(
            @Nonnull SkillProjectile entity,
            float yaw,
            float partialTicks,
            @Nonnull PoseStack poseStack,
            @Nonnull MultiBufferSource buffer,
            int packedLight
    ) {
        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.PROJECTILE_RENDER)) {
            super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);

            String style = resolveStyle(entity);
            float time = entity.tickCount + partialTicks;
            Vec3 vel = entity.getDeltaMovement();
            if (vel.lengthSqr() < 1.0e-5) {
                vel = entity.getLookAngle();
            }
            if (vel.lengthSqr() < 1.0e-5) {
                vel = new Vec3(0.0, 0.0, 1.0);
            }
            Vec3 dir = vel.normalize();
            float yawDeg = (float) (Mth.atan2(dir.x, dir.z) * (180.0 / Math.PI));
            double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
            float pitchDeg = (float) -(Mth.atan2(dir.y, horiz) * (180.0 / Math.PI));

            ProjectileTrailRenderer.recordSample(entity, partialTicks);
            Quaternionf camRot = this.entityRenderDispatcher.cameraOrientation();
            Vec3 entPos = new Vec3(
                    Mth.lerp(partialTicks, entity.xOld, entity.getX()),
                    Mth.lerp(partialTicks, entity.yOld, entity.getY()),
                    Mth.lerp(partialTicks, entity.zOld, entity.getZ()));

            // Pass 1: dark cores (shadow_bolt, void_orb, rock_spike) and dark trail ribbon.
            boolean hasDark = "shadow_bolt".equals(style) || "void_orb".equals(style) || "rock_spike".equals(style);
            if (hasDark) {
                VertexConsumer dark = buffer.getBuffer(ReactionRenderTypes.REACTION_DARK_CORE);
                ProjectileTrailRenderer.renderDarkTrail(entity, style, entPos, poseStack.last(), dark);
                poseStack.pushPose();
                poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg));
                poseStack.mulPose(Axis.XP.rotationDegrees(pitchDeg));
                renderDarkBody(poseStack.last(), dark, style, time);
                poseStack.popPose();
            }

            // Pass 2: true alpha-weighted additive trail ribbon + glowing body.
            VertexConsumer glow = buffer.getBuffer(ReactionRenderTypes.REACTION_GLOW);
            ProjectileTrailRenderer.renderGlowTrail(entity, style, entPos, poseStack.last(), glow);

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitchDeg));
            renderGlowBody(poseStack.last(), glow, style, entity.getId(), time);
            poseStack.popPose();

            // Subtle camera-facing spark heart for bright orb projectiles.
            if ("fireball".equals(style) || "lightning_orb".equals(style) || "magic_missile".equals(style)) {
                float[] rgb = ProjectileTrailRenderer.colorForStyle(style);
                ReactionShapes.billboard(poseStack.last(), glow, camRot, 0.0,
                        "fireball".equals(style) ? 0.20 : 0.14,
                        (rgb[0] + 1.0f) * 0.5f, (rgb[1] + 1.0f) * 0.5f, (rgb[2] + 1.0f) * 0.5f, 0.30f);
            }
        }
    }

    private static void renderDarkBody(PoseStack.Pose pose, VertexConsumer dark, String style, float time) {
        switch (style) {
            case "shadow_bolt" -> ReactionShapes.crystalSpike(pose, dark,
                    0.0, 0.0, -0.20, 0.0, 0.0, 1.0,
                    0.56, 0.11, 5, 0.04f, 0.01f, 0.08f, 0.85f);
            case "void_orb" -> {
                ReactionShapes.sphereShellSingle(pose, dark, 0.0, 0.18, 6, 10,
                        0.02f, 0.01f, 0.05f, 0.86f);
                ReactionShapes.softHaloDisc(pose, dark, 0.0, 0.24, 14,
                        0.03f, 0.01f, 0.06f, 0.45f);
            }
            case "rock_spike" -> ReactionShapes.crystalSpike(pose, dark,
                    0.0, 0.0, -0.22, 0.0, 0.0, 1.0,
                    0.62, 0.16, 5, 0.16f, 0.13f, 0.11f, 0.88f);
            default -> {}
        }
    }

    private static void renderGlowBody(PoseStack.Pose pose, VertexConsumer glow,
                                       String style, int entityId, float time) {
        switch (style) {
            case "fireball" -> {
                ReactionShapes.sphereShellSingle(pose, glow, 0.0, 0.20, 6, 10,
                        1.00f, 0.52f, 0.10f, 0.36f);
                ReactionShapes.sphereShellSingle(pose, glow, 0.0, 0.12, 5, 8,
                        1.00f, 0.88f, 0.42f, 0.42f);
                ReactionShapes.curvedRibbon(pose, glow, 0.0, 0.24, 0.08,
                        time * 0.45, Math.PI * 0.8, 0.5, 9, 1.00f, 0.38f, 0.05f, 0.28f);
                ReactionShapes.curvedRibbon(pose, glow, 0.0, 0.24, 0.08,
                        -time * 0.45 + Math.PI, Math.PI * 0.8, -0.5, 9, 1.00f, 0.62f, 0.12f, 0.24f);
            }
            case "ice_spear" -> {
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.32, 0.0, 0.0, 1.0,
                        0.82, 0.10, 4, 0.62f, 0.94f, 1.00f, 0.40f);
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.04, 0.35, 0.18, -0.8,
                        0.28, 0.04, 3, 0.82f, 1.00f, 1.00f, 0.30f);
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.04, -0.35, -0.18, -0.8,
                        0.28, 0.04, 3, 0.82f, 1.00f, 1.00f, 0.30f);
            }
            case "chain_bolt" -> {
                int seed = entityId * 17 + (int) time * 13;
                ReactionShapes.bipyramid(pose, glow, 0.0, 0.0, 0.08,
                        0.08, 0.16, 4, time * 0.5, 0.72f, 0.94f, 1.00f, 0.42f);
                ReactionShapes.lightningBolt(pose, glow,
                        0.0, 0.0, -0.34, 0.0, 0.0, 0.28,
                        0.055, 4, 0.10, seed, 0.55f, 0.88f, 1.00f, 0.40f);
            }
            case "lightning_orb" -> {
                int seed = entityId * 23 + (int) time * 11;
                ReactionShapes.sphereShellSingle(pose, glow, 0.0, 0.18, 6, 10,
                        0.58f, 0.88f, 1.00f, 0.30f);
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.4 + Math.PI * 2 * i / 3.0;
                    ReactionShapes.lightningBolt(pose, glow,
                            0.0, 0.0, 0.0,
                            Math.cos(a) * 0.32, Math.sin(a * 1.4) * 0.22, Math.sin(a) * 0.32,
                            0.035, 3, 0.07, seed + i * 29, 0.92f, 0.98f, 0.55f, 0.36f);
                }
            }
            case "water_blade" -> {
                ReactionShapes.curvedRibbon(pose, glow, 0.0, 0.34, 0.16,
                        -Math.PI * 0.42, Math.PI * 0.84, 0.08, 12, 0.24f, 0.76f, 1.00f, 0.36f);
                ReactionShapes.curvedRibbon(pose, glow, 0.0, 0.30, 0.08,
                        -Math.PI * 0.38, Math.PI * 0.76, -0.05, 10, 0.72f, 0.96f, 1.00f, 0.28f);
            }
            case "wind_blade" -> {
                ReactionShapes.curvedRibbon(pose, glow, 0.0, 0.40, 0.13,
                        -Math.PI * 0.45, Math.PI * 0.90, 0.18, 12, 0.76f, 0.98f, 0.90f, 0.34f);
                ReactionShapes.curvedRibbon(pose, glow, 0.04, 0.32, 0.07,
                        -Math.PI * 0.36, Math.PI * 0.72, -0.18, 10, 0.90f, 1.00f, 0.96f, 0.22f);
            }
            case "rock_spike" -> {
                // Warm amber edge sheen over the dark basalt spike.
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.22, 0.0, 0.0, 1.0,
                        0.66, 0.175, 5, 0.85f, 0.62f, 0.28f, 0.22f);
            }
            case "poison_dart" -> {
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.24, 0.0, 0.0, 1.0,
                        0.58, 0.065, 4, 0.64f, 0.96f, 0.22f, 0.40f);
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.10, 0.35, 0.0, -0.9,
                        0.18, 0.025, 3, 0.56f, 0.24f, 0.82f, 0.28f);
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.10, -0.35, 0.0, -0.9,
                        0.18, 0.025, 3, 0.56f, 0.24f, 0.82f, 0.28f);
            }
            case "thorn_whip" -> {
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.30, 0.0, 0.0, 1.0,
                        0.72, 0.07, 4, 0.34f, 0.84f, 0.32f, 0.34f);
                ReactionShapes.helixRibbon(pose, glow, -0.16, 0.16, 0.09, 0.09,
                        1.4, 0.04, time * 0.4, 12, 0.52f, 0.96f, 0.40f, 0.30f);
            }
            case "holy_arrow" -> {
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.32, 0.0, 0.0, 1.0,
                        0.78, 0.06, 4, 1.00f, 0.94f, 0.62f, 0.42f);
                ReactionShapes.quadSingle(pose, glow,
                        0.0, 0.0, -0.34, 0.0, 0.13, -0.38,
                        0.0, 0.02, -0.18, 0.0, 0.0, -0.22,
                        1.00f, 0.98f, 0.82f, 0.32f);
                ReactionShapes.quadSingle(pose, glow,
                        0.0, 0.0, -0.34, 0.13, 0.0, -0.38,
                        0.02, 0.0, -0.18, 0.0, 0.0, -0.22,
                        1.00f, 0.98f, 0.82f, 0.32f);
            }
            case "radiant_beam" -> {
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.52, 0.0, 0.0, 1.0,
                        1.15, 0.075, 5, 1.00f, 0.97f, 0.78f, 0.42f);
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.44, 0.0, 0.0, 1.0,
                        0.96, 0.13, 5, 1.00f, 0.88f, 0.48f, 0.22f);
            }
            case "shadow_bolt" -> {
                // Indigo-violet glow rim hugging the pitch-black dart.
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.22, 0.0, 0.0, 1.0,
                        0.60, 0.125, 5, 0.64f, 0.24f, 0.96f, 0.30f);
            }
            case "void_orb" -> {
                // Tilted violet accretion ring hugging the obsidian sphere.
                ReactionShapes.curvedRibbon(pose, glow, 0.0, 0.28, 0.07,
                        time * 0.32, Math.PI * 1.4, 0.48, 14, 0.68f, 0.24f, 0.98f, 0.34f);
                ReactionShapes.curvedRibbon(pose, glow, 0.0, 0.24, 0.045,
                        -time * 0.28 + Math.PI, Math.PI * 1.2, -0.48, 12, 0.42f, 0.78f, 1.00f, 0.22f);
            }
            default -> {
                // magic_missile (and fallback): sleek violet-cyan arcane diamond.
                ReactionShapes.bipyramid(pose, glow, 0.0, 0.0, 0.04,
                        0.10, 0.18, 4, time * 0.35, 0.74f, 0.56f, 1.00f, 0.40f);
                ReactionShapes.crystalSpike(pose, glow,
                        0.0, 0.0, -0.24, 0.0, 0.0, 1.0,
                        0.48, 0.06, 4, 0.48f, 0.88f, 1.00f, 0.28f);
            }
        }
    }

    static String resolveStyle(@Nonnull SkillProjectile entity) {
        ProjectileDefinition def = entity.getDefinition();
        if (def != null) {
            String path = def.getId().getPath();
            return switch (path) {
                case "fireball", "ice_spear", "chain_bolt", "lightning_orb",
                        "water_blade", "wind_blade", "rock_spike", "poison_dart",
                        "thorn_whip", "holy_arrow", "radiant_beam", "shadow_bolt",
                        "void_orb", "magic_missile" -> path;
                default -> styleFromTags(def);
            };
        }
        return "magic_missile";
    }

    private static String styleFromTags(ProjectileDefinition def) {
        for (String tag : def.getTags()) {
            return switch (tag) {
                case "fire" -> "fireball";
                case "ice" -> "ice_spear";
                case "lightning" -> "chain_bolt";
                case "water" -> "water_blade";
                case "wind" -> "wind_blade";
                case "earth" -> "rock_spike";
                case "poison" -> "poison_dart";
                case "nature" -> "thorn_whip";
                case "holy", "light" -> "holy_arrow";
                case "shadow" -> "shadow_bolt";
                case "darkness" -> "void_orb";
                default -> "magic_missile";
            };
        }
        return "magic_missile";
    }

    @Nonnull
    @Override
    public ResourceLocation getTextureLocation(@Nonnull SkillProjectile entity) {
        return DEFAULT_TEXTURE;
    }
}
