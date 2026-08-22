package com.ember.duality.element.reaction.entity;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.executor.ReactionSplash;
import com.ember.duality.element.resistance.ReactionRules;
import com.ember.duality.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nonnull;

/**
 * Stationary seed entity spawned by the Bloom reaction (Water + Nature).
 *
 * <p>The core is deliberately <em>not</em> a projectile. It follows {@code SkillProjectile}'s shape
 * (plain {@link Entity}, synched data, client/server split tick, spawn packet) but inherits none of
 * its movement, targeting or collision semantics: there is no owner reference, no target reference,
 * no velocity integration and no collision handling anywhere in this class.
 *
 * <p>Lifecycle: spawn at the reaction contact point, hold position while breathing for
 * {@link #LIFETIME_TICKS} ticks, contract and pop at {@link #PRIME_TICKS} remaining, then burst
 * exactly once for a small AoE and remove itself. Damage is dealt <em>only</em> at that final burst.
 *
 * <p>The presentation is deliberately <em>ground-oriented</em>. Seeds are released at the core and
 * fall, a short stem connects the core to the surface below it so the core reads as rooted rather
 * than hovering, and the bloom ring is drawn flat on that surface, widening as the charge advances
 * so the area the burst will fill is legible before it fires. The surface is found with a single
 * downward {@link ClipContext.Block#COLLIDER} clip - the same idiom the spell circles use - and
 * nothing about it moves the core: only particles descend.
 *
 * <p>No blast API is used anywhere: no level detonation call, no blast particle, no block damage.
 * That absence is asserted by {@code BloomCoreLifecycleTest}, which greps this very file for the
 * forbidden vocabulary - so this class must not even name the APIs it avoids, blast or movement.
 */
public class BloomCore extends Entity {

    /** Total charging lifetime, ~3 seconds at 20 tps. */
    public static final int LIFETIME_TICKS = 60;
    /** Remaining-tick threshold at which the core contracts and plays its short air-pop. */
    public static final int PRIME_TICKS = 12;
    /** Base burst damage. {@link ReactionSplash} scales it per victim through {@link ReactionRules#calculateDamage}. */
    public static final float BURST_DAMAGE = 3.0f;
    /** Burst reach. Small on purpose - this is a seed pop, not a blast. */
    public static final double BURST_RADIUS = 2.0;
    /**
     * Bodies one burst may reach. The shared reaction cap, so a bloom in a mob farm pays out over the
     * three nearest victims rather than over however many happen to be standing in the radius.
     */
    public static final int BURST_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    private static final int IDLE_PARTICLE_INTERVAL = 4;
    private static final int IDLE_PARTICLE_COUNT = 2;
    private static final double IDLE_RADIUS_BASE = 0.30;
    private static final double IDLE_RADIUS_SWING = 0.12;
    private static final int BURST_PARTICLE_COUNT = 8;
    private static final float PRIME_SOUND_VOLUME = 0.35f;
    private static final float BURST_SOUND_VOLUME = 0.50f;

    /** How far below the core the surface search reaches before giving up. */
    private static final double GROUND_SEARCH_DEPTH = 6.0;
    /** Nudged just clear of the surface so flat particles are not swallowed by the block face. */
    private static final double GROUND_CLEARANCE = 0.05;
    /** Seeds released per emission, given a downward velocity so the descent is visible. */
    private static final int SEED_COUNT = 3;
    private static final double SEED_DESCENT_SPEED = -0.14;
    private static final double SEED_SPREAD = 0.55;
    /** Particles marking the path between the core and the surface, so the core reads as rooted. */
    private static final int STEM_PARTICLE_COUNT = 2;
    /** The bloom ring drawn flat on the surface, widening as the charge advances. */
    private static final int RING_PARTICLE_COUNT = 10;
    private static final double RING_RADIUS_MIN = 0.45;
    private static final double RING_RADIUS_MAX = 1.20;
    /** Flat vertical spread on the burst, so the shell reads as a disc on the ground. */
    private static final double BURST_FLATNESS = 0.08;

    private static final EntityDataAccessor<Integer> REMAINING_TICKS =
            SynchedEntityData.defineId(BloomCore.class, EntityDataSerializers.INT);

    /** Server-side latch guaranteeing the burst runs exactly once. */
    private boolean hasBurst = false;
    /** Server-side latch guaranteeing the prime pop plays exactly once. */
    private boolean primed = false;

    public BloomCore(EntityType<? extends BloomCore> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
    }

