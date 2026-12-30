package com.ember.duality.entity.mob;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Levitating gilded-robed spire priest inhabiting the Celestial Spire cloisters.
 * Channels an interruptible golden beam or buffs nearby Solar Sentinels.
 */
public class AstralAcolyteEntity extends Monster implements GeoEntity {

    private static final EntityDataAccessor<Boolean> CHANTING =
            SynchedEntityData.defineId(AstralAcolyteEntity.class, EntityDataSerializers.BOOLEAN);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation CHANT = RawAnimation.begin().thenLoop("chant");
    private static final ResourceLocation ABILITY_ID = new ResourceLocation("duality", "astral_acolyte_beam");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int channelTicks = 0;
    private int castCooldown = 70;

    public AstralAcolyteEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 16;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 42.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.FOLLOW_RANGE, 26.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(CHANTING, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) return;
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            channelTicks = 0;
            this.entityData.set(CHANTING, false);
            return;
        }
        if (channelTicks > 0) {
            this.entityData.set(CHANTING, true);
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            channelTicks++;
            if (this.level() instanceof ServerLevel sl && channelTicks % 5 == 0) {
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getEyeY() + 0.5, this.getZ(), 2, 0.3, 0.2, 0.3, 0.02);
            }
            if (channelTicks >= 40) {
                channelTicks = 0;
                this.entityData.set(CHANTING, false);
                castCooldown = 90;
                if (this.distanceToSqr(target) <= 440.0 && this.hasLineOfSight(target)) {
                    this.playSound(ModSounds.WISP_CAST.get(), 0.9F, 1.25F);
                    DualityDamageTypes.through(target, target.damageSources().indirectMagic(this, this),
                            (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE));
                    ElementAPI.apply(ElementApplication.fromAbility(
                            target, ElementIds.LIGHT, 1, 70, this, ABILITY_ID));
                }
                // Brief shield buff to nearby Solar Sentinels.
                for (SolarSentinelEntity ally : this.level().getEntitiesOfClass(
                        SolarSentinelEntity.class, this.getBoundingBox().inflate(10.0))) {
                    ally.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, 0));
                }
            }
        } else if (--castCooldown <= 0 && this.distanceToSqr(target) < 400.0 && this.hasLineOfSight(target)) {
            channelTicks = 1;
            this.entityData.set(CHANTING, true);
            this.playSound(ModSounds.ACOLYTE_CHANT.get(), 0.85F, 1.0F);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide() && channelTicks > 0 && source.getDirectEntity() instanceof LivingEntity) {
            channelTicks = 0; // Interruptible by melee hit
            this.entityData.set(CHANTING, false);
            castCooldown = 60;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4,
                state -> state.setAndContinue(this.entityData.get(CHANTING) ? CHANT : IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
