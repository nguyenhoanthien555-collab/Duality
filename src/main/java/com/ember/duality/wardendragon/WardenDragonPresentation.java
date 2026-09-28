package com.ember.duality.wardendragon;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * The server-side half of the boss's presentation: bounded, event-driven particles and the few
 * broadcast sounds the fight owns.
 *
 * <p>THE SPLIT THIS CLASS RESPECTS. The client already plays a cue for every marker of every clip -
 * that is {@code WardenDragonEntity}'s marker instruction handler, and it costs nothing new. So this
 * class never repeats it: it adds the <em>visual</em> half of markers, the moments no marker covers
 * (phase transitions, death), and exactly one layered sound - the ultimate's boom, over the generic
 * impact cue, and the transition roar, over nothing at all. No sustained loops, no per-tick emitters,
 * no second copy of a sound the client already plays.
 *
 * <p>EVERY BOUND IS A NAMED CONSTANT. The largest single burst this class can emit is
 * {@link #BURST_COUNT} particles; a ring is {@link #RING_POINTS} single-particle sends that draw a
 * circle rather than one spread call, because a spread call is a blob and a telegraph has to be a
 * shape. Everything fires from an event - a marker, a transition, a death, a sustained pulse - and
 * nothing here has a tick loop, a level scan, or a reference to networking. That is the performance
 * contract: the cost of a moment is paid when the moment happens, never per tick.
 *
 * <p>THE SHAPES ARE THE TELEGRAPHS. A radial attack rings the arena at its reach; an anchored attack
 * rings the captured position at the zone's radius, which is the ground the player has to leave; a
 * directional attack fans along its lane. The impact then repeats the same geometry, so the danger
 * shape and the warning shape are one shape - the player learns to read a ring once and has read
 * every ring in the fight.
 */
final class WardenDragonPresentation {

    /** Points drawn per warning or impact ring. A ring is one send per point, precisely placed. */
    static final int RING_POINTS = 24;
    /** The fan of puffs that marks a directional lane. */
    static final int FAN_POINTS = 6;
    /** The largest particle count any single burst call passes. */
    static final int BURST_COUNT = 24;
    /** Particles per sustained pulse - deliberately small, because pulses repeat. */
    static final int PULSE_COUNT = 12;
    /** The boss volume the client's own marker cues already use; broadcasts match it. */
    static final float SOUND_VOLUME = 5.0F;

    private WardenDragonPresentation() {
    }

    /**
     * The visual half of a marker that just fired, for a real attack clip only - the entity never
     * calls this for a stagger or a transition, which is half of why those clips cannot be mistaken
     * for attacks.
     *
     * <p>{@code CHARGE} draws nothing: the committed wind-up's cue is the body the player can already
     * see, and a dash's cue is the dash. {@code RECOVERY} and {@code END} are state boundaries, not
     * beats.
     */
    static void onMarker(WardenDragonEntity dragon, WardenDragonAttack attack,
                         WardenDragonMarker marker) {
        ServerLevel level = serverLevel(dragon);
        if (level == null) {
            return;
        }
        switch (marker) {
            case TELEGRAPH -> telegraph(level, dragon, attack);
            case IMPACT -> impact(level, dragon, attack, 1.0);
            case SECONDARY_IMPACT -> impact(level, dragon, attack, attack.secondaryReachScale());
            default -> { }
        }
    }

    /**
     * A sustained pulse: the smallest presentation in the fight, because it repeats - a breath pulse
     * draws the lane the stream is burning, a vent pulse hints the aura's edge, and nothing here
     * scales with how long the window stays open.
     */
    static void onSustainedPulse(WardenDragonEntity dragon, WardenDragonAttack attack) {
        ServerLevel level = serverLevel(dragon);
        if (level == null) {
            return;
        }
        Vec3 origin = WardenDragonImpact.volumeOrigin(dragon, attack);
        double reach = attack.horizontalReach(dragon.getBbWidth());
        if (attack.isRadial()) {
            ring(level, ParticleTypes.SCULK_SOUL, origin, reach * 0.5, RING_POINTS / 2);
            return;
        }
        Vec3 axis = WardenDragonHitVolume.axis(attack, dragon.getYRot());
        for (int i = 1; i <= PULSE_COUNT; i++) {
            Vec3 at = origin.add(axis.scale(reach * i / (double) PULSE_COUNT));
            level.sendParticles(ParticleTypes.DRAGON_BREATH, at.x, at.y + 0.5, at.z, 1, 0, 0, 0, 0);
        }
    }

    /**
     * The moment a phase begins: one roar, one soul burst, one explosion emitter. Fired exactly once
     * per phase because the transition itself is exactly once per phase - the machine refuses a second
     * transition while one runs, and the entity only fires this inside a successful begin.
     */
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
        level.playSound(null, dragon.getX(), centre.y, dragon.getZ(), SoundEvents.WARDEN_ROAR,
                SoundSource.HOSTILE, SOUND_VOLUME, 0.7F);
    }

    /**
     * Death: particles only. The death sound is vanilla's own, played once through the entity's
     * {@code getDeathSound} at exactly the right point in the death sequence - playing it again here
     * would be the duplicate this class exists not to have.
     */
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

    /**
     * The warning, drawn in the shape the impact will land in.
     *
     * <p>Anchored attacks warn at the captured position - the dodge is geometric, so the geometry is
     * what gets published. Radial attacks ring their own reach. Directional attacks fan their lane.
     */
    private static void telegraph(ServerLevel level, WardenDragonEntity dragon,
                                  WardenDragonAttack attack) {
        Vec3 origin = WardenDragonImpact.volumeOrigin(dragon, attack);
        double reach = attack.horizontalReach(dragon.getBbWidth());
        if (attack.isRadial()) {
            ring(level, ParticleTypes.SCULK_CHARGE_POP, origin, reach, RING_POINTS);
            return;
        }
        Vec3 axis = WardenDragonHitVolume.axis(attack, dragon.getYRot());
        for (int i = 1; i <= FAN_POINTS; i++) {
            Vec3 at = origin.add(axis.scale(reach * i / (double) FAN_POINTS));
            level.sendParticles(ParticleTypes.SCULK_CHARGE_POP, at.x, at.y + 0.2, at.z, 1, 0, 0, 0, 0);
        }
    }

    /**
     * The impact, in the same shape the warning drew. {@code reachScale} is the ring expansion for a
     * secondary marker; the ultimate additionally layers its own boom over the client's generic impact
     * cue, because a signature moment is the one place the kit spends an extra sound.
     */
    private static void impact(ServerLevel level, WardenDragonEntity dragon,
                               WardenDragonAttack attack, double reachScale) {
        Vec3 origin = WardenDragonImpact.volumeOrigin(dragon, attack);
        double reach = attack.horizontalReach(dragon.getBbWidth()) * reachScale;

        if (attack == WardenDragonAttack.WORLD_BREAK) {
            ring(level, ParticleTypes.CLOUD, origin, reach, RING_POINTS);
            ring(level, ParticleTypes.SCULK_SOUL, origin, reach, RING_POINTS);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, origin.x, origin.y, origin.z,
                    1, 0, 0, 0, 0);
            level.playSound(null, dragon.getX(), origin.y, dragon.getZ(),
                    SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, SOUND_VOLUME, 0.8F);
            return;
        }

        if (attack.damageKind() == WardenDragonAttack.DamageKind.SONIC) {
            level.sendParticles(ParticleTypes.SONIC_BOOM, origin.x, origin.y, origin.z, 1, 0, 0, 0, 0);
            return;
        }

        if (attack.isRadial()) {
            ring(level, ParticleTypes.CLOUD, origin, reach, RING_POINTS);
            level.sendParticles(ParticleTypes.SCULK_SOUL, origin.x, origin.y, origin.z,
                    BURST_COUNT / 2, reach * 0.3, attack.verticalReach() * 0.5, reach * 0.3, 0.02);
            return;
        }

        Vec3 axis = WardenDragonHitVolume.axis(attack, dragon.getYRot());
        level.sendParticles(ParticleTypes.POOF, origin.x + axis.x * reach * 0.5, origin.y,
                origin.z + axis.z * reach * 0.5, BURST_COUNT,
                reach * 0.25, attack.verticalReach() * 0.4, reach * 0.25, 0.05);
    }

    /**
     * A ring of single particles: one send per point, each precisely placed, because a spread call
     * draws a blob and a telegraph has to be a shape. The ring sits just above the ground the volume
     * is measured on.
     */
    private static void ring(ServerLevel level, ParticleOptions particle, Vec3 center,
                             double radius, int points) {
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            level.sendParticles(particle, x, center.y + 0.15, z, 1, 0, 0, 0, 0);
        }
    }

    /** The level as a {@link ServerLevel}, or null on the client - every caller is a no-op there. */
    private static ServerLevel serverLevel(WardenDragonEntity dragon) {
        return dragon.level() instanceof ServerLevel server ? server : null;
    }
}
