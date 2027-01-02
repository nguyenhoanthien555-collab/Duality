package com.ember.duality.dawnseraph;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Active destroyable crystal pylon summoned by Dawn Seraph (Solariel) during Phase 2 &amp; 3.
 * <ul>
 *   <li>Tethers golden radiant energy to Solariel, healing and restoring Radiant Aegis while alive.</li>
 *   <li>Periodically emits a jumpable low-altitude <b>Radiant Pulse Ring</b> forcing active positioning.</li>
 *   <li>On destruction, channels a <b>Shatter Backlash</b> directly into Solariel, stripping
 *       {@link SolarielTiming#PYLON_BACKLASH_POISE} poise from her Radiant Aegis.</li>
 * </ul>
 */
public class SolarPylonEntity extends Mob implements GeoEntity, net.minecraft.world.entity.monster.Enemy {

    private static final int OWNER_CHECK_INTERVAL = 18;
    private static final double PULSE_START_RADIUS = 1.4;
    private static final double PULSE_END_RADIUS = 10.5;
    private static final ResourceLocation PYLON_PULSE_ABILITY_ID =
            new ResourceLocation("duality", "solar_pylon_pulse");

    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(SolarPylonEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int lifeTicks = 0;
    private int pulseCooldown = 55;
    private int pulseActiveTicks = 0;
    private final Set<UUID> pulseHitThisWave = new HashSet<>();

    public SolarPylonEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = false;
        this.xpReward = 15;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 28.0)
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

    /** Computes expanding pulse ring radius at tick {@code elapsed} in {@code [0, PYLON_PULSE_DURATION]}. */
    public static double pulseRadiusAt(int elapsed) {
        return SolarielTiming.pylonPulseRadiusAt(elapsed);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;
        this.setDeltaMovement(0, Math.sin((this.tickCount + getId()) * 0.08) * 0.012, 0);

        if ((this.tickCount + this.getId()) % OWNER_CHECK_INTERVAL == 0) {
            UUID ownerId = getOwnerUuid();
            if (ownerId != null) {
                Entity owner = sl.getEntity(ownerId);
                if (owner != null && !owner.isAlive()) {
                    this.discard();
                    return;
                }
            }
        }

        // Active Radiant Pulse Ring (low jumpable golden ring every 5s)
        if (pulseActiveTicks > 0) {
            int elapsed = SolarielTiming.PYLON_PULSE_DURATION - pulseActiveTicks;
            double r = pulseRadiusAt(elapsed);
            double band = 1.05;
            AABB box = new AABB(getX() - r - band, getY() - 1.2, getZ() - r - band,
                    getX() + r + band, getY() + 1.5, getZ() + r + band);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box)) {
                if (e == this || !e.isAlive() || e instanceof DawnSeraphEntity || e instanceof SolarPylonEntity) continue;
                if (e instanceof Player pl && (pl.isCreative() || pl.isSpectator())) continue;
                if (!(e instanceof Player)) continue;
                if (pulseHitThisWave.contains(e.getUUID())) continue;
                // Jumpable low-altitude wave! Jumping cleanly above y + 1.25 dodges it!
                if (e.getY() > this.getY() + 1.25) continue;
                double dist = Math.hypot(e.getX() - getX(), e.getZ() - getZ());
                if (Math.abs(dist - r) <= band) {
                    pulseHitThisWave.add(e.getUUID());
                    DualityDamageTypes.through(e, e.damageSources().indirectMagic(this, this), 5.5F);
                    ElementAPI.apply(ElementApplication.fromAbility(
                            e, ElementIds.LIGHT, 1, 70, this, PYLON_PULSE_ABILITY_ID));
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0));
                }
            }
            pulseActiveTicks--;
            if (pulseActiveTicks == 0) {
                pulseHitThisWave.clear();
            }
        } else if (--pulseCooldown <= 0) {
            pulseCooldown = SolarielTiming.PYLON_PULSE_INTERVAL;
            pulseActiveTicks = SolarielTiming.PYLON_PULSE_DURATION;
            pulseHitThisWave.clear();
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.ELEMENT_LIGHT_RELEASE.get(),
                    SoundSource.HOSTILE, 0.72F, 1.28F);
            SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_PYLON_PULSE,
                    getX(), getY() + 0.25, getZ(),
                    getX(), getY() + 0.25, getZ(), (float) PULSE_END_RADIUS);
        }

        if (getOwnerUuid() != null && ++lifeTicks > 480) {
            this.discard();
        }
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_AEGIS_SHATTER.get(),
                    SoundSource.HOSTILE, 0.9F, 1.35F);
            SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_AEGIS_SHATTER,
                    getX(), getY() + 1.1, getZ(), getX(), getY() + 1.1, getZ(), 2.8F);

            // Shatter Backlash: destroying a pylon blasts poise damage directly back into Solariel!
            UUID ownerId = getOwnerUuid();
            if (ownerId != null && sl.getEntity(ownerId) instanceof DawnSeraphEntity owner && owner.isAlive()) {
                owner.applyPylonShatterBacklash(sl, this);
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
}
