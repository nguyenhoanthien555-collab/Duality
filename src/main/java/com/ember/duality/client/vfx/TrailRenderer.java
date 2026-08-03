package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders motion trails — weapon swing arcs, dash streaks, and
 * afterimage effects that follow an entity's recent positions.
 *
 * Handles TRAIL category. Stores a short history of entity positions
 * and renders interpolated particles between them. Uses
 * RenderLevelStageEvent for world-space rendering between blocks
 * and entities.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class TrailRenderer {

    /** Active trails: profile ID → trail state. */
    private static final Map<String, TrailState> trails = new LinkedHashMap<>();

    /** Position history per entity UUID: entity UUID → recent positions. */
    private static final Map<java.util.UUID, Deque<Vec3>> positionHistory = new HashMap<>();

    private static final int MAX_HISTORY = 12;
    private static final Random RNG = new Random();

    private TrailRenderer() {}

    // ===== ADD / REMOVE =====

    /** Start tracking a trail effect. */
    public static void start(VFXProfile profile, VFXContext context) {
        LivingEntity entity = context.getSourceEntity();
        if (entity == null) return;

        ParticleOptions particle = resolveParticle(profile.getParticlePreset());
        trails.put(profile.getId().toString(),
                new TrailState(profile, context, entity, particle, System.currentTimeMillis()));

        positionHistory.computeIfAbsent(entity.getUUID(), k -> new ArrayDeque<>(MAX_HISTORY));
    }

    /** Stop tracking a trail effect. */
    public static void stop(String profileId) {
        TrailState ts = trails.remove(profileId);
        if (ts != null) {
            // Clean up position history if no other trails reference this entity
            java.util.UUID entityId = ts.entity.getUUID();
            boolean stillReferenced = trails.values().stream()
                    .anyMatch(t -> t.entity.getUUID().equals(entityId));
            if (!stillReferenced) positionHistory.remove(entityId);
        }
    }

    // ===== TICK (position recording) =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;

        // Record positions for active trail entities
        long now = System.currentTimeMillis();
        List<String> expired = new ArrayList<>();

        for (Map.Entry<String, TrailState> entry : trails.entrySet()) {
            TrailState ts = entry.getValue();

            int durationMs = ts.profile.getDurationTicks() * 50;
            if (!ts.profile.isPersistent() && now - ts.startedAt > durationMs) {
                expired.add(entry.getKey());
                continue;
            }

            Deque<Vec3> history = positionHistory.get(ts.entity.getUUID());
            if (history == null) continue;

            history.addLast(ts.entity.position());
            while (history.size() > MAX_HISTORY) history.pollFirst();
        }

        for (String key : expired) stop(key);
    }

    // ===== RENDER (world stage) =====

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        for (TrailState ts : trails.values()) {
            Deque<Vec3> history = positionHistory.get(ts.entity.getUUID());
            if (history == null || history.size() < 2) continue;

            Vec3[] positions = history.toArray(new Vec3[0]);
            for (int i = 1; i < positions.length; i++) {
                Vec3 prev = positions[i - 1];
                Vec3 curr = positions[i];
                double dist = prev.distanceTo(curr);
                int steps = Math.max(1, (int) (dist * 4));
                for (int s = 0; s < steps; s++) {
                    double t = (double) s / steps;
                    double x = prev.x + (curr.x - prev.x) * t;
                    double y = prev.y + (curr.y - prev.y) * t + ts.entity.getBbHeight() * 0.5;
                    double z = prev.z + (curr.z - prev.z) * t;
                    float alpha = (float) i / positions.length;
                    level.addParticle(ts.particle, x, y, z, 0, 0, 0);
                }
            }
        }
    }

    // ===== PARTICLE RESOLUTION =====

    private static ParticleOptions resolveParticle(String preset) {
        if (preset == null) return ParticleTypes.END_ROD;
        return switch (preset) {
            case "end_rod", "holy_trail" -> ParticleTypes.END_ROD;
            case "soul", "dark_trail" -> ParticleTypes.SOUL;
            case "soul_fire" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "dragon_breath" -> ParticleTypes.DRAGON_BREATH;
            case "firework" -> ParticleTypes.FIREWORK;
            case "flame" -> ParticleTypes.FLAME;
            case "electric_spark", "dash" -> ParticleTypes.ELECTRIC_SPARK;
            case "portal" -> ParticleTypes.PORTAL;
            default -> ParticleTypes.END_ROD;
        };
    }

    // ===== INNER TYPE =====

    private static class TrailState {
        final VFXProfile profile;
        final VFXContext context;
        final LivingEntity entity;
        final ParticleOptions particle;
        final long startedAt;

        TrailState(VFXProfile p, VFXContext c, LivingEntity e, ParticleOptions pt, long st) {
            this.profile = p; this.context = c; this.entity = e;
            this.particle = pt; this.startedAt = st;
        }
    }
}
