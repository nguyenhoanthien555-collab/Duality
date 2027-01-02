package com.ember.duality.dawnseraph;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.item.LegendaryStage;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Light-aligned endgame boss counterpart to {@code WardenDragonEntity}:
 * <b>Solariel, The Gilded Arbiter</b> (Dawn Seraph).
 *
 * <ul>
 *   <li><b>Radiant Aegis:</b> Poise shield (260F max) granting 0.16F damage reduction while intact;
 *       shattered rapidly by Eclipse Blade Stage II Lunar (&times;2.6), Stage III Absolute (&times;2.4),
 *       Darkness skills/reactions (&times;2.2), or heavy charged strikes (&times;1.8) for 70t stagger (0.40F dmg).
 *       Non-player poise damage is capped so vanilla mobs/Wardens cannot stun-lock her.</li>
 *   <li><b>Phase 1 — Gilded Duelist (100%–65%):</b> Solaris Sweep, Gilded Lance Thrust, 7-Lance Halo Barrage (plus Zenith Rain at long range).</li>
 *   <li><b>Phase 2 — Armillary Judgment (65%–30%):</b> Solar Pylons, Cascading Zenith Lance Rain, Sanctuary Pillar Ring, rare Dawn Judgment.</li>
 *   <li><b>Phase 3 — Supernova Arbiter (&lt;30%):</b> 4-Pillar Tracking Zenith Rain, Twin Cross-Lance, prominent Dawn Judgment (5.5..9.0m sanctuary ring).</li>
 * </ul>
 */
public class DawnSeraphEntity extends Monster implements GeoEntity {

    public static final float MAX_RADIANT_POISE = 220.0F;
    public static final float INTACT_DR_MULT = com.ember.duality.boss.BossRageFormula.DS_INTACT_BASE_INCOMING;
    public static final float SHATTERED_DR_MULT = com.ember.duality.boss.BossRageFormula.DS_SHATTERED_BASE_INCOMING;
    public static final int SHATTER_STAGGER_TICKS = 70;
    public static final float PHASE2_THRESHOLD = 0.65F;
    public static final float PHASE3_THRESHOLD = 0.30F;

    private static final int PILLAR_RING_DURATION = SolarielTiming.RING_DURATION;
    private static final double PILLAR_RING_START_RADIUS = 2.5;
    private static final double PILLAR_RING_END_RADIUS = 16.5;
    private static final double PILLAR_RING_ANGULAR_VEL = 0.042;
    private static final int PILLAR_RING_COUNT = 6;
    private static final double CROSS_LANCE_LENGTH = 20.0;
    private static final double CROSS_LANCE_HALF_WIDTH = 2.0;
    private static final float RADIANT_MARK_MULT = 1.20F;

