package com.ember.duality.client.vfx;

import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Spawns Minecraft particles based on VFXProfile presets.
 *
 * Handles PARTICLE and TRAIL categories. Supports burst emission,
 * continuous loops, entity-following, and radius-based distribution.
 * Preset strings map to Minecraft ParticleTypes constants.
 *
 * Does NOT: own entity state, make gameplay decisions, or modify
 * the world beyond visual particles.
 */
public final class ParticleRenderer {

    /** Active looping particle effects: profile ID → loop state. */
    private static final Map<String, LoopState> loops = new LinkedHashMap<>();

    private static final Random RNG = new Random();

    private ParticleRenderer() {}

    // ===== EMIT =====

    /** Emit particles for a VFX profile. Looping effects register for tick updates. */
    public static void emit(VFXProfile profile, VFXContext context) {
        ParticleOptions particle = resolveParticle(profile.getParticlePreset());
        if (particle == null) return;

        Level level = getLevel(context);
        if (level == null) return;

        Vec3 pos = getPosition(context);
        int count = particleCount(profile, context);

        if (profile.isLoop()) {
            loops.put(profile.getId().toString(), new LoopState(profile, context, particle, pos, count));
        } else {
            spawnBurst(level, particle, pos, profile.getRadius(), count, context);
        }
    }

    /** Spawn a one-shot burst of particles. */
    private static void spawnBurst(Level level, ParticleOptions particle, Vec3 pos,
                                    double radius, int count, VFXContext context) {
        for (int i = 0; i < count; i++) {
            double ox = (RNG.nextDouble() - 0.5) * radius * 2;
            double oy = RNG.nextDouble() * radius * 0.6;
            double oz = (RNG.nextDouble() - 0.5) * radius * 2;
            level.addParticle(particle,
                    pos.x + ox, pos.y + oy, pos.z + oz,
                    (RNG.nextDouble() - 0.5) * 0.1,
                    RNG.nextDouble() * 0.05,
                    (RNG.nextDouble() - 0.5) * 0.1);
        }
    }

    // ===== TICK (for loops) =====

    /** Update all looping particle effects. Called from VFXRenderer tick. */
    public static void tickLoops() {
        List<String> finished = new ArrayList<>();
        long now = System.currentTimeMillis();

        for (Map.Entry<String, LoopState> entry : loops.entrySet()) {
            LoopState ls = entry.getValue();
            if (!ls.profile.isPersistent()) {
                int durationMs = ls.profile.getDurationTicks() * 50;
                if (now - ls.startedAt > durationMs) {
                    finished.add(entry.getKey());
                    continue;
                }
            }

            Level level = getLevel(ls.context);
            if (level == null) continue;

            Vec3 pos = ls.followPos();
            spawnBurst(level, ls.particle, pos, ls.profile.getRadius(), ls.count, ls.context);
        }

        for (String key : finished) loops.remove(key);
    }

    /** Stop a looping particle effect. */
    public static void stopLoop(String profileId) {
        loops.remove(profileId);
    }

    // ===== PARTICLE RESOLUTION =====

    /** Map a preset string to a Minecraft ParticleOptions. */
    private static ParticleOptions resolveParticle(String preset) {
        if (preset == null) return ParticleTypes.END_ROD;
        return switch (preset) {
            case "end_rod", "holy_spark" -> ParticleTypes.END_ROD;
            case "soul", "dark_mote" -> ParticleTypes.SOUL;
            case "soul_fire" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "dragon_breath" -> ParticleTypes.DRAGON_BREATH;
            case "smoke" -> ParticleTypes.SMOKE;
            case "large_smoke" -> ParticleTypes.LARGE_SMOKE;
            case "firework", "balance_spark" -> ParticleTypes.FIREWORK;
            case "instant_effect" -> ParticleTypes.INSTANT_EFFECT;
            case "enchant", "epic_glow" -> ParticleTypes.ENCHANT;
            case "portal" -> ParticleTypes.PORTAL;
            case "crit" -> ParticleTypes.CRIT;
            case "magic_crit" -> ParticleTypes.ENCHANTED_HIT;
            case "flame" -> ParticleTypes.FLAME;
            case "lava" -> ParticleTypes.LAVA;
            case "glow" -> ParticleTypes.GLOW;
            case "electric_spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "witch" -> ParticleTypes.WITCH;
            case "note" -> ParticleTypes.NOTE;
            case "heart" -> ParticleTypes.HEART;
            case "ash" -> ParticleTypes.ASH;
            case "white_ash" -> ParticleTypes.WHITE_ASH;
            case "splash" -> ParticleTypes.SPLASH;
            case "bubble" -> ParticleTypes.BUBBLE;
            case "rain" -> ParticleTypes.RAIN;
            case "snowflake" -> ParticleTypes.SNOWFLAKE;
            case "spore" -> ParticleTypes.SPORE_BLOSSOM_AIR;
            default -> ParticleTypes.END_ROD;
        };
    }

    // ===== HELPERS =====

    private static Level getLevel(VFXContext context) {
        if (context.getPlayer() != null) return context.getPlayer().level();
        Minecraft mc = Minecraft.getInstance();
        return mc.level;
    }

    private static Vec3 getPosition(VFXContext context) {
        if (context.getSourceEntity() != null)
            return context.getSourceEntity().position();
        if (context.getPosition() != null)
            return Vec3.atCenterOf(context.getPosition());
        if (context.getPlayer() != null)
            return context.getPlayer().position();
        return Vec3.ZERO;
    }

    private static int particleCount(VFXProfile profile, VFXContext context) {
        return profile.getRadius() > 32 ? 20 : profile.getRadius() > 16 ? 12 : 6;
    }

    // ===== INNER TYPE =====

    private static class LoopState {
        final VFXProfile profile;
        final VFXContext context;
        final ParticleOptions particle;
        final Vec3 origin;
        final int count;
        final long startedAt;

        LoopState(VFXProfile p, VFXContext c, ParticleOptions particle, Vec3 origin, int count) {
            this.profile = p;
            this.context = c;
            this.particle = particle;
            this.origin = origin;
            this.count = count;
            this.startedAt = System.currentTimeMillis();
        }

        Vec3 followPos() {
            if (profile.isFollowEntity() && context.getSourceEntity() != null) {
                return context.getSourceEntity().position();
            }
            return origin;
        }
    }
}
