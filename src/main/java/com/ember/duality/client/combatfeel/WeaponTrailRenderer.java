package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders interpolated weapon trails during swing arcs.
 *
 * Supports visual styles: single_slash, dual_slash, greatsword,
 * dagger, spear, execution_slash. Stores a short history of
 * entity positions and renders smooth particle trails between them.
 * Uses RenderLevelStageEvent for world-space rendering.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class WeaponTrailRenderer {

    private static final Map<ResourceLocation, TrailState> trails = new LinkedHashMap<>();
    private static final Map<UUID, Deque<Vec3>> positions = new HashMap<>();
    private static final int MAX_HISTORY = 10;

    private WeaponTrailRenderer() {}

    /** Start a weapon trail. */
    public static void start(CombatFeelProfile profile, CombatFeelContext context) {
        LivingEntity entity = context.getSourceEntity();
        if (entity == null) return;

        ParticleOptions particle = resolveTrailParticle(profile.getPreset());
        trails.put(profile.getId(),
                new TrailState(profile, entity, particle, System.currentTimeMillis()));
        positions.computeIfAbsent(entity.getUUID(), k -> new ArrayDeque<>(MAX_HISTORY));
    }

    /** Stop a weapon trail. */
    public static void stop(ResourceLocation profileId) {
        trails.remove(profileId);
    }

    /** Record entity positions each tick. */
    public static void tickPositions() {
        long now = System.currentTimeMillis();
        List<ResourceLocation> expired = new ArrayList<>();
        for (Map.Entry<ResourceLocation, TrailState> e : trails.entrySet()) {
            TrailState ts = e.getValue();
            if (!ts.profile.isPersistent()
                    && now - ts.startedAt > ts.profile.getDurationTicks() * 50L) {
                expired.add(e.getKey());
                continue;
            }
            Deque<Vec3> hist = positions.get(ts.entity.getUUID());
            if (hist != null) {
                hist.addLast(ts.entity.position().add(0, ts.entity.getBbHeight() * 0.7, 0));
                while (hist.size() > MAX_HISTORY) hist.pollFirst();
            }
        }
        for (ResourceLocation id : expired) stop(id);
    }

    /** Render trails in world space. */
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        for (TrailState ts : trails.values()) {
            Deque<Vec3> hist = positions.get(ts.entity.getUUID());
            if (hist == null || hist.size() < 2) continue;

            Vec3[] pts = hist.toArray(new Vec3[0]);
            for (int i = 1; i < pts.length; i++) {
                Vec3 prev = pts[i - 1];
                Vec3 curr = pts[i];
                double dist = prev.distanceTo(curr);
                int steps = Math.max(1, (int) (dist * 6));
                for (int s = 0; s < steps; s++) {
                    double t = (double) s / steps;
                    double x = prev.x + (curr.x - prev.x) * t;
                    double y = prev.y + (curr.y - prev.y) * t;
                    double z = prev.z + (curr.z - prev.z) * t;
                    level.addParticle(ts.particle, x, y, z, 0, 0, 0);
                }
            }
        }
    }

    private static ParticleOptions resolveTrailParticle(String preset) {
        if (preset == null) return ParticleTypes.END_ROD;
        return switch (preset) {
            case "single_slash", "dual_slash" -> ParticleTypes.END_ROD;
            case "greatsword" -> ParticleTypes.SWEEP_ATTACK;
            case "dagger" -> ParticleTypes.CRIT;
            case "spear" -> ParticleTypes.ELECTRIC_SPARK;
            case "execution_slash" -> ParticleTypes.SOUL_FIRE_FLAME;
            default -> ParticleTypes.END_ROD;
        };
    }

    private static class TrailState {
        final CombatFeelProfile profile;
        final LivingEntity entity;
        final ParticleOptions particle;
        final long startedAt;
        TrailState(CombatFeelProfile p, LivingEntity e, ParticleOptions pt, long st) {
            profile = p; entity = e; particle = pt; startedAt = st;
        }
    }
}
