package com.ember.duality.entity.mob;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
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
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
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
    private static final RawAnimation REND = RawAnimation.begin().thenPlay("rend");
    private static final RawAnimation SLASH = RawAnimation.begin().thenPlay("slash");
    private static final RawAnimation BLINK_STRIKE = RawAnimation.begin().thenPlay("blink_strike");

    private static final ResourceLocation BACKSTAB_ABILITY_ID =
            new ResourceLocation("duality", "umbral_stalker_backstab");
    private static final ResourceLocation REND_ABILITY_ID =
            new ResourceLocation("duality", "umbral_stalker_rend_wave");

    private static final int COLOR_BLINK_VIOLET = 0xFF9C4BFF;
    private static final int COLOR_X_SLASH = 0xFFC8A2FF;
    private static final int COLOR_REND_WAVE = 0xFF7B2CFF;

    public static final int GLOBAL_SKILL_COOLDOWN_TICKS = 140;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int nextActionTick;
    private int globalSkillCooldown = 80;
    private int blinkCooldown = 90;
    private int ambushBonusTicks = 0;

    private int rendCooldown = 110;
    private int rendTelegraphTicks = 0;
    private int rendTravelTicks = 0;
    private final java.util.Set<Integer> rendHits = new java.util.HashSet<>();
    private double rendOriginX, rendOriginY, rendOriginZ;
    private double rendDirX, rendDirZ;

    public UmbralStalkerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 98.0)
                .add(Attributes.ATTACK_DAMAGE, 14.0)
                .add(Attributes.MOVEMENT_SPEED, 0.36)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.FOLLOW_RANGE, 28.0);
    }

    public static boolean checkStalkerSpawnRules(EntityType<UmbralStalkerEntity> type, LevelAccessor level,
                                                 MobSpawnType spawnType, BlockPos pos, RandomSource rng) {
        // Cathedral-exclusive: never spawn naturally underground or during chunk gen.
        if (spawnType == MobSpawnType.NATURAL || spawnType == MobSpawnType.CHUNK_GENERATION) {
            return false;
        }
        float m = DualityConfig.customMobSpawnMultiplier();
        if (m <= 0.0F) return false;
        return level instanceof net.minecraft.world.level.ServerLevelAccessor sla
                && Monster.checkMonsterSpawnRules(type, sla, spawnType, pos, rng);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new TimedMeleeGoal(this, 1.28, MobAttackTiming.SLASH,
                () -> tickCount < nextActionTick,
                () -> {
                    nextActionTick = tickCount + 13;
                    triggerAnim("main", "slash");
                }));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide() || !isAlive()) return;

        if (ambushBonusTicks > 0) ambushBonusTicks--;
        if (globalSkillCooldown > 0) globalSkillCooldown--;
        if (blinkCooldown > 0) blinkCooldown--;
        if (rendCooldown > 0) rendCooldown--;

        // Resolve traveling Abyssal Rend Wave hit check (fair sidestep window)
        if (rendTravelTicks > 0) {
            rendTravelTicks--;
            resolveRendWaveHits();
        }

        LivingEntity target = this.getTarget();

        // Active Abyssal Rend Wave telegraph
        if (rendTelegraphTicks > 0) {
            rendTelegraphTicks--;
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.4, 1.0, 0.4));
            if (target != null && target.isAlive()) {
                this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            }
            if (rendTelegraphTicks == 0) {
                launchRendWave();
            }
            return;
        }

        if (tickCount < nextActionTick) return;
        if (target != null && target.isAlive()) {
            double distSq = this.distanceToSqr(target);

            // Skill 1: Shadowstep Blink-Ambush (5..14b)
            if (blinkCooldown <= 0 && globalSkillCooldown <= 0 && distSq > 25.0 && distSq < 196.0 && this.hasLineOfSight(target)) {
                blinkCooldown = 160 + this.random.nextInt(40);
                globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                Vec3 flatLook = target.getLookAngle().multiply(1, 0, 1);
                if (flatLook.lengthSqr() < 1e-4) flatLook = new Vec3(0, 0, 1);
                Vec3 back = target.position().subtract(flatLook.normalize().scale(2.2));
                BlockPos dest = BlockPos.containing(back.x, target.getY(), back.z);
                boolean safeDest = this.level().getWorldBorder().isWithinBounds(dest)
                        && this.level().getFluidState(dest).isEmpty()
                        && this.level().getFluidState(dest.below()).isEmpty()
                        && (!this.level().getBlockState(dest.below()).isAir()
                            || !this.level().getBlockState(dest.below(2)).isAir())
                        && this.level().noCollision(this.getBoundingBox().move(back.subtract(this.position())));
                if (safeDest) {
                    double ox = this.getX();
                    double oy = this.getY() + 1.0;
                    double oz = this.getZ();
                    this.playSound(ModSounds.STALKER_BLINK.get(), 0.50F, 1.0F);
                    this.teleportTo(back.x, target.getY(), back.z);
                    this.getLookControl().setLookAt(target, 60.0F, 30.0F);
                    nextActionTick = tickCount + 16;
                    triggerAnim("main", "blink_strike");
                    // Shadow Veil self-buff: brief invisibility + Speed II ambush rush
                    this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 16, 0, false, false));
                    this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, true));
                    this.ambushBonusTicks = 32;
                    if (this.level() instanceof ServerLevel sl) {
                        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_BLINK,
                                ox, oy, oz,
                                back.x, target.getY() + 1.0, back.z,
                                COLOR_BLINK_VIOLET);
                        sl.sendParticles(ParticleTypes.PORTAL,
                                this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.3, 0.5, 0.3, 0.08);
                    }
                    return;
                }
            }

            // Skill 3: Abyssal Rend Wave (mid-range 6..12b, 12t dodgeable telegraph)
            if (rendTravelTicks == 0 && rendCooldown <= 0 && globalSkillCooldown <= 0 && distSq >= 36.0 && distSq <= 144.0 && this.hasLineOfSight(target)) {
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (flat.lengthSqr() > 1e-4) {
                    Vec3 dir = flat.normalize();
                    this.rendDirX = dir.x;
                    this.rendDirZ = dir.z;
                    this.rendTelegraphTicks = MobAttackTiming.REND_RELEASE;
                    nextActionTick = tickCount + rendTelegraphTicks + 8;
                    this.rendCooldown = 180 + this.random.nextInt(40);
                    this.globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                    triggerAnim("main", "rend");
                    this.playSound(ModSounds.STALKER_BLINK.get(), 0.48F, 0.82F);
                    if (this.level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.PORTAL,
                                this.getX(), this.getY() + 1.1, this.getZ(), 6, 0.3, 0.25, 0.3, 0.05);
                    }
                }
            }
        }
    }

    private void launchRendWave() {
        double range = 11.0;
        this.rendOriginX = this.getX();
        this.rendOriginY = this.getY() + 1.0;
        this.rendOriginZ = this.getZ();
        double endX = rendOriginX + rendDirX * range;
        double endZ = rendOriginZ + rendDirZ * range;
        this.rendTravelTicks = MobAttackTiming.REND_FLIGHT;
        rendHits.clear();
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_REND_WAVE,
                    rendOriginX, rendOriginY, rendOriginZ,
                    endX, rendOriginY, endZ,
                    COLOR_REND_WAVE);
        }
    }

    private void resolveRendWaveHits() {
        double range = 11.0;
        double endX = rendOriginX + rendDirX * range;
        double endZ = rendOriginZ + rendDirZ * range;
        AABB box = new AABB(
                Math.min(rendOriginX, endX) - 1.5, rendOriginY - 1.5, Math.min(rendOriginZ, endZ) - 1.5,
                Math.max(rendOriginX, endX) + 1.5, rendOriginY + 1.8, Math.max(rendOriginZ, endZ) + 1.5);
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.85F;
        for (LivingEntity hit : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (hit == this || !hit.isAlive()) continue;
            if (!(hit instanceof Player) && hit != this.getTarget()) continue;
            double relX = hit.getX() - rendOriginX;
            double relZ = hit.getZ() - rendOriginZ;
            double along = relX * rendDirX + relZ * rendDirZ;
            int elapsed = MobAttackTiming.REND_FLIGHT - rendTravelTicks;
            double from = range * MobAttackTiming.progress(elapsed - 1, MobAttackTiming.REND_FLIGHT);
            double to = range * MobAttackTiming.progress(elapsed, MobAttackTiming.REND_FLIGHT);
            if (along < from || along > to + 0.75 || rendHits.contains(hit.getId())) continue;
            double perp = Math.abs(relX * (-rendDirZ) + relZ * rendDirX);
            if (perp > 1.35) continue;
            if (Math.abs((hit.getY() + hit.getBbHeight() * 0.5) - rendOriginY) > 1.8) continue;
            if (!this.hasLineOfSight(hit)) continue;

            if (hit instanceof Player pl && (pl.isSpectator() || pl.isCreative())) continue;
            rendHits.add(hit.getId());
            DualityDamageTypes.through(hit, hit.damageSources().indirectMagic(this, this), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(
                    hit, ElementIds.DARKNESS, 1, 80, this, REND_ABILITY_ID));
            hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !this.level().isClientSide() && this.level() instanceof ServerLevel sl) {
            Vec3 toTarget = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
            Vec3 dir = toTarget.lengthSqr() > 1e-4 ? toTarget.normalize() : this.getLookAngle().multiply(1, 0, 1).normalize();
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_X_SLASH,
                    target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                    dir.x, 0.0, dir.z,
                    COLOR_X_SLASH);

            if (ambushBonusTicks > 0 && target instanceof LivingEntity living && living.isAlive()) {
                ambushBonusTicks = 0;
                DualityDamageTypes.through(living, this.damageSources().mobAttack(this), 3.5F);
                ElementAPI.apply(ElementApplication.fromAbility(
                        living, ElementIds.DARKNESS, 1, 60, this, BACKSTAB_ABILITY_ID));
                living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0));
                living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
            }
        }
        return hit;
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
        AnimationController<UmbralStalkerEntity> controller = new AnimationController<>(this, "main", 4, state -> {
            state.getController().transitionLength(4);
            return state.setAndContinue(MobAttackTiming.isHorizontallyMoving(this, state.isMoving()) ? WALK : IDLE);
        }) {
            @Override
            public boolean tryTriggerAnimation(String key) {
                transitionLength(1);
                return super.tryTriggerAnimation(key);
            }
        };
        controllers.add(controller
                .triggerableAnim("slash", SLASH)
                .triggerableAnim("rend", REND)
                .triggerableAnim("blink_strike", BLINK_STRIKE));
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
