package com.ember.duality.dawnseraph;

import com.ember.duality.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Optional;
import java.util.UUID;

/**
 * Destroyable crystal pylon summoned by Dawn Seraph (Solariel) during Phase 2.
 * Tethers golden radiant energy to Solariel, healing and restoring Radiant Aegis while alive.
 * Pulses {@link SolarielVfxPacket#KIND_PYLON_BEAM} at a low 18-tick cadence and shatters with
 * {@link SolarielVfxPacket#KIND_AEGIS_SHATTER} when destroyed.
 */
public class SolarPylonEntity extends Mob implements GeoEntity {

    private static final int BEAM_PULSE_INTERVAL = 18;

    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(SolarPylonEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int lifeTicks = 0;

    public SolarPylonEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = false;
        this.xpReward = 15;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(OWNER_UUID, Optional.empty());
    }

    public void setOwnerUuid(@javax.annotation.Nullable UUID uuid) {
        this.entityData.set(OWNER_UUID, Optional.ofNullable(uuid));
    }

    @javax.annotation.Nullable
    public UUID getOwnerUuid() {
        return this.entityData.get(OWNER_UUID).orElse(null);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;
        this.setDeltaMovement(0, Math.sin((this.tickCount + getId()) * 0.08) * 0.012, 0);

        if ((this.tickCount + this.getId()) % BEAM_PULSE_INTERVAL == 0) {
            UUID ownerId = getOwnerUuid();
            if (ownerId != null) {
                Entity owner = sl.getEntity(ownerId);
                if (owner instanceof DawnSeraphEntity boss && boss.isAlive()) {
                    SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_PYLON_BEAM,
                            getX(), getY() + 1.35, getZ(),
                            boss.getX(), boss.getY() + 2.2, boss.getZ(), 1.0F);
                } else if (owner != null && !owner.isAlive()) {
                    this.discard();
                    return;
                }
            }
        }

        if (getOwnerUuid() != null && ++lifeTicks > 900) {
            this.discard();
        }
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_AEGIS_SHATTER.get(),
                    SoundSource.HOSTILE, 0.9F, 1.35F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_AEGIS_SHATTER,
                    getX(), getY() + 1.1, getZ(), getX(), getY() + 1.1, getZ(), 2.8F);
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
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) setOwnerUuid(tag.getUUID("Owner"));
        lifeTicks = tag.getInt("LifeTicks");
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 2, state -> state.setAndContinue(IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public boolean isCurrentlyGlowing() {
        return false;
    }
}
