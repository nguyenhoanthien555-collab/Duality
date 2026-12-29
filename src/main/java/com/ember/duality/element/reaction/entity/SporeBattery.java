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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Stationary seed entity spawned by the Galvanic Growth reaction (Lightning + Nature).
 *
 * <p>The battery is {@code BloomCore}'s exact shape - plain {@link Entity}, synched remaining-tick
 * counter, client/server split tick, spawn packet, hold position for {@link #LIFETIME_TICKS} ticks,
 * contract at {@link #PRIME_TICKS} remaining, pay out exactly once, remove itself - with the payoff
 * swapped: where the bloom pops for a disc of Nature on the ground, the battery discharges a chain
 * of Lightning, one capped {@link ReactionSplash} that arcs to the nearest bodies around it. The
 * reaction's own victim has already taken the zap as a direct hit at the moment of the reaction;
 * the battery's burst is the <em>chain</em> - the same zap reaching bodies the reaction never
 * touched, three seconds late, which is the whole trade the Design Bible gives this pairing: area
 * later in exchange for area now. There is no target reference, no velocity integration and no
 * collision handling anywhere in this class.
 *
 * <p>The one identity the battery does carry is the reaction's author: {@link #authorId}, handed
 * over at spawn and persisted, is an <em>exclusion</em> list of one - the chain must never arc back
 * into the player whose reaction planted the seed - resolved through
 * {@link ReactionSplash#resolveAuthor} at burst time because the author may die or log out during
 * the three-second charge. It is not an ownership link: nothing about the battery follows, obeys or
 * credits the author.
 *
 * <p>No block is touched anywhere in this class, and no blast API is used: no level detonation
 * call, no blast particle. That absence is asserted by {@code SporeBatteryLifecycleTest}, which
 * greps this very file for the forbidden vocabulary - so this class must not even name the APIs it
 * avoids.
 */
public class SporeBattery extends Entity {

    /** Total charging lifetime, ~3 seconds at 20 tps - Bloom's charge, exactly. */
    public static final int LIFETIME_TICKS = 60;
    /** Remaining-tick threshold at which the battery contracts and plays its short charge-whine. */
    public static final int PRIME_TICKS = 12;
    /** Chain damage per victim. The reaction's direct hit deals the same figure to its own victim. */
    public static final float ZAP_DAMAGE = 2.0f;
    /** Chain reach. Longer than the bloom's pop: arcs travel, petals do not. */
    public static final double ZAP_RADIUS = 3.0;
    /**
     * Bodies the chain may reach. The shared reaction cap, so a battery popping in a mob farm arcs
     * to the three nearest victims rather than to however many happen to be standing near it.
     */
    public static final int ZAP_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    // 2026-09-14 global tone-down + seed redesign (owner's verdict: "quá chói, chiếm diện tích
    // quá" / "lỡ có nhiều bloom thì thấy gì mà chạy"): the core is a small seed now and the burst
    // throws half the particles over a third less spread. 2026-09-15 (owner's order: "xóa vòng
    // bên ngoài của spore_battery"): the ground ring is gone entirely - wire and particles - and
    // the sounds dropped a step. A charging battery draws nothing but its seed and its sparks.
    private static final int IDLE_PARTICLE_INTERVAL = 6;
    private static final int IDLE_PARTICLE_COUNT = 2;
    private static final double IDLE_RADIUS_BASE = 0.15;
    private static final double IDLE_RADIUS_SWING = 0.06;
    private static final int SPARK_PARTICLE_INTERVAL = 10;
    private static final int SPARK_PARTICLE_COUNT = 1;
    private static final int BURST_PARTICLE_COUNT = 4;
    private static final float PRIME_SOUND_VOLUME = 0.20f;
    private static final float BURST_SOUND_VOLUME = 0.25f;
    private static final double BURST_FLATNESS = 0.35;

    private static final EntityDataAccessor<Integer> REMAINING_TICKS =
            SynchedEntityData.defineId(SporeBattery.class, EntityDataSerializers.INT);

    /** Server-side latch guaranteeing the burst runs exactly once. */
    private boolean hasBurst = false;
    /** Server-side latch guaranteeing the prime whine plays exactly once. */
    private boolean primed = false;
    /**
     * The reaction's author, if one is known - the one living body the chain must never arc into. A
     * UUID rather than a reference: the author may die or log out during the three-second charge,
     * and a stale reference would keep them loaded. Null means "no author to protect" (a
     * command-spawned battery), which gathers exactly as before.
     */
    @Nullable
    private UUID authorId;

    public SporeBattery(EntityType<? extends SporeBattery> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
    }

    public SporeBattery(Level level) {
        this(ModEntities.SPORE_BATTERY.get(), level);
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

        // The battery is stationary. No movement integration exists anywhere here, and any delta the
        // base entity tick picked up (fluid push, for instance) is discarded immediately.
        this.setDeltaMovement(Vec3.ZERO);

        if (level().isClientSide()) {
            clientTick();
            return;
        }

        int remaining = getRemainingTicks();

        if (remaining <= PRIME_TICKS && !primed) {
            primed = true;
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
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
     * Client-side presentation only: the charging spore ball. Never damages, never moves the
     * entity, never discards. The inflate/contract animation is particle geometry - the renderer
     * draws no model.
     *
     * <p>Two layers on the nature-spore palette: the small breathing seed, and the electric
     * sparks leaking out of it as the charge builds - the Lightning half of the pairing showing
     * through the Nature half. The 2026-09-15 owner order removed every ring the battery drew -
     * wire and particles alike ("xóa vòng bên ngoài của spore_battery"): the seed and its sparks
     * are the whole show, and a field of charging batteries paints nothing on the floor.
     */
    private void clientTick() {
        if (this.tickCount % IDLE_PARTICLE_INTERVAL != 0) return;

        boolean priming = getRemainingTicks() <= PRIME_TICKS;
        double breathe = IDLE_RADIUS_BASE + Math.sin(this.tickCount * 0.15) * IDLE_RADIUS_SWING;
        double radius = priming ? IDLE_RADIUS_BASE * 0.4 : breathe;

        for (int i = 0; i < IDLE_PARTICLE_COUNT; i++) {
            double angle = Math.PI * 2 * i / IDLE_PARTICLE_COUNT + this.tickCount * 0.1;
            level().addParticle(ParticleTypes.COMPOSTER, true,
                    getX() + Math.cos(angle) * radius,
                    getY() + 0.95,
                    getZ() + Math.sin(angle) * radius,
                    0.0, priming ? -0.01 : 0.01, 0.0);
        }

        if (this.tickCount % SPARK_PARTICLE_INTERVAL == 0) {
            for (int i = 0; i < SPARK_PARTICLE_COUNT; i++) {
                level().addParticle(ParticleTypes.ELECTRIC_SPARK, true,
                        getX() + (this.random.nextDouble() - 0.5) * 0.4,
                        getY() + 0.95 + (this.random.nextDouble() - 0.5) * 0.35,
                        getZ() + (this.random.nextDouble() - 0.5) * 0.4,
                        0.0, 0.0, 0.0);
            }
        }
    }

    /**
     * The single discharge: a shell of electric sparks through a haze of spores, one short crack,
     * one capped splash of Lightning arcing to the nearest bodies, then removal. Guarded by
     * {@link #hasBurst} so it can never run twice.
     */
    private void burst() {
        if (hasBurst) return;
        hasBurst = true;

        if (level() instanceof ServerLevel serverLevel) {
            // The discharge reads as arcs leaving the seed in every direction, a near-spherical
            // shell of sparks wrapped in the spores that carried the charge, rather than as a
            // ground disc like the bloom's pop.
            // Per-player overload with its force flag - the flag survives the Minimal particle
            // setting, and the null target these calls used to pass crashed the server (the
            // overload dereferences its player unconditionally; it was never a broadcast).
            for (ServerPlayer witness : serverLevel.players()) {
                if (witness.distanceToSqr(this) <= 1024.0) {
                    // The discharge reads as arcs leaving the seed in every direction, a near-spherical
                    // shell of sparks wrapped in the spores that carried the charge, rather than as a
                    // ground disc like the bloom's pop.
                    serverLevel.sendParticles(witness, ParticleTypes.ELECTRIC_SPARK, true, getX(), getY() + 0.2, getZ(),
                            BURST_PARTICLE_COUNT * 2, ZAP_RADIUS * 0.3, BURST_FLATNESS, ZAP_RADIUS * 0.3, 0.08);
                    serverLevel.sendParticles(witness, ParticleTypes.COMPOSTER, true, getX(), getY() + 0.2, getZ(),
                            BURST_PARTICLE_COUNT, ZAP_RADIUS * 0.25, BURST_FLATNESS * 0.7, ZAP_RADIUS * 0.25, 0.03);
                    serverLevel.sendParticles(witness, ParticleTypes.SPORE_BLOSSOM_AIR, true, getX(), getY() + 0.25, getZ(),
                            BURST_PARTICLE_COUNT, ZAP_RADIUS * 0.25, 0.35, ZAP_RADIUS * 0.25, 0.01);
                }
            }
        }

        // A short electric crack, not a thunderclap: this is a seed popping, not a strike. The mod's
        // layered spore-battery event (zap + composter rustle) so the chain is audible as the
        // battery's own voice, distinct from the storm cell's discharge.
        level().playSound(null, getX(), getY(), getZ(), ModSounds.HAZARD_SPORE_BATTERY.get(),
                SoundSource.PLAYERS, BURST_SOUND_VOLUME, 2.0f);

        // Damage goes through the shared splash helper rather than a loop of this class's own. That
        // is what buys the chain a target cap, distance falloff, and per-victim resistance, and it
        // is what stops a pile of batteries popping together from stacking on one body: the helper
        // leaves vanilla invulnerability frames alone, so simultaneous batteries land once, not
        // once each. The author is resolved at burst time, not spawn time: three seconds may have
        // passed since the reaction planted this seed, and a dead or logged-out author protects
        // nobody further.
        LivingEntity author = ReactionSplash.resolveAuthor(authorId, level());
        int victims = ReactionSplash.splash(this, ElementIds.LIGHTNING, ZAP_RADIUS, ZAP_TARGETS, ZAP_DAMAGE, null, author);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=SPORE_BATTERY_BURST pos={},{},{} victims={}",
                getX(), getY(), getZ(), victims);

        discard();
    }

    /** Called by the executor at spawn: the chain will never arc into the author of the reaction. */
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
