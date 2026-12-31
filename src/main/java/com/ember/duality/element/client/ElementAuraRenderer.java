package com.ember.duality.element.client;

import com.ember.duality.Duality;
import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.element.network.AfflictionSnapshot;
import com.ember.duality.element.network.ClientElementCache;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Coded-geometry 3D aura renderer for all nine elements.
 *
 * <p>Replaces the old particle-based aura emitter (which vanished on {@code Particles: Minimal}
 * and spammed fat {@code POOF}/{@code CLOUD}/{@code INSTANT_EFFECT} sprites) with sleek,
 * silhouette-hugging geometry drawn through {@link ReactionRenderTypes#REACTION_DARK_CORE} and
 * {@link ReactionRenderTypes#REACTION_GLOW}. Multiple simultaneous elements separate cleanly into
 * staggered radius and vertical bands so stacks stay legible without becoming a visual blob.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ElementAuraRenderer {

    private static final double MAX_RENDER_DISTANCE_SQR = 32.0 * 32.0;
    private static final int MAX_ENTITIES = 48;

    private record AuraTarget(LivingEntity entity, List<AfflictionSnapshot> afflictions) {}

    private static final List<AuraTarget> TARGET_BUFFER = new ArrayList<>(MAX_ENTITIES);

    private ElementAuraRenderer() {}

    /** Clears transient frame scratch state (called on logout and dimension change). */
    public static void clear() {
        TARGET_BUFFER.clear();
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (!ClientElementCache.hasAnyAfflictions()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            TARGET_BUFFER.clear();
            return;
        }

        Vec3 camPos = event.getCamera().getPosition();
        TARGET_BUFFER.clear();

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (TARGET_BUFFER.size() >= MAX_ENTITIES) break;
            if (!(entity instanceof LivingEntity living) || !living.isAlive()) continue;
            if (living.distanceToSqr(camPos) > MAX_RENDER_DISTANCE_SQR) continue;

            List<AfflictionSnapshot> afflictions = ClientElementCache.getAfflictions(living.getUUID());
            if (afflictions.isEmpty()) {
                afflictions = ClientElementCache.getAfflictions(living.getId());
            }
            if (afflictions.isEmpty()) continue;

            TARGET_BUFFER.add(new AuraTarget(living, afflictions));
        }

        if (TARGET_BUFFER.isEmpty()) return;

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partial = event.getPartialTick();
        float gameTime = mc.level.getGameTime() + partial;

        // Pass 1: dark cores & subtle daylight contrast backing so all elements pop cleanly against bright stone too.
        boolean drewDark = false;
        VertexConsumer dark = null;
        for (AuraTarget target : TARGET_BUFFER) {
            LivingEntity living = target.entity();
            List<AfflictionSnapshot> afflictions = target.afflictions();
            double ex = Mth.lerp(partial, living.xOld, living.getX()) - camPos.x;
            double ey = Mth.lerp(partial, living.yOld, living.getY()) - camPos.y;
            double ez = Mth.lerp(partial, living.zOld, living.getZ()) - camPos.z;
            double height = living.getBbHeight();
            double baseRadius = Math.max(0.36, living.getBbWidth() * 0.56 + 0.14);
            float time = gameTime + (living.getId() & 31) * 1.37f;

            for (int i = 0; i < afflictions.size(); i++) {
                String elem = afflictions.get(i).elementId().getPath();
                if (!drewDark) {
                    dark = buffers.getBuffer(ReactionRenderTypes.REACTION_DARK_CORE);
                    drewDark = true;
                }
                double radius = baseRadius + i * 0.09;
                double bandY = height * (0.50 + 0.15 * (i % 3));
                poseStack.pushPose();
                poseStack.translate(ex, ey, ez);
                renderDarkAura(poseStack.last(), dark, elem, radius, height, bandY, time);
                poseStack.popPose();
            }
        }
        if (drewDark) {
            buffers.endBatch(ReactionRenderTypes.REACTION_DARK_CORE);
        }

        // Pass 2: soft alpha-weighted additive aura geometry (chest/shoulder bands, crisp daylight readability).
        VertexConsumer glow = buffers.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        for (AuraTarget target : TARGET_BUFFER) {
            LivingEntity living = target.entity();
            List<AfflictionSnapshot> afflictions = target.afflictions();
            double ex = Mth.lerp(partial, living.xOld, living.getX()) - camPos.x;
            double ey = Mth.lerp(partial, living.yOld, living.getY()) - camPos.y;
            double ez = Mth.lerp(partial, living.zOld, living.getZ()) - camPos.z;
            double height = living.getBbHeight();
            double baseRadius = Math.max(0.36, living.getBbWidth() * 0.56 + 0.14);
            float time = gameTime + (living.getId() & 31) * 1.37f;
            int seed = living.getId() * 37;

            poseStack.pushPose();
            poseStack.translate(ex, ey, ez);
            for (int i = 0; i < afflictions.size(); i++) {
                String elem = afflictions.get(i).elementId().getPath();
                double radius = baseRadius + i * 0.09;
                double bandY = height * (0.50 + 0.15 * (i % 3));
                renderGlowAura(poseStack.last(), glow, elem, radius, height, bandY, time, seed + i * 19);
            }
            poseStack.popPose();
        }
        buffers.endBatch(ReactionRenderTypes.REACTION_GLOW);
        TARGET_BUFFER.clear();
    }

    private static void renderDarkAura(PoseStack.Pose pose, VertexConsumer dark, String element,
                                       double radius, double height, double bandY, float time) {
        switch (element) {
            case "fire" -> {
                for (int i = 0; i < 2; i++) {
                    double a = time * 0.14 + Math.PI * i;
                    double y = bandY + 0.10 * Mth.sin(time * 0.16f + i * 3.1f);
                    ReactionShapes.curvedRibbon(pose, dark, y, radius - 0.01, 0.095,
                            a, Math.PI * 0.65, 0.36, 9,
                            0.78f, 0.20f, 0.02f, 0.42f);
                }
            }
            case "water" -> {
                double y = bandY + 0.05 * Mth.sin(time * 0.12f);
                ReactionShapes.softHaloRing(pose, dark, y, radius - 0.09, radius + 0.09, 18,
                        0.06f, 0.36f, 0.72f, 0.36f);
            }
            case "ice" -> {
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.06 + Math.PI * 2 * i / 3.0;
                    double y = bandY + 0.16 + 0.08 * Mth.sin(time * 0.10f + i * 2.0f);
                    ReactionShapes.bipyramid(pose, dark,
                            Math.cos(a) * radius, y, Math.sin(a) * radius,
                            0.058, 0.105, 4, a * 1.5,
                            0.32f, 0.76f, 0.96f, 0.46f);
                }
            }
            case "nature" -> {
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.08 + Math.PI * 2 * i / 3.0;
                    double y = height * 0.35 + ((time * 0.04 + i * 0.33) % 1.0) * (height * 0.52);
                    ReactionShapes.bipyramid(pose, dark,
                            Math.cos(a) * radius, y, Math.sin(a) * radius,
                            0.052, 0.082, 4, a,
                            0.10f, 0.56f, 0.16f, 0.48f);
                }
            }
            case "earth" -> {
                // Three angular basalt stone shards orbiting at waist/chest height.
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.055 + Math.PI * 2 * i / 3.0;
                    double bob = 0.05 * Mth.sin(time * 0.10f + i * 2.1f);
                    ReactionShapes.bipyramid(pose, dark,
                            Math.cos(a) * radius, bandY - 0.18 + bob, Math.sin(a) * radius,
                            0.085, 0.125, 5, a,
                            0.12f, 0.09f, 0.07f, 0.80f);
                }
            }
            case "darkness" -> {
                // Sleek ink-black orbiting crescents around chest/shoulder height.
                double y = Math.min(height * 0.80, Math.max(height * 0.48, bandY));
                ReactionShapes.curvedRibbon(pose, dark, y, radius + 0.04, 0.115,
                        time * 0.09, Math.PI * 0.88, 0.32, 10,
                        0.03f, 0.01f, 0.06f, 0.78f);
                ReactionShapes.curvedRibbon(pose, dark, y + 0.12, radius + 0.04, 0.095,
                        time * 0.09 + Math.PI, Math.PI * 0.78, -0.30, 10,
                        0.03f, 0.01f, 0.06f, 0.72f);
            }
            case "wind" -> {
                ReactionShapes.curvedRibbon(pose, dark, bandY, radius + 0.03, 0.08,
                        time * 0.19, Math.PI * 0.88, 0.42, 10,
                        0.28f, 0.62f, 0.58f, 0.34f);
            }
            default -> {}
        }
    }

    private static void renderGlowAura(PoseStack.Pose pose, VertexConsumer glow, String element,
                                       double radius, double height, double bandY, float time, int seed) {
        float breathe = 0.5f + 0.5f * Mth.sin(time * 0.14f);
        switch (element) {
            case "fire" -> {
                // Orbiting flame wisps + tiny rising ember flecks.
                for (int i = 0; i < 2; i++) {
                    double a = time * 0.14 + Math.PI * i;
                    double y = bandY + 0.10 * Mth.sin(time * 0.16f + i * 3.1f);
                    ReactionShapes.curvedRibbon(pose, glow, y, radius, 0.105,
                            a, Math.PI * 0.68, 0.36, 9,
                            1.00f, 0.44f, 0.08f, 0.38f + 0.08f * breathe);
                    ReactionShapes.bipyramid(pose, glow,
                            Math.cos(a + 0.6) * radius, y + 0.18, Math.sin(a + 0.6) * radius,
                            0.042, 0.072, 4, a,
                            1.00f, 0.74f, 0.20f, 0.42f);
                }
            }
            case "water" -> {
                // Slim undulating aqua hydro-ring + tiny droplet diamonds.
                double y = bandY + 0.05 * Mth.sin(time * 0.12f);
                ReactionShapes.softHaloRing(pose, glow, y, radius - 0.09, radius + 0.09, 18,
                        0.20f, 0.74f, 1.00f, 0.34f + 0.08f * breathe);
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.09 + Math.PI * 2 * i / 3.0;
                    ReactionShapes.bipyramid(pose, glow,
                            Math.cos(a) * radius, y + 0.16 + 0.05 * Mth.sin(time * 0.18f + i),
                            Math.sin(a) * radius, 0.038, 0.062, 4, a,
                            0.46f, 0.90f, 1.00f, 0.38f);
                }
            }
            case "ice" -> {
                // Three crisp orbiting faceted frost crystals at chest height.
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.06 + Math.PI * 2 * i / 3.0;
                    double y = bandY + 0.16 + 0.08 * Mth.sin(time * 0.10f + i * 2.0f);
                    ReactionShapes.bipyramid(pose, glow,
                            Math.cos(a) * radius, y, Math.sin(a) * radius,
                            0.062, 0.112, 4, a * 1.5,
                            0.62f, 0.96f, 1.00f, 0.42f);
                }
            }
            case "lightning" -> {
                // Crisp snapping micro-arcs hugging torso/shoulders.
                int slot = (int) (time * 0.75);
                if (((seed + slot) % 3) != 0) {
                    double a0 = (slot * 1.7 + seed) % (Math.PI * 2);
                    double a1 = a0 + 1.4;
                    double y0 = height * 0.42;
                    double y1 = height * 0.90;
                    ReactionShapes.lightningBolt(pose, glow,
                            Math.cos(a0) * radius * 0.95, y0, Math.sin(a0) * radius * 0.95,
                            Math.cos(a1) * radius * 0.95, y1, Math.sin(a1) * radius * 0.95,
                            0.042, 4, 0.10, seed + slot * 23,
                            0.62f, 0.90f, 1.00f, 0.48f);
                }
            }
            case "earth" -> {
                // Warm amber rim glints on the orbiting basalt shards (no POOF smoke).
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.055 + Math.PI * 2 * i / 3.0;
                    double bob = 0.05 * Mth.sin(time * 0.10f + i * 2.1f);
                    ReactionShapes.bipyramid(pose, glow,
                            Math.cos(a) * radius, bandY - 0.18 + bob, Math.sin(a) * radius,
                            0.095, 0.135, 5, a,
                            0.92f, 0.68f, 0.24f, 0.30f);
                }
            }
            case "wind" -> {
                // Sleek slanted dual slipstream ribbon arcs at chest/shoulders.
                ReactionShapes.curvedRibbon(pose, glow, bandY, radius + 0.03, 0.085,
                        time * 0.19, Math.PI * 0.90, 0.42, 10,
                        0.72f, 0.98f, 0.92f, 0.34f);
                ReactionShapes.curvedRibbon(pose, glow, bandY + 0.22, radius, 0.070,
                        time * 0.22 + Math.PI, Math.PI * 0.80, -0.36, 10,
                        0.60f, 0.94f, 0.98f, 0.28f);
            }
            case "nature" -> {
                // Spiraling emerald leaf-diamonds + crisp rising helix ribbon.
                ReactionShapes.helixRibbon(pose, glow, height * 0.32, height * 0.92,
                        radius * 0.95, radius, 0.9, 0.050, time * 0.07, 14,
                        0.32f, 0.92f, 0.38f, 0.28f);
                for (int i = 0; i < 3; i++) {
                    double a = time * 0.08 + Math.PI * 2 * i / 3.0;
                    double y = height * 0.35 + ((time * 0.04 + i * 0.33) % 1.0) * (height * 0.52);
                    ReactionShapes.bipyramid(pose, glow,
                            Math.cos(a) * radius, y, Math.sin(a) * radius,
                            0.046, 0.072, 4, a,
                            0.42f, 1.00f, 0.44f, 0.38f);
                }
            }
            case "light" -> {
                // Clean thin golden-white halo floating cleanly above head.
                double haloY = height + 0.22 + 0.03 * Mth.sin(time * 0.10f);
                ReactionShapes.softHaloRing(pose, glow, haloY,
                        radius * 0.44, radius * 0.78, 22,
                        1.00f, 0.94f, 0.62f, 0.42f + 0.08f * breathe);
            }
            case "darkness" -> {
                // Crisp violet rim hugging the dark-core crescents.
                double y = Math.min(height * 0.80, Math.max(height * 0.48, bandY));
                ReactionShapes.curvedRibbon(pose, glow, y, radius + 0.05, 0.060,
                        time * 0.09, Math.PI * 0.90, 0.32, 10,
                        0.68f, 0.22f, 1.00f, 0.38f + 0.08f * breathe);
                ReactionShapes.curvedRibbon(pose, glow, y + 0.12, radius + 0.05, 0.052,
                        time * 0.09 + Math.PI, Math.PI * 0.80, -0.30, 10,
                        0.55f, 0.18f, 0.92f, 0.34f);
            }
            default -> {
                ReactionShapes.softHaloRing(pose, glow, bandY, radius - 0.06, radius + 0.06, 16,
                        0.92f, 0.92f, 0.96f, 0.26f);
            }
        }
    }
}
