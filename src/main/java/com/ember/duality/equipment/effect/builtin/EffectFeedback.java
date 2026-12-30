package com.ember.duality.equipment.effect.builtin;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared particle and sound output for equipment effects.
 *
 * <p>The visual counterpart to {@link EffectDescriptions}: every proc that needs to be seen or heard
 * routes through here, so the shapes stay consistent between items and no effect type re-derives its
 * own emission code. Before this existed no equipment effect produced any feedback at all — a relic
 * could fire and the only evidence was the health bar moving.
 *
 * <p>Both palettes are deliberately closed allowlists of vanilla identifiers rather than free-form
 * resource locations. Content authors pick a token; an unrecognised token falls back to a neutral
 * default instead of crashing or silently emitting nothing. Vanilla is the whole palette on purpose:
 * a proc must be legible without shipping a new texture or {@code .ogg}, and borrowing another
 * item's signature sound would make two unrelated things read as the same event.
 *
 * <p>Volumes are held low and counts small. A proc has to be noticeable on the hit it happens and
 * gone by the next one; a relic that fires every few seconds cannot afford a full particle bloom.
 */
public final class EffectFeedback {

    private static final Map<String, Long> THROTTLES = new ConcurrentHashMap<>();

    private EffectFeedback() {
    }

    /**
     * Resolves an authored particle token.
     *
     * <p>The set spans the elemental vocabulary the mod already uses — flame, frost, storm, void,
     * light, shadow — so an effect can match the element it represents without a bespoke particle.
     */
    @Nonnull
    public static ParticleOptions particle(@Nonnull String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "flame" -> ParticleTypes.FLAME;
            case "soul_flame" -> ParticleTypes.SOUL_FIRE_FLAME;
            case "lava" -> ParticleTypes.LAVA;
            case "snowflake" -> ParticleTypes.SNOWFLAKE;
            case "spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "light" -> ParticleTypes.END_ROD;
            case "shadow" -> ParticleTypes.SCULK_SOUL;
            case "smoke" -> ParticleTypes.LARGE_SMOKE;
            case "portal" -> ParticleTypes.REVERSE_PORTAL;
            case "dragon_breath" -> ParticleTypes.DRAGON_BREATH;
            case "enchant" -> ParticleTypes.ENCHANT;
            case "heart" -> ParticleTypes.HEART;
            case "soul" -> ParticleTypes.SOUL;
            case "totem" -> ParticleTypes.TOTEM_OF_UNDYING;
            case "crit" -> ParticleTypes.CRIT;
            default -> ParticleTypes.ENCHANTED_HIT;
        };
    }

    /** Resolves an authored sound token. */
    @Nonnull
    public static SoundEvent sound(@Nonnull String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "detonate" -> SoundEvents.GENERIC_EXPLODE;
            case "blast" -> SoundEvents.DRAGON_FIREBALL_EXPLODE;
            case "thunder" -> SoundEvents.LIGHTNING_BOLT_IMPACT;
            case "shatter" -> SoundEvents.GLASS_BREAK;
            case "chime" -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case "resonate" -> SoundEvents.AMETHYST_BLOCK_RESONATE;
            case "ward" -> SoundEvents.TOTEM_USE;
            case "shield" -> SoundEvents.SHIELD_BLOCK;
            case "drink" -> SoundEvents.GENERIC_DRINK;
            case "beacon" -> SoundEvents.BEACON_ACTIVATE;
            case "portal" -> SoundEvents.PORTAL_TRIGGER;
            case "growl" -> SoundEvents.WARDEN_ANGRY;
            case "bell" -> SoundEvents.BELL_RESONATE;
            default -> SoundEvents.AMETHYST_BLOCK_HIT;
        };
    }

    /**
     * A single small marker at an entity's mid-height. Used for incremental feedback — one pip per
     * accumulated stack — where a burst would be far too loud for something that happens every hit.
     */
    public static void pip(@Nonnull ServerLevel level, @Nonnull Entity at, @Nonnull ParticleOptions particle) {
        Vec3 pos = at.position().add(0.0, at.getBbHeight() * 0.6, 0.0);
        level.sendParticles(particle, pos.x, pos.y, pos.z, 2, 0.25, 0.25, 0.25, 0.02);
    }

    /**
     * An expanding puff centred on a point, for a proc that resolves in one place.
     *
     * @param spread radius the particles are scattered across, in blocks
     */
    public static void burst(@Nonnull ServerLevel level,
                             @Nonnull Vec3 centre,
                             @Nonnull ParticleOptions particle,
                             int count,
                             double spread) {
        level.sendParticles(particle, centre.x, centre.y, centre.z,
                Math.max(1, count), spread, spread * 0.5, spread, 0.05);
    }

    /**
     * A horizontal ring at the given radius, drawn so an area effect's actual reach is visible
     * rather than guessed. A player who cannot see where a detonation ended cannot position for it.
     */
    public static void ring(@Nonnull ServerLevel level,
                            @Nonnull Vec3 centre,
                            @Nonnull ParticleOptions particle,
                            double radius,
                            int points) {
        int steps = Math.max(8, points);
        for (int i = 0; i < steps; i++) {
            double angle = (Math.PI * 2.0 / steps) * i;
            double x = centre.x + Math.cos(angle) * radius;
            double z = centre.z + Math.sin(angle) * radius;
            level.sendParticles(particle, x, centre.y + 0.2, z, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /** Plays a sound at a point in the world, audible to everyone nearby rather than to the wearer alone. */
    public static void play(@Nonnull ServerLevel level,
                            @Nonnull Vec3 at,
                            @Nonnull SoundEvent sound,
                            float volume,
                            float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    /**
     * Emits a throttled, restrained cue (2 particles + soft sound) so frequent procs remain
     * perceptible without flooding the screen or audio mix.
     */
    public static void subtlePip(@Nonnull ServerLevel level,
                                 @Nonnull Entity at,
                                 @Nonnull String particleToken,
                                 @Nonnull String soundToken,
                                 @Nonnull String throttleKey,
                                 int cooldownTicks) {
        long now = level.getGameTime();
        String key = at.getUUID() + ":" + throttleKey;
        Long readyAt = THROTTLES.get(key);
        if (readyAt != null && now < readyAt && readyAt - now < 12000L) {
            return;
        }
        if (THROTTLES.size() > 2048) {
            THROTTLES.values().removeIf(until -> now >= until || until - now >= 12000L);
        }
        THROTTLES.put(key, now + Math.max(1, cooldownTicks));
        pip(level, at, particle(particleToken));
        if (!soundToken.isEmpty() && !"none".equalsIgnoreCase(soundToken)) {
            play(level, at.position(), sound(soundToken), 0.22f, 1.35f);
        }
    }

    /** Drops throttle entries belonging to a logged-out player or removed entity. */
    public static void clearFor(@Nonnull UUID entityId) {
        String prefix = entityId + ":";
        THROTTLES.keySet().removeIf(k -> k.startsWith(prefix));
    }
}
