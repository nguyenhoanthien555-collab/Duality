package com.ember.duality.element.reaction.entity;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementConfig;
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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Roaming storm entity spawned by the Storm Cell reaction (Lightning + Wind).
 *
 * <p>The cell follows {@link BloomCore}'s shape (plain {@link Entity}, synched remaining-tick
 * counter, client/server split tick, spawn packet) with one deliberate difference: where the core
 * roots itself and charges, the cell <em>drifts</em>. Every {@link #WANDER_INTERVAL_TICKS} it takes
 * a small random horizontal impulse, the impulse decays each tick, and a leash around the spawn
 * anchor steers it back once it reaches the edge - so it reads as a restless scrap of weather
 * wandering a few blocks, never as a pathfinding mob and never as a projectile chasing anything.
 * There is no target reference and no collision handling anywhere in this class. The one identity the
 * cell does carry is the reaction's author: {@link #authorId}, handed over at spawn and persisted, is
 * an <em>exclusion</em> list of one - the discharge must never hit the player whose reaction created
 * the cell - and it is resolved through {@link ReactionSplash#resolveAuthor} at discharge time because
 * the author may die or log out during the cell's four seconds of life. It is not an ownership link:
 * nothing about the cell follows, obeys or credits the author.
 *
 * <p>Lifecycle: spawn at the reaction contact point, drift for {@link #LIFETIME_TICKS} ticks,
 * discharge every {@link #DISCHARGE_INTERVAL_TICKS} of them, and the final discharge at expiry
 * removes the cell. Each discharge is one capped {@link ReactionSplash} zap plus a shove, so the
 * payoff inherits per-victim resistance, the shared target cap and vanilla invulnerability frames -
 * two cells over one crowd do not double-dip a body.
 *
 * <p>No blast API is used anywhere: no level detonation call, no blast particle, no block damage.
 * That absence is asserted by {@code StormCellLifecycleTest}, which greps this very file for the
 * forbidden vocabulary - so this class must not even name the APIs it avoids.
 */
public class StormCell extends Entity {

    /** Total lifetime, 2.5 seconds at 20 tps. */
    public static final int LIFETIME_TICKS = 50;
    /** Ticks between discharges; the first fires at this age, the second at expiry. */
    public static final int DISCHARGE_INTERVAL_TICKS = 25;
    /** Damage per discharge (2 x 1.25 = 2.5 total). {@link ReactionSplash} scales it per victim through resistance. */
    public static final float ZAP_DAMAGE = 1.25f;
    /** Discharge reach. Slightly wider than a Bloom pop - the cell roams, so it earns a little room. */
    public static final double ZAP_RADIUS = 3.0;
    /**
     * Bodies one discharge may reach. The shared reaction cap, so a storm over a mob farm pays out
     * over the three nearest victims rather than over however many happen to be standing in it.
     */
    public static final int ZAP_TARGETS = ReactionSplash.DEFAULT_MAX_TARGETS;

    private static final int WANDER_INTERVAL_TICKS = 10;
    private static final double DRIFT_SPEED = 0.08;
    private static final double DRIFT_DECAY = 0.90;
    /** How far from its spawn anchor the cell may wander before impulses steer it back. */
    private static final double DRIFT_LEASH = 2.5;

    // 2026-09-14 global tone-down (owner's verdict: "quá chói, chiếm diện tích quá"): the restless
    // ball throws half the sparks at half the cadence, and the discharge shell covers a third less
    // ground. 2026-09-15: the zap sound dropped a step with the rest of the reaction family. The
    // zap radius itself is untouched - it is the damage, and the renderer's ground ring still
    // promises it.
    private static final int IDLE_PARTICLE_INTERVAL = 4;
    private static final int IDLE_PARTICLE_COUNT = 2;
    private static final int ZAP_PARTICLE_COUNT = 4;
    private static final float ZAP_SOUND_VOLUME = 0.25f;

    private static final EntityDataAccessor<Integer> REMAINING_TICKS =
            SynchedEntityData.defineId(StormCell.class, EntityDataSerializers.INT);

    /** Server-side discharge counter; the latch that caps the cell at its two zaps. */
    private int zapsFired = 0;
    /** The anchor the drift leash is measured from. */
    private double anchorX;
    private double anchorZ;
    /** False until an anchor exists, so a cell spawned outside the executor adopts its own position. */
    private boolean hasAnchor = false;
    /**
     * The reaction's author, if one is known - the one living body each discharge must never touch.
     * A UUID rather than a reference: the author may die or log out during the cell's lifetime, and a
     * stale reference would keep them loaded. Null means "no author to protect" (a command-spawned
     * cell), which gathers exactly as before.
     */
    @Nullable
    private UUID authorId;

    public StormCell(EntityType<? extends StormCell> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
    }

    public StormCell(Level level) {
        this(ModEntities.STORM_CELL.get(), level);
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

        if (level().isClientSide()) {
            clientTick();
            return;
        }

        int remaining = getRemainingTicks();

        if (remaining <= 0) {
            // Expiry is the final discharge: the cell goes out with its second zap.
            zap();
            discard();
            return;
        }

        int age = LIFETIME_TICKS - remaining;
        if (age >= DISCHARGE_INTERVAL_TICKS * (zapsFired + 1)) {
            zap();
        }

        drift();

        // No damage is dealt outside zap(); the tick only wanders and counts down.
        setRemainingTicks(remaining - 1);
    }

    /**
     * Client-side presentation only: the restless ball of sparks the cell is. Never damages, never
     * moves the entity, never discards.
     */
    private void clientTick() {
        if (this.tickCount % IDLE_PARTICLE_INTERVAL != 0) return;

        for (int i = 0; i < IDLE_PARTICLE_COUNT; i++) {
            double angle = Math.PI * 2 * i / IDLE_PARTICLE_COUNT + this.tickCount * 0.25;
            double radius = 0.25 + Math.sin(this.tickCount * 0.12) * 0.10;
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, true,
                    getX() + Math.cos(angle) * radius,
                    getY() + 0.2 + Math.sin(this.tickCount * 0.2 + i) * 0.08,
                    getZ() + Math.sin(angle) * radius,
                    0.0, 0.01, 0.0);
        }
        // The cloud the sparks live in: one soft puff per emission, so the cell reads as
        // weather rather than as a loose handful of sparks.
        level().addParticle(ParticleTypes.CLOUD, true,
                getX() + (this.random.nextDouble() - 0.5) * 0.3,
                getY() + 0.25,
                getZ() + (this.random.nextDouble() - 0.5) * 0.3,
                0.0, 0.01, 0.0);
    }

    /**
     * The drift: decay last impulse's momentum, then every {@link #WANDER_INTERVAL_TICKS} take a new
     * small horizontal one. Inside the leash the direction is random; at or past the leash it points
     * back at the anchor, which is what bounds the wander without a pathfinder.
     */
    private void drift() {
        setDeltaMovement(getDeltaMovement().scale(DRIFT_DECAY));

        if (!hasAnchor) {
            // The only spawn path that sets an anchor is the executor; anything else (a command,
            // a spawn egg) deserves a leash too, so adopt the spawn position as the anchor.
            this.anchorX = getX();
            this.anchorZ = getZ();
            this.hasAnchor = true;
        }

        if (this.tickCount % WANDER_INTERVAL_TICKS != 0) {
            this.move(MoverType.SELF, getDeltaMovement());
            return;
        }

        double dx = getX() - anchorX;
        double dz = getZ() - anchorZ;
        double distance = Math.sqrt(dx * dx + dz * dz);

        double dirX;
        double dirZ;
        if (distance >= DRIFT_LEASH) {
            // Steer home: the leash is a radius, not a wall - the cell slows its own departure
            // rather than snapping back.
            dirX = -dx / distance;
            dirZ = -dz / distance;
        } else {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            dirX = Math.cos(angle);
            dirZ = Math.sin(angle);
        }
        setDeltaMovement(new Vec3(dirX * DRIFT_SPEED, 0.0, dirZ * DRIFT_SPEED));
        this.move(MoverType.SELF, getDeltaMovement());
    }

    /**
     * One discharge: a flash, a spark shell, one capped splash of Lightning, and a shove outward.
     * Latched by {@link #zapsFired} so the cell can never zap more than its two times.
     */
    private void zap() {
        if (zapsFired >= 2) return;
        zapsFired++;

        if (level() instanceof ServerLevel serverLevel) {
            // Per-player overload with its force flag - the flag survives the Minimal particle
            // setting, and the null target these calls used to pass crashed the server (the
            // overload dereferences its player unconditionally; it was never a broadcast).
            for (ServerPlayer witness : serverLevel.players()) {
                if (witness.distanceToSqr(this) <= 1024.0) {
                    serverLevel.sendParticles(witness, ParticleTypes.FLASH, true, getX(), getY() + 0.2, getZ(),
                            1, 0.0, 0.0, 0.0, 0.0);
                    serverLevel.sendParticles(witness, ParticleTypes.ELECTRIC_SPARK, true, getX(), getY() + 0.2, getZ(),
                            ZAP_PARTICLE_COUNT, ZAP_RADIUS * 0.2, 0.15, ZAP_RADIUS * 0.2, 0.05);
                }
            }
        }

        // Short crack, not a thunderclap: this fires twice per cell and must not wear out its
        // welcome. The mod's layered storm-cell event (impact + a low thunder bed) so a player who
        // hears it knows the cell discharged, not something else.
        level().playSound(null, getX(), getY(), getZ(), ModSounds.HAZARD_STORM_CELL.get(),
                SoundSource.PLAYERS, ZAP_SOUND_VOLUME, 1.9f);

        // Damage goes through the shared splash helper - that is what buys the cap, the falloff and
        // the per-victim resistance - and the shove rides the same gather via onHit, so a body is
        // pushed only by a zap that actually damaged it. The author is resolved fresh each zap: they
        // may have died or logged out between discharges, and a gone author protects nobody further.
        LivingEntity author = ReactionSplash.resolveAuthor(authorId, level());
        double strength = (ElementConfig.knockbackStrength != null ? ElementConfig.knockbackStrength.get() : 0.5) * 0.7;
        int victims = ReactionSplash.splash(this, ElementIds.LIGHTNING, ZAP_RADIUS, ZAP_TARGETS, ZAP_DAMAGE,
                victim -> {
                    double awayX = getX() - victim.getX();
                    double awayZ = getZ() - victim.getZ();
                    double length = Math.sqrt(awayX * awayX + awayZ * awayZ);
                    if (length < 1.0e-4) {
                        awayX = 1.0;
                        awayZ = 0.0;
                        length = 1.0;
                    }
                    // MC knockback(strength, ratioX, ratioZ) pushes opposite to (ratioX, ratioZ);
                    // with awayX = getX() - victim.getX(), +awayX/length shoves outward from the cell.
                    victim.knockback(strength, awayX / length, awayZ / length);
                },
                author);

        Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=STORM_CELL_ZAP pos={},{},{} victims={} zaps={}",
                getX(), getY(), getZ(), victims, zapsFired);
    }

    /** Called by the executor at spawn so the leash anchors to the reaction contact point. */
    public void setAnchor(double x, double z) {
        this.anchorX = x;
        this.anchorZ = z;
        this.hasAnchor = true;
    }

    /** Called by the executor at spawn: the discharge will never touch the author of the reaction. */
    public void setAuthorId(@Nullable UUID authorId) {
        this.authorId = authorId;
    }

    @Override
    protected void addAdditionalSaveData(@Nonnull CompoundTag tag) {
        tag.putInt("remaining_ticks", getRemainingTicks());
        tag.putInt("zaps_fired", zapsFired);
        tag.putDouble("anchor_x", anchorX);
        tag.putDouble("anchor_z", anchorZ);
        tag.putBoolean("has_anchor", hasAnchor);
        if (authorId != null) {
            tag.putUUID("author_id", authorId);
        }
    }

    @Override
    protected void readAdditionalSaveData(@Nonnull CompoundTag tag) {
        if (tag.contains("remaining_ticks")) {
            setRemainingTicks(tag.getInt("remaining_ticks"));
        }
        this.zapsFired = tag.getInt("zaps_fired");
        this.anchorX = tag.getDouble("anchor_x");
        this.anchorZ = tag.getDouble("anchor_z");
        this.hasAnchor = tag.getBoolean("has_anchor");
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
