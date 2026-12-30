package com.ember.duality.entity.mob;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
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
 * Shadow-veil assassin patrolling deep caves (Y &lt; 0), dark forests, and Warden Depths outer halls.
 * Vulnerable (+25%) to Light element/reactions.
 */
public class UmbralStalkerEntity extends Monster implements GeoEntity {

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation SLASH = RawAnimation.begin().thenPlay("slash");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int blinkCooldown = 80;

    public UmbralStalkerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 52.0)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.MOVEMENT_SPEED, 0.33)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    public static boolean checkStalkerSpawnRules(EntityType<UmbralStalkerEntity> type, LevelAccessor level,
                                                 MobSpawnType spawnType, BlockPos pos, RandomSource rng) {
        float m = DualityConfig.customMobSpawnMultiplier();
        if (m <= 0.0F) return false;
        if (spawnType == MobSpawnType.NATURAL && m < 1.0F && rng.nextFloat() > m) {
            return false;
        }
        return level instanceof net.minecraft.world.level.ServerLevelAccessor sla
                && Monster.checkMonsterSpawnRules(type, sla, spawnType, pos, rng);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive()) {
            double distSq = this.distanceToSqr(target);
            if (--blinkCooldown <= 0 && distSq > 25.0 && distSq < 196.0) {
                blinkCooldown = 100;
                Vec3 flatLook = target.getLookAngle().multiply(1, 0, 1);
                if (flatLook.lengthSqr() < 1e-4) flatLook = new Vec3(0, 0, 1);
                Vec3 back = target.position().subtract(flatLook.normalize().scale(2.2));
                net.minecraft.core.BlockPos dest = net.minecraft.core.BlockPos.containing(back.x, target.getY(), back.z);
                boolean safeDest = this.level().getWorldBorder().isWithinBounds(dest)
                        && this.level().getFluidState(dest).isEmpty()
                        && this.level().getFluidState(dest.below()).isEmpty()
                        && (!this.level().getBlockState(dest.below()).isAir() || !this.level().getBlockState(dest.below(2)).isAir())
                        && this.level().noCollision(this.getBoundingBox().move(back.subtract(this.position())));
                if (safeDest) {
                    this.playSound(ModSounds.STALKER_BLINK.get(), 0.85F, 1.0F);
                    this.teleportTo(back.x, target.getY(), back.z);
                    this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false));
                    if (this.level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.3, 0.5, 0.3, 0.08);
                    }
                }
            }
        }
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        triggerAnim("main", "slash");
        return super.doHurtTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide() && ElementAPI.hasElement(this, ElementIds.LIGHT)) {
            amount *= 1.25F;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4,
                state -> state.setAndContinue(state.isMoving() ? WALK : IDLE))
                .triggerableAnim("slash", SLASH));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
