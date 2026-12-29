package com.ember.duality.element.reaction.entity;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementManager;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
 * Stationary ground hazard spawned by the Frost Spore reaction (Ice + Nature).
 *
 * <p>The patch follows {@code BloomCore}'s shape (plain {@link Entity}, synched remaining-tick
 * counter, client/server split tick, spawn packet, ground-oriented presentation) and
 * {@code MagmaPuddle}'s timing: one small capped {@link ReactionSplash} of Ice per second for its
 * whole ~4 second life. Where the puddle only scalds, the patch is the reaction's seeding made
 * spatial - each pulse chills its victims, slows them, and blooms a fresh Ice aura on them, which
 * is what the instant spread this entity replaced used to do, but as a zone a player can see and
 * leave rather than an invisible exchange between bodies. There is no target reference, no
 * velocity integration and no collision handling anywhere in this class.
 *
 * <p>The one identity the patch does carry is the reaction's author: {@link #authorId}, handed
 * over at spawn and persisted, is an <em>exclusion</em> list of one - the pulses must never hit
 * the player whose reaction planted the spores - resolved through
 * {@link ReactionSplash#resolveAuthor} each pulse because the author may die or log out during
 * the patch's life. It is not an ownership link: nothing about the patch follows, obeys or
 * credits the author.
 *
 * <p>No block is touched anywhere in this class, and no blast API is used: no level detonation
 * call, no blast particle. That absence is asserted by {@code FrostSporeLifecycleTest}, which
 * greps this very file for the forbidden vocabulary - so this class must not even name the APIs
 * it avoids.
 */
public class FrostSpore extends Entity {

    /** Total lifetime, ~4 seconds at 20 tps. */
    public static final int LIFETIME_TICKS = 80;
    /** Ticks between damage pulses: the periodic states' one-per-second cadence floor. */
    public static final int TICK_INTERVAL_TICKS = 20;
    /** Damage per pulse. {@link ReactionSplash} scales it per victim through resistance and falloff. */
    public static final float TICK_DAMAGE = 1.0f;
    /** Pulse reach. A creeping patch, wider than the puddle it shares a shape with. */
    public static final double SPORE_RADIUS = 2.5;
    /**
     * The visual echo of the radius: the 2026-09-15 global tone-down shrank the coded crust and
     * this rim to match, while the damage radius stayed honest. The renderer and the rim
     * particles both read this, so the drawn crust and its snowflakes can never drift apart.
     */
    public static final float VISUAL_RADIUS_SCALE = 0.6f;
    /**
     * Bodies one pulse may reach. The shared reaction cap, so a patch in a mob farm pays out over
     * the three nearest victims rather than over however many happen to be standing in it.
     */
    public static final int SPORE_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    /** The chill each pulse lands on a victim it damaged - a tease, not the freeze. */
    public static final int SLOW_TICKS = 40;
    /** The Ice aura each pulse blooms on a victim it damaged - the seeding this reaction exists for. */
    public static final int SEED_DURATION_TICKS = 60;

    /** The reaction this patch seeds in its victims' auras, for attribution. */
    public static final ResourceLocation REACTION_ID = new ResourceLocation(Duality.MOD_ID, "frost_spore");

    // 2026-09-14 global tone-down (owner's verdict: "quá chói, chiếm diện tích quá"): the mist
    // breathes at half the old cadence over a third less area, and the rim/pulse throw half the
    // flakes. 2026-09-15: the rim rides the scaled visual radius now and the pulse sound dropped
    // a step - the damage radius constant stays honest.
    private static final int IDLE_PARTICLE_INTERVAL = 6;
    private static final int IDLE_MIST_COUNT = 1;
    private static final int RING_PARTICLE_COUNT = 6;
    private static final int PULSE_PARTICLE_COUNT = 4;
    private static final float PULSE_SOUND_VOLUME = 0.18f;

    /** How far below the patch the surface search reaches before giving up. */
    private static final double GROUND_SEARCH_DEPTH = 4.0;
    /** Nudged just clear of the surface so flat particles are not swallowed by the block face. */
    private static final double GROUND_CLEARANCE = 0.05;

    private static final EntityDataAccessor<Integer> REMAINING_TICKS =
            SynchedEntityData.defineId(FrostSpore.class, EntityDataSerializers.INT);

    /** Server-side pulse counter; the latch that caps the patch at its four pulses. */
    private int pulsesFired = 0;
    /**
     * The reaction's author, if one is known - the one living body each pulse must never touch. A
     * UUID rather than a reference: the author may die or log out during the patch's lifetime, and
     * a stale reference would keep them loaded. Null means "no author to protect" (a command-spawned
     * patch), which gathers exactly as before.
     */
    @Nullable
    private UUID authorId;

    public FrostSpore(EntityType<? extends FrostSpore> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
    }

    public FrostSpore(Level level) {
        this(ModEntities.FROST_SPORE.get(), level);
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

        // The patch is stationary. No movement integration exists anywhere here, and any delta the
        // base entity tick picked up (fluid push, for instance) is discarded immediately.
        this.setDeltaMovement(Vec3.ZERO);

        if (level().isClientSide()) {
            clientTick();
            return;
        }

        int remaining = getRemainingTicks();

        if (remaining <= 0) {
            // Expiry is the final pulse: the patch dies blooming.
            pulse();
            discard();
            return;
        }

        int age = LIFETIME_TICKS - remaining;
        if (age >= TICK_INTERVAL_TICKS * (pulsesFired + 1)) {
            pulse();
        }

        // No damage is dealt outside pulse(); the tick only shimmers and counts down.
        setRemainingTicks(remaining - 1);
    }

    /**
     * Client-side presentation only: the ice-flower patch. Never damages, never moves the entity,
     * never discards.
     *
     * <p>Two layers on the nature-spore palette the Design Bible assigns this pairing: a flat ring
     * of snowflakes marking the patch's edge on the surface - the radius made legible, Bloom's ring
     * idiom - and a cold spore mist breathing above it, so the patch reads as flora that happens
     * to be frozen rather than as a flat decal.
     */
    private void clientTick() {
        if (this.tickCount % IDLE_PARTICLE_INTERVAL != 0) return;

        double surfaceY = surfaceBelow();

        for (int i = 0; i < IDLE_MIST_COUNT; i++) {
            level().addParticle(ParticleTypes.SPORE_BLOSSOM_AIR, true,
                    getX() + (this.random.nextDouble() - 0.5) * 0.9,
                    surfaceY + 0.2 + this.random.nextDouble() * 0.5,
                    getZ() + (this.random.nextDouble() - 0.5) * 0.9,
                    0.0, 0.005, 0.0);
        }

        double charge = 1.0 - (double) getRemainingTicks() / LIFETIME_TICKS;
        double rim = 0.45 + (SPORE_RADIUS * VISUAL_RADIUS_SCALE - 0.45) * Math.min(1.0, Math.max(0.0, charge));
        for (int i = 0; i < RING_PARTICLE_COUNT; i++) {
            double angle = Math.PI * 2 * i / RING_PARTICLE_COUNT + this.tickCount * 0.05;
            level().addParticle(ParticleTypes.SNOWFLAKE, true,
                    getX() + Math.cos(angle) * rim,
                    surfaceY,
                    getZ() + Math.sin(angle) * rim,
                    0.0, 0.01, 0.0);
        }
    }

    /**
     * One pulse: a burst of snowflakes, a soft crunch, one capped splash of Ice whose victims are
     * chilled, slowed and freshly seeded with an Ice aura. Latched by {@link #pulsesFired} so the
     * patch can never pulse more than its four times.
     */
    private void pulse() {
        if (pulsesFired >= LIFETIME_TICKS / TICK_INTERVAL_TICKS) return;
        pulsesFired++;

        if (level() instanceof ServerLevel serverLevel) {
            double surfaceY = surfaceBelow();
            // Per-player overload with its force flag - the flag survives the Minimal particle
            // setting, and the null target these calls used to pass crashed the server (the
            // overload dereferences its player unconditionally; it was never a broadcast).
            for (ServerPlayer witness : serverLevel.players()) {
                if (witness.distanceToSqr(this) <= 1024.0) {
                    serverLevel.sendParticles(witness, ParticleTypes.SNOWFLAKE, true, getX(), surfaceY + 0.1, getZ(),
                            PULSE_PARTICLE_COUNT, SPORE_RADIUS * 0.25, 0.12, SPORE_RADIUS * 0.25, 0.01);
                }
            }
        }

        // A step in the snow, not a roar: this fires four times per patch. The mod's layered
        // frost-spore event (snow crunch + an ice chime) so the patch reads as its own thing.
        level().playSound(null, getX(), getY(), getZ(), ModSounds.HAZARD_FROST_SPORE.get(),
                SoundSource.PLAYERS, PULSE_SOUND_VOLUME, 1.2f);

        // Damage goes through the shared splash helper - that is what buys the cap, the falloff and
        // the per-victim resistance - and the chill, the slow and the seeding ride the same gather
        // via onHit, so a body is seeded only by a pulse that actually damaged it. The author is
        // resolved fresh each pulse: they may have died or logged out since the last one, and a
        // gone author protects nobody further.
        LivingEntity author = ReactionSplash.resolveAuthor(authorId, level());
        int victims = ReactionSplash.splash(this, ElementIds.ICE, SPORE_RADIUS, SPORE_TARGETS, TICK_DAMAGE,
                victim -> {
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, 0));
                    ElementManager.applyElement(victim, ElementIds.ICE, SEED_DURATION_TICKS, 1,
                            AfflictionSource.reaction(REACTION_ID));
                },
                author);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=FROST_SPORE_PULSE pos={},{},{} victims={} pulses={}",
                getX(), getY(), getZ(), victims, pulsesFired);
    }

    /**
     * The Y of the first solid surface below the patch, nudged clear of the block face. Falls back
     * to the patch's own Y when nothing is found within {@link #GROUND_SEARCH_DEPTH}, so a patch
     * over a drop still draws something instead of scattering its ring into the void.
     *
     * <p>This is a read, not a reposition: it computes where to draw particles and never touches the
     * patch's position. Same downward-clip idiom as {@code BloomCore}.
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
