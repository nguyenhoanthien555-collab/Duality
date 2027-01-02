package com.ember.duality.entity.mob;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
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
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation GUARD = RawAnimation.begin().thenLoop("guard");
    private static final RawAnimation SWEEP = RawAnimation.begin().thenPlay("sweep");
    private static final RawAnimation CHARGE = RawAnimation.begin().thenPlay("charge");
    private static final RawAnimation BASH = RawAnimation.begin().thenPlay("bash");
    private static final RawAnimation SLAM = RawAnimation.begin().thenPlay("slam");
    private static final RawAnimation JAVELIN = RawAnimation.begin().thenPlay("javelin");
    private static final RawAnimation PHALANX = RawAnimation.begin().thenPlay("phalanx");

    private static final ResourceLocation JOUST_ABILITY_ID =
            new ResourceLocation("duality", "solar_sentinel_joust");
    private static final ResourceLocation SLAM_ABILITY_ID =
            new ResourceLocation("duality", "solar_sentinel_consecrated_slam");
    private static final ResourceLocation JAVELIN_ABILITY_ID =
            new ResourceLocation("duality", "solar_sentinel_sun_javelin");

    private static final int COLOR_WARD_GOLD = 0xFFFFDF7A;
    private static final int COLOR_SHATTER_GOLD = 0xFFFFC44D;
    private static final int COLOR_JOUST_GOLD = 0xFFFFD45A;
    private static final int COLOR_BASH_SUN = 0xFFFFE27A;
    private static final int COLOR_CONSECRATED = 0xFFFFD058;
    private static final int COLOR_PHALANX = 0xFFFFEE9C;

    public static final int GLOBAL_SKILL_COOLDOWN_TICKS = 62;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int shieldBreakTicks = 0;
    private int nextActionTick;
    private int globalSkillCooldown = 20;

    private int joustCooldown = 36;
    private int joustTelegraphTicks = 0;
    private int joustDashTicks = 0;
    private double joustDirX, joustDirZ;
    private boolean joustHitDone = false;

    private int bashCooldown = 24;
    private int bashTelegraphTicks = 0;
    private double bashDirX, bashDirZ;

    // 3 New Cathedral Paladin Skills (body-language animation + active 3D VFX, zero ground warning clutter)
    private int slamCooldown = 34;
    private int slamCastTicks = 0;
    private int consecrationTicks = 0;
    private double consecrationX, consecrationY, consecrationZ;

    private int javelinCooldown = 30;
    private int javelinCastTicks = 0;
    private int javelinFlightTicks = 0;
    private Vec3 javelinAimPos;
    private LivingEntity javelinTarget;

    private int phalanxCooldown = 45;
    private int phalanxActiveTicks = 0;
    private int phalanxCounterCooldown = 0;

    public SolarSentinelEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 18;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 140.0)
                .add(Attributes.ATTACK_DAMAGE, 13.0)
                .add(Attributes.ARMOR, 13.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.65)
                .add(Attributes.MOVEMENT_SPEED, 0.31)
                .add(Attributes.FOLLOW_RANGE, 28.0);
    }

    public static boolean checkSentinelSpawnRules(EntityType<SolarSentinelEntity> type, LevelAccessor level,
                                                  MobSpawnType spawnType, BlockPos pos, RandomSource rng) {
        // Cathedral-exclusive: never spawn naturally or during chunk gen outside Celestial Spire.
        if (spawnType == MobSpawnType.NATURAL || spawnType == MobSpawnType.CHUNK_GENERATION) {
            return false;
        }
        float m = DualityConfig.customMobSpawnMultiplier();
        if (m <= 0.0F) return false;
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
        this.goalSelector.addGoal(2, new TimedMeleeGoal(this, 1.18, MobAttackTiming.SWEEP, 16, 1.35,
                () -> tickCount < nextActionTick || joustTelegraphTicks > 0 || joustDashTicks > 0 || slamCastTicks > 0 || bashTelegraphTicks > 0,
                () -> {
                    nextActionTick = tickCount + 14;
                    triggerAnim("main", "sweep");
                }));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.80));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, net.minecraft.world.entity.animal.IronGolem.class, false));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            MobCombatBrain.syncClientCombatBodyYaw(this);
            return;
        }
        if (!isAlive()) return;

        LivingEntity curCombatTarget = this.getTarget();
        this.setAggressive(curCombatTarget != null && curCombatTarget.isAlive());
        if (curCombatTarget != null && curCombatTarget.isAlive()) {
            MobCombatBrain.faceTarget(this, curCombatTarget, 36.0F);
        }

        if (shieldBreakTicks > 0) {
            shieldBreakTicks--;
            this.entityData.set(SHIELDING, false);
        } else {
            this.entityData.set(SHIELDING, true);
        }

        if (globalSkillCooldown > 0) globalSkillCooldown--;
        if (joustCooldown > 0) joustCooldown--;
        if (bashCooldown > 0) bashCooldown--;
        if (slamCooldown > 0) slamCooldown--;
        if (javelinCooldown > 0) javelinCooldown--;
        if (phalanxCooldown > 0) phalanxCooldown--;
        if (phalanxCounterCooldown > 0) phalanxCounterCooldown--;

        // Tick active Consecrated Ground zone (pulses radiant damage every 20t)
        if (consecrationTicks > 0) {
            consecrationTicks--;
            if (consecrationTicks % 20 == 0) {
                pulseConsecratedGround();
            }
        }

        // Tick active Phalanx Bulwark Aura (buffs nearby allied mobs every 20t)
        if (phalanxActiveTicks > 0) {
            phalanxActiveTicks--;
            if (phalanxActiveTicks % 20 == 0) {
                buffPhalanxAllies();
            }
        }

        // Tick thrown Sun-Lance Javelin flight
        if (javelinFlightTicks > 0 && --javelinFlightTicks == 0) {
            resolveSunJavelinHit();
        }

        // Active Consecrated Ground Slam raise -> impact at tick 10
        if (slamCastTicks > 0) {
            slamCastTicks--;
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.3, 1.0, 0.3));
            if (slamCastTicks == 0) {
                executeConsecratedSlam();
            }
            return;
        }

        // Active Sun-Lance Javelin hurl coil -> release at tick 9
        if (javelinCastTicks > 0) {
            javelinCastTicks--;
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.35, 1.0, 0.35));
            LivingEntity curTarget = this.getTarget();
            if (curTarget != null && curTarget.isAlive()) {
                this.getLookControl().setLookAt(curTarget, 40.0F, 30.0F);
                javelinAimPos = curTarget.position().add(0.0, curTarget.getBbHeight() * 0.55, 0.0);
                javelinTarget = curTarget;
            }
            if (javelinCastTicks == 0) {
                launchSunJavelin();
            }
            return;
        }

        // Active Radiant Joust Charge windup (presses forward slightly & locks facing, never frozen stiff)
        if (joustTelegraphTicks > 0) {
            joustTelegraphTicks--;
            if (curCombatTarget != null && curCombatTarget.isAlive()) {
                Vec3 toT = curCombatTarget.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (toT.lengthSqr() > 1e-4) {
                    Vec3 d = toT.normalize();
                    joustDirX = d.x;
                    joustDirZ = d.z;
                }
            }
            this.setDeltaMovement(joustDirX * 0.10, this.getDeltaMovement().y, joustDirZ * 0.10);
            if (joustTelegraphTicks == 0) {
                joustDashTicks = MobAttackTiming.JOUST_DASH;
                joustHitDone = false;
            }
            return;
        }

        // Active Radiant Joust Charge dash
        if (joustDashTicks > 0) {
            joustDashTicks--;
            this.setDeltaMovement(joustDirX * 0.85, Math.min(0.05, this.getDeltaMovement().y), joustDirZ * 0.85);
            this.hurtMarked = true;
            if (!joustHitDone) {
                float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.15F;
                for (LivingEntity hit : this.level().getEntitiesOfClass(
                        LivingEntity.class, this.getBoundingBox().inflate(1.35))) {
                    if (!MobCombatBrain.isValidCombatVictim(this, hit)) continue;
                    if (!this.hasLineOfSight(hit)) continue;
                    DualityDamageTypes.through(hit, this.damageSources().mobAttack(this), dmg);
                    ElementAPI.apply(ElementApplication.fromAbility(
                            hit, ElementIds.LIGHT, 1, 70, this, JOUST_ABILITY_ID));
                    hit.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 70, 0));
                    hit.push(joustDirX * 0.95, 0.28, joustDirZ * 0.95);
                    hit.hurtMarked = true;
                    this.playSound(ModSounds.SENTINEL_SHIELD.get(), 0.54F, 0.95F);
                    if (this.level() instanceof ServerLevel sl) {
                        sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, hit.getX(),
                                hit.getY() + hit.getBbHeight() * 0.55, hit.getZ(), 8, 0.22, 0.25, 0.22, 0.08);
                    }
                    joustHitDone = true;
                    break;
                }
            }
            return;
        }

        // Active Sunburst Shield Bash telegraph (10t)
        if (bashTelegraphTicks > 0) {
            bashTelegraphTicks--;
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.3, 1.0, 0.3));
            if (bashTelegraphTicks == 0) {
                executeSunburstBash();
            }
            return;
        }

        if (tickCount < nextActionTick) return;
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive() && this.hasLineOfSight(target)) {
            double distSq = this.distanceToSqr(target);

            // New Skill: Phalanx Bulwark Aura (when protecting nearby allies or wounded < 70% HP while shielding)
            if (isShielding() && phalanxCooldown <= 0 && globalSkillCooldown <= 0 && phalanxActiveTicks == 0) {
                boolean hasAlly = !this.level().getEntitiesOfClass(Monster.class,
                        this.getBoundingBox().inflate(9.0), m -> m != this && m.isAlive()).isEmpty();
                if (hasAlly || this.getHealth() < this.getMaxHealth() * 0.75F) {
                    phalanxActiveTicks = MobAttackTiming.SENTINEL_PHALANX_TICKS;
                    phalanxCooldown = 165 + this.random.nextInt(35);
                    globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                    nextActionTick = tickCount + 16;
                    triggerAnim("main", "phalanx");
                    this.playSound(ModSounds.EVERGUARD_RALLY.get(), 0.72F, 1.05F);
                    if (this.level() instanceof ServerLevel sl) {
                        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_PHALANX_AURA,
                                this.getX(), this.getY() + 1.0, this.getZ(), 5.5, 0.0, 0.0, COLOR_PHALANX);
                    }
                    buffPhalanxAllies();
                    return;
                }
            }

            // New Skill: Consecrated Ground Slam (close-mid < 4.8b)
            if (distSq < 23.04 && slamCooldown <= 0 && globalSkillCooldown <= 0) {
                slamCastTicks = MobAttackTiming.SENTINEL_SLAM_IMPACT;
                nextActionTick = tickCount + slamCastTicks + 8;
                slamCooldown = 115 + this.random.nextInt(30);
                globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                triggerAnim("main", "slam");
                this.playSound(ModSounds.ELEMENT_LIGHT_CHARGE.get(), 0.62F, 0.95F);
                return;
            }

            // New Skill: Sun-Lance Javelin (anti-kite ranged throw 8.5..18b)
            if (distSq >= 72.25 && distSq <= 324.0 && javelinCooldown <= 0 && globalSkillCooldown <= 0) {
                javelinCastTicks = MobAttackTiming.SENTINEL_JAVELIN_RELEASE;
                javelinTarget = target;
                javelinAimPos = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
                nextActionTick = tickCount + javelinCastTicks + 8;
                javelinCooldown = 95 + this.random.nextInt(25);
                globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                triggerAnim("main", "javelin");
                this.playSound(ModSounds.SOLARIEL_LANCE.get(), 0.58F, 1.12F);
                return;
            }

            // Skill 3: Sunburst Shield Bash (< 4.2b)
            if (distSq < 17.64 && bashCooldown <= 0 && globalSkillCooldown <= 0) {
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                Vec3 dir = flat.lengthSqr() > 1e-4 ? flat.normalize() : this.getLookAngle().multiply(1, 0, 1).normalize();
                bashDirX = dir.x;
                bashDirZ = dir.z;
                bashTelegraphTicks = MobAttackTiming.BASH;
                nextActionTick = tickCount + bashTelegraphTicks + 6;
                bashCooldown = 105 + this.random.nextInt(30);
                globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                triggerAnim("main", "bash");
                return;
            }

            // Skill 2: Radiant Joust Charge (5..15b)
            if (distSq >= 25.0 && distSq <= 225.0 && joustCooldown <= 0 && globalSkillCooldown <= 0) {
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (flat.lengthSqr() > 1e-4) {
                    Vec3 dir = flat.normalize();
                    double laneLen = MobAttackTiming.JOUST_DASH * 0.85;
                    joustDirX = dir.x;
                    joustDirZ = dir.z;
                    joustTelegraphTicks = MobAttackTiming.JOUST_RELEASE;
                    nextActionTick = tickCount + joustTelegraphTicks + MobAttackTiming.JOUST_DASH + 6;
                    joustCooldown = 125 + this.random.nextInt(30);
                    globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                    triggerAnim("main", "charge");
                    if (this.level() instanceof ServerLevel sl) {
                        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_JOUST,
                                this.getX(), this.getY() + 0.08, this.getZ(),
                                this.getX() + joustDirX * laneLen, this.getY() + 0.08, this.getZ() + joustDirZ * laneLen,
                                COLOR_JOUST_GOLD);
                    }
                }
            }
        }
    }

    private void executeSunburstBash() {
        double range = 4.0;
        this.playSound(ModSounds.SENTINEL_SHIELD.get(), 0.56F, 0.88F);
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_BASH,
                    this.getX(), this.getY() + 1.0, this.getZ(),
                    bashDirX, 0.0, bashDirZ,
                    COLOR_BASH_SUN);
        }
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.85F;
        for (LivingEntity hit : this.level().getEntitiesOfClass(
                LivingEntity.class, this.getBoundingBox().inflate(range))) {
            if (!MobCombatBrain.isValidCombatVictim(this, hit)) continue;
            if (this.distanceToSqr(hit) > range * range || !this.hasLineOfSight(hit)) continue;
            Vec3 toHit = hit.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
            if (toHit.lengthSqr() > 1e-4) {
                Vec3 n = toHit.normalize();
                if (n.x * bashDirX + n.z * bashDirZ < 0.25) continue;
                DualityDamageTypes.through(hit, this.damageSources().mobAttack(this), dmg);
                hit.push(n.x * 0.80, 0.24, n.z * 0.80);
                hit.hurtMarked = true;
                hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
                hit.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 0));
            }
        }
    }

    private void executeConsecratedSlam() {
        consecrationX = this.getX();
        consecrationY = this.getY();
        consecrationZ = this.getZ();
        consecrationTicks = MobAttackTiming.SENTINEL_CONSECRATION_TICKS;
        this.playSound(ModSounds.AEGIS_SLAM.get(), 0.80F, 1.0F);
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_CONSECRATED_SLAM,
                    consecrationX, consecrationY + 0.08, consecrationZ, 3.8, 0.0, 0.0, COLOR_CONSECRATED);
        }
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.95F;
        for (LivingEntity hit : this.level().getEntitiesOfClass(
                LivingEntity.class, this.getBoundingBox().inflate(4.2))) {
            if (!MobCombatBrain.isValidCombatVictim(this, hit)) continue;
            if (this.distanceToSqr(hit) > 4.2 * 4.2) continue;
            DualityDamageTypes.through(hit, this.damageSources().mobAttack(this), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(hit, ElementIds.LIGHT, 1, 80, this, SLAM_ABILITY_ID));
            Vec3 away = hit.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
            if (away.lengthSqr() > 1e-4) {
                Vec3 n = away.normalize();
                hit.push(n.x * 0.65, 0.28, n.z * 0.65);
                hit.hurtMarked = true;
            }
        }
    }

    private void pulseConsecratedGround() {
        double r = 3.8;
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(
                consecrationX - r, consecrationY - 1.0, consecrationZ - r,
                consecrationX + r, consecrationY + 2.5, consecrationZ + r);
        for (LivingEntity hit : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (hit == this || !hit.isAlive()) continue;
            if (hit instanceof Player pl && (pl.isSpectator() || pl.isCreative())) continue;
            if (!(hit instanceof Player) && hit != this.getTarget()) continue;
            if (Math.hypot(hit.getX() - consecrationX, hit.getZ() - consecrationZ) > r) continue;
            DualityDamageTypes.through(hit, hit.damageSources().indirectMagic(this, this), 2.2F);
            ElementAPI.apply(ElementApplication.fromAbility(hit, ElementIds.LIGHT, 1, 60, this, SLAM_ABILITY_ID));
        }
    }

    private void launchSunJavelin() {
        if (javelinAimPos == null) return;
        this.playSound(ModSounds.TRIDENT_THROW.get(), 0.72F, 1.15F);
        javelinFlightTicks = MobAttackTiming.SENTINEL_JAVELIN_FLIGHT;
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_JAVELIN,
                    this.getX(), this.getEyeY() - 0.1, this.getZ(),
                    javelinAimPos.x, javelinAimPos.y, javelinAimPos.z, COLOR_JOUST_GOLD);
        }
    }

    private void resolveSunJavelinHit() {
        if (javelinTarget != null && javelinAimPos != null && javelinTarget.isAlive()
                && !(javelinTarget instanceof Player pl && (pl.isCreative() || pl.isSpectator()))) {
            Vec3 center = javelinTarget.position().add(0.0, javelinTarget.getBbHeight() * 0.55, 0.0);
            if (center.distanceToSqr(javelinAimPos) <= 4.41 && this.hasLineOfSight(javelinTarget)) {
                float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.90F;
                DualityDamageTypes.through(javelinTarget, javelinTarget.damageSources().indirectMagic(this, this), dmg);
                ElementAPI.apply(ElementApplication.fromAbility(javelinTarget, ElementIds.LIGHT, 1, 80, this, JAVELIN_ABILITY_ID));
                this.playSound(ModSounds.TRIDENT_IMPALE.get(), 0.72F, 1.12F);
            }
        }
        javelinTarget = null;
        javelinAimPos = null;
    }

    private void buffPhalanxAllies() {
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 35, 0, true, true));
        for (Monster ally : this.level().getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(6.0))) {
            if (ally == this || !ally.isAlive()) continue;
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 35, 0, true, true));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide()) {
            boolean dark = ElementAPI.hasElement(this, ElementIds.DARKNESS);
            if (dark && (isShielding() || phalanxActiveTicks > 0)) {
                shieldBreakTicks = 120;
                phalanxActiveTicks = 0;
                this.entityData.set(SHIELDING, false);
                this.removeEffect(MobEffects.DAMAGE_RESISTANCE);
                this.playSound(ModSounds.SENTINEL_SHIELD.get(), 0.56F, 0.68F);
                if (this.level() instanceof ServerLevel sl) {
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_SHATTER,
                            this.getX(), this.getY() + 1.1, this.getZ(),
                            2.6, 0.0, 0.0, COLOR_SHATTER_GOLD);
                }
            } else if (phalanxActiveTicks > 0 && phalanxCounterCooldown <= 0
                    && source.getDirectEntity() instanceof LivingEntity attacker && isFromFront(attacker)) {
                phalanxCounterCooldown = 24;
                this.playSound(ModSounds.SENTINEL_SHIELD.get(), 0.75F, 1.18F);
                if (this.level() instanceof ServerLevel sl) {
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_PHALANX_AURA,
                            this.getX(), this.getY() + 1.0, this.getZ(), 3.6, 1.0, 0.0, COLOR_PHALANX);
                }
                Vec3 away = attacker.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (away.lengthSqr() > 1e-4) {
                    Vec3 n = away.normalize();
                    attacker.push(n.x * 0.72, 0.22, n.z * 0.72);
                    attacker.hurtMarked = true;
                }
                DualityDamageTypes.through(attacker, this.damageSources().mobAttack(this), 3.8F);
                amount *= 0.65F;
            } else if (isShielding() && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow) {
                if (isFromFront(arrow)) {
                    // Aegis Bulwark self-buff on frontal guard reflect
                    this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, true));
                    this.playSound(ModSounds.SENTINEL_SHIELD.get(), 0.52F, 1.25F);
                    arrow.setDeltaMovement(arrow.getDeltaMovement().scale(-0.75));
                    arrow.hurtMarked = true;
                    if (this.level() instanceof ServerLevel sl) {
                        Vec3 fwd = this.getLookAngle().multiply(1.0, 0.0, 1.0);
                        Vec3 dir = fwd.lengthSqr() > 1e-4 ? fwd.normalize() : new Vec3(0, 0, 1);
                        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_WARD,
                                this.getX(), this.getY() + 1.15, this.getZ(),
                                dir.x, 0.0, dir.z, COLOR_WARD_GOLD);
                    }
                    return false;
                }
            } else if (isShielding() && source.getDirectEntity() instanceof LivingEntity attacker && isFromFront(attacker)) {
                // Frontal Radiant Shield mitigates 35% frontal melee damage (flanking or Darkness bypasses/shatters!)
                amount *= 0.65F;
                this.playSound(ModSounds.SENTINEL_SHIELD.get(), 0.42F, 1.12F);
                if (this.level() instanceof ServerLevel sl && (this.tickCount & 3) == 0) {
                    Vec3 fwd = this.getLookAngle().multiply(1.0, 0.0, 1.0);
                    Vec3 dir = fwd.lengthSqr() > 1e-4 ? fwd.normalize() : new Vec3(0, 0, 1);
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_SENTINEL_WARD,
                            this.getX(), this.getY() + 1.15, this.getZ(),
                            dir.x, 0.0, dir.z, COLOR_WARD_GOLD);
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
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<SolarSentinelEntity> controller = new AnimationController<>(this, "main", 4, state -> {
            state.getController().transitionLength(4);
            // Smooth marching animation always plays while moving so Sentinel never glides stiffly in guard!
            if (MobAttackTiming.isHorizontallyMoving(this, state.isMoving())) {
                return state.setAndContinue(WALK);
            }
            return state.setAndContinue(isShielding() ? GUARD : IDLE);
        }) {
            @Override
            public boolean tryTriggerAnimation(String key) {
                transitionLength(1);
                return super.tryTriggerAnimation(key);
            }
        };
        controllers.add(controller
                .triggerableAnim("sweep", SWEEP)
                .triggerableAnim("charge", CHARGE)
                .triggerableAnim("bash", BASH)
                .triggerableAnim("slam", SLAM)
                .triggerableAnim("javelin", JAVELIN)
                .triggerableAnim("phalanx", PHALANX));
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
