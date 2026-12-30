package com.ember.duality.entity.mob;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Floating golden-marble guardian of mountain peaks and the Celestial Spire courtyards.
 * Raises a frontal Radiant Shield reflecting frontal arrows until flanked or broken by Darkness.
 */
public class SolarSentinelEntity extends Monster implements GeoEntity {

    private static final EntityDataAccessor<Boolean> SHIELDING =
            SynchedEntityData.defineId(SolarSentinelEntity.class, EntityDataSerializers.BOOLEAN);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation GUARD = RawAnimation.begin().thenLoop("guard");
    private static final RawAnimation SWEEP = RawAnimation.begin().thenPlay("sweep");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int shieldBreakTicks = 0;

    public SolarSentinelEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 18;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 68.0)
                .add(Attributes.ATTACK_DAMAGE, 9.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    public static boolean checkSentinelSpawnRules(EntityType<SolarSentinelEntity> type, LevelAccessor level,
                                                  MobSpawnType spawnType, BlockPos pos, RandomSource rng) {
        float m = DualityConfig.customMobSpawnMultiplier();
        if (m <= 0.0F) return false;
        if (spawnType == MobSpawnType.NATURAL && m < 1.0F && rng.nextFloat() > m) {
            return false;
        }
        return checkMobSpawnRules(type, level, spawnType, pos, rng);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(SHIELDING, true);
    }

    public boolean isShielding() {
        return this.entityData.get(SHIELDING);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.75));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        if (shieldBreakTicks > 0) {
            shieldBreakTicks--;
            this.entityData.set(SHIELDING, false);
        } else {
            this.entityData.set(SHIELDING, true);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide()) {
            boolean dark = ElementAPI.hasElement(this, ElementIds.DARKNESS);
            if (dark && isShielding()) {
                shieldBreakTicks = 120;
                this.entityData.set(SHIELDING, false);
                this.playSound(ModSounds.SENTINEL_SHIELD.get(), 1.0F, 0.65F);
            } else if (isShielding() && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow) {
                if (isFromFront(arrow)) {
                    this.playSound(ModSounds.SENTINEL_SHIELD.get(), 0.9F, 1.3F);
                    arrow.setDeltaMovement(arrow.getDeltaMovement().scale(-0.75));
                    arrow.hurtMarked = true;
                    return false;
                }
            }
        }
        return super.hurt(source, amount);
    }

    private boolean isFromFront(Entity source) {
        Vec3 forward = this.getLookAngle().multiply(1, 0, 1);
        if (forward.lengthSqr() < 1e-4) return false;
        Vec3 toSource = source.position().subtract(this.position()).multiply(1, 0, 1);
        if (toSource.lengthSqr() < 1e-4) return true;
        return forward.normalize().dot(toSource.normalize()) > 0.35;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("main", "sweep");
        return super.doHurtTarget(target);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4,
                state -> state.setAndContinue(isShielding() ? GUARD : IDLE))
                .triggerableAnim("sweep", SWEEP));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