    private static final EntityDataAccessor<Integer> PHASE =
            SynchedEntityData.defineId(DawnSeraphEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> POISE =
            SynchedEntityData.defineId(DawnSeraphEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> SHATTERED =
            SynchedEntityData.defineId(DawnSeraphEntity.class, EntityDataSerializers.BOOLEAN);

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation FLY = RawAnimation.begin().thenLoop("fly");
    private static final RawAnimation SWEEP = RawAnimation.begin().thenPlay("sweep");
    private static final RawAnimation THRUST = RawAnimation.begin().thenPlay("thrust");
    private static final RawAnimation JUDGMENT = RawAnimation.begin().thenPlay("judgment");
    private static final RawAnimation PILLAR_CAST = RawAnimation.begin().thenPlay("pillar_cast");
    private static final RawAnimation STAGGER = RawAnimation.begin().thenLoop("stagger");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent = new ServerBossEvent(
            Component.translatable("entity.duality.dawn_seraph"),
            BossEvent.BossBarColor.YELLOW,
            BossEvent.BossBarOverlay.NOTCHED_12);

    private static final int MAX_PYLON_WAVES = 3;
    private static final int HEAL_FLOAT_DURATION_TICKS = 36;
    private static final double HEAL_FLOAT_HEIGHT = 4.5;

    private int attackCooldown = 48;
    private int pylonCooldown = 900;
    private int pylonWavesUsed = 0;
    private int pylonWaveAgeTicks = 0;
    private int healFloatTicks = 0;
    private double healFloatTargetY = 0.0;
    private int staggerTicks = 0;
    private int strafeSign = 1;

    // Phase 1 telegraphs
    private int sweepTelegraph = 0;
    private Vec3 sweepForward = new Vec3(0, 0, 1);

    private int thrustTelegraph = 0;
    private Vec3 thrustOrigin = Vec3.ZERO;
    private Vec3 thrustDir = new Vec3(0, 0, 1);

    private int barrageTelegraph = 0;
    private Vec3 barrageOrigin = Vec3.ZERO;
    private Vec3 barrageAim = new Vec3(0, 0, 1);
    private final Map<UUID, Integer> barrageHitCounts = new HashMap<>();

    // Expanded Boss Skills: Seraphic Feather Storm, Solar Prism Beam, Gilded Dive-Judgment
    private int featherTicks = 0;
    private Vec3 featherOrigin = Vec3.ZERO;
    private Vec3 featherAim = new Vec3(0, 0, 1);

    private int prismTicks = 0;
    private Vec3 prismOrigin = Vec3.ZERO;
    private double prismBaseYaw = 0.0;
    private double prismPitchY = 0.0;
    private final Map<UUID, Integer> prismHitTick = new HashMap<>();

    private int diveTicks = 0;
    private Vec3 diveOrigin = Vec3.ZERO;
    private Vec3 diveTarget = Vec3.ZERO;

    // Phase 2 telegraphs
    private int rainTelegraph = 0;
    private int rainCascadeTicks = 0;
    private int rainCascadeStage = 0;
    private Vec3 rainCenter = Vec3.ZERO;
    private Vec3 rainFlankDir = new Vec3(1, 0, 0);
    private Vec3 rainLeftCenter = Vec3.ZERO;
    private Vec3 rainRightCenter = Vec3.ZERO;
    private Vec3 rainFourthCenter = Vec3.ZERO;
    private int rainLeftTelegraph = 0;
    private int rainRightTelegraph = 0;
    private int rainFourthTelegraph = 0;

    private int pillarRingTicks = 0;
    private Vec3 pillarRingCenter = Vec3.ZERO;
    private double pillarRingBaseAngle = 0.0;
    private final Set<UUID> pillarRingHit = new HashSet<>();

    // Phase 3 telegraphs
    private int crossTelegraph = 0;
    private Vec3 crossOrigin = Vec3.ZERO;
    private double crossYaw = 0.0;

    private int judgmentTelegraph = 0;
    private Vec3 judgmentCenter = Vec3.ZERO;
    private boolean judgmentGuaranteedP3 = false;

    private int lastAttackRoll = -1;
    private long sanctumKey = 0L;
    private int phaseGateTicks = 0;
    private boolean encounterAnnounced = false;

    public DawnSeraphEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 18, true);
        this.setNoGravity(true);
        this.xpReward = 2500;
        this.bossEvent.setDarkenScreen(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, com.ember.duality.boss.BossRageFormula.BOSS_MAX_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, 38.0)
                .add(Attributes.ARMOR, com.ember.duality.boss.BossRageFormula.BOSS_ARMOR)
                .add(Attributes.ARMOR_TOUGHNESS, com.ember.duality.boss.BossRageFormula.BOSS_TOUGHNESS)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.95)
                .add(Attributes.MOVEMENT_SPEED, 0.38)
                .add(Attributes.FLYING_SPEED, 0.66)
                .add(Attributes.FOLLOW_RANGE, 56.0);
    }

    /** Pure counterplay multiplier for breaking Solariel's Radiant Aegis. */
    public static float radiantPoiseMultiplier(boolean isLunarEclipse, boolean isAbsoluteEclipse,
                                               boolean targetHasDarkness, float rawAmount) {
        return DawnSeraphMath.radiantPoiseMultiplier(isLunarEclipse, isAbsoluteEclipse, targetHasDarkness, rawAmount);
    }

    public static int phaseForHealthFraction(float frac) {
        return DawnSeraphMath.phaseForHealthFraction(frac);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        return nav;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(PHASE, 1);
        this.entityData.define(POISE, MAX_RADIANT_POISE);
        this.entityData.define(SHATTERED, false);
    }

    public int getPhase() { return this.entityData.get(PHASE); }
    public float getPoise() { return this.entityData.get(POISE); }
    public boolean isAegisShattered() { return this.entityData.get(SHATTERED); }
    public long getSanctumKey() { return sanctumKey; }
    public void setSanctumKey(long key) { this.sanctumKey = key; }
    public void markEncounterAnnounced() { this.encounterAnnounced = true; }

    public void refreshAscendedBossBar() {
        if (com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this)) {
            this.bossEvent.setName(Component.literal(com.ember.duality.boss.ascension.AscensionMath.ASCENDED_SOLARIEL_NAME)
                    .withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD));
            this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        }
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, net.minecraft.world.entity.animal.IronGolem.class, false));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                e -> isValidCombatTarget(e) && !(e instanceof DawnSeraphEntity) && e.getMaxHealth() >= 80.0F));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            com.ember.duality.entity.mob.MobCombatBrain.syncClientCombatBodyYaw(this);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    public boolean isBusy() {
        return sweepTelegraph > 0 || thrustTelegraph > 0 || barrageTelegraph > 0
                || rainTelegraph > 0 || rainCascadeTicks > 0 || rainLeftTelegraph > 0
                || rainRightTelegraph > 0 || rainFourthTelegraph > 0
                || pillarRingTicks > 0 || crossTelegraph > 0 || judgmentTelegraph > 0
                || featherTicks > 0 || prismTicks > 0 || diveTicks > 0;
    }

    private boolean isValidCombatTarget(LivingEntity cand) {
        if (cand == this || !cand.isAlive()) return false;
        if (cand instanceof Player p) return !p.isSpectator() && !p.isCreative();
        if (cand instanceof SolarPylonEntity) return false;
        return !(cand instanceof com.ember.duality.entity.mob.SolarSentinelEntity)
                && !(cand instanceof com.ember.duality.entity.mob.AstralAcolyteEntity)
                && !(cand instanceof com.ember.duality.entity.mob.UmbralStalkerEntity)
                && !(cand instanceof com.ember.duality.entity.mob.ElementalWispEntity);
    }

    private void applyMarkedDamage(LivingEntity target, DamageSource src, float baseDmg) {
        applyMarkedDamage(target, src, baseDmg, 0.0F);
    }

    private void applyMarkedDamage(LivingEntity target, DamageSource src, float baseDmg, float divineTrueDmg) {
        if (!isValidCombatTarget(target)) return;
        float markMult = target.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING)
                ? RADIANT_MARK_MULT : 1.0F;
        float rageMult = com.ember.duality.boss.BossRageFormula.outgoingDamageMultiplier(
                this.getHealth(), this.getMaxHealth());
        float smiteMult = (target instanceof Player) ? 1.0F : 1.35F;
        DualityDamageTypes.through(target, src, baseDmg * markMult * rageMult * smiteMult);
        if (divineTrueDmg > 0.0F && target.isAlive()) {
            DualityDamageTypes.strike(target, this, divineTrueDmg * rageMult * smiteMult);
        }
    }

    private static Vec3 aimPoint(LivingEntity target) {
        return target.position().add(0.0, DawnSeraphMath.targetAimOffsetY(target.getBbHeight()), 0.0);
    }

    private static boolean canBeKnockedBack(LivingEntity target) {
        return target.isPushable() && target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) < 0.99;
    }

    private boolean hasClearRayTo(LivingEntity target) {
        if (this.hasLineOfSight(target)) return true;
        Vec3 from = this.getEyePosition();
        Vec3 to = aimPoint(target);
        return this.level().clip(new net.minecraft.world.level.ClipContext(
                from, to,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, this))
                .getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private void applyBossLight(LivingEntity target, int ticks) {
        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.LIGHT, 1, ticks, this,
                new net.minecraft.resources.ResourceLocation("duality", "solariel_radiance")));
    }

    private void cancelAllTelegraphs() {
        if (isBusy() && level() instanceof ServerLevel sl) {
            SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_CANCEL,
                    getX(), getY(), getZ(), 0.0, 0.0, 0.0, 0.0F);
        }
        sweepTelegraph = 0;
        thrustTelegraph = 0;
        barrageTelegraph = 0;
        barrageHitCounts.clear();
        rainTelegraph = 0;
        rainCascadeTicks = 0;
        rainCascadeStage = 0;
        rainLeftTelegraph = 0;
        rainRightTelegraph = 0;
        rainFourthTelegraph = 0;
        pillarRingTicks = 0;
        pillarRingHit.clear();
        crossTelegraph = 0;
        judgmentTelegraph = 0;
        featherTicks = 0;
        prismTicks = 0;
        prismHitTick.clear();
        diveTicks = 0;
    }

    /**
     * Called by {@link SolarPylonEntity#die} when a player shatters an active Solar Pylon:
     * blasts radiant backlash back into Solariel and strips {@link SolarielTiming#PYLON_BACKLASH_POISE}
     * from her Radiant Poise Aegis (shattering it if poise drops to zero).
     */
    public void applyPylonShatterBacklash(ServerLevel sl, SolarPylonEntity pylon) {
        if (!this.isAlive()) return;
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_PYLON_BACKLASH,
                pylon.getX(), pylon.getY() + 1.2, pylon.getZ(),
                this.getX(), this.getY() + 2.0, this.getZ(), 1.0F);
        if (!isAegisShattered()) {
            float nextPoise = Math.max(0.0F, getPoise() - SolarielTiming.PYLON_BACKLASH_POISE);
            this.entityData.set(POISE, nextPoise);
            if (nextPoise <= 0.0F) {
                this.entityData.set(SHATTERED, true);
                staggerTicks = SHATTER_STAGGER_TICKS;
                triggerAnim("main", "break");
                cancelAllTelegraphs();
                this.removeEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
                sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_AEGIS_SHATTER.get(),
                        SoundSource.HOSTILE, 0.72F, 1.0F);
                SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_AEGIS_SHATTER,
                        getX(), getY() + 2.0, getZ(), getX(), getY() + 2.0, getZ(), 5.0F);
            }
        }
    }

    @Override
    public void customServerAiStep() {
        super.customServerAiStep();
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (!encounterAnnounced) {
            encounterAnnounced = true;
        }
        if (phaseGateTicks > 0) phaseGateTicks--;
        if (com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this)
                && this.tickCount % com.ember.duality.boss.ascension.AscensionMath.CADENCE_BONUS_TICK_INTERVAL == 0
                && attackCooldown > 1) {
            attackCooldown--;
        }
        this.bossEvent.setProgress(Math.max(0.0F, Math.min(1.0F, this.getHealth() / this.getMaxHealth())));

        // Phase transitions
        int prevPhase = getPhase();
        int expectedPhase = DawnSeraphMath.phaseForHealthFraction(this.getHealth() / this.getMaxHealth());
        if (expectedPhase > prevPhase) {
            this.entityData.set(PHASE, expectedPhase);
            this.entityData.set(POISE, MAX_RADIANT_POISE);
            this.entityData.set(SHATTERED, false);
            staggerTicks = 0;
            phaseGateTicks = 40;
            cancelAllTelegraphs();
            attackCooldown = 22;
            triggerAnim("main", "pillar_cast");
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_PHASE.get(), SoundSource.HOSTILE, 0.65F, 1.0F);
            SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_PHASE_PUSH,
                    getX(), getY() + 1.5, getZ(), getX(), getY() + 1.5, getZ(), 9.5F);
            SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_AEGIS_DOME,
                    getX(), getY() + 1.8, getZ(), getX(), getY() + 1.8, getZ(), 3.6F);
            pushBackPlayers(sl, 9.0, 1.25);
            if (prevPhase == 1 && expectedPhase == 2 && pylonWavesUsed < 1) {
                startHealingAscent(sl, 2, true);
            } else if (expectedPhase >= 3 && pylonWavesUsed < 2) {
                startHealingAscent(sl, 3, true);
            }
        }

        // Solar Pylon tether regen (capped 0.45 HP/s per pylon, softens after 20s)
        if (this.tickCount % SolarielTiming.HEAL_INTERVAL == 0) {
            List<SolarPylonEntity> pylons = activePylons(sl);
            if (!pylons.isEmpty()) {
                pylonWaveAgeTicks += 20;
                float healPerPylon = pylonWaveAgeTicks > 400 ? 0.30F : 0.45F;
                float healAmt = Math.min(1.35F, healPerPylon * pylons.size());
                this.heal(healAmt);
                for (SolarPylonEntity pylon : pylons) {
                    SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_PYLON_BEAM,
                            pylon.getX(), pylon.getY() + 1.35, pylon.getZ(),
                            getX(), getY() + 2.2, getZ(), 1.0F);
                }
                if (!isAegisShattered()) {
                    this.entityData.set(POISE, Math.min(MAX_RADIANT_POISE, getPoise() + 1.2F * pylons.size()));
                }
            } else {
                pylonWaveAgeTicks = 0;
            }
        }

        // Graceful 4-5 block upward ascent during healing wave invocation
        if (healFloatTicks > 0) {
            healFloatTicks--;
            double dy = healFloatTargetY - this.getY();
            double vy = Math.max(-0.18, Math.min(0.24, dy * 0.12));
            this.setDeltaMovement(this.getDeltaMovement().x * 0.65, vy, this.getDeltaMovement().z * 0.65);
            this.getLookControl().setLookAt(getX(), getY() - 2.0, getZ() + 2.0, 12.0F, 12.0F);
            if (this.tickCount % 10 == 0) {
                SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_AEGIS_DOME,
                        getX(), getY() + 1.8, getZ(), getX(), getY() + 1.8, getZ(), 3.2F);
            }
            if (healFloatTicks % 20 == 0 && activePylons(sl).isEmpty()) {
                healFloatTicks = 0;
            }
            return;
        }

        // Shattered stagger window
        if (staggerTicks > 0) {
            staggerTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.8));
            if (staggerTicks == 0) {
                this.entityData.set(SHATTERED, false);
                this.entityData.set(POISE, MAX_RADIANT_POISE);
                SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_AEGIS_DOME,
                        getX(), getY() + 1.8, getZ(), getX(), getY() + 1.8, getZ(), 3.4F);
            }
            return;
        }

        // Pending telegraphed detonations (cancelled cleanly if Radiant Aegis shatters!)
        tickPendingSkills(sl);

        if (this.tickCount % 90 == 0) {
            strafeSign = -strafeSign;
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || !isValidCombatTarget(target)) {
            LivingEntity fallback = null;
            LivingEntity lastHurt = this.getLastHurtByMob();
            if (lastHurt != null && isValidCombatTarget(lastHurt) && !(lastHurt instanceof DawnSeraphEntity)
                    && this.distanceToSqr(lastHurt) <= 48.0 * 48.0) {
                fallback = lastHurt;
            }
            if (fallback == null) {
                double bestPlayerDistSq = 48.0 * 48.0;
                for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class,
                        this.getBoundingBox().inflate(48.0), this::isValidCombatTarget)) {
                    double dSq = this.distanceToSqr(sp);
                    if (dSq <= bestPlayerDistSq) {
                        bestPlayerDistSq = dSq;
                        fallback = sp;
                    }
                }
            }
            if (fallback == null) {
                double bestThreatDistSq = 36.0 * 36.0;
                for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class,
                        this.getBoundingBox().inflate(36.0, 20.0, 36.0),
                        e -> isValidCombatTarget(e) && !(e instanceof DawnSeraphEntity) && e.getMaxHealth() >= 80.0F)) {
                    double dSq = this.distanceToSqr(cand);
                    if (dSq <= bestThreatDistSq) {
                        bestThreatDistSq = dSq;
                        fallback = cand;
                    }
                }
            }
            this.setTarget(fallback);
            target = fallback;
            this.setAggressive(target != null && target.isAlive());
            if (target == null) return;
        }
        this.setAggressive(true);

        // Archangel aerial kiting & strafing AI: majestic hover, always facing target (never turns back!)
        double dist = this.distanceTo(target);
        if (prismTicks <= 0) {
            com.ember.duality.entity.mob.MobCombatBrain.faceTarget(this, target, 36.0F);
        } else {
            this.getLookControl().setLookAt(target, 24.0F, 24.0F);
        }
        double desiredY = target.getY() + Math.min(3.6, target.getBbHeight() * 0.42) + (getPhase() >= 3 ? 2.6 : 2.0);
        if (sanctumKey != 0L) {
            double spireCeil = com.ember.duality.worldgen.spire.CelestialSpireLayout.FLOOR_Y + 12.0;
            desiredY = Math.min(desiredY, spireCeil);
        }
        Vec3 toTargetHoriz = new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ());
        double horizDist = toTargetHoriz.length();
        double surfaceDist = DawnSeraphMath.horizontalDistanceToBox(this.getX(), this.getZ(), target.getBoundingBox());
        Vec3 toDir = horizDist > 1e-4 ? toTargetHoriz.scale(1.0 / horizDist)
                : Vec3.directionFromRotation(0.0F, this.getYRot());
        Vec3 strafe = new Vec3(-toDir.z * strafeSign, 0.0, toDir.x * strafeSign);
        double vy = Math.max(-0.22, Math.min(0.28, (desiredY - this.getY()) * 0.14));

        if (isBusy()) {
            Vec3 cur = this.getDeltaMovement();
            this.setDeltaMovement(cur.x * 0.72, cur.y * 0.65 + vy * 0.35, cur.z * 0.72);
        } else if (surfaceDist < 4.6) {
            Vec3 away = toDir.scale(-1.0);
            Vec3 desired = new Vec3(away.x * 0.36 + strafe.x * 0.24, vy, away.z * 0.36 + strafe.z * 0.24);
            this.setDeltaMovement(this.getDeltaMovement().lerp(desired, 0.32));
        } else if (surfaceDist <= 11.5) {
            double radialSpeed = Math.max(-0.14, Math.min(0.14, (surfaceDist - 7.5) * 0.05));
            Vec3 desired = new Vec3(
                    strafe.x * 0.30 + toDir.x * radialSpeed,
                    vy,
                    strafe.z * 0.30 + toDir.z * radialSpeed);
            this.setDeltaMovement(this.getDeltaMovement().lerp(desired, 0.28));
        } else {
            double speed = getPhase() >= 3 ? 0.50 : 0.42;
            Vec3 desired = new Vec3(toDir.x * speed, vy, toDir.z * speed);
            this.setDeltaMovement(this.getDeltaMovement().lerp(desired, 0.30));
        }

        // Final optional 3rd healing wave below 18% HP (strictly capped at MAX_PYLON_WAVES = 3 per fight!)
        if (getPhase() >= 3 && pylonWavesUsed < MAX_PYLON_WAVES
                && this.getHealth() / this.getMaxHealth() <= 0.18F
                && !isBusy() && --pylonCooldown <= 0) {
            pylonCooldown = 900;
            if (activePylons(sl).isEmpty()) {
                startHealingAscent(sl, 2, false);
            }
        }

        // Single-skill lock: ONLY count down recovery & pick next skill once previous skill fully finishes!
        if (!isBusy() && --attackCooldown <= 0) {
            chooseAttack(sl, target, dist);
        }
    }

    private void tickPendingSkills(ServerLevel sl) {
        if (sweepTelegraph > 0 && --sweepTelegraph == 0) {
            resolveSolarisSweep(sl);
        }
        if (thrustTelegraph > 0 && --thrustTelegraph == 0) {
            resolveGildedThrust(sl);
        }
        if (barrageTelegraph > 0) {
            barrageTelegraph--;
            // Fire cleanly as ONE unified 7-lance fan volley (no sound spam!)
            if (barrageTelegraph == SolarielTiming.BARRAGE_RECOVERY) {
                for (int spearIdx = 0; spearIdx < 7; spearIdx++) {
                    resolveHaloBarrageSpear(sl, spearIdx);
                }
                barrageHitCounts.clear();
            }
        }
        if (rainCascadeTicks > 0) {
            rainCascadeTicks++;
            if (rainCascadeStage == 1 && rainCascadeTicks >= 1 * SolarielTiming.RAIN_STEP) {
                rainCascadeStage = 2;
                rainLeftTelegraph = SolarielTiming.RAIN;
                SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_RAIN_FOLLOWUP,
                        rainLeftCenter.x, rainLeftCenter.y, rainLeftCenter.z,
                        rainLeftCenter.x, rainLeftCenter.y + 24.0, rainLeftCenter.z, 3.8F);
            } else if (rainCascadeStage == 2 && rainCascadeTicks >= 2 * SolarielTiming.RAIN_STEP) {
                rainRightTelegraph = SolarielTiming.RAIN;
                SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_RAIN_FOLLOWUP,
                        rainRightCenter.x, rainRightCenter.y, rainRightCenter.z,
                        rainRightCenter.x, rainRightCenter.y + 24.0, rainRightCenter.z, 3.8F);
                if (getPhase() >= 3) {
                    rainCascadeStage = 3;
                } else {
                    rainCascadeStage = 0;
                    rainCascadeTicks = 0;
                }
            } else if (rainCascadeStage == 3 && rainCascadeTicks >= 3 * SolarielTiming.RAIN_STEP) {
                rainCascadeStage = 0;
                rainCascadeTicks = 0;
                LivingEntity liveTarget = this.getTarget();
                rainFourthCenter = (liveTarget != null && liveTarget.isAlive()) ? liveTarget.position() : rainCenter;
                rainFourthTelegraph = SolarielTiming.RAIN;
                SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_RAIN_FOLLOWUP,
                        rainFourthCenter.x, rainFourthCenter.y, rainFourthCenter.z,
                        rainFourthCenter.x, rainFourthCenter.y + 24.0, rainFourthCenter.z, 3.8F);
            }
        }
        if (rainTelegraph > 0 && --rainTelegraph == 0) {
            resolveZenithRainAt(sl, rainCenter, 3.8, 24.0F, 1.0F);
        }
        if (rainLeftTelegraph > 0 && --rainLeftTelegraph == 0) {
            resolveZenithRainAt(sl, rainLeftCenter, 3.8, 19.0F, 0.72F);
        }
        if (rainRightTelegraph > 0 && --rainRightTelegraph == 0) {
            resolveZenithRainAt(sl, rainRightCenter, 3.8, 19.0F, 0.72F);
        }
        if (rainFourthTelegraph > 0 && --rainFourthTelegraph == 0) {
            resolveZenithRainAt(sl, rainFourthCenter, 3.8, 19.0F, 0.85F);
        }
        if (pillarRingTicks > 0) {
            tickSanctuaryPillarRing(sl);
        }
        if (crossTelegraph > 0 && --crossTelegraph == 0) {
            resolveTwinCrossLance(sl);
        }
        if (judgmentTelegraph > 0) {
            judgmentTelegraph--;
            if (judgmentTelegraph == SolarielTiming.JUDGMENT - SolarielTiming.FIRST_PULSE) {
                resolveDawnJudgmentPulse(sl, false);
            } else if (judgmentTelegraph == 0) {
                resolveDawnJudgmentPulse(sl, true);
            }
        }
        if (featherTicks > 0) {
            int elapsed = SolarielTiming.FEATHER_TOTAL - featherTicks;
            if (elapsed == SolarielTiming.FEATHER_WAVE1) {
                resolveFeatherStormWave(sl, false);
            } else if (elapsed == SolarielTiming.FEATHER_WAVE2) {
                resolveFeatherStormWave(sl, true);
            }
            featherTicks--;
        }
        if (prismTicks > 0) {
            tickSolarPrismBeam(sl);
        }
        if (diveTicks > 0) {
            tickGildedDiveJudgment(sl);
        }
    }

    private void chooseAttack(ServerLevel sl, LivingEntity target, double dist) {
        int phase = getPhase();
        // Guarantee Dawn Judgment early in Phase 3
        if (phase >= 3 && !judgmentGuaranteedP3) {
            judgmentGuaranteedP3 = true;
            lastAttackRoll = 6;
            startDawnJudgment(sl, target);
            return;
        }

        // Phase 1: 0=Sweep, 1=Thrust, 2=Halo Barrage, 7=Feather Storm (+ 3=Zenith Rain if dist > 10.5)
        // Phase 2: 0..4 + 7=Feather Storm, 8=Prism Beam, 9=Dive-Judgment + rare Dawn Judgment (6)
        // Phase 3: Full 10-skill repertoire with prominent Dawn Judgment
        int[] candidates;
        if (phase == 1) {
            candidates = dist > 10.5 ? new int[]{1, 2, 3, 7} : new int[]{0, 1, 2, 7};
        } else if (phase == 2) {
            if (lastAttackRoll != 6 && this.random.nextFloat() < 0.11F) {
                candidates = new int[]{6};
            } else {
                candidates = dist > 10.5 ? new int[]{1, 2, 3, 4, 7, 8, 9} : new int[]{0, 1, 2, 3, 4, 7, 8, 9};
            }
        } else {
            if (lastAttackRoll != 6 && this.random.nextFloat() < 0.15F) {
                candidates = new int[]{6};
            } else {
                candidates = dist > 10.5 ? new int[]{1, 2, 3, 4, 5, 7, 8, 9} : new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, 9};
            }
        }
        int roll = candidates[this.random.nextInt(candidates.length)];
        if (roll == lastAttackRoll && candidates.length > 1) {
            for (int tries = 0; tries < 4 && roll == lastAttackRoll; tries++) {
                roll = candidates[this.random.nextInt(candidates.length)];
            }
        }
        lastAttackRoll = roll;

        switch (roll) {
            case 0 -> startSolarisSweep(sl, target);
            case 1 -> startGildedLanceThrust(sl, target);
            case 2 -> startHaloBarrage(sl, target);
            case 3 -> startZenithLanceRain(sl, target);
            case 4 -> startSanctuaryPillarRing(sl, target);
            case 5 -> startTwinCrossLance(sl, target);
            case 7 -> startFeatherStorm(sl, target);
            case 8 -> startSolarPrismBeam(sl, target);
            case 9 -> startGildedDiveJudgment(sl, target);
            default -> startDawnJudgment(sl, target);
        }
    }

    // ---- Expanded Boss Skills (Feather Storm, Solar Prism Beam, Gilded Dive-Judgment) ----

    private void startFeatherStorm(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "feather_storm");
        featherOrigin = new Vec3(getX(), getY() + 2.2, getZ());
        Vec3 aim = aimPoint(target).subtract(featherOrigin);
        featherAim = aim.lengthSqr() > 1e-4 ? aim.normalize() : this.getLookAngle().normalize();
        featherTicks = SolarielTiming.FEATHER_TOTAL;
        Vec3 end = featherOrigin.add(featherAim.scale(22.0));
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_BARRAGE.get(), SoundSource.HOSTILE, 0.84F, 1.18F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_FEATHER_STORM,
                featherOrigin.x, featherOrigin.y, featherOrigin.z,
                end.x, end.y, end.z, 7.0F);
        attackCooldown = nextAttackCooldown();
    }

    private void resolveFeatherStormWave(ServerLevel sl, boolean secondWave) {
        double[] angles = secondWave
                ? new double[]{-33.0, -21.0, -9.0, 3.0, 15.0, 27.0, 39.0}
                : new double[]{-39.0, -27.0, -15.0, -3.0, 9.0, 21.0, 33.0};
        double baseYaw = Math.atan2(featherAim.z, featherAim.x);
        double pitchY = featherAim.y;
        double horizScale = Math.sqrt(Math.max(0.05, 1.0 - pitchY * pitchY));
        Set<UUID> hitThisWave = new HashSet<>();
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.ELEMENT_WIND_RELEASE.get(), SoundSource.HOSTILE, 0.72F, secondWave ? 1.25F : 1.12F);
        for (double deg : angles) {
            double yaw = baseYaw + Math.toRadians(deg);
            Vec3 rayDir = new Vec3(Math.cos(yaw) * horizScale, pitchY, Math.sin(yaw) * horizScale).normalize();
            Vec3 rayEnd = featherOrigin.add(rayDir.scale(22.0));
            AABB search = new AABB(featherOrigin, rayEnd).inflate(2.5);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, search, this::isValidCombatTarget)) {
                if (hitThisWave.contains(e.getUUID())) continue;
                if (DawnSeraphMath.segmentHitsBox(featherOrigin, rayEnd, e.getBoundingBox(), 0.75) && hasClearRayTo(e)) {
                    hitThisWave.add(e.getUUID());
                    applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 11.0F, 2.0F);
                    applyBossLight(e, 75);
                }
            }
        }
    }

    private void startSolarPrismBeam(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "prism_beam");
        prismOrigin = new Vec3(getX(), getY() + 2.3, getZ());
        Vec3 toT = aimPoint(target).subtract(prismOrigin);
        double len = Math.max(0.05, toT.length());
        prismBaseYaw = Math.atan2(toT.z, toT.x);
        prismPitchY = Math.max(-0.55, Math.min(0.55, toT.y / len));
        prismHitTick.clear();
        prismTicks = SolarielTiming.PRISM_TOTAL;
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.ANIME_SOLAR_CHARGE.get(), SoundSource.HOSTILE, 0.90F, 1.05F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_PRISM_BEAM,
                prismOrigin.x, prismOrigin.y, prismOrigin.z,
                prismBaseYaw, prismPitchY, 24.0, (float) SolarielTiming.PRISM_TOTAL);
        attackCooldown = nextAttackCooldown() + 12;
    }

    private void tickSolarPrismBeam(ServerLevel sl) {
        int elapsed = SolarielTiming.PRISM_TOTAL - prismTicks;
        prismTicks--;
        if (elapsed == SolarielTiming.PRISM_WINDUP) {
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.ANIME_SOLAR_JUDGMENT.get(), SoundSource.HOSTILE, 0.85F, 1.12F);
        }
        if (elapsed >= SolarielTiming.PRISM_WINDUP && elapsed < SolarielTiming.PRISM_WINDUP + SolarielTiming.PRISM_SWEEP) {
            double frac = (elapsed - SolarielTiming.PRISM_WINDUP) / (double) SolarielTiming.PRISM_SWEEP;
            double sweepAngle = Math.toRadians(-55.0 + 110.0 * frac);
            double yaw = prismBaseYaw + sweepAngle;
            double horizScale = Math.sqrt(Math.max(0.05, 1.0 - prismPitchY * prismPitchY));
            Vec3 dir = new Vec3(Math.cos(yaw) * horizScale, prismPitchY, Math.sin(yaw) * horizScale).normalize();
            Vec3 end = prismOrigin.add(dir.scale(24.0));
            AABB box = new AABB(prismOrigin, end).inflate(2.5);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
                int lastHit = prismHitTick.getOrDefault(e.getUUID(), -999);
                if (this.tickCount - lastHit < 8) continue;
                if (DawnSeraphMath.segmentHitsBox(prismOrigin, end, e.getBoundingBox(), 1.05) && hasClearRayTo(e)) {
                    prismHitTick.put(e.getUUID(), this.tickCount);
                    applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 9.5F, 2.0F);
                    applyBossLight(e, 90);
                    e.setSecondsOnFire(2);
                }
            }
        }
    }

    private void startGildedDiveJudgment(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "dive_judgment");
        diveOrigin = this.position();
        diveTarget = target.position();
        diveTicks = SolarielTiming.DIVE_TOTAL;
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.ANIME_AZURE_LOTUS_PLUNGE.get(), SoundSource.HOSTILE, 0.88F, 1.08F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_DIVE_JUDGMENT,
                diveOrigin.x, diveOrigin.y + 4.5, diveOrigin.z,
                diveTarget.x, diveTarget.y + 0.12, diveTarget.z, 7.5F);
        attackCooldown = nextAttackCooldown() + 12;
    }

    private void tickGildedDiveJudgment(ServerLevel sl) {
        int elapsed = SolarielTiming.DIVE_TOTAL - diveTicks;
        diveTicks--;
        if (elapsed < SolarielTiming.DIVE_ASCENT) {
            // Soar gracefully upward before diving
            this.setDeltaMovement(this.getDeltaMovement().x * 0.5, 0.42, this.getDeltaMovement().z * 0.5);
            this.hurtMarked = true;
        } else if (elapsed < SolarielTiming.DIVE_IMPACT) {
            // High-speed diagonal meteor plunge toward locked diveTarget
            Vec3 toSpot = diveTarget.add(0, 0.6, 0).subtract(this.position());
            int rem = Math.max(1, SolarielTiming.DIVE_IMPACT - elapsed);
            this.setDeltaMovement(toSpot.scale(1.0 / rem));
            this.hurtMarked = true;
        } else if (elapsed == SolarielTiming.DIVE_IMPACT) {
            this.setDeltaMovement(0, 0, 0);
            sl.playSound(null, diveTarget.x, diveTarget.y, diveTarget.z,
                    ModSounds.SOLARIEL_ZENITH_IMPACT.get(), SoundSource.HOSTILE, 0.95F, 1.02F);
            AABB box = new AABB(diveTarget, diveTarget).inflate(8.5, 6.0, 8.5);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
                double hd = DawnSeraphMath.horizontalDistanceToBox(diveTarget.x, diveTarget.z, e.getBoundingBox());
                if (hd <= 3.2) {
                    applyMarkedDamage(e, e.damageSources().mobAttack(this), 25.0F, 6.0F);
                    applyBossLight(e, 110);
                } else if (hd <= 7.5 && e.getY() <= diveTarget.y + 1.35) {
                    // Outer radiant shockwave ring (jumpable!)
                    applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 16.0F, 3.0F);
                    applyBossLight(e, 80);
                    if (canBeKnockedBack(e)) {
                        Vec3 away = e.position().subtract(diveTarget).multiply(1, 0, 1);
                        if (away.lengthSqr() > 1e-4) {
                            Vec3 n = away.normalize();
                            e.push(n.x * 0.78, 0.30, n.z * 0.78);
                            e.hurtMarked = true;
                        }
                    }
                }
            }
        }
    }

    // ---- Phase 1 Skills ----

    private int nextAttackCooldown() {
        int p = getPhase();
        if (p >= 3) return 38 + this.random.nextInt(11); // 1.90–2.40s deliberate Phase 3 tempo
        if (p == 2) return 46 + this.random.nextInt(13); // 2.30–2.90s
        return 54 + this.random.nextInt(15);             // 2.70–3.40s fair Phase 1 opening rhythm
    }

    private void startSolarisSweep(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "sweep");
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_SWEEP.get(), SoundSource.HOSTILE, 0.85F, 1.0F);
        Vec3 tgtAim = aimPoint(target);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_SWEEP,
                getX(), getY() + 1.5, getZ(),
                tgtAim.x, tgtAim.y, tgtAim.z, 7.5F);

        Vec3 aim = target.position().subtract(this.position()).multiply(1, 0, 1);
        Vec3 forward = aim.lengthSqr() > 1e-4 ? aim.normalize() : this.getLookAngle().multiply(1, 0, 1);
        if (forward.lengthSqr() > 1e-6) {
            forward = forward.normalize();
        } else {
            forward = Vec3.directionFromRotation(0.0F, this.getYRot());
        }
        sweepForward = forward;
        sweepTelegraph = SolarielTiming.SWEEP;
        attackCooldown = nextAttackCooldown();
    }

    private void resolveSolarisSweep(ServerLevel sl) {
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(8.5, 6.5, 8.5),
                this::isValidCombatTarget)) {
            Vec3 toP = e.position().subtract(this.position()).multiply(1, 0, 1);
            double surfaceDist = DawnSeraphMath.horizontalDistanceToBox(this.getX(), this.getZ(), e.getBoundingBox());
            double centerDist = toP.length();
            if (surfaceDist <= 7.5 && (surfaceDist <= 2.4 || centerDist < 1e-4 || toP.normalize().dot(sweepForward) >= 0.05)) {
                applyMarkedDamage(e, e.damageSources().mobAttack(this), 22.0F, 4.5F);
                applyBossLight(e, 90);
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.WEAKNESS, 90, 0));
                e.setSecondsOnFire(3);
                if (canBeKnockedBack(e)) {
                    Vec3 kb = centerDist > 1e-4 ? toP.normalize().scale(0.95) : sweepForward.scale(0.95);
                    e.setDeltaMovement(e.getDeltaMovement().add(kb.x, 0.32, kb.z));
                    e.hurtMarked = true;
                }
            }
        }
    }

    private void startGildedLanceThrust(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "thrust");
        thrustOrigin = new Vec3(getX(), getY() + 1.5, getZ());
        Vec3 toTarget = aimPoint(target).subtract(thrustOrigin);
        thrustDir = toTarget.lengthSqr() > 1e-4 ? toTarget.normalize() : this.getLookAngle().normalize();
        thrustTelegraph = SolarielTiming.THRUST;
        Vec3 beamEnd = thrustOrigin.add(thrustDir.scale(18.0));
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 0.82F, 1.05F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_THRUST,
                thrustOrigin.x, thrustOrigin.y, thrustOrigin.z,
                beamEnd.x, beamEnd.y, beamEnd.z, 1.0F);
        attackCooldown = nextAttackCooldown();
    }

    private void resolveGildedThrust(ServerLevel sl) {
        this.setDeltaMovement(thrustDir.scale(0.85).add(0.0, 0.18, 0.0));
        this.hurtMarked = true;
        Vec3 segEnd = thrustOrigin.add(thrustDir.scale(18.0));
        AABB sweepBox = new AABB(thrustOrigin, segEnd).inflate(3.0);
        boolean hitAny = false;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, sweepBox, this::isValidCombatTarget)) {
            if (DawnSeraphMath.segmentHitsBox(thrustOrigin, segEnd, e.getBoundingBox(), 1.45)) {
                hitAny = true;
                applyMarkedDamage(e, e.damageSources().mobAttack(this), 27.0F, 7.5F);
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.GLOWING, 120, 0));
            }
        }
        if (!hitAny) {
            // Brief punish window on clean sidestep (capped at +8t)
            attackCooldown += 8;
        }
    }

    private void startHaloBarrage(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "barrage");
        barrageOrigin = new Vec3(getX(), getY() + 2.6, getZ());
        Vec3 flat = aimPoint(target).subtract(barrageOrigin);
        barrageAim = flat.lengthSqr() > 1e-4 ? flat.normalize() : this.getLookAngle().normalize();
        barrageHitCounts.clear();
        barrageTelegraph = SolarielTiming.BARRAGE + SolarielTiming.BARRAGE_RECOVERY;
        Vec3 end = barrageOrigin.add(barrageAim.scale(26.0));
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_BARRAGE.get(), SoundSource.HOSTILE, 0.84F, 1.0F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_HALO_BARRAGE,
                barrageOrigin.x, barrageOrigin.y, barrageOrigin.z,
                end.x, end.y, end.z, 7.0F);
        attackCooldown = nextAttackCooldown();
    }

    private void resolveHaloBarrageSpear(ServerLevel sl, int idx) {
        // Unified fan of 7 radiant light spears (-36, -24, -12, 0, +12, +24, +36 degrees)
        double[] spreadDeg = {-36.0, -24.0, -12.0, 0.0, 12.0, 24.0, 36.0};
        if (idx < 0 || idx >= spreadDeg.length) return;

        double baseYaw = Math.atan2(barrageAim.z, barrageAim.x);
        double pitchY = barrageAim.y;
        double horizScale = Math.sqrt(Math.max(0.05, 1.0 - pitchY * pitchY));
        double yaw = baseYaw + Math.toRadians(spreadDeg[idx]);
        Vec3 rayDir = new Vec3(Math.cos(yaw) * horizScale, pitchY, Math.sin(yaw) * horizScale).normalize();
        Vec3 rayEnd = barrageOrigin.add(rayDir.scale(26.0));

        AABB search = new AABB(barrageOrigin, rayEnd).inflate(2.8);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, search, this::isValidCombatTarget)) {
            int hits = barrageHitCounts.getOrDefault(e.getUUID(), 0);
            if (hits >= 2) continue;
            if (DawnSeraphMath.segmentHitsBox(barrageOrigin, rayEnd, e.getBoundingBox(), 0.95) && hasClearRayTo(e)) {
                barrageHitCounts.put(e.getUUID(), hits + 1);
                applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 14.0F, 3.0F);
                applyBossLight(e, 90);
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.GLOWING, 120, 0));
            }
        }
    }

    // ---- Phase 2 Skills ----

    private void startZenithLanceRain(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", getPhase() >= 3 ? "rain_final" : "rain");
        rainCenter = target.position();
        rainTelegraph = SolarielTiming.RAIN;
        Vec3 toBoss = this.position().subtract(rainCenter).multiply(1, 0, 1);
        Vec3 perp = toBoss.lengthSqr() > 1e-4 ? new Vec3(-toBoss.z, 0, toBoss.x).normalize() : new Vec3(1, 0, 0);
        rainFlankDir = perp;
        rainLeftCenter = rainCenter.add(rainFlankDir.scale(4.2));
        rainRightCenter = rainCenter.add(rainFlankDir.scale(-4.2));
        rainCascadeTicks = 1;
        rainCascadeStage = 1;
        sl.playSound(null, rainCenter.x, rainCenter.y, rainCenter.z,
                ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 0.60F, 0.92F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_ZENITH_RAIN,
                rainCenter.x, rainCenter.y, rainCenter.z,
                rainCenter.x, rainCenter.y + 24.0, rainCenter.z, 3.8F);
        attackCooldown = nextAttackCooldown();
    }

    private void resolveZenithRainAt(ServerLevel sl, Vec3 center, double radius, float dmg, float soundScale) {
        AABB box = new AABB(center, center).inflate(radius + 4.0, 12.0, radius + 4.0);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
            double d = DawnSeraphMath.horizontalDistanceToBox(center.x, center.z, e.getBoundingBox());
            if (d <= radius) {
                applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), dmg, 7.0F);
                applyBossLight(e, 90);
                e.setSecondsOnFire(3);
            }
        }
        sl.playSound(null, center.x, center.y, center.z,
                ModSounds.SOLARIEL_ZENITH_IMPACT.get(), SoundSource.HOSTILE, 0.85F * soundScale, 1.0F);
        sl.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1.0, center.z,
                8, 1.2, 1.8, 1.2, 0.06);
    }

    private void startSanctuaryPillarRing(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "ring");
        pillarRingCenter = new Vec3(getX(), Math.max(target.getY(), getY() - 2.0), getZ());
        pillarRingBaseAngle = Math.atan2(target.getZ() - getZ(), target.getX() - getX());
        pillarRingTicks = PILLAR_RING_DURATION;
        pillarRingHit.clear();
        sl.playSound(null, pillarRingCenter.x, pillarRingCenter.y, pillarRingCenter.z,
                ModSounds.SOLARIEL_PHASE.get(), SoundSource.HOSTILE, 0.72F, 1.12F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_PILLAR_RING,
                pillarRingCenter.x, pillarRingCenter.y, pillarRingCenter.z,
                pillarRingCenter.x + Math.cos(pillarRingBaseAngle),
                pillarRingCenter.y,
                pillarRingCenter.z + Math.sin(pillarRingBaseAngle),
                (float) PILLAR_RING_END_RADIUS);
        attackCooldown = nextAttackCooldown();
    }

    private void tickSanctuaryPillarRing(ServerLevel sl) {
        int elapsed = PILLAR_RING_DURATION - pillarRingTicks;
        pillarRingTicks--;
        // Give 6t visual anticipation before pillars begin dealing contact damage
        if (elapsed + 1 < SolarielTiming.RING_CONTACT) return;

        float progress = (float) elapsed / (float) PILLAR_RING_DURATION;
        double radius = PILLAR_RING_START_RADIUS + (PILLAR_RING_END_RADIUS - PILLAR_RING_START_RADIUS) * progress;
        double rot = pillarRingBaseAngle + elapsed * PILLAR_RING_ANGULAR_VEL;

        AABB box = new AABB(pillarRingCenter, pillarRingCenter).inflate(radius + 2.5, 12.5, radius + 2.5);
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget);
        if (targets.isEmpty()) return;

        for (int i = 0; i < PILLAR_RING_COUNT; i++) {
            double ang = rot + i * (Math.PI * 2.0 / PILLAR_RING_COUNT);
            double px = pillarRingCenter.x + Math.cos(ang) * radius;
            double pz = pillarRingCenter.z + Math.sin(ang) * radius;
            for (LivingEntity e : targets) {
                if (pillarRingHit.contains(e.getUUID())) continue;
                double dy = e.getY() - pillarRingCenter.y;
                if (dy < -3.0 || dy > 12.0) continue;
                double dist = DawnSeraphMath.horizontalDistanceToBox(px, pz, e.getBoundingBox());
                if (dist <= 1.65) {
                    pillarRingHit.add(e.getUUID());
                    applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 22.0F, 4.5F);
                    applyBossLight(e, 80);
                    e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.BLINDNESS, 25, 0));
                    if (canBeKnockedBack(e)) {
                        Vec3 away = e.position().subtract(pillarRingCenter).multiply(1, 0, 1);
                        if (away.lengthSqr() > 0.01) {
                            away = away.normalize().scale(0.85);
                            e.setDeltaMovement(e.getDeltaMovement().add(away.x, 0.26, away.z));
                            e.hurtMarked = true;
                        }
                    }
                }
            }
        }
    }

    // ---- Phase 3 Skills ----

    private void startTwinCrossLance(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "cross");
        crossOrigin = new Vec3(target.getX(), target.getY(), target.getZ());
        double aimYaw = Math.atan2(target.getZ() - getZ(), target.getX() - getX());
        crossYaw = aimYaw + Math.PI * 0.25; // X-shaped diagonals across the arena
        crossTelegraph = SolarielTiming.CROSS;
        sl.playSound(null, crossOrigin.x, crossOrigin.y, crossOrigin.z,
                ModSounds.SOLARIEL_CROSS_LANCE.get(), SoundSource.HOSTILE, 0.88F, 1.0F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_CROSS_LANCE,
                crossOrigin.x, crossOrigin.y, crossOrigin.z,
                crossOrigin.x + Math.cos(crossYaw) * CROSS_LANCE_LENGTH,
                crossOrigin.y,
                crossOrigin.z + Math.sin(crossYaw) * CROSS_LANCE_LENGTH,
                (float) CROSS_LANCE_LENGTH);
        attackCooldown = nextAttackCooldown() + 12;
    }

    private void resolveTwinCrossLance(ServerLevel sl) {
        double c1 = Math.cos(crossYaw), s1 = Math.sin(crossYaw);
        double c2 = -s1, s2 = c1; // perpendicular second arm of the X
        AABB box = new AABB(crossOrigin, crossOrigin).inflate(CROSS_LANCE_LENGTH + 4.0, 12.0, CROSS_LANCE_LENGTH + 4.0);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
            double halfW = CROSS_LANCE_HALF_WIDTH + e.getBbWidth() * 0.45;
            double dx = e.getX() - crossOrigin.x;
            double dz = e.getZ() - crossOrigin.z;
            double along1 = Math.abs(dx * c1 + dz * s1);
            double perp1 = Math.abs(-dx * s1 + dz * c1);
            double along2 = Math.abs(dx * c2 + dz * s2);
            double perp2 = Math.abs(-dx * s2 + dz * c2);
            boolean hitArm1 = along1 <= CROSS_LANCE_LENGTH + e.getBbWidth() * 0.45 && perp1 <= halfW;
            boolean hitArm2 = along2 <= CROSS_LANCE_LENGTH + e.getBbWidth() * 0.45 && perp2 <= halfW;
            if (hitArm1 || hitArm2) {
                applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 30.0F, 9.0F);
                applyBossLight(e, 100);
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.WITHER, 80, 0));
            }
        }
        sl.sendParticles(ParticleTypes.END_ROD, crossOrigin.x, crossOrigin.y + 1.0, crossOrigin.z,
                10, 3.0, 1.2, 3.0, 0.09);
    }

    private void startDawnJudgment(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "judgment");
        judgmentCenter = new Vec3(getX(), target.getY(), getZ());
        judgmentTelegraph = SolarielTiming.JUDGMENT;
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_JUDGMENT.get(), SoundSource.HOSTILE, 0.90F, 1.0F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_SKY_MANDALA,
                judgmentCenter.x, judgmentCenter.y + 16.0, judgmentCenter.z,
                judgmentCenter.x, judgmentCenter.y + 16.0, judgmentCenter.z, 12.0F);
        SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_DAWN_JUDGMENT,
                judgmentCenter.x, judgmentCenter.y, judgmentCenter.z,
                judgmentCenter.x, judgmentCenter.y, judgmentCenter.z, SolarielTiming.JUDGMENT_RADIUS);
        attackCooldown = nextAttackCooldown() + 18;
    }

    private void resolveDawnJudgmentPulse(ServerLevel sl, boolean finalClimax) {
        AABB box = new AABB(judgmentCenter, judgmentCenter).inflate(22.0, 14.0, 22.0);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
            double d = DawnSeraphMath.horizontalDistanceToBox(judgmentCenter.x, judgmentCenter.z, e.getBoundingBox());
            if (e instanceof Player && d >= 5.5 && d <= 9.0) {
                if (finalClimax) {
                    e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 80, 0));
                }
            } else if (d <= SolarielTiming.JUDGMENT_RADIUS) {
                if (finalClimax) {
                    applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 36.0F, 13.5F);
                    applyBossLight(e, 120);
                } else {
                    applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 17.5F, 4.5F);
                    applyBossLight(e, 80);
                }
            }
        }
        sl.sendParticles(ParticleTypes.END_ROD, judgmentCenter.x, judgmentCenter.y + 1.0, judgmentCenter.z,
                finalClimax ? 18 : 10, 4.5, 1.5, 4.5, 0.09);
    }

    private static double distanceToSegmentSq(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        if (lenSq < 1e-6) return p.distanceToSqr(a);
        double t = Math.max(0.0, Math.min(1.0, p.subtract(a).dot(ab) / lenSq));
        Vec3 closest = a.add(ab.scale(t));
        return p.distanceToSqr(closest);
    }

    private void pushBackPlayers(ServerLevel sl, double radius, double strength) {
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(radius),
                this::isValidCombatTarget)) {
            if (!canBeKnockedBack(e)) continue;
            Vec3 away = e.position().subtract(this.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
            away = away.normalize().scale(strength);
            e.setDeltaMovement(e.getDeltaMovement().add(away.x, 0.45, away.z));
            e.hurtMarked = true;
        }
    }

    private void startHealingAscent(ServerLevel sl, int pylonCount, boolean phaseCast) {
        pylonWavesUsed++;
        pylonWaveAgeTicks = 0;
        pylonCooldown = 900;
        healFloatTicks = HEAL_FLOAT_DURATION_TICKS;
        double capY = com.ember.duality.worldgen.spire.CelestialSpireLayout.FLOOR_Y + 9.5;
        healFloatTargetY = getSanctumKey() != 0L
                ? Math.min(capY, Math.max(getY() + HEAL_FLOAT_HEIGHT, com.ember.duality.worldgen.spire.CelestialSpireLayout.FLOOR_Y + HEAL_FLOAT_HEIGHT))
                : getY() + HEAL_FLOAT_HEIGHT;
        if (!phaseCast) {
            triggerAnim("main", "pillar_cast");
            SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_AEGIS_DOME,
                    getX(), getY() + 1.8, getZ(), getX(), getY() + 1.8, getZ(), 3.8F);
        }
        spawnSolarPylons(sl, pylonCount);
    }

    private void spawnSolarPylons(ServerLevel sl, int count) {
        double anchorX = getX();
        double anchorZ = getZ();
        long key = getSanctumKey();
        if (key != 0L) {
            net.minecraft.core.BlockPos catCenter = net.minecraft.core.BlockPos.of(key);
            double scx = catCenter.getX() + 0.5;
            double scz = catCenter.getZ() + com.ember.duality.worldgen.spire.CelestialSpireLayout.SANCTUM_CENTER_Z + 0.5;
            double maxArenaR = com.ember.duality.worldgen.spire.CelestialSpireLayout.SANCTUM_RADIUS - 5.5;
            double adx = anchorX - scx;
            double adz = anchorZ - scz;
            double adist = Math.hypot(adx, adz);
            if (adist > maxArenaR - 5.0) {
                double scale = (maxArenaR - 5.0) / adist;
                anchorX = scx + adx * scale;
                anchorZ = scz + adz * scale;
            }
            for (int i = 0; i < count; i++) {
                double ang = i * Math.PI * 2.0 / Math.max(1, count);
                double px = anchorX + Math.cos(ang) * 10.0;
                double pz = anchorZ + Math.sin(ang) * 10.0;
                double pdx = px - scx;
                double pdz = pz - scz;
                double pdist = Math.hypot(pdx, pdz);
                if (pdist > maxArenaR) {
                    double scale = maxArenaR / pdist;
                    px = scx + pdx * scale;
                    pz = scz + pdz * scale;
                }
                SolarPylonEntity pylon = ModEntities.SOLAR_PYLON.get().create(sl);
                if (pylon == null) continue;
                pylon.moveTo(px, Math.max(com.ember.duality.worldgen.spire.CelestialSpireLayout.FLOOR_Y + 0.5, getY() + 0.5), pz, 0, 0);
                pylon.setOwnerUuid(this.getUUID());
                sl.addFreshEntity(pylon);
            }
            return;
        }
        for (long kc : com.ember.duality.worldgen.spire.CelestialSpireData.get(sl).getKnownCenters()) {
            net.minecraft.core.BlockPos catCenter = net.minecraft.core.BlockPos.of(kc);
            double scx = catCenter.getX() + 0.5;
            double scz = catCenter.getZ() + com.ember.duality.worldgen.spire.CelestialSpireLayout.SANCTUM_CENTER_Z + 0.5;
            if (Math.hypot(anchorX - scx, anchorZ - scz) <= com.ember.duality.worldgen.spire.CelestialSpireLayout.SANCTUM_RADIUS + 4.0) {
                setSanctumKey(kc);
                spawnSolarPylons(sl, count);
                return;
            }
        }
        for (int i = 0; i < count; i++) {
            double ang = i * Math.PI * 2.0 / Math.max(1, count);
            SolarPylonEntity pylon = ModEntities.SOLAR_PYLON.get().create(sl);
            if (pylon == null) continue;
            pylon.moveTo(getX() + Math.cos(ang) * 9.0, getY() + 0.5, getZ() + Math.sin(ang) * 9.0, 0, 0);
            pylon.setOwnerUuid(this.getUUID());
            sl.addFreshEntity(pylon);
        }
    }

    private List<SolarPylonEntity> activePylons(ServerLevel sl) {
        return sl.getEntitiesOfClass(SolarPylonEntity.class, this.getBoundingBox().inflate(64.0),
                p -> p.isAlive() && this.getUUID().equals(p.getOwnerUuid()));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide()) return super.hurt(source, amount);
        if (amount <= 0.0F || this.isInvulnerableTo(source) || this.invulnerableTime > 10) return false;
        if (phaseGateTicks > 0) {
            float mult = com.ember.duality.boss.ascension.AscensionMath.scaleIncomingDamage(
                    com.ember.duality.boss.BossRageFormula.DS_PHASE_GATE_MULT,
                    com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this));
            return super.hurt(source, amount * mult);
        }

        boolean lunar = false;
        boolean absolute = false;
        if (source.getEntity() instanceof LivingEntity attacker) {
            ItemStack main = attacker.getMainHandItem();
            if (main.getItem() instanceof EclipseBladeItem) {
                int stage = LegendaryStage.of(main);
                String branch = LegendaryStage.branchOf(main);
                lunar = stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.BRANCH_UNHOLY.equals(branch);
                absolute = stage >= LegendaryStage.STAGE_ABSOLUTE;
            }
        }
        boolean hasDark = ElementAPI.hasElement(this, ElementIds.DARKNESS);
        float mult = radiantPoiseMultiplier(lunar, absolute, hasDark, amount);

        if (!isAegisShattered()) {
            float poiseDmg = amount * mult * 0.85F;
            boolean isSovereignRival = source.getEntity() instanceof com.ember.duality.wardendragon.WardenDragonEntity;
            if (!(source.getEntity() instanceof Player) && !isSovereignRival) {
                poiseDmg = Math.min(poiseDmg * 0.42F, 18.0F);
            } else if (isSovereignRival) {
                poiseDmg *= 0.90F; // Balanced Darkness Sovereign poise shred so boss clashes stay thrillingly neck-and-neck
            }
            float nextPoise = Math.max(0.0F, getPoise() - poiseDmg);
            this.entityData.set(POISE, nextPoise);
            if (nextPoise <= 0.0F && this.level() instanceof ServerLevel sl) {
                this.entityData.set(SHATTERED, true);
                staggerTicks = SHATTER_STAGGER_TICKS;
                triggerAnim("main", "break");
                cancelAllTelegraphs();
                this.removeEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
                sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_AEGIS_SHATTER.get(),
                        SoundSource.HOSTILE, 0.62F, 1.0F);
                SolarielVfxPacket.send(sl, getId(), SolarielVfxPacket.KIND_AEGIS_SHATTER,
                        getX(), getY() + 2.0, getZ(), getX(), getY() + 2.0, getZ(), 5.0F);
            }
            float baseDr = com.ember.duality.boss.BossRageFormula.dawnSeraphIncomingMultiplier(
                    this.getHealth(), this.getMaxHealth(), false, false);
            float dr = com.ember.duality.boss.ascension.AscensionMath.scaleIncomingDamage(
                    baseDr, com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this));
            return super.hurt(source, amount * dr);
        }
        float baseShatteredDr = com.ember.duality.boss.BossRageFormula.dawnSeraphIncomingMultiplier(
                this.getHealth(), this.getMaxHealth(), false, true);
        float shatteredDr = com.ember.duality.boss.ascension.AscensionMath.scaleIncomingDamage(
                baseShatteredDr, com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this));
        return super.hurt(source, amount * shatteredDr);
    }

    @Override
    public void die(DamageSource cause) {
        cancelAllTelegraphs();
        super.die(cause);
        if (this.level() instanceof ServerLevel sl) {
            for (SolarPylonEntity p : activePylons(sl)) {
                p.discard();
            }
        }
    }

    @Override
    public boolean causeFallDamage(float fall, float mult, DamageSource src) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distSq) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", getPhase());
        tag.putFloat("Poise", getPoise());
        tag.putBoolean("Shattered", isAegisShattered());
        tag.putInt("StaggerTicks", staggerTicks);
        tag.putInt("PylonCooldown", pylonCooldown);
        tag.putInt("PylonWavesUsed", pylonWavesUsed);
        tag.putInt("PylonWaveAgeTicks", pylonWaveAgeTicks);
        tag.putInt("HealFloatTicks", healFloatTicks);
        tag.putDouble("HealFloatTargetY", healFloatTargetY);
        tag.putLong("SanctumKey", sanctumKey);
        tag.putBoolean("EncounterAnnounced", encounterAnnounced);
        tag.putBoolean("JudgmentGuaranteedP3", judgmentGuaranteedP3);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Phase")) this.entityData.set(PHASE, Math.max(1, Math.min(3, tag.getInt("Phase"))));
        if (tag.contains("Poise")) this.entityData.set(POISE, Math.max(0.0F, Math.min(MAX_RADIANT_POISE, tag.getFloat("Poise"))));
        if (tag.contains("StaggerTicks")) staggerTicks = Math.max(0, tag.getInt("StaggerTicks"));
        if (tag.contains("PylonCooldown")) pylonCooldown = Math.max(0, tag.getInt("PylonCooldown"));
        if (tag.contains("PylonWavesUsed")) pylonWavesUsed = Math.max(0, Math.min(MAX_PYLON_WAVES, tag.getInt("PylonWavesUsed")));
        if (tag.contains("PylonWaveAgeTicks")) pylonWaveAgeTicks = Math.max(0, tag.getInt("PylonWaveAgeTicks"));
        if (tag.contains("HealFloatTicks")) healFloatTicks = Math.max(0, tag.getInt("HealFloatTicks"));
        if (tag.contains("HealFloatTargetY")) healFloatTargetY = tag.getDouble("HealFloatTargetY");
        if (tag.contains("SanctumKey")) sanctumKey = tag.getLong("SanctumKey");
        if (tag.contains("EncounterAnnounced")) encounterAnnounced = tag.getBoolean("EncounterAnnounced");
        if (tag.contains("JudgmentGuaranteedP3")) judgmentGuaranteedP3 = tag.getBoolean("JudgmentGuaranteedP3");
        if (tag.contains("Shattered")) {
            boolean sh = tag.getBoolean("Shattered") && staggerTicks > 0;
            this.entityData.set(SHATTERED, sh);
            if (!sh && tag.getBoolean("Shattered")) {
                this.entityData.set(POISE, MAX_RADIANT_POISE);
            }
        }
        if (this.hasCustomName()) this.bossEvent.setName(this.getDisplayName());
        refreshAscendedBossBar();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Locomotion blends smoothly (4t) between hover idle and 6-wing flight; cast triggers stay 0t-crisp for contact timing.
        AnimationController<DawnSeraphEntity> controller = new AnimationController<>(this, "main", 4, state -> {
            state.getController().transitionLength(4);
            if (isAegisShattered()) {
                return state.setAndContinue(STAGGER);
            }
            double dx = this.getX() - this.xo;
            double dz = this.getZ() - this.zo;
            boolean moving = state.isMoving()
                    || (dx * dx + dz * dz) > 0.0004
                    || this.getDeltaMovement().horizontalDistanceSqr() > 0.0004;
            return state.setAndContinue(moving ? FLY : IDLE);
        }) {
            @Override
            public boolean tryTriggerAnimation(String key) {
                transitionLength(0);
                return super.tryTriggerAnimation(key);
            }
        };
        controllers.add(controller
                .triggerableAnim("sweep", SWEEP)
                .triggerableAnim("thrust", THRUST)
                .triggerableAnim("judgment", JUDGMENT)
                .triggerableAnim("pillar_cast", PILLAR_CAST)
                .triggerableAnim("barrage", RawAnimation.begin().thenPlay("barrage"))
                .triggerableAnim("rain", RawAnimation.begin().thenPlay("rain"))
                .triggerableAnim("rain_final", RawAnimation.begin().thenPlay("rain_final"))
                .triggerableAnim("ring", RawAnimation.begin().thenPlay("ring"))
                .triggerableAnim("cross", RawAnimation.begin().thenPlay("cross"))
                .triggerableAnim("break", RawAnimation.begin().thenPlay("break"))
                .triggerableAnim("feather_storm", RawAnimation.begin().thenPlay("feather_storm"))
                .triggerableAnim("prism_beam", RawAnimation.begin().thenPlay("prism_beam"))
                .triggerableAnim("dive_judgment", RawAnimation.begin().thenPlay("dive_judgment")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /** Suppress vanilla's expensive 2x outline pass on this high-poly sculpted boss. */
    @Override
    public boolean isCurrentlyGlowing() {
        return false;
    }
}
