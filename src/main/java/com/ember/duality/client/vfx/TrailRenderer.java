package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.client.render.reaction.ReactionRenderTypes;
import com.ember.duality.client.render.reaction.ReactionShapes;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders sleek tapered motion ribbons for the {@code TRAIL} VFX category.
 *
 * <p>Position history is sampled on {@link TickEvent.ClientTickEvent} (20 TPS) rather than per
 * render frame, and drawn as low-alpha coded-geometry ribbons via
 * {@link ReactionRenderTypes#REACTION_GLOW} so trails stay smooth at any FPS and visible even on
 * {@code Particles: Minimal} without flooding the particle engine.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class TrailRenderer {

    private static final Map<String, TrailState> trails = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<UUID, Deque<Vec3>> positionHistory = new java.util.concurrent.ConcurrentHashMap<>();

    private static final int MAX_HISTORY = 12;

    private TrailRenderer() {}

    public static void start(VFXProfile profile, VFXContext context) {
        LivingEntity entity = context.getSourceEntity();
        if (entity == null) return;

        float[] rgb = resolveColor(profile.getParticlePreset());
        trails.put(profile.getId().toString(),
                new TrailState(profile, context, entity, rgb, System.currentTimeMillis()));
        positionHistory.computeIfAbsent(entity.getUUID(), k -> new ArrayDeque<>(MAX_HISTORY));
    }

    public static void stop(String profileId) {
        TrailState ts = trails.remove(profileId);
        if (ts != null) {
            UUID entityId = ts.entity.getUUID();
            boolean stillReferenced = trails.values().stream()
                    .anyMatch(t -> t.entity.getUUID().equals(entityId));
            if (!stillReferenced) positionHistory.remove(entityId);
        }
    }

    /** Clears all active trails and cached position histories. */
    public static void clearAll() {
        trails.clear();
        positionHistory.clear();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || trails.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;

        long now = System.currentTimeMillis();
        List<String> expired = new ArrayList<>();

        for (Map.Entry<String, TrailState> entry : trails.entrySet()) {
            TrailState ts = entry.getValue();
            int durationMs = ts.profile.getDurationTicks() * 50;
            if (!ts.entity.isAlive() || (!ts.profile.isPersistent() && now - ts.startedAt > durationMs)) {
                expired.add(entry.getKey());
                continue;
            }

            Deque<Vec3> history = positionHistory.get(ts.entity.getUUID());
            if (history == null) continue;

            history.addLast(ts.entity.position().add(0.0, ts.entity.getBbHeight() * 0.5, 0.0));
            while (history.size() > MAX_HISTORY) history.pollFirst();
        }

        for (String key : expired) stop(key);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (trails.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(ReactionRenderTypes.REACTION_GLOW);
        boolean drewAny = false;

        for (TrailState ts : trails.values()) {
            Deque<Vec3> history = positionHistory.get(ts.entity.getUUID());
            if (history == null || history.size() < 2) continue;

            drewAny = true;
            Vec3[] pts = history.toArray(new Vec3[0]);
            for (int i = 0; i < pts.length - 1; i++) {
                float t0 = (float) i / (pts.length - 1);
                float t1 = (float) (i + 1) / (pts.length - 1);
                double w0 = 0.09 * t0;
                double w1 = 0.09 * t1;
                float a0 = 0.24f * t0 * t0;
                float a1 = 0.24f * t1 * t1;

                Vec3 p0 = pts[i];
                Vec3 p1 = pts[i + 1];
                ReactionShapes.quadSingleAlpha(poseStack.last(), consumer,
                        p0.x - cam.x, p0.y - w0 - cam.y, p0.z - cam.z, a0,
                        p0.x - cam.x, p0.y + w0 - cam.y, p0.z - cam.z, a0,
                        p1.x - cam.x, p1.y + w1 - cam.y, p1.z - cam.z, a1,
                        p1.x - cam.x, p1.y - w1 - cam.y, p1.z - cam.z, a1,
                        ts.rgb[0], ts.rgb[1], ts.rgb[2]);
            }
        }

        if (drewAny) {
            buffers.endBatch(ReactionRenderTypes.REACTION_GLOW);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clearAll();
    }

    @SubscribeEvent
    public static void onPlayerCloned(ClientPlayerNetworkEvent.Clone event) {
        clearAll();
    }

    private static float[] resolveColor(String preset) {
        if (preset == null) return new float[]{1.0f, 0.94f, 0.72f};
        return switch (preset) {
            case "end_rod", "holy_trail" -> new float[]{1.00f, 0.94f, 0.68f};
            case "soul", "dark_trail" -> new float[]{0.58f, 0.24f, 0.92f};
            case "soul_fire" -> new float[]{0.32f, 0.85f, 0.96f};
            case "dragon_breath" -> new float[]{0.86f, 0.34f, 0.95f};
            case "flame" -> new float[]{1.00f, 0.48f, 0.12f};
            case "electric_spark", "dash" -> new float[]{0.62f, 0.92f, 1.00f};
            case "portal" -> new float[]{0.66f, 0.30f, 0.98f};
            default -> new float[]{0.92f, 0.95f, 1.00f};
        };
    }

    private static final class TrailState {
        final VFXProfile profile;
        final VFXContext context;
        final LivingEntity entity;
        final float[] rgb;
        final long startedAt;

        TrailState(VFXProfile p, VFXContext c, LivingEntity e, float[] rgb, long st) {
            this.profile = p;
            this.context = c;
            this.entity = e;
            this.rgb = rgb;
            this.startedAt = st;
        }
    }
}
