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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Stationary steam hazard spawned by the Steam reaction (Fire + Water).
 *
 * <p>The cloud follows {@code BloomCore}'s shape (plain {@link Entity}, synched remaining-tick
 * counter, client/server split tick, spawn packet) and {@code MagmaPuddle}'s timing: one small
 * capped {@link ReactionSplash} per second for its whole ~4 second life. Where the puddle dares a
 * body to stand in it, the cloud obscures - the particles are the payload as much as the chip
 * damage is, which is the whole identity the Design Bible gives this hazard. There is no target
 * reference, no velocity integration and no collision handling anywhere in this class.
 *
 * <p>The one identity the cloud does carry is the reaction's author: {@link #authorId}, handed
 * over at spawn and persisted, is an <em>exclusion</em> list of one - the pulses must never hit
 * the player whose reaction raised the steam - resolved through
 * {@link ReactionSplash#resolveAuthor} each pulse because the author may die or log out during
 * the cloud's life. It is not an ownership link: nothing about the cloud follows, obeys or
 * credits the author.
 *
 * <p>No block is touched anywhere in this class, and no blast API is used: no level detonation
 * call, no blast particle. That absence is asserted by {@code VaporCloudLifecycleTest}, which
 * greps this very file for the forbidden vocabulary - so this class must not even name the APIs
 * it avoids.
 */
public class VaporCloud extends Entity {

    /** Total lifetime, 2 seconds at 20 tps (thin obscuring steam cloud). */
    public static final int LIFETIME_TICKS = 40;
    /** Ticks between cloud pulses: the periodic states' one-per-second cadence floor. */
    public static final int TICK_INTERVAL_TICKS = 20;
    /** Damage per pulse: 0.0 (thin obscuring steam cloud; Steam's damage is in its direct multiplier burst). */
    public static final float TICK_DAMAGE = 0.0f;
    /** Pulse reach. Wider than a puddle: a cloud hangs, a pool sits. */
    public static final double CLOUD_RADIUS = 2.5;
    /**
     * Bodies one pulse may reach. The shared reaction cap, so a cloud over a mob farm pays out over
     * the three nearest victims rather than over however many happen to be standing in it.
     */
    public static final int CLOUD_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;
    /**
     * The visual echo of the radius: the 2026-09-15 global tone-down shrank the coded shells and
     * these puffs to match, while the damage radius stayed honest. The renderer and the puff
     * spread both read this, so the drawn bank and its billow can never drift apart.
     */
    public static final float VISUAL_RADIUS_SCALE = 0.6f;

    // 2026-09-14 global tone-down (owner's verdict: "quá chói, chiếm diện tích quá"): the puffs
    // billow at half the old cadence and the pulse throws half the particles over a third less
    // spread. The obscuring stays the cloud's identity - the puffs just no longer fill the whole
    // damage radius wall-to-wall. 2026-09-15: the spread rides the scaled visual radius and the
    // pulse sound dropped a step.
    private static final int IDLE_PARTICLE_INTERVAL = 4;
    private static final int IDLE_PUFF_COUNT = 1;
    private static final int PULSE_PARTICLE_COUNT = 4;
    private static final float PULSE_SOUND_VOLUME = 0.14f;

    private static final EntityDataAccessor<Integer> REMAINING_TICKS =
            SynchedEntityData.defineId(VaporCloud.class, EntityDataSerializers.INT);

    /** Server-side pulse counter; the latch that caps the cloud at its four pulses. */
    private int pulsesFired = 0;
    /**
     * The reaction's author, if one is known - the one living body each pulse must never touch. A
     * UUID rather than a reference: the author may die or log out during the cloud's lifetime, and
     * a stale reference would keep them loaded. Null means "no author to protect" (a command-spawned
     * cloud), which gathers exactly as before.
     */
    @Nullable
    private UUID authorId;

    public VaporCloud(EntityType<? extends VaporCloud> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
    }

    public VaporCloud(Level level) {
        this(ModEntities.VAPOR_CLOUD.get(), level);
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

        // The cloud is stationary - it hangs where the reaction raised it. No movement integration
        // exists anywhere here, and any delta the base entity tick picked up is discarded.
        this.setDeltaMovement(Vec3.ZERO);

        if (level().isClientSide()) {
            clientTick();
            return;
        }

        int remaining = getRemainingTicks();

        if (remaining <= 0) {
            // Expiry is the final pulse: the cloud condenses out with one last scald.
            pulse();
            discard();
            return;
        }

        int age = LIFETIME_TICKS - remaining;
        if (age >= TICK_INTERVAL_TICKS * (pulsesFired + 1)) {
            pulse();
        }

        // No damage is dealt outside pulse(); the tick only billows and counts down.
        setRemainingTicks(remaining - 1);
    }

    /**
     * Client-side presentation only: the billowing steam. Never damages, never moves the entity,
     * never discards.
     *
     * <p>Puffs of cloud drifting outward and slightly up, dense enough to read as a bank of steam
     * a player cannot see through, sparse enough to stay inside a particle budget. The obscuring
     * is purely visual - the same promise the puddle's rim makes about its radius, made here by
     * the cloud simply being in the way.
     */
    private void clientTick() {
        if (this.tickCount % IDLE_PARTICLE_INTERVAL != 0) return;

        for (int i = 0; i < IDLE_PUFF_COUNT; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double distance = this.random.nextDouble() * (CLOUD_RADIUS * VISUAL_RADIUS_SCALE - 0.2) * 0.75;
            level().addParticle(ParticleTypes.CLOUD, true,
                    getX() + Math.cos(angle) * distance,
                    getY() + 0.2 + this.random.nextDouble() * 0.5,
                    getZ() + Math.sin(angle) * distance,
                    0.02, 0.015, 0.02);
        }
    }

    /**
     * One damage pulse: a burst of extra steam, a quiet hiss, one capped splash of Water. Latched
     * by {@link #pulsesFired} so the cloud can never pulse more than its four times.
     */
    private void pulse() {
        if (pulsesFired >= LIFETIME_TICKS / TICK_INTERVAL_TICKS) return;
        pulsesFired++;

        if (level() instanceof ServerLevel serverLevel) {
            // Per-player overload with its force flag - the flag survives the Minimal particle
            // setting, and the null target these calls used to pass crashed the server (the
            // overload dereferences its player unconditionally; it was never a broadcast).
            for (ServerPlayer witness : serverLevel.players()) {
                if (witness.distanceToSqr(this) <= 1024.0) {
                    serverLevel.sendParticles(witness, ParticleTypes.CLOUD, true, getX(), getY() + 0.3, getZ(),
                            PULSE_PARTICLE_COUNT, CLOUD_RADIUS * 0.35, 0.30, CLOUD_RADIUS * 0.35, 0.01);
                }
            }
        }

        // A continued hiss, not a new one: the cloud's spawn already made the sound of steam. The
        // mod's layered vapor-cloud event (extinguish hiss + a bucket slosh) keeps the pulses wet.
        level().playSound(null, getX(), getY(), getZ(), ModSounds.HAZARD_VAPOR_CLOUD.get(),
                SoundSource.PLAYERS, PULSE_SOUND_VOLUME, 1.6f);

        // Damage goes through the shared splash helper - that is what buys the cap, the falloff and
        // the per-victim resistance. The author is resolved fresh each pulse: they may have died or
        // logged out since the last one, and a gone author protects nobody further.
        LivingEntity author = ReactionSplash.resolveAuthor(authorId, level());
        int victims = ReactionSplash.splash(this, ElementIds.WATER, CLOUD_RADIUS, CLOUD_TARGETS, TICK_DAMAGE,
                null, author);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=VAPOR_CLOUD_PULSE pos={},{},{} victims={} pulses={}",
                getX(), getY(), getZ(), victims, pulsesFired);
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