    public BloomCore(Level level) {
        this(ModEntities.BLOOM_CORE.get(), level);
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

        // The core is stationary. No movement integration exists anywhere here, and any delta the base
        // entity tick picked up (fluid push, for instance) is discarded immediately.
        this.setDeltaMovement(Vec3.ZERO);

        if (level().isClientSide()) {
            clientTick();
            return;
        }

        int remaining = getRemainingTicks();

        if (remaining <= PRIME_TICKS && !primed) {
            primed = true;
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.BONE_MEAL_USE,
                    SoundSource.PLAYERS, PRIME_SOUND_VOLUME, 1.8f);
        }

        if (remaining <= 0) {
            burst();
            return;
        }

        // No damage of any kind is dealt during the charging lifetime.
        setRemainingTicks(remaining - 1);
    }

    /**
     * Client-side presentation only: particles. Never damages, never moves, never discards.
     * The inflate/deflate animation is particle geometry - the renderer draws no model.
     *
     * <p>Four layers, drawn in the order a viewer reads them: the breathing core itself, seeds
     * falling out of it, the stem those seeds fall along, and the ring forming on the ground. The
     * last three are what make the effect ground-oriented; the core layer is unchanged.
     */
    private void clientTick() {
        if (this.tickCount % IDLE_PARTICLE_INTERVAL != 0) return;

        boolean priming = getRemainingTicks() <= PRIME_TICKS;
        double breathe = IDLE_RADIUS_BASE + Math.sin(this.tickCount * 0.15) * IDLE_RADIUS_SWING;
        double radius = priming ? IDLE_RADIUS_BASE * 0.4 : breathe;

        for (int i = 0; i < IDLE_PARTICLE_COUNT; i++) {
            double angle = Math.PI * 2 * i / IDLE_PARTICLE_COUNT + this.tickCount * 0.1;
            double jitter = priming ? (this.random.nextDouble() - 0.5) * 0.12 : 0.0;
            level().addParticle(
                    i % 2 == 0 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.COMPOSTER,
                    getX() + Math.cos(angle) * radius + jitter,
                    getY() + 0.2 + jitter,
                    getZ() + Math.sin(angle) * radius + jitter,
                    0.0, priming ? -0.01 : 0.01, 0.0
            );
        }

        double surfaceY = surfaceBelow();
        drawDescendingSeeds(priming);
        drawStem(surfaceY);
        drawGroundRing(surfaceY, priming);
    }

    /**
     * The single burst: a small green/teal shell, one short fwoop, one small AoE, then removal.
     * Guarded by {@link #hasBurst} so it can never run twice.
     */
    private void burst() {
        if (hasBurst) return;
        hasBurst = true;

        if (level() instanceof ServerLevel serverLevel) {
            double surfaceY = surfaceBelow();

            // The shell opens flat on the surface the ring formed on: a wide horizontal spread
            // against a near-zero vertical one, which reads as a disc rather than a ball.
            serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), surfaceY, getZ(),
                    BURST_PARTICLE_COUNT * 2, BURST_RADIUS * 0.5, BURST_FLATNESS, BURST_RADIUS * 0.5, 0.02);
            serverLevel.sendParticles(ParticleTypes.COMPOSTER, getX(), surfaceY, getZ(),
                    BURST_PARTICLE_COUNT, BURST_RADIUS * 0.45, BURST_FLATNESS, BURST_RADIUS * 0.45, 0.03);

            // A column of spores rises out of the disc, then petals descend through it, so the
            // payoff resolves downward onto the ground instead of simply ending.
            serverLevel.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, getX(), surfaceY + 0.25, getZ(),
                    BURST_PARTICLE_COUNT, 0.35, 0.45, 0.35, 0.01);
            serverLevel.sendParticles(ParticleTypes.FALLING_SPORE_BLOSSOM, getX(), getY() + 0.3, getZ(),
                    BURST_PARTICLE_COUNT, BURST_RADIUS * 0.4, 0.1, BURST_RADIUS * 0.4, 0.0);
        }

        // Short air-pop, not a detonation. FIRECHARGE_USE is vanilla's whoosh, and no
        // blast sound event is referenced anywhere in this class.
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.FIRECHARGE_USE,
                SoundSource.PLAYERS, BURST_SOUND_VOLUME, 1.4f);

        // Damage goes through the shared splash helper rather than a loop of this class's own. That
        // is what buys the burst a target cap, distance falloff, and per-victim resistance, and it is
        // what stops a pile of cores popping together from stacking on one body: the helper leaves
        // vanilla invulnerability frames alone, so simultaneous cores land once, not once each.
        int victims = ReactionSplash.splash(this, ElementIds.NATURE, BURST_RADIUS, BURST_TARGETS, BURST_DAMAGE, null);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=BLOOM_CORE_BURST pos={},{},{} victims={}",
                getX(), getY(), getZ(), victims);

        discard();
    }

    /**
     * The Y of the first solid surface below the core, nudged clear of the block face. Falls back to
     * the core's own Y when nothing is found within {@link #GROUND_SEARCH_DEPTH}, so a bloom over a
     * drop still draws something instead of scattering its ring into the void.
     *
     * <p>This is a read, not a reposition: it computes where to draw particles and never touches the
     * core's position. Same downward-clip idiom as {@code SpellCircleAnchor}.
     */
    private double surfaceBelow() {
        Vec3 from = new Vec3(getX(), getY(), getZ());
        Vec3 to = new Vec3(getX(), getY() - GROUND_SEARCH_DEPTH, getZ());
        BlockHitResult hit = level().clip(new ClipContext(
                from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() != HitResult.Type.MISS ? hit.getLocation().y + GROUND_CLEARANCE : getY();
    }

    /**
     * Seeds leaving the core with a downward velocity, so they are seen travelling rather than
     * appearing where they land. The falling spore particle carries vanilla's own gravity and
     * landing puff, which is what sells the descent; the spread tightens while priming so the last
     * seeds drop straight into the middle of the ring.
     */
    private void drawDescendingSeeds(boolean priming) {
        double spread = priming ? SEED_SPREAD * 0.45 : SEED_SPREAD;
        double speed = priming ? SEED_DESCENT_SPEED * 2.0 : SEED_DESCENT_SPEED;

        for (int i = 0; i < SEED_COUNT; i++) {
            level().addParticle(ParticleTypes.FALLING_SPORE_BLOSSOM,
                    getX() + (this.random.nextDouble() - 0.5) * spread,
                    getY() + 0.15,
                    getZ() + (this.random.nextDouble() - 0.5) * spread,
                    0.0, speed, 0.0);
        }
    }

    /**
     * The path between the core and the surface, marked so the core reads as rooted to the ground
     * and so the descent stays legible between seed releases rather than only at the moment one
     * happens.
     */
    private void drawStem(double surfaceY) {
        double drop = getY() - surfaceY;
        if (drop <= 0.0) return;

        for (int i = 1; i <= STEM_PARTICLE_COUNT; i++) {
            double fraction = (double) i / (STEM_PARTICLE_COUNT + 1);
            level().addParticle(ParticleTypes.COMPOSTER,
                    getX(), getY() - drop * fraction, getZ(),
                    0.0, SEED_DESCENT_SPEED, 0.0);
        }
    }

    /**
     * The bloom forming on the ground: a flat ring on the surface, widening from
     * {@link #RING_RADIUS_MIN} to {@link #RING_RADIUS_MAX} as the charge advances, so the area the
     * burst will fill is readable before it fires. Drawn at the surface rather than at the core,
     * which is the whole of what makes the effect ground-oriented.
     */
    private void drawGroundRing(double surfaceY, boolean priming) {
        double charge = 1.0 - (double) getRemainingTicks() / LIFETIME_TICKS;
        double eased = Math.min(1.0, Math.max(0.0, charge));
        double radius = RING_RADIUS_MIN + (RING_RADIUS_MAX - RING_RADIUS_MIN) * eased;
        double spin = this.tickCount * 0.06;

        for (int i = 0; i < RING_PARTICLE_COUNT; i++) {
            double angle = Math.PI * 2 * i / RING_PARTICLE_COUNT + spin;
            level().addParticle(
                    priming || i % 3 == 0 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.COMPOSTER,
                    getX() + Math.cos(angle) * radius,
                    surfaceY,
                    getZ() + Math.sin(angle) * radius,
                    0.0, 0.01, 0.0);
        }
    }

    @Override
    protected void addAdditionalSaveData(@Nonnull CompoundTag tag) {
        tag.putInt("remaining_ticks", getRemainingTicks());
        tag.putBoolean("primed", primed);
    }

    @Override
    protected void readAdditionalSaveData(@Nonnull CompoundTag tag) {
        if (tag.contains("remaining_ticks")) {
            setRemainingTicks(tag.getInt("remaining_ticks"));
        }
        this.primed = tag.getBoolean("primed");
    }

    @Nonnull
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
