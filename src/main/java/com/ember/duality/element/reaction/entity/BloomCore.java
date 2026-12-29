package com.ember.duality.element.reaction.entity;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.reaction.executor.ReactionSplash;
import com.ember.duality.element.resistance.ReactionRules;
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
import net.minecraft.sounds.SoundEvents;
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
 * Stationary seed entity spawned by the Bloom reaction (Water + Nature).
 *
 * <p>The core is deliberately <em>not</em> a projectile. It follows {@code SkillProjectile}'s shape
 * (plain {@link Entity}, synched data, client/server split tick, spawn packet) but inherits none of
 * its movement, targeting or collision semantics: there is no target reference, no velocity
 * integration and no collision handling anywhere in this class. The one identity the core does
 * carry is the reaction's author: {@link #authorId}, handed over at spawn and persisted, exists so
 * the burst can exclude the player whose reaction planted the seed - it is an exclusion list of
 * one, not an ownership link, and it is resolved through {@link ReactionSplash#resolveAuthor} at
 * burst time because the author may die or log out before the core pops.
 *
 * <p>Lifecycle: spawn at the reaction contact point, hold position while breathing for
 * {@link #LIFETIME_TICKS} ticks, contract and pop at {@link #PRIME_TICKS} remaining, then burst
 * exactly once for a small AoE and remove itself. Damage is dealt <em>only</em> at that final burst.
 *
 * <p>The presentation is deliberately <em>ground-oriented</em> and, since the 2026-09-14 seed
 * redesign, deliberately <em>small</em>: the owner's verdict on the old bloom was that several
 * charging cores together covered so much of the screen there was nothing left to run to. The core
 * is now a seed - the coded shell the renderer draws starts small and swells gently with the
 * charge - and the particles follow suit: a few seeds fall from it, one stem particle marks the
 * path, and a tight root flare hugs the stem's base on the surface. The burst-radius promise
 * moved out of particles entirely; the renderer's thin wire ring at {@link #BURST_RADIUS} carries
 * it. The surface is found with a single downward {@link ClipContext.Block#COLLIDER} clip - the
 * same idiom the spell circles use - and nothing about it moves the core: only particles descend.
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

    // 2026-09-15 owner order ("cho bloom nhỏ lại hơn nữa, nhỏ gấp nhiều lần, nó chỉ nên là dạng
    // hạt nhỏ thôi"): everything the bloom draws came down again - the root flare halved, the
    // seed spread tightened, the sounds dropped a step. The bloom is small particles around a
    // swelling pip, nothing more.
    private static final int IDLE_PARTICLE_INTERVAL = 6;
    private static final int IDLE_PARTICLE_COUNT = 2;
    private static final double IDLE_RADIUS_BASE = 0.15;
    private static final double IDLE_RADIUS_SWING = 0.06;
    private static final int BURST_PARTICLE_COUNT = 4;
    private static final float PRIME_SOUND_VOLUME = 0.25f;
    private static final float BURST_SOUND_VOLUME = 0.35f;

    /** How far below the core the surface search reaches before giving up. */
    private static final double GROUND_SEARCH_DEPTH = 6.0;
    /** Nudged just clear of the surface so flat particles are not swallowed by the block face. */
    private static final double GROUND_CLEARANCE = 0.05;
    /** Seeds released per emission, given a downward velocity so the descent is visible. */
    private static final int SEED_COUNT = 2;
    private static final double SEED_DESCENT_SPEED = -0.14;
    private static final double SEED_SPREAD = 0.25;
    /** Particles marking the path between the core and the surface, so the core reads as rooted. */
    private static final int STEM_PARTICLE_COUNT = 1;
    /**
     * The root flare on the surface - a tight ring of particles around the stem's base that
     * widens slightly as the charge advances. Deliberately tiny: since the 2026-09-15 order the
     * bloom is nothing but small particles around its seed, and the flare marks where the stem
     * meets the ground - no radius promise is drawn anywhere anymore.
     */
    private static final int RING_PARTICLE_COUNT = 8;
    private static final double RING_RADIUS_MIN = 0.15;
    private static final double RING_RADIUS_MAX = 0.30;
    /** Flat vertical spread on the burst, so the shell reads as a disc on the ground. */
    private static final double BURST_FLATNESS = 0.08;

    private static final EntityDataAccessor<Integer> REMAINING_TICKS =
            SynchedEntityData.defineId(BloomCore.class, EntityDataSerializers.INT);

    /** Server-side latch guaranteeing the burst runs exactly once. */
    private boolean hasBurst = false;
    /** Server-side latch guaranteeing the prime pop plays exactly once. */
    private boolean primed = false;
    /**
     * The reaction's author, if one is known - the one living body the burst must never touch. A UUID
     * rather than a reference: the author may die or log out during the three-second charge, and a
     * stale reference would keep them loaded. Null means "no author to protect" (a command-spawned
     * core), which gathers exactly as before.
     */
    @Nullable
    private UUID authorId;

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
     * <p>Four layers, drawn in the order a viewer reads them: the breathing seed itself, seeds
     * falling out of it, the stem those seeds fall along, and the tight root flare where they land.
     * The last three are what make the effect ground-oriented; the seed layer is the telegraph.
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
                    i % 2 == 0 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.COMPOSTER, true,
                    getX() + Math.cos(angle) * radius + jitter,
                    getY() + 0.92 + jitter,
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
            // One packet per witnessing player through the per-player overload with its force
            // flag set: that flag is what survives the Minimal particle setting, and the null
            // target the calls used to pass crashed the server on every burst (the overload
            // dereferences its player unconditionally - it was never a broadcast).
            for (ServerPlayer witness : serverLevel.players()) {
                if (witness.distanceToSqr(this) <= 1024.0) {
                    // The shell opens flat on the surface the ring formed on: a wide horizontal
                    // spread against a near-zero vertical one, which reads as a disc rather than a ball.
                    serverLevel.sendParticles(witness, ParticleTypes.HAPPY_VILLAGER, true, getX(), surfaceY, getZ(),
                            BURST_PARTICLE_COUNT * 2, BURST_RADIUS * 0.35, BURST_FLATNESS, BURST_RADIUS * 0.35, 0.02);
                    serverLevel.sendParticles(witness, ParticleTypes.COMPOSTER, true, getX(), surfaceY, getZ(),
                            BURST_PARTICLE_COUNT, BURST_RADIUS * 0.30, BURST_FLATNESS, BURST_RADIUS * 0.30, 0.03);

                    // A column of spores rises out of the disc, then petals descend through it, so the
                    // payoff resolves downward onto the ground instead of simply ending.
                    serverLevel.sendParticles(witness, ParticleTypes.SPORE_BLOSSOM_AIR, true, getX(), surfaceY + 0.25, getZ(),
                            BURST_PARTICLE_COUNT, 0.25, 0.45, 0.25, 0.01);
                    serverLevel.sendParticles(witness, ParticleTypes.FALLING_SPORE_BLOSSOM, true, getX(), getY() + 0.3, getZ(),
                            BURST_PARTICLE_COUNT, BURST_RADIUS * 0.30, 0.1, BURST_RADIUS * 0.30, 0.0);
                }
            }
        }

        // Short air-pop, not a detonation: the mod's layered bloom-core event, vanilla's whoosh and
        // bone-meal cues stacked in sounds.json. No blast sound event is referenced anywhere in
        // this class.
        level().playSound(null, getX(), getY(), getZ(), ModSounds.HAZARD_BLOOM_CORE.get(),
                SoundSource.PLAYERS, BURST_SOUND_VOLUME, 1.4f);

        // Damage goes through the shared splash helper rather than a loop of this class's own. That
        // is what buys the burst a target cap, distance falloff, and per-victim resistance, and it is
        // what stops a pile of cores popping together from stacking on one body: the helper leaves
        // vanilla invulnerability frames alone, so simultaneous cores land once, not once each. The
        // author is resolved at burst time, not spawn time: three seconds may have passed since the
        // reaction planted this seed, and a dead or logged-out author protects nobody further.
        LivingEntity author = ReactionSplash.resolveAuthor(authorId, level());
        int victims = ReactionSplash.splash(this, ElementIds.NATURE, BURST_RADIUS, BURST_TARGETS, BURST_DAMAGE, null, author);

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
            level().addParticle(ParticleTypes.FALLING_SPORE_BLOSSOM, true,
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
            level().addParticle(ParticleTypes.COMPOSTER, true,
                    getX(), getY() - drop * fraction, getZ(),
                    0.0, SEED_DESCENT_SPEED, 0.0);
        }
    }

    /**
     * The root flare: a tight flat ring on the surface around the stem's base, widening slightly
     * from {@link #RING_RADIUS_MIN} to {@link #RING_RADIUS_MAX} as the charge advances. Small on
     * purpose - the seed itself is the telegraph now, and several charging cores must not paint
     * the floor between them. The burst's own reach is promised by the renderer's wire ring at
     * {@link #BURST_RADIUS}, not by these particles.
     */
    private void drawGroundRing(double surfaceY, boolean priming) {
        double charge = 1.0 - (double) getRemainingTicks() / LIFETIME_TICKS;
        double eased = Math.min(1.0, Math.max(0.0, charge));
        double radius = RING_RADIUS_MIN + (RING_RADIUS_MAX - RING_RADIUS_MIN) * eased;
        double spin = this.tickCount * 0.06;

        for (int i = 0; i < RING_PARTICLE_COUNT; i++) {
            double angle = Math.PI * 2 * i / RING_PARTICLE_COUNT + spin;
            level().addParticle(
                    priming || i % 3 == 0 ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.COMPOSTER, true,
                    getX() + Math.cos(angle) * radius,
                    surfaceY,
                    getZ() + Math.sin(angle) * radius,
                    0.0, 0.01, 0.0);
        }
    }

    /** Called by the executor at spawn: the burst will never touch the author of the reaction. */
    public void setAuthorId(@Nullable UUID authorId) {
        this.authorId = authorId;
    }

    @Override
    protected void addAdditionalSaveData(@Nonnull CompoundTag tag) {
        tag.putInt("remaining_ticks", getRemainingTicks());
        tag.putBoolean("primed", primed);
        if (authorId != null) {
            tag.putUUID("author_id", authorId);
        }
    }

    @Override
    protected void readAdditionalSaveData(@Nonnull CompoundTag tag) {
        if (tag.contains("remaining_ticks")) {
            setRemainingTicks(tag.getInt("remaining_ticks"));
        }
        this.primed = tag.getBoolean("primed");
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
