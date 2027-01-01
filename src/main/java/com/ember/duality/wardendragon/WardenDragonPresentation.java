package com.ember.duality.wardendragon;

import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The server-side half of the boss's presentation: minimal bounded sculk accents and authoritative
 * custom SFX cues.
 *
 * <p>Heavy visual spectacle (telegraphs, expanding charge rings, volumetric sonic beams, breath
 * cones, swept claw/tail ribbons, shockwave domes, phase soul pillars, death core overload) is
 * rendered as coded 3D geometry in {@code WardenDragonVfxRenderer}, so fights look crisp even with
 * {@code particles: Minimal}. Cheap {@code POOF}/{@code CLOUD} particle spam is intentionally gone.
 *
 * <p>Sound ownership is split cleanly with {@link WardenDragonEntity}: this class broadcasts all
 * attack telegraph/impact/secondary cues and phase transition roars using {@code ModSounds.WD_*};
 * {@link WardenDragonEntity} owns ambient, step, hurt and death sounds directly, so no cue fires
 * twice.
 */
final class WardenDragonPresentation {

    /** Points drawn per minimal sculk accent ring. */
    static final int RING_POINTS = 24;
    /** Points along a directional accent lane. */
    static final int FAN_POINTS = 6;
    /** The largest particle count any single burst call passes. */
    static final int BURST_COUNT = 24;
    /** Particles per sustained pulse - deliberately small, because pulses repeat. */
    static final int PULSE_COUNT = 12;
    /** Boss volume shared with entity-owned cues. */
    static final float SOUND_VOLUME = 5.0F;

    private WardenDragonPresentation() {
    }

    static void onMarker(WardenDragonEntity dragon, WardenDragonAttack attack,
                         WardenDragonMarker marker) {
        ServerLevel level = serverLevel(dragon);
        if (level == null) {
            return;
        }
        switch (marker) {
            case TELEGRAPH -> telegraph(level, dragon, attack);
            case IMPACT -> impact(level, dragon, attack, 1.0, false);
            case SECONDARY_IMPACT -> impact(level, dragon, attack, attack.secondaryReachScale(), true);
            default -> { }
        }
    }

    static void onSustainedPulse(WardenDragonEntity dragon, WardenDragonAttack attack) {
        ServerLevel level = serverLevel(dragon);
        if (level == null) {
            return;
        }
        Vec3 origin = WardenDragonImpact.volumeOrigin(dragon, attack);
        double reach = attack.horizontalReach(dragon.getBbWidth());
        if (attack.isRadial()) {
            ring(level, ParticleTypes.SCULK_SOUL, origin, reach * 0.5, RING_POINTS / 2);
            if (attack == WardenDragonAttack.CORE_VENT) {
                Vec3 belly = WardenDragonPartZone.BELLY.worldPosition(dragon.position(), dragon.yBodyRot);
                level.sendParticles(ParticleTypes.SCULK_CHARGE_POP, belly.x, belly.y + 1.2, belly.z,
                        PULSE_COUNT, 0.9, 0.6, 0.9, 0.06);
            }
            return;
        }
        Vec3 axis = WardenDragonHitVolume.axis(attack, dragon.yBodyRot);
        for (int i = 1; i <= PULSE_COUNT; i++) {
            Vec3 at = origin.add(axis.scale(reach * i / (double) PULSE_COUNT));
            level.sendParticles(ParticleTypes.SCULK_SOUL, at.x, at.y + 0.35, at.z, 1, 0, 0, 0, 0);
            if (attack == WardenDragonAttack.ELEMENTAL_BREATH && (i & 1) == 0) {
                level.sendParticles(ParticleTypes.SCULK_CHARGE_POP, at.x, at.y + 0.2, at.z,
                        1, 0.35, 0.25, 0.35, 0.02);
                level.sendParticles(ParticleTypes.SQUID_INK, at.x, at.y + 0.15, at.z,
                        1, 0.45, 0.2, 0.45, 0.01);
            }
        }
    }

