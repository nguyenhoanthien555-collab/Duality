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
 * Spawns Minecraft particles based on VFXProfile presets.
 * <p>
 * Supports burst emission, continuous loops, entity-following, and radius-based distribution.
 * Optimized with tick-driven loop lifetimes and reusable garbage-free collection buffers.
 */
public final class ParticleRenderer {

    private static final Map<String, LoopState> loops = new HashMap<>();
    private static final List<String> FINISHED_BUFFER = new ArrayList<>();
    private static final Random RNG = new Random();

    private ParticleRenderer() {}

    /** Emit particles for a VFX profile. Looping effects register for tick updates. */
    public static void emit(VFXProfile profile, VFXContext context) {
        ParticleOptions particle = resolveParticle(profile.getParticlePreset());
        if (particle == null) return;

        Level level = getLevel(context);
        if (level == null) return;

        Vec3 pos = getPosition(context);
        int count = particleCount(profile, context);

        if (profile.isLoop()) {
            int duration = Math.max(1, profile.getDurationTicks());
            loops.put(profile.getId().toString(), new LoopState(profile, context, particle, pos, count, duration));
        } else {
            spawnBurst(level, particle, pos, profile.getRadius(), count);
        }
    }

    /** Spawn a one-shot burst of particles. */
    private static void spawnBurst(Level level, ParticleOptions particle, Vec3 pos, double radius, int count) {
        for (int i = 0; i < count; i++) {
            double ox = (RNG.nextDouble() - 0.5) * radius * 2.0;
            double oy = RNG.nextDouble() * radius * 0.6;
            double oz = (RNG.nextDouble() - 0.5) * radius * 2.0;
            level.addParticle(particle,
                    pos.x + ox, pos.y + oy, pos.z + oz,
                    (RNG.nextDouble() - 0.5) * 0.1,
                    RNG.nextDouble() * 0.05,
                    (RNG.nextDouble() - 0.5) * 0.1);
        }
    }

    /** Update all looping particle effects. Called from VFXRenderer tick. */
    public static void tickLoops() {
        if (loops.isEmpty()) return;

        FINISHED_BUFFER.clear();
        for (Map.Entry<String, LoopState> entry : loops.entrySet()) {
            LoopState ls = entry.getValue();
            if (!ls.profile.isPersistent() && ls.elapsedTicks >= ls.durationTicks) {
                FINISHED_BUFFER.add(entry.getKey());
                continue;
            }

            ls.elapsedTicks++;
            Level level = getLevel(ls.context);
            if (level == null) continue;

            Vec3 pos = ls.followPos();
            spawnBurst(level, ls.particle, pos, ls.profile.getRadius(), ls.count);
        }

        for (int i = 0; i < FINISHED_BUFFER.size(); i++) {
            loops.remove(FINISHED_BUFFER.get(i));
        }
    }

    /** Stop a looping particle effect. */
    public static void stopLoop(String profileId) {
        loops.remove(profileId);
    }

    /** Clear all looping particle effects. */
    public static void clearAll() {
        loops.clear();
        FINISHED_BUFFER.clear();
    }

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

    private static Level getLevel(VFXContext context) {
        if (context.getPlayer() != null) return context.getPlayer().level();
        return Minecraft.getInstance().level;
    }

    private static Vec3 getPosition(VFXContext context) {
        if (context.getSourceEntity() != null) return context.getSourceEntity().position();
        if (context.getPosition() != null) return Vec3.atCenterOf(context.getPosition());
        if (context.getPlayer() != null) return context.getPlayer().position();
        return Vec3.ZERO;
    }

    private static int particleCount(VFXProfile profile, VFXContext context) {
        return profile.getRadius() > 32 ? 20 : profile.getRadius() > 16 ? 12 : 6;
    }

    private static final class LoopState {
        final VFXProfile profile;
        final VFXContext context;
        final ParticleOptions particle;
        final Vec3 origin;
        final int count;
        final int durationTicks;
        int elapsedTicks;

        LoopState(VFXProfile p, VFXContext c, ParticleOptions particle, Vec3 origin, int count, int durationTicks) {
            this.profile = p;
            this.context = c;
            this.particle = particle;
            this.origin = origin;
            this.count = count;
            this.durationTicks = durationTicks;
            this.elapsedTicks = 0;
        }

        Vec3 followPos() {
            if (profile.isFollowEntity() && context.getSourceEntity() != null) {
                return context.getSourceEntity().position();
            }
            return origin;
        }
    }
}
