package com.ember.duality.client.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nonnull;

/**
 * Emitter for particles that are meant to stay with a moving entity.
 *
 * <p>Vanilla particles are anchored to the world, not to whatever spawned them. An aura built by dropping a
 * particle at an entity's current position each tick therefore paints a stationary trail of where the entity
 * <em>was</em>: the effect visibly detaches and smears behind anything that moves, which is worst on exactly the
 * mobs a player is fighting. Every Duality effect that is supposed to travel with an entity emits through here
 * so the two corrections cannot be forgotten at a call site:
 *
 * <ul>
 *   <li><b>The particle inherits the entity's movement.</b> Read from the position delta of the tick that just
 *       finished, not from {@code getDeltaMovement()} — a mob on the client is moved by interpolating server
 *       position packets, and its delta-movement vector does not reliably reflect that motion.</li>
 *   <li><b>The particle's lifetime is clamped.</b> A vanilla flame lives around thirty ticks; at sprinting speed
 *       that is several blocks of tail even with motion inherited. Short-lived particles cannot accumulate into
 *       a ghost, and an aura reads as a tight shell rather than a comet.</li>
 * </ul>
 *
 * <p>Reaching the particle engine directly is the only way to set a lifetime, so the culling that
 * {@code Level.addParticle} would have applied is reproduced here with vanilla's own numbers — cull past 32
 * blocks from the camera, drop one in three on Decreased, emit nothing on Minimal. Skipping that would quietly
 * override a graphics setting the player chose.
 *
 * <p>Deliberately not used by effects whose <em>point</em> is to be left behind — dash streaks, weapon arcs,
 * impact bursts. Those are trails; inheriting motion would defeat them.
 */
public final class EntityParticleEmitter {

    /**
     * Ticks an entity-attached particle is allowed to live.
     *
     * <p>Long enough to register as a shape, short enough that any residual tail stays under a block at
     * sprinting speed.
     */
    public static final int DEFAULT_LIFETIME = 8;

    /**
     * Ceiling on the per-tick movement a particle may inherit, in blocks.
     *
     * <p>A teleport, a respawn, or a dimension change appears as an enormous single-tick position delta. Handing
     * that to a particle as velocity would fire the aura across the world.
     */
    private static final double MAX_INHERITED_MOTION = 1.0;

    private static final double CAMERA_CULL_DISTANCE_SQR = 1024.0;

    private EntityParticleEmitter() {}

    /**
     * Whether entity-attached particles should be emitted at all this tick.
     *
     * <p>Covers the paused case as well as the graphics setting. {@code ClientTickEvent} keeps firing on the
     * pause screen while {@code tickCount} stops advancing, so any cadence gate of the form
     * {@code tickCount % n == 0} stays stuck on whichever tick it was true for and orbit angles stop changing —
     * every paused frame stacked another particle onto the same point until the aura became a solid blob.
     */
    public static boolean suppressed(@Nonnull Minecraft mc) {
        return mc.level == null
                || mc.isPaused()
                || mc.options.particles().get() == ParticleStatus.MINIMAL;
    }

    /**
     * The movement an entity actually made during the tick that just ended.
     *
     * <p>{@code xOld}/{@code yOld}/{@code zOld} are stamped by {@code setOldPosAndRot()} at the top of the
     * entity's tick and read nowhere else in vanilla, so at the end of the tick their difference from the
     * current position is precisely this tick's displacement — whether it came from AI, from knockback, or from
     * interpolating a server position packet.
     */
    @Nonnull
    public static Vec3 inheritedMotion(@Nonnull LivingEntity anchor) {
        return new Vec3(
                clamp(anchor.getX() - anchor.xOld),
                clamp(anchor.getY() - anchor.yOld),
                clamp(anchor.getZ() - anchor.zOld));
    }

    /** Package-private rather than private so the clamp can be asserted without a world or an entity. */
    static double clamp(double delta) {
        if (!Double.isFinite(delta)) {
            return 0.0;
        }
        return Math.max(-MAX_INHERITED_MOTION, Math.min(MAX_INHERITED_MOTION, delta));
    }

    /** Emits one particle that travels with {@code anchor} and expires after {@link #DEFAULT_LIFETIME}. */
    public static void emit(@Nonnull Minecraft mc, @Nonnull LivingEntity anchor, @Nonnull ParticleOptions type,
                            double x, double y, double z, double dx, double dy, double dz) {
        emit(mc, inheritedMotion(anchor), type, x, y, z, dx, dy, dz, DEFAULT_LIFETIME);
    }

    /**
     * Emits one particle carried by a precomputed motion vector.
     *
     * <p>Takes the vector rather than the entity so a caller emitting many particles for one entity in one tick
     * resolves the motion once. {@link #inheritedMotion} produces it.
     */
    public static void emit(@Nonnull Minecraft mc, @Nonnull Vec3 carry, @Nonnull ParticleOptions type,
                            double x, double y, double z, double dx, double dy, double dz, int lifetime) {
        if (mc.level == null) {
            return;
        }
        if (mc.options.particles().get() == ParticleStatus.DECREASED && mc.level.random.nextInt(3) == 0) {
            return;
        }
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z) > CAMERA_CULL_DISTANCE_SQR) {
            return;
        }

        Particle particle = mc.particleEngine.createParticle(type, x, y, z,
                dx + carry.x, dy + carry.y, dz + carry.z);
        if (particle != null) {
            particle.setLifetime(Math.max(1, lifetime));
        }
    }
}
