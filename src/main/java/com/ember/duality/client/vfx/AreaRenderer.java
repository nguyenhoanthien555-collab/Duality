package com.ember.duality.client.vfx;

import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Renders area-of-effect indicators — ground circles, boss arena
 * boundaries, and encounter zone markers.
 *
 * Handles AREA category. Draws ground-level particle rings at a
 * configurable radius. Supports radius interpolation for expanding
 * or contracting zones.
 */
public final class AreaRenderer {

    /** Active area effects: profile ID → area state. */
    private static final Map<String, AreaState> areas = new LinkedHashMap<>();

    private static final Random RNG = new Random();

    private AreaRenderer() {}

    // ===== DRAW / CLEAR =====

    /** Start drawing an area effect. */
    public static void draw(VFXProfile profile, VFXContext context) {
        ParticleOptions particle = resolveParticle(profile.getParticlePreset());
        areas.put(profile.getId().toString(),
                new AreaState(profile, context, particle, System.currentTimeMillis()));
    }

    /** Remove an area effect. */
    public static void clear(VFXProfile profile, VFXContext context) {
        areas.remove(profile.getId().toString());
    }

    // ===== TICK (particle emission) =====

    /** Render all active area effects each tick. */
    public static void tick() {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        List<String> finished = new ArrayList<>();
        long now = System.currentTimeMillis();

        for (Map.Entry<String, AreaState> entry : areas.entrySet()) {
            AreaState as = entry.getValue();

            if (!as.profile.isPersistent()) {
                int durationMs = as.profile.getDurationTicks() * 50;
                if (now - as.startedAt > durationMs) {
                    finished.add(entry.getKey());
                    continue;
                }
            }

            Vec3 center = getCenter(as);
            double radius = as.profile.getRadius();
            int ringCount = Math.max(1, (int) (radius / 4));
            int particlesPerRing = Math.max(8, (int) (radius * 0.8));

            for (int ring = 0; ring < ringCount; ring++) {
                double r = radius * (ring + 1) / ringCount;
                for (int i = 0; i < particlesPerRing; i++) {
                    double angle = (Math.PI * 2 * i) / particlesPerRing + as.phase;
                    double x = center.x + Math.cos(angle) * r;
                    double z = center.z + Math.sin(angle) * r;
                    level.addParticle(as.particle,
                            x, center.y + 0.05 + ring * 0.02, z,
                            0, 0.01 + RNG.nextDouble() * 0.02, 0);
                }
            }
            as.phase += 0.02;
        }

        for (String key : finished) areas.remove(key);
    }

    // ===== HELPERS =====

    private static Vec3 getCenter(AreaState as) {
        if (as.context.getPosition() != null)
            return Vec3.atCenterOf(as.context.getPosition());
        if (as.context.getSourceEntity() != null)
            return as.context.getSourceEntity().position();
        if (as.context.getPlayer() != null)
            return as.context.getPlayer().position();
        return Vec3.ZERO;
    }

    private static ParticleOptions resolveParticle(String preset) {
        if (preset == null) return ParticleTypes.ENCHANT;
        return switch (preset) {
            case "end_rod", "holy_zone" -> ParticleTypes.END_ROD;
            case "soul", "dark_zone" -> ParticleTypes.SOUL;
            case "soul_fire", "danger_zone" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "enchant", "arena" -> ParticleTypes.ENCHANT;
            case "firework", "safe_zone" -> ParticleTypes.FIREWORK;
            case "flame", "fire_zone" -> ParticleTypes.FLAME;
            case "glow" -> ParticleTypes.GLOW;
            case "portal" -> ParticleTypes.PORTAL;
            case "dragon_breath", "toxic_zone" -> ParticleTypes.DRAGON_BREATH;
            case "electric_spark" -> ParticleTypes.ELECTRIC_SPARK;
            default -> ParticleTypes.ENCHANT;
        };
    }

    // ===== INNER TYPE =====

    private static class AreaState {
        final VFXProfile profile;
        final VFXContext context;
        final ParticleOptions particle;
        final long startedAt;
        double phase;

        AreaState(VFXProfile p, VFXContext c, ParticleOptions pt, long st) {
            this.profile = p; this.context = c; this.particle = pt;
            this.startedAt = st; this.phase = 0;
        }
    }
}
