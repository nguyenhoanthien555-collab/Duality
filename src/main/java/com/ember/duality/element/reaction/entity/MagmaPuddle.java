package com.ember.duality.element.reaction.entity;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.executor.ReactionSplash;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Stationary ground hazard spawned by the Magma reaction (Fire + Earth).
 *
 * <p>The puddle follows {@code BloomCore}'s shape (plain {@link Entity}, synched remaining-tick
 * counter, client/server split tick, spawn packet, ground-oriented presentation) with Bloom's
 * charge-then-burst timing turned inside out: instead of one payoff at the end, it pays out on a
 * cadence - one small capped {@link ReactionSplash} of Fire per second for its whole ~5 second
 * life. A puddle is an area you leave, not a hit you take, so the counterplay is walking out of
 * it, and the cadence rather than a single burst is what makes leaving matter. There is no target
 * reference, no velocity integration and no collision handling anywhere in this class.
 *
 * <p>The one identity the puddle does carry is the reaction's author: {@link #authorId}, handed
 * over at spawn and persisted, is an <em>exclusion</em> list of one - the pulses must never hit
 * the player whose reaction poured the magma - resolved through
 * {@link ReactionSplash#resolveAuthor} each pulse because the author may die or log out during
 * the puddle's life. It is not an ownership link: nothing about the puddle follows, obeys or
 * credits the author.
 *
 * <p>No block is touched anywhere in this class: no fire is set, no block is placed, nothing is
 * destroyed. That absence is asserted by {@code MagmaPuddleLifecycleTest}, which greps this very
 * file for the forbidden vocabulary - so this class must not even name the APIs it avoids.
 */
public class MagmaPuddle extends Entity {

    /** Total lifetime, 2.5 seconds at 20 tps (3 pulses of 0.5 = 1.5 total). */
    public static final int LIFETIME_TICKS = 50;
    /** Ticks between damage pulses: the periodic states' one-per-second cadence floor. */
    public static final int TICK_INTERVAL_TICKS = 20;
    /** Maximum number of pulses over the puddle's lifetime (at ticks 20, 40, and expiry 50). */
    public static final int MAX_PULSES = 3;
    /** Damage per pulse. {@link ReactionSplash} scales it per victim through resistance and falloff. */
    public static final float TICK_DAMAGE = 0.5f;
    /** Pulse reach. A puddle on the ground, not a lake - a body standing one step out is safe. */
    public static final double PUDDLE_RADIUS = 2.0;
    /**
     * The visual echo of the radius: the 2026-09-15 owner order shrank the coded pool ("cho cái
     * vũng magma nhỏ lại tí") while the damage radius stayed honest. The renderer and the rim
     * particles both read this, so the drawn puddle and its particle rim can never drift apart.
     */
    public static final float VISUAL_RADIUS_SCALE = 0.6f;
    /**
     * Bodies one pulse may reach. The shared reaction cap, so a puddle in a mob farm pays out over
     * the three nearest victims rather than over however many happen to be standing in it.
     */
    public static final int PUDDLE_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    // 2026-09-14 global tone-down (owner's verdict: "quá chói, chiếm diện tích quá"): every hazard
    // emits at half its old cadence with roughly half the particles and a third-less spread.
    // 2026-09-15: the rim rides the scaled visual radius now and the pulse sound dropped a step -
    // the damage radius constants stay honest and untouched.
    private static final int IDLE_PARTICLE_INTERVAL = 6;
    private static final int IDLE_PARTICLE_COUNT = 1;
    private static final int RIM_PARTICLE_COUNT = 4;
    private static final int PULSE_PARTICLE_COUNT = 3;
    private static final float PULSE_SOUND_VOLUME = 0.18f;

    /** How far below the puddle the surface search reaches before giving up. */
    private static final double GROUND_SEARCH_DEPTH = 4.0;
    /** Nudged just clear of the surface so flat particles are not swallowed by the block face. */
    private static final double GROUND_CLEARANCE = 0.05;

    private static final EntityDataAccessor<Integer> REMAINING_TICKS =
            SynchedEntityData.defineId(MagmaPuddle.class, EntityDataSerializers.INT);

    /** Server-side pulse counter; the latch that caps the puddle at its five pulses. */
    private int pulsesFired = 0;
    /**
     * The reaction's author, if one is known - the one living body each pulse must never touch. A
     * UUID rather than a reference: the author may die or log out during the puddle's lifetime, and
     * a stale reference would keep them loaded. Null means "no author to protect" (a command-spawned
     * puddle), which gathers exactly as before.
     */
    @Nullable
    private UUID authorId;

    public MagmaPuddle(EntityType<? extends MagmaPuddle> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
    }

    public MagmaPuddle(Level level) {
        this(ModEntities.MAGMA_PUDDLE.get(), level);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(REMAINING_TICKS, LIFETIME_TICKS);
    }

    public int getRemainingTicks() {
        return this.entityData.get(REMAINING_TICKS);
    }

    public void setRemainingTicks(int ticks) {
        this.entityData.set(REMAINING_TICKS, Math.max(0, ticks));
    }

    @Override
    public void tick() {
        super.tick();

        // The puddle is stationary. No movement integration exists anywhere here, and any delta the
        // base entity tick picked up (fluid push, for instance) is discarded immediately.
        this.setDeltaMovement(Vec3.ZERO);

        if (level().isClientSide()) {
            clientTick();
            return;
        }

        int remaining = getRemainingTicks();

        if (remaining <= 0) {
            // Expiry is the final pulse: the puddle cools with one last scald.
            pulse();
            discard();
            return;
        }

        int age = LIFETIME_TICKS - remaining;
        if (age >= TICK_INTERVAL_TICKS * (pulsesFired + 1)) {
            pulse();
        }

        // No damage is dealt outside pulse(); the tick only simmers and counts down.
        setRemainingTicks(remaining - 1);
    }

    /**
     * Client-side presentation only: the simmering pool. Never damages, never moves the entity,
     * never discards.
     *
     * <p>Two layers, both drawn on the surface the executor spawned the puddle over: the molten
     * middle breathing where the reaction landed, and a dim rim marking the edge a body must step
     * past to be safe - the radius made legible, the way Bloom's ring announces its burst.
     */
    private void clientTick() {
        if (this.tickCount % IDLE_PARTICLE_INTERVAL != 0) return;

        double surfaceY = surfaceBelow();

        for (int i = 0; i < IDLE_PARTICLE_COUNT; i++) {
            level().addParticle(ParticleTypes.LAVA, true,
                    getX() + (this.random.nextDouble() - 0.5) * 0.35,
                    surfaceY + 0.05,
                    getZ() + (this.random.nextDouble() - 0.5) * 0.35,
                    0.0, 0.02, 0.0);
        }
        // Smoke off the surface, one thread per emission, so the pool reads hot rather than painted.
        level().addParticle(ParticleTypes.SMOKE, true,
                getX() + (this.random.nextDouble() - 0.5) * 0.4,
                surfaceY + 0.15,
                getZ() + (this.random.nextDouble() - 0.5) * 0.4,
                0.0, 0.03, 0.0);

        double rim = PUDDLE_RADIUS * VISUAL_RADIUS_SCALE - 0.12;
        for (int i = 0; i < RIM_PARTICLE_COUNT; i++) {
            double angle = Math.PI * 2 * i / RIM_PARTICLE_COUNT + this.tickCount * 0.04;
            level().addParticle(ParticleTypes.DRIPPING_LAVA, true,
                    getX() + Math.cos(angle) * rim,
                    surfaceY + 0.4,
                    getZ() + Math.sin(angle) * rim,
                    0.0, 0.0, 0.0);
        }
    }

    /**
     * One damage pulse: a splatter of lava, a soft pop, one capped splash of Fire. Latched by
     * {@link #pulsesFired} so the puddle can never pulse more than its five times.
     */
    private void pulse() {
        if (pulsesFired >= MAX_PULSES) return;
        pulsesFired++;

        if (level() instanceof ServerLevel serverLevel) {
            double surfaceY = surfaceBelow();
            // Per-player overload with its force flag - the flag survives the Minimal particle
            // setting, and the null target these calls used to pass crashed the server (the
            // overload dereferences its player unconditionally; it was never a broadcast).
            for (ServerPlayer witness : serverLevel.players()) {
                if (witness.distanceToSqr(this) <= 1024.0) {
                    serverLevel.sendParticles(witness, ParticleTypes.LAVA, true, getX(), surfaceY + 0.1, getZ(),
                            PULSE_PARTICLE_COUNT, PUDDLE_RADIUS * 0.25, 0.10, PUDDLE_RADIUS * 0.25, 0.02);
                }
            }
        }

        // A bubble popping in the pool, not a roar: this fires five times per puddle. The mod's
        // layered magma-puddle event (lava pop + fire crackle) so the pool has its own voice.
        level().playSound(null, getX(), getY(), getZ(), ModSounds.HAZARD_MAGMA_PUDDLE.get(),
                SoundSource.PLAYERS, PULSE_SOUND_VOLUME, 0.9f);

        // Damage goes through the shared splash helper - that is what buys the cap, the falloff and
        // the per-victim resistance. The author is resolved fresh each pulse: they may have died or
        // logged out since the last one, and a gone author protects nobody further.
        LivingEntity author = ReactionSplash.resolveAuthor(authorId, level());
        int victims = ReactionSplash.splash(this, ElementIds.FIRE, PUDDLE_RADIUS, PUDDLE_TARGETS, TICK_DAMAGE,
                null, author);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=MAGMA_PUDDLE_PULSE pos={},{},{} victims={} pulses={}",
                getX(), getY(), getZ(), victims, pulsesFired);
    }

    /**
     * The Y of the first solid surface below the puddle, nudged clear of the block face. Falls back
     * to the puddle's own Y when nothing is found within {@link #GROUND_SEARCH_DEPTH}, so a puddle
     * over a drop still draws something instead of scattering its rim into the void.
     *
     * <p>This is a read, not a reposition: it computes where to draw particles and never touches the
     * puddle's position. Same downward-clip idiom as {@code BloomCore}.
     */
    private double surfaceBelow() {
        Vec3 from = new Vec3(getX(), getY(), getZ());
        Vec3 to = new Vec3(getX(), getY() - GROUND_SEARCH_DEPTH, getZ());
        BlockHitResult hit = level().clip(new ClipContext(
                from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() != HitResult.Type.MISS ? hit.getLocation().y + GROUND_CLEARANCE : getY();
    }

    /** Called by the executor at spawn: the pulses will never touch the author of the reaction. */
    public void setAuthorId(@Nullable UUID authorId) {
        this.authorId = authorId;
    }

    @Override
    protected void addAdditionalSaveData(@Nonnull CompoundTag tag) {
        tag.putInt("remaining_ticks", getRemainingTicks());
        tag.putInt("pulses_fired", pulsesFired);
        if (authorId != null) {
            tag.putUUID("author_id", authorId);
        }
    }

    @Override
    protected void readAdditionalSaveData(@Nonnull CompoundTag tag) {
        if (tag.contains("remaining_ticks")) {
            setRemainingTicks(tag.getInt("remaining_ticks"));
        }
        this.pulsesFired = tag.getInt("pulses_fired");
        if (tag.hasUUID("author_id")) {
            this.authorId = tag.getUUID("author_id");
        }
    }

    @Nonnull
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
