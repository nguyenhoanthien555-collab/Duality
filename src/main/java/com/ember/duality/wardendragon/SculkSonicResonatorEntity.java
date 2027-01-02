package com.ember.duality.wardendragon;

import com.ember.duality.boss.BossRageFormula;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.entity.mob.V4MobVfxPacket;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * Destroyable floating Sculk Sonic Resonator summoned by {@link WardenDragonEntity}.
 *
 * <ul>
 *   <li>Locks the target's static position when beginning its charge (non-homing, ZERO laser warning line).</li>
 *   <li>After {@link #CHARGE_TICKS} (1.3s) of pulsing crystal resonance + directional audio, fires a
 *       terrain-clipped Sonic Boom directly at the locked coordinate.</li>
 *   <li>Players must destroy all Resonators to stop the barrage; shattering one deals
 *       {@link #SHATTER_BACKLASH_POISE} Sonic Poise backlash directly to the Warden Dragon.</li>
 * </ul>
 */
public class SculkSonicResonatorEntity extends Mob implements Enemy {

    public static final float MAX_HP = 32.0F;
    public static final int FIRE_INTERVAL_TICKS = 82;
    public static final int CHARGE_TICKS = 26;
    public static final int MAX_LIFETIME_TICKS = 480; // 24s failsafe
    public static final double SONIC_RANGE = 34.0D;
    public static final double SONIC_HIT_RADIUS = 1.45D;
    public static final float SHATTER_BACKLASH_POISE = 22.0F;

    /** Special ARGB marker telling client renderer to play instant sonic blast (NO charge laser line). */
    public static final int VFX_INSTANT_SONIC_COLOR = 0xFE1AEFE0;

    private static final ResourceLocation ABILITY_ID =
            new ResourceLocation("duality", "sculk_sonic_resonator");

    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(SculkSonicResonatorEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> CHARGE_PROGRESS =
            SynchedEntityData.defineId(SculkSonicResonatorEntity.class, EntityDataSerializers.FLOAT);

    private int lifeTicks = 0;
    private int cooldownTicks = 34;
    private int chargeTicksRemaining = 0;
    @Nullable
    private Vec3 lockedSpot;

    public SculkSonicResonatorEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.xpReward = 15;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HP)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(OWNER_UUID, Optional.empty());
        this.entityData.define(CHARGE_PROGRESS, 0.0F);
    }

    public void setOwnerUuid(@Nullable UUID uuid) {
        this.entityData.set(OWNER_UUID, Optional.ofNullable(uuid));
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.entityData.get(OWNER_UUID).orElse(null);
    }

    public void setInitialDelay(int ticks) {
        this.cooldownTicks = Math.max(18, ticks);
    }

    /** Normalized charge progress in {@code [0, 1]} for crystal pulse rendering. */
    public float getChargeProgress() {
        return this.entityData.get(CHARGE_PROGRESS);
    }

    /** Pure math helper: non-homing static lock — once locked, target movement does not shift the aim point. */
    public static Vec3 computeFireEnd(Vec3 origin, Vec3 lockedTarget, double maxRange) {
        Vec3 delta = lockedTarget.subtract(origin);
        double dist = delta.length();
        if (dist < 1.0E-4D) {
            return origin.add(0.0D, 0.0D, maxRange);
        }
        double clampedLen = Math.min(maxRange, Math.max(4.0D, dist + 1.5D));
        return origin.add(delta.scale(clampedLen / dist));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        this.setDeltaMovement(0.0D, Math.sin((this.tickCount + this.getId()) * 0.09D) * 0.015D, 0.0D);

        WardenDragonEntity owner = resolveOwner(sl);
        if (getOwnerUuid() != null && (this.tickCount % 16 == 0)) {
            Entity raw = sl.getEntity(getOwnerUuid());
            if (raw != null && !raw.isAlive()) {
                this.discard();
                return;
            }
        }
        if (++lifeTicks > MAX_LIFETIME_TICKS) {
            sl.sendParticles(ParticleTypes.SCULK_SOUL, getX(), getY() + 0.9, getZ(), 10, 0.3, 0.4, 0.3, 0.02);
            this.discard();
            return;
        }

        if (chargeTicksRemaining > 0) {
            chargeTicksRemaining--;
            float progress = 1.0F - (chargeTicksRemaining / (float) CHARGE_TICKS);
            this.entityData.set(CHARGE_PROGRESS, Mth.clamp(progress, 0.0F, 1.0F));
            if (chargeTicksRemaining % 6 == 0) {
                sl.sendParticles(ParticleTypes.SCULK_CHARGE_POP, getX(), getY() + 0.95, getZ(),
                        3, 0.25, 0.25, 0.25, 0.01);
            }
            if (chargeTicksRemaining == 0) {
                fireLockedSonic(sl, owner);
                this.entityData.set(CHARGE_PROGRESS, 0.0F);
                this.lockedSpot = null;
                this.cooldownTicks = FIRE_INTERVAL_TICKS;
            }
            return;
        }

        this.entityData.set(CHARGE_PROGRESS, 0.0F);
        if (--cooldownTicks > 0) {
            return;
        }

        LivingEntity target = findTarget(sl, owner);
        if (target == null) {
            cooldownTicks = 20;
            return;
        }
        // Snapshot the target's static position right now — non-homing, zero laser warning line!
        this.lockedSpot = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        this.chargeTicksRemaining = CHARGE_TICKS;
        sl.playSound(null, getX(), getY() + 0.9, getZ(), ModSounds.WD_ABYSSAL_BEAM_CHARGE.get(),
                SoundSource.HOSTILE, 1.45F, 1.32F);
    }

    private void fireLockedSonic(ServerLevel sl, @Nullable WardenDragonEntity owner) {
        if (this.lockedSpot == null) return;
        Vec3 origin = new Vec3(getX(), getY() + 0.95D, getZ());
        Vec3 rawEnd = computeFireEnd(origin, this.lockedSpot, SONIC_RANGE);
        // Strictly clip beam to solid terrain blocks (ZERO wall bleed-through!)
        Vec3 clippedEnd = VfxRayClip.clipRay(sl, origin, rawEnd, VfxRayClip.DEFAULT_WALL_PULLBACK);

        sl.playSound(null, origin.x, origin.y, origin.z, ModSounds.WD_SONIC_BLAST.get(),
                SoundSource.HOSTILE, 1.65F, 1.15F);
        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WD_ANTIAIR_SONIC,
                origin.x, origin.y, origin.z,
                clippedEnd.x, clippedEnd.y, clippedEnd.z,
                VFX_INSTANT_SONIC_COLOR);

        float rageMult = owner != null
                ? BossRageFormula.outgoingDamageMultiplier(owner.getHealth(), owner.getMaxHealth())
                : 1.0F;
        LivingEntity attacker = owner != null ? owner : this;

        AABB search = new AABB(origin, clippedEnd).inflate(SONIC_HIT_RADIUS + 1.5D);
        for (LivingEntity victim : sl.getEntitiesOfClass(LivingEntity.class, search)) {
            if (!isValidVictim(victim, owner)) continue;
            AABB expanded = victim.getBoundingBox().inflate(SONIC_HIT_RADIUS);
            boolean hit = expanded.contains(origin)
                    || expanded.contains(clippedEnd)
                    || expanded.clip(origin, clippedEnd).isPresent();
            if (!hit) continue;
            ElementAPI.apply(ElementApplication.fromAbility(victim, ElementIds.DARKNESS, 1, 70, attacker, ABILITY_ID));
            float dmg = (victim instanceof Player ? 11.5F : 15.0F) * rageMult;
            DualityDamageTypes.through(victim, victim.damageSources().sonicBoom(attacker), dmg);
            victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 45, 0));
        }
    }

    @Nullable
    private WardenDragonEntity resolveOwner(ServerLevel sl) {
        UUID id = getOwnerUuid();
        if (id == null) return null;
        return sl.getEntity(id) instanceof WardenDragonEntity wd && wd.isAlive() ? wd : null;
    }

    @Nullable
    private LivingEntity findTarget(ServerLevel sl, @Nullable WardenDragonEntity owner) {
        if (owner != null && owner.getTarget() != null && owner.getTarget().isAlive()
                && isValidVictim(owner.getTarget(), owner)
                && this.distanceToSqr(owner.getTarget()) <= SONIC_RANGE * SONIC_RANGE) {
            return owner.getTarget();
        }
        Player nearest = sl.getNearestPlayer(this, SONIC_RANGE);
        if (nearest != null && isValidVictim(nearest, owner)) {
            return nearest;
        }
        return null;
    }

    private boolean isValidVictim(LivingEntity e, @Nullable WardenDragonEntity owner) {
        if (e == this || !e.isAlive() || e instanceof SculkSonicResonatorEntity || e instanceof GlacialSculkCrystalEntity) {
            return false;
        }
        if (owner != null && (e == owner || e.isAlliedTo(owner))) {
            return false;
        }
        if (e instanceof WardenDragonEntity) {
            return false;
        }
        return !(e instanceof Player pl && (pl.isCreative() || pl.isSpectator()));
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, getX(), getY() + 0.9, getZ(), ModSounds.WD_MONOLITH_ERUPT.get(),
                    SoundSource.HOSTILE, 1.1F, 1.45F);
            sl.sendParticles(ParticleTypes.SCULK_SOUL, getX(), getY() + 0.9, getZ(),
                    16, 0.45, 0.55, 0.45, 0.06);
            WardenDragonEntity owner = resolveOwner(sl);
            if (owner != null) {
                owner.applySonicPoiseDamage(SHATTER_BACKLASH_POISE, cause.getEntity());
            }
        }
    }

    @Override
    public boolean causeFallDamage(float fall, float mult, DamageSource src) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distSq) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        this.entityData.get(OWNER_UUID).ifPresent(u -> tag.putUUID("Owner", u));
        tag.putInt("LifeTicks", lifeTicks);
        tag.putInt("CooldownTicks", cooldownTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) setOwnerUuid(tag.getUUID("Owner"));
        lifeTicks = tag.getInt("LifeTicks");
        cooldownTicks = tag.getInt("CooldownTicks");
    }
}