    /** Crisp server-side hit feedback distinguishing weakpoints from thick armored sculk scales. */
    static void onPartHit(WardenDragonEntity dragon, WardenDragonPart part) {
        ServerLevel level = serverLevel(dragon);
        if (level == null || part == null) {
            return;
        }
        Vec3 center = part.getBoundingBox().getCenter();
        WardenDragonPartZone zone = part.zone();
        if (zone.isWeakpoint()) {
            level.sendParticles(ParticleTypes.SCULK_SOUL, center.x, center.y, center.z,
                    PULSE_COUNT, 0.55, 0.45, 0.55, 0.06);
            level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z,
                    PULSE_COUNT, 0.45, 0.40, 0.45, 0.12);
            level.playSound(null, center.x, center.y, center.z,
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.8F, 1.45F);
            level.playSound(null, center.x, center.y, center.z,
                    SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1.4F, 1.25F);
        } else if (zone.isArmored()) {
            level.sendParticles(ParticleTypes.SMOKE, center.x, center.y, center.z,
                    FAN_POINTS, 0.45, 0.35, 0.45, 0.04);
            level.sendParticles(ParticleTypes.SCULK_CHARGE_POP, center.x, center.y, center.z,
                    FAN_POINTS, 0.40, 0.35, 0.40, 0.05);
            level.playSound(null, center.x, center.y, center.z,
                    SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.6F, 0.68F);
            level.playSound(null, center.x, center.y, center.z,
                    SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 0.65F, 0.55F);
        } else {
            level.sendParticles(ParticleTypes.SCULK_CHARGE_POP, center.x, center.y, center.z,
                    FAN_POINTS, 0.35, 0.30, 0.35, 0.04);
        }
    }

    static void onPhaseTransition(WardenDragonEntity dragon, WardenDragonBossPhase phase) {
        ServerLevel level = serverLevel(dragon);
        if (level == null) {
            return;
        }
        Vec3 centre = dragon.position().add(0.0, dragon.getBbHeight() * 0.5, 0.0);
        level.sendParticles(ParticleTypes.SCULK_SOUL, centre.x, centre.y, centre.z,
                BURST_COUNT, dragon.getBbWidth() * 0.4, dragon.getBbHeight() * 0.3,
                dragon.getBbWidth() * 0.4, 0.03);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, centre.x, centre.y, centre.z,
                1, 0, 0, 0, 0);
        play(level, dragon.getX(), centre.y, dragon.getZ(), ModSounds.WD_ROAR_PHASE.get(), 0.7F);
    }

    static void onDeath(WardenDragonEntity dragon) {
        ServerLevel level = serverLevel(dragon);
        if (level == null) {
            return;
        }
        Vec3 centre = dragon.position().add(0.0, dragon.getBbHeight() * 0.4, 0.0);
        level.sendParticles(ParticleTypes.SCULK_SOUL, centre.x, centre.y, centre.z,
                BURST_COUNT, dragon.getBbWidth() * 0.4, dragon.getBbHeight() * 0.3,
                dragon.getBbWidth() * 0.4, 0.05);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, centre.x, centre.y, centre.z,
                1, 0, 0, 0, 0);
    }

    /** Bounded sculk-crystal shatter burst & sound when sonic poise breaks into WD_HIT_STAGGER. */
    static void onResonanceShatter(WardenDragonEntity dragon) {
        ServerLevel level = serverLevel(dragon);
        if (level == null) {
            return;
        }
        Vec3 centre = dragon.position().add(0.0, dragon.getBbHeight() * 0.45, 0.0);
        ring(level, ParticleTypes.SCULK_CHARGE_POP, centre, dragon.getBbWidth() * 0.85, RING_POINTS);
        level.sendParticles(ParticleTypes.SCULK_SOUL, centre.x, centre.y, centre.z,
                BURST_COUNT, dragon.getBbWidth() * 0.45, dragon.getBbHeight() * 0.3,
                dragon.getBbWidth() * 0.45, 0.08);
        level.sendParticles(ParticleTypes.SONIC_BOOM, centre.x, centre.y, centre.z,
                1, 0, 0, 0, 0);
        play(level, centre.x, centre.y, centre.z, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.65F);
        play(level, centre.x, centre.y, centre.z, ModSounds.WD_HEAVY_SLAM.get(), 0.75F);
    }

    /** Bounded feedback when an Eclipse Blade bisects and reflects WD_SONIC_ROAR. */
    static void onSonicRoarBisected(WardenDragonEntity dragon, LivingEntity defender) {
        ServerLevel level = serverLevel(dragon);
        if (level == null) {
            return;
        }
        Vec3 mouth = WardenDragonHitVolume.mouthOrigin(
                dragon.position(), dragon.getBbHeight(), dragon.yBodyRot);
        level.sendParticles(ParticleTypes.SCULK_CHARGE_POP, mouth.x, mouth.y, mouth.z,
                PULSE_COUNT, 0.6, 0.4, 0.6, 0.08);
        level.sendParticles(ParticleTypes.END_ROD, mouth.x, mouth.y, mouth.z,
                PULSE_COUNT, 0.5, 0.35, 0.5, 0.06);
        play(level, mouth.x, mouth.y, mouth.z, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.15F);
    }

    private static void telegraph(ServerLevel level, WardenDragonEntity dragon,
                                  WardenDragonAttack attack) {
        Vec3 origin = WardenDragonImpact.volumeOrigin(dragon, attack);
        double reach = attack.horizontalReach(dragon.getBbWidth());
        if (attack == WardenDragonAttack.WORLD_BREAK) {
            play(level, origin.x, origin.y, origin.z, ModSounds.WD_WORLD_BREAK_CHARGE.get(), 0.8F);
            ring(level, ParticleTypes.SCULK_CHARGE_POP, origin, reach, RING_POINTS);
            return;
        }
        if (attack.emitsFromMouth()) {
            play(level, origin.x, origin.y, origin.z, ModSounds.WD_SONIC_CHARGE.get(), 0.85F);
        }
        if (attack.isRadial()) {
            ring(level, ParticleTypes.SCULK_CHARGE_POP, origin, reach, RING_POINTS);
            return;
        }
        Vec3 axis = WardenDragonHitVolume.axis(attack, dragon.yBodyRot);
        for (int i = 1; i <= FAN_POINTS; i++) {
            Vec3 at = origin.add(axis.scale(reach * i / (double) FAN_POINTS));
            level.sendParticles(ParticleTypes.SCULK_CHARGE_POP, at.x, at.y + 0.2, at.z, 1, 0, 0, 0, 0);
        }
    }

    private static void impact(ServerLevel level, WardenDragonEntity dragon,
                               WardenDragonAttack attack, double reachScale, boolean secondary) {
        Vec3 origin = WardenDragonImpact.volumeOrigin(dragon, attack);
        double reach = attack.horizontalReach(dragon.getBbWidth()) * reachScale;

        if (attack == WardenDragonAttack.WORLD_BREAK) {
            ring(level, ParticleTypes.SCULK_SOUL, origin, reach, RING_POINTS);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, origin.x, origin.y, origin.z,
                    1, 0, 0, 0, 0);
            play(level, origin.x, origin.y, origin.z,
                    ModSounds.WD_WORLD_BREAK_IMPACT.get(), secondary ? 0.7F : 0.9F);
            play(level, origin.x, origin.y, origin.z,
                    SoundEvents.WARDEN_SONIC_BOOM, secondary ? 0.55F : 0.65F);
            return;
        }

        if (attack == WardenDragonAttack.SONIC_ROAR) {
            level.sendParticles(ParticleTypes.SONIC_BOOM, origin.x, origin.y, origin.z, 1, 0, 0, 0, 0);
            play(level, origin.x, origin.y, origin.z,
                    ModSounds.WD_SONIC_BLAST.get(), secondary ? 0.8F : 1.0F);
            return;
        }

        if (attack == WardenDragonAttack.ELEMENTAL_BREATH) {
            level.sendParticles(ParticleTypes.SCULK_SOUL, origin.x, origin.y, origin.z,
                    PULSE_COUNT, 0.4, 0.4, 0.4, 0.04);
            play(level, origin.x, origin.y, origin.z, ModSounds.WD_BREATH.get(), 0.9F);
            return;
        }

        if (attack.isRadial()) {
            ring(level, ParticleTypes.SCULK_SOUL, origin, reach, RING_POINTS);
            if (attack == WardenDragonAttack.CRYSTAL_ERUPTION
                    || attack == WardenDragonAttack.SCULK_TENDRIL_CAST
                    || attack == WardenDragonAttack.ELEMENTAL_POUND
                    || attack == WardenDragonAttack.SCULK_BURST) {
                ring(level, ParticleTypes.SCULK_CHARGE_POP, origin, reach * 0.75, RING_POINTS / 2);
                play(level, origin.x, origin.y, origin.z,
                        SoundEvents.AMETHYST_CLUSTER_BREAK, secondary ? 0.75F : 0.90F);
            }
            play(level, origin.x, origin.y, origin.z,
                    ModSounds.WD_HEAVY_SLAM.get(), secondary ? 0.85F : 1.0F);
            return;
        }

        Vec3 axis = WardenDragonHitVolume.axis(attack, dragon.yBodyRot);
        level.sendParticles(ParticleTypes.SCULK_SOUL,
                origin.x + axis.x * reach * 0.5, origin.y + 0.3,
                origin.z + axis.z * reach * 0.5, PULSE_COUNT,
                reach * 0.2, 0.35, reach * 0.2, 0.03);
        if (attack == WardenDragonAttack.BITE) {
            level.sendParticles(ParticleTypes.SCULK_CHARGE_POP,
                    origin.x + axis.x * reach * 0.55, origin.y + 0.4,
                    origin.z + axis.z * reach * 0.55, PULSE_COUNT, 0.45, 0.35, 0.45, 0.06);
            play(level, origin.x, origin.y, origin.z, SoundEvents.EVOKER_FANGS_ATTACK, 0.65F);
        }
        play(level, origin.x, origin.y, origin.z,
                isClawOrBite(attack) ? ModSounds.WD_CLAW_SWIPE.get() : ModSounds.WD_HEAVY_SLAM.get(),
                secondary ? 0.85F : 1.0F);
    }

    private static boolean isClawOrBite(WardenDragonAttack attack) {
        return switch (attack) {
            case BITE, CLAW_L, CLAW_R, HIND_CLAW_L, HIND_CLAW_R,
                    TAIL_SWEEP_L, TAIL_SWEEP_R, STONE_GRAB -> true;
            default -> false;
        };
    }

    private static void play(ServerLevel level, double x, double y, double z,
                             SoundEvent sound, float pitch) {
        level.playSound(null, x, y, z, sound, SoundSource.HOSTILE, SOUND_VOLUME, pitch);
    }

    private static void ring(ServerLevel level, ParticleOptions particle, Vec3 center,
                             double radius, int points) {
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            level.sendParticles(particle, x, center.y + 0.15, z, 1, 0, 0, 0, 0);
        }
    }

    private static ServerLevel serverLevel(WardenDragonEntity dragon) {
        return dragon.level() instanceof ServerLevel server ? server : null;
    }
}
