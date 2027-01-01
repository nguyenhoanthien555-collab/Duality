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

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Light-aligned endgame boss counterpart to {@code WardenDragonEntity}:
 * <b>Solariel, The Gilded Arbiter</b> (Dawn Seraph).
 *
 * <ul>
 *   <li><b>Radiant Aegis:</b> Poise shield (180F max) granting 0.26F damage reduction while intact;
 *       shattered rapidly by Eclipse Blade Stage II Lunar (&times;2.6), Stage III Absolute (&times;2.4),
 *       Darkness skills/reactions (&times;2.2), or heavy charged strikes (&times;1.8) for 140t stagger (0.62F dmg).</li>
 *   <li><b>Phase 1 — Gilded Duelist (100%–65%):</b> Solaris Sweep, Gilded Lance Thrust, Halo Barrage (5-lance fan).</li>
 *   <li><b>Phase 2 — Armillary Judgment (65%–30%):</b> Solar Pylons, Zenith Lance Rain, Sanctuary Pillar Ring.</li>
 *   <li><b>Phase 3 — Supernova Arbiter (&lt;30%):</b> Twin Cross-Lance, Dawn Judgment (5.5..9.0m sanctuary ring).</li>
 * </ul>
 */
public class DawnSeraphEntity extends Monster implements GeoEntity {

    public static final float MAX_RADIANT_POISE = 180.0F;
    public static final float INTACT_DR_MULT = 0.16F;
    public static final float SHATTERED_DR_MULT = 0.40F;
    public static final int SHATTER_STAGGER_TICKS = 110;
    public static final float PHASE2_THRESHOLD = 0.65F;
    public static final float PHASE3_THRESHOLD = 0.30F;

    private static final int PILLAR_RING_DURATION = 38;
    private static final double PILLAR_RING_START_RADIUS = 2.5;
    private static final double PILLAR_RING_END_RADIUS = 15.5;
    private static final double PILLAR_RING_ANGULAR_VEL = 0.042;
    private static final int PILLAR_RING_COUNT = 6;
    private static final double CROSS_LANCE_LENGTH = 18.0;
    private static final double CROSS_LANCE_HALF_WIDTH = 1.65;
    private static final float RADIANT_MARK_MULT = 1.20F;

    private static final EntityDataAccessor<Integer> PHASE =
            SynchedEntityData.defineId(DawnSeraphEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> POISE =
            SynchedEntityData.defineId(DawnSeraphEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> SHATTERED =
            SynchedEntityData.defineId(DawnSeraphEntity.class, EntityDataSerializers.BOOLEAN);

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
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
    private static final int HEAL_FLOAT_DURATION_TICKS = 80;
    private static final double HEAL_FLOAT_HEIGHT = 4.5;

    private int attackCooldown = 36;
    private int pylonCooldown = 900;
    private int pylonWavesUsed = 0;
    private int pylonWaveAgeTicks = 0;
    private int healFloatTicks = 0;
    private double healFloatTargetY = 0.0;
    private int staggerTicks = 0;

    // Phase 1 telegraphs
    private int sweepTelegraph = 0;
    private Vec3 sweepForward = new Vec3(0, 0, 1);

    private int thrustTelegraph = 0;
    private Vec3 thrustOrigin = Vec3.ZERO;
    private Vec3 thrustDir = new Vec3(0, 0, 1);

    private int barrageTelegraph = 0;
    private Vec3 barrageOrigin = Vec3.ZERO;
    private Vec3 barrageAim = new Vec3(0, 0, 1);
    private final Set<UUID> barrageHit = new HashSet<>();

    // Phase 2 telegraphs
    private int rainTelegraph = 0;
    private int rainCascadeTicks = 0;
    private int rainCascadeStage = 0;
    private Vec3 rainCenter = Vec3.ZERO;
    private Vec3 rainFlankDir = new Vec3(1, 0, 0);
    private Vec3 rainLeftCenter = Vec3.ZERO;
    private Vec3 rainRightCenter = Vec3.ZERO;
    private int rainLeftTelegraph = 0;
    private int rainRightTelegraph = 0;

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
                .add(Attributes.MAX_HEALTH, 1024.0)
                .add(Attributes.ATTACK_DAMAGE, 46.0)
                .add(Attributes.ARMOR, 14.0)
                .add(Attributes.ARMOR_TOUGHNESS, 10.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.FLYING_SPEED, 0.58)
                .add(Attributes.FOLLOW_RANGE, 48.0);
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
                || rainTelegraph > 0 || rainCascadeTicks > 0 || rainLeftTelegraph > 0 || rainRightTelegraph > 0
                || pillarRingTicks > 0 || crossTelegraph > 0 || judgmentTelegraph > 0;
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
        if (!isValidCombatTarget(target)) return;
        float dmg = target.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING)
                ? baseDmg * RADIANT_MARK_MULT : baseDmg;
        DualityDamageTypes.through(target, src, dmg);
    }

    private void applyBossLight(LivingEntity target, int ticks) {
        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.LIGHT, 1, ticks, this,
                new net.minecraft.resources.ResourceLocation("duality", "solariel_radiance")));
    }

    private void cancelAllTelegraphs() {
        sweepTelegraph = 0;
        thrustTelegraph = 0;
        barrageTelegraph = 0;
        barrageHit.clear();
        rainTelegraph = 0;
        rainCascadeTicks = 0;
        rainCascadeStage = 0;
        rainLeftTelegraph = 0;
        rainRightTelegraph = 0;
        pillarRingTicks = 0;
        pillarRingHit.clear();
        crossTelegraph = 0;
        judgmentTelegraph = 0;
    }

    @Override
    public void customServerAiStep() {
        super.customServerAiStep();
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (!encounterAnnounced) {
            encounterAnnounced = true;
            Component banner = Component.literal("[BOSS ENCOUNTER] ")
                    .withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD)
                    .append(Component.translatable("message.duality.solariel.awaken")
                            .withStyle(net.minecraft.ChatFormatting.YELLOW));
            for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(64.0))) {
                sp.displayClientMessage(banner, false);
            }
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
            attackCooldown = 40;
            triggerAnim("main", "pillar_cast");
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_PHASE.get(), SoundSource.HOSTILE, 0.65F, 1.0F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_PHASE_PUSH,
                    getX(), getY() + 1.5, getZ(), getX(), getY() + 1.5, getZ(), 9.5F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_AEGIS_DOME,
                    getX(), getY() + 1.8, getZ(), getX(), getY() + 1.8, getZ(), 3.6F);
            pushBackPlayers(sl, 9.0, 1.25);
            if (prevPhase == 1 && expectedPhase == 2 && pylonWavesUsed < 1) {
                startHealingAscent(sl, 2);
            } else if (expectedPhase >= 3 && pylonWavesUsed < 2) {
                startHealingAscent(sl, 3);
            }
        }

        // Solar Pylon tether regen (capped 0.75 HP/s per pylon, softens after 20s, NO double Resistance!)
        if (this.tickCount % 20 == 0) {
            List<SolarPylonEntity> pylons = activePylons(sl);
            if (!pylons.isEmpty()) {
                pylonWaveAgeTicks += 20;
                float healPerPylon = pylonWaveAgeTicks > 400 ? 0.50F : 0.75F;
                float healAmt = Math.min(2.25F, healPerPylon * pylons.size());
                this.heal(healAmt);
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
                SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_AEGIS_DOME,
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
                SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_AEGIS_DOME,
                        getX(), getY() + 1.8, getZ(), getX(), getY() + 1.8, getZ(), 3.4F);
            }
            return;
        }

        // Pending telegraphed detonations (cancelled cleanly if Radiant Aegis shatters!)
        tickPendingSkills(sl);

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            this.setTarget(sl.getNearestPlayer(this, 42.0));
            return;
        }

        // Direct pursuit when idle; hold hover/aim commitment during active telegraphs
        double dist = this.distanceTo(target);
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (isBusy()) {
            this.setDeltaMovement(this.getDeltaMovement().scale(0.68));
        } else if (dist > 6.5) {
            Vec3 dir = target.position().add(0, 1.4, 0).subtract(this.position()).normalize();
            double speed = getPhase() == 3 ? 0.38 : 0.32;
            this.setDeltaMovement(this.getDeltaMovement().lerp(dir.scale(speed), 0.25));
        } else {
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.85, 0.85, 0.85));
        }

        // Final optional 3rd healing wave below 18% HP (strictly capped at MAX_PYLON_WAVES = 3 per fight!)
        if (getPhase() >= 3 && pylonWavesUsed < MAX_PYLON_WAVES
                && this.getHealth() / this.getMaxHealth() <= 0.18F
                && !isBusy() && --pylonCooldown <= 0) {
            pylonCooldown = 900;
            if (activePylons(sl).isEmpty()) {
                startHealingAscent(sl, 2);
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
            // Fire cleanly as ONE unified fan volley (no 5-sound spam wall!)
            if (barrageTelegraph == 8) {
                for (int spearIdx = 0; spearIdx < 5; spearIdx++) {
                    resolveHaloBarrageSpear(sl, spearIdx);
                }
                barrageHit.clear();
            }
        }
        if (rainCascadeTicks > 0) {
            rainCascadeTicks++;
            if (rainCascadeStage == 1 && rainCascadeTicks >= 10) {
                rainCascadeStage = 2;
                rainLeftTelegraph = 26;
                SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_ZENITH_RAIN,
                        rainLeftCenter.x, rainLeftCenter.y, rainLeftCenter.z,
                        rainLeftCenter.x, rainLeftCenter.y + 22.0, rainLeftCenter.z, 3.4F);
            } else if (rainCascadeStage == 2 && rainCascadeTicks >= 20) {
                rainCascadeStage = 0;
                rainCascadeTicks = 0;
                rainRightTelegraph = 26;
                SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_ZENITH_RAIN,
                        rainRightCenter.x, rainRightCenter.y, rainRightCenter.z,
                        rainRightCenter.x, rainRightCenter.y + 22.0, rainRightCenter.z, 3.4F);
            }
        }
        if (rainTelegraph > 0 && --rainTelegraph == 0) {
            resolveZenithRainAt(sl, rainCenter, 3.4, 18.0F, true);
        }
        if (rainLeftTelegraph > 0 && --rainLeftTelegraph == 0) {
            resolveZenithRainAt(sl, rainLeftCenter, 3.4, 15.0F, false);
        }
        if (rainRightTelegraph > 0 && --rainRightTelegraph == 0) {
            resolveZenithRainAt(sl, rainRightCenter, 3.4, 15.0F, false);
        }
        if (pillarRingTicks > 0) {
            tickSanctuaryPillarRing(sl);
        }
        if (crossTelegraph > 0 && --crossTelegraph == 0) {
            resolveTwinCrossLance(sl);
        }
        if (judgmentTelegraph > 0 && --judgmentTelegraph == 0) {
            resolveDawnJudgment(sl);
        }
    }

    private void chooseAttack(ServerLevel sl, LivingEntity target, double dist) {
        int phase = getPhase();
        // Phase 1: 0=Sweep, 1=Thrust, 2=Halo Barrage
        // Phase 2: adds 3=Zenith Lance Rain, 4=Sanctuary Pillar Ring
        // Phase 3: adds 5=Twin Cross-Lance, 6=Dawn Judgment
        int pool = phase == 1 ? 3 : (phase == 2 ? 5 : 7);
        int roll = this.random.nextInt(pool);
        if (roll == lastAttackRoll && pool > 1) {
            roll = (roll + 1 + this.random.nextInt(pool - 1)) % pool;
        }
        // Bias ranged/arena skills when target kites far away
        if (dist > 11.5 && roll == 0) {
            roll = phase >= 2 && this.random.nextBoolean() ? 3 : 2;
        }
        lastAttackRoll = roll;

        switch (roll) {
            case 0 -> startSolarisSweep(sl, target);
            case 1 -> startGildedLanceThrust(sl, target);
            case 2 -> startHaloBarrage(sl, target);
            case 3 -> startZenithLanceRain(sl, target);
            case 4 -> startSanctuaryPillarRing(sl, target);
            case 5 -> startTwinCrossLance(sl, target);
            default -> startDawnJudgment(sl, target);
        }
    }

    // ---- Phase 1 Skills ----

    private int nextAttackCooldown() {
        int p = getPhase();
        if (p >= 3) return 38 + this.random.nextInt(11); // 1.9–2.4s clear dodge/punish window
        if (p == 2) return 44 + this.random.nextInt(13); // 2.2–2.8s
        return 52 + this.random.nextInt(15);             // 2.6–3.3s
    }

    private void startSolarisSweep(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "sweep");
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 0.50F, 1.22F);
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_SWEEP,
                getX(), getY() + 1.5, getZ(),
                target.getX(), target.getY() + 1.2, target.getZ(), 5.8F);

        Vec3 aim = target.position().subtract(this.position()).multiply(1, 0, 1);
        Vec3 forward = aim.lengthSqr() > 1e-4 ? aim.normalize() : this.getLookAngle().multiply(1, 0, 1);
        if (forward.lengthSqr() > 1e-6) {
            forward = forward.normalize();
        } else {
            forward = Vec3.directionFromRotation(0.0F, this.getYRot());
        }
        sweepForward = forward;
        sweepTelegraph = 14;
        attackCooldown = nextAttackCooldown();
    }

    private void resolveSolarisSweep(ServerLevel sl) {
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6.0, 3.0, 6.0),
                this::isValidCombatTarget)) {
            Vec3 toP = e.position().subtract(this.position()).multiply(1, 0, 1);
            double horizDist = toP.length();
            if (horizDist <= 5.8 && (horizDist <= 1.9 || toP.normalize().dot(sweepForward) >= 0.17)) {
                applyMarkedDamage(e, e.damageSources().mobAttack(this), 18.0F);
                applyBossLight(e, 80);
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.WEAKNESS, 80, 0));
                e.setSecondsOnFire(2);
            }
        }
    }

    private void startGildedLanceThrust(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "thrust");
        thrustOrigin = new Vec3(getX(), getY() + 1.5, getZ());
        Vec3 toTarget = target.position().add(0, 1.0, 0).subtract(thrustOrigin);
        thrustDir = toTarget.lengthSqr() > 1e-4 ? toTarget.normalize() : this.getLookAngle().normalize();
        thrustTelegraph = 16;
        Vec3 beamEnd = thrustOrigin.add(thrustDir.scale(13.0));
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 0.52F, 1.08F);
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_THRUST,
                thrustOrigin.x, thrustOrigin.y, thrustOrigin.z,
                beamEnd.x, beamEnd.y, beamEnd.z, 1.0F);
        attackCooldown = nextAttackCooldown();
    }

    private void resolveGildedThrust(ServerLevel sl) {
        this.setDeltaMovement(thrustDir.scale(1.30));
        this.hurtMarked = true;
        Vec3 segEnd = thrustOrigin.add(thrustDir.scale(12.5));
        AABB sweepBox = new AABB(thrustOrigin, segEnd).inflate(2.2);
        boolean hitAny = false;
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, sweepBox, this::isValidCombatTarget)) {
            Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
            if (distanceToSegmentSq(center, thrustOrigin, segEnd) <= 1.9 * 1.9) {
                hitAny = true;
                applyMarkedDamage(e, e.damageSources().mobAttack(this), 22.0F);
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 70, 0));
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN, 70, 0));
            }
        }
        if (!hitAny) {
            // Reward clean sidestep with an extra 0.9s melee punish window
            attackCooldown += 18;
        }
    }

    private void startHaloBarrage(ServerLevel sl, LivingEntity target) {
        barrageOrigin = new Vec3(getX(), getY() + 2.6, getZ());
        Vec3 flat = target.position().add(0, 1.0, 0).subtract(barrageOrigin);
        barrageAim = flat.lengthSqr() > 1e-4 ? flat.normalize() : this.getLookAngle().normalize();
        barrageHit.clear();
        barrageTelegraph = 24;
        Vec3 end = barrageOrigin.add(barrageAim.scale(22.0));
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_BARRAGE.get(), SoundSource.HOSTILE, 0.54F, 1.0F);
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_HALO_BARRAGE,
                barrageOrigin.x, barrageOrigin.y, barrageOrigin.z,
                end.x, end.y, end.z, 5.0F);
        attackCooldown = nextAttackCooldown();
    }

    private void resolveHaloBarrageSpear(ServerLevel sl, int idx) {
        // Unified fan of 5 radiant light spears (-34, -17, 0, +17, +34 degrees) — zero sound spam!
        double[] spreadDeg = {-34.0, -17.0, 0.0, 17.0, 34.0};
        if (idx < 0 || idx >= spreadDeg.length) return;

        double baseYaw = Math.atan2(barrageAim.z, barrageAim.x);
        double pitchY = barrageAim.y;
        double horizScale = Math.sqrt(Math.max(0.05, 1.0 - pitchY * pitchY));
        double yaw = baseYaw + Math.toRadians(spreadDeg[idx]);
        Vec3 rayDir = new Vec3(Math.cos(yaw) * horizScale, pitchY, Math.sin(yaw) * horizScale).normalize();
        Vec3 rayEnd = barrageOrigin.add(rayDir.scale(22.0));

        AABB search = new AABB(barrageOrigin, rayEnd).inflate(2.0);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, search, this::isValidCombatTarget)) {
            if (barrageHit.contains(e.getUUID())) continue;
            Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
            if (distanceToSegmentSq(center, barrageOrigin, rayEnd) <= 1.15 * 1.15 && this.hasLineOfSight(e)) {
                barrageHit.add(e.getUUID());
                applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 14.0F);
                applyBossLight(e, 80);
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.GLOWING, 120, 0));
            }
        }
    }

    // ---- Phase 2 Skills ----

    private void startZenithLanceRain(ServerLevel sl, LivingEntity target) {
        rainCenter = target.position();
        rainTelegraph = 26;
        Vec3 toBoss = this.position().subtract(rainCenter).multiply(1, 0, 1);
        Vec3 perp = toBoss.lengthSqr() > 1e-4 ? new Vec3(-toBoss.z, 0, toBoss.x).normalize() : new Vec3(1, 0, 0);
        rainFlankDir = perp;
        rainLeftCenter = rainCenter.add(rainFlankDir.scale(4.4));
        rainRightCenter = rainCenter.add(rainFlankDir.scale(-4.4));
        if (getPhase() >= 2) {
            rainCascadeTicks = 1;
            rainCascadeStage = 1;
        }
        sl.playSound(null, rainCenter.x, rainCenter.y, rainCenter.z,
                ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 0.50F, 0.96F);
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_ZENITH_RAIN,
                rainCenter.x, rainCenter.y, rainCenter.z,
                rainCenter.x, rainCenter.y + 22.0, rainCenter.z, 3.4F);
        attackCooldown = nextAttackCooldown();
    }

    private void resolveZenithRainAt(ServerLevel sl, Vec3 center, double radius, float dmg, boolean playSound) {
        AABB box = new AABB(center, center).inflate(radius + 0.2, 5.0, radius + 0.2);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
            double d = Math.hypot(e.getX() - center.x, e.getZ() - center.z);
            if (d <= radius) {
                applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), dmg);
                applyBossLight(e, 80);
                e.setSecondsOnFire(2);
            }
        }
        if (playSound) {
            sl.playSound(null, center.x, center.y, center.z,
                    ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 0.48F, 1.28F);
        }
        sl.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1.0, center.z,
                6, 1.1, 1.5, 1.1, 0.06);
    }

    private void startSanctuaryPillarRing(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "pillar_cast");
        pillarRingCenter = new Vec3(getX(), Math.max(target.getY(), getY() - 2.0), getZ());
        pillarRingBaseAngle = Math.atan2(target.getZ() - getZ(), target.getX() - getX());
        pillarRingTicks = PILLAR_RING_DURATION;
        pillarRingHit.clear();
        sl.playSound(null, pillarRingCenter.x, pillarRingCenter.y, pillarRingCenter.z,
                ModSounds.SOLARIEL_PHASE.get(), SoundSource.HOSTILE, 0.56F, 1.12F);
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_PILLAR_RING,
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
        if (elapsed < 6) return;

        float progress = (float) elapsed / (float) PILLAR_RING_DURATION;
        double radius = PILLAR_RING_START_RADIUS + (PILLAR_RING_END_RADIUS - PILLAR_RING_START_RADIUS) * progress;
        double rot = pillarRingBaseAngle + elapsed * PILLAR_RING_ANGULAR_VEL;

        AABB box = new AABB(pillarRingCenter, pillarRingCenter).inflate(radius + 2.0, 7.5, radius + 2.0);
        List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget);
        if (targets.isEmpty()) return;

        for (int i = 0; i < PILLAR_RING_COUNT; i++) {
            double ang = rot + i * (Math.PI * 2.0 / PILLAR_RING_COUNT);
            double px = pillarRingCenter.x + Math.cos(ang) * radius;
            double pz = pillarRingCenter.z + Math.sin(ang) * radius;
            for (LivingEntity e : targets) {
                if (pillarRingHit.contains(e.getUUID())) continue;
                double dy = e.getY() - pillarRingCenter.y;
                if (dy < -1.5 || dy > 6.5) continue;
                double distSq = (e.getX() - px) * (e.getX() - px) + (e.getZ() - pz) * (e.getZ() - pz);
                if (distSq <= 1.35 * 1.35) {
                    pillarRingHit.add(e.getUUID());
                    applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 16.0F);
                    e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.BLINDNESS, 30, 0));
                    Vec3 away = e.position().subtract(pillarRingCenter).multiply(1, 0, 1);
                    if (away.lengthSqr() > 0.01) {
                        away = away.normalize().scale(0.55);
                        e.setDeltaMovement(e.getDeltaMovement().add(away.x, 0.22, away.z));
                        e.hurtMarked = true;
                    }
                }
            }
        }
    }

    // ---- Phase 3 Skills ----

    private void startTwinCrossLance(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "pillar_cast");
        crossOrigin = new Vec3(target.getX(), target.getY(), target.getZ());
        double aimYaw = Math.atan2(target.getZ() - getZ(), target.getX() - getX());
        crossYaw = aimYaw + Math.PI * 0.25; // X-shaped diagonals across the arena
        crossTelegraph = 24;
        sl.playSound(null, crossOrigin.x, crossOrigin.y, crossOrigin.z,
                ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 0.56F, 0.82F);
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_CROSS_LANCE,
                crossOrigin.x, crossOrigin.y, crossOrigin.z,
                crossOrigin.x + Math.cos(crossYaw) * CROSS_LANCE_LENGTH,
                crossOrigin.y,
                crossOrigin.z + Math.sin(crossYaw) * CROSS_LANCE_LENGTH,
                (float) CROSS_LANCE_LENGTH);
        attackCooldown = nextAttackCooldown();
    }

    private void resolveTwinCrossLance(ServerLevel sl) {
        double c1 = Math.cos(crossYaw), s1 = Math.sin(crossYaw);
        double c2 = -s1, s2 = c1; // perpendicular second arm of the X
        AABB box = new AABB(crossOrigin, crossOrigin).inflate(CROSS_LANCE_LENGTH + 2.0, 5.5, CROSS_LANCE_LENGTH + 2.0);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
            double dx = e.getX() - crossOrigin.x;
            double dz = e.getZ() - crossOrigin.z;
            double along1 = Math.abs(dx * c1 + dz * s1);
            double perp1 = Math.abs(-dx * s1 + dz * c1);
            double along2 = Math.abs(dx * c2 + dz * s2);
            double perp2 = Math.abs(-dx * s2 + dz * c2);
            boolean hitArm1 = along1 <= CROSS_LANCE_LENGTH && perp1 <= CROSS_LANCE_HALF_WIDTH;
            boolean hitArm2 = along2 <= CROSS_LANCE_LENGTH && perp2 <= CROSS_LANCE_HALF_WIDTH;
            if (hitArm1 || hitArm2) {
                applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 22.0F);
                applyBossLight(e, 80);
                e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.WITHER, 60, 0));
            }
        }
        sl.sendParticles(ParticleTypes.END_ROD, crossOrigin.x, crossOrigin.y + 1.0, crossOrigin.z,
                10, 3.0, 1.2, 3.0, 0.09);
    }

    private void startDawnJudgment(ServerLevel sl, LivingEntity target) {
        triggerAnim("main", "judgment");
        judgmentCenter = new Vec3(getX(), Math.max(target.getY(), getY() - 2.5), getZ());
        judgmentTelegraph = 48;
        sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_JUDGMENT.get(), SoundSource.HOSTILE, 0.68F, 0.96F);
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_SKY_MANDALA,
                judgmentCenter.x, judgmentCenter.y + 10.5, judgmentCenter.z,
                judgmentCenter.x, judgmentCenter.y + 10.5, judgmentCenter.z, 8.2F);
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_DAWN_JUDGMENT,
                judgmentCenter.x, judgmentCenter.y, judgmentCenter.z,
                judgmentCenter.x, judgmentCenter.y, judgmentCenter.z, 18.0F);
        attackCooldown = 70; // 3.5s exhaustion window after Judgment!
    }

    private void resolveDawnJudgment(ServerLevel sl) {
        AABB box = new AABB(judgmentCenter, judgmentCenter).inflate(24.0);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, this::isValidCombatTarget)) {
            double d = Math.hypot(e.getX() - judgmentCenter.x, e.getZ() - judgmentCenter.z);
            if (d >= 5.5 && d <= 9.0) {
                if (e instanceof Player) {
                    e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 60, 0));
                }
            } else if (d < 5.5 || d < 18.0) {
                applyMarkedDamage(e, e.damageSources().indirectMagic(this, this), 26.0F);
                applyBossLight(e, 100);
            }
        }
        sl.sendParticles(ParticleTypes.END_ROD, judgmentCenter.x, judgmentCenter.y + 1.0, judgmentCenter.z,
                14, 4.5, 1.0, 4.5, 0.08);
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
            Vec3 away = e.position().subtract(this.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
            away = away.normalize().scale(strength);
            e.setDeltaMovement(e.getDeltaMovement().add(away.x, 0.45, away.z));
            e.hurtMarked = true;
        }
    }

    private void startHealingAscent(ServerLevel sl, int pylonCount) {
        pylonWavesUsed++;
        pylonWaveAgeTicks = 0;
        pylonCooldown = 900;
        healFloatTicks = HEAL_FLOAT_DURATION_TICKS;
        double capY = com.ember.duality.worldgen.spire.CelestialSpireLayout.FLOOR_Y + 9.5;
        healFloatTargetY = getSanctumKey() != 0L
                ? Math.min(capY, Math.max(getY() + HEAL_FLOAT_HEIGHT, com.ember.duality.worldgen.spire.CelestialSpireLayout.FLOOR_Y + HEAL_FLOAT_HEIGHT))
                : getY() + HEAL_FLOAT_HEIGHT;
        triggerAnim("main", "pillar_cast");
        SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_AEGIS_DOME,
                getX(), getY() + 1.8, getZ(), getX(), getY() + 1.8, getZ(), 3.8F);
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
                    0.15F, com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this));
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
            float nextPoise = Math.max(0.0F, getPoise() - poiseDmg);
            this.entityData.set(POISE, nextPoise);
            if (nextPoise <= 0.0F && this.level() instanceof ServerLevel sl) {
                this.entityData.set(SHATTERED, true);
                staggerTicks = SHATTER_STAGGER_TICKS;
                cancelAllTelegraphs();
                this.removeEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE);
                sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_AEGIS_SHATTER.get(),
                        SoundSource.HOSTILE, 0.62F, 1.0F);
                SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_AEGIS_SHATTER,
                        getX(), getY() + 2.0, getZ(), getX(), getY() + 2.0, getZ(), 5.0F);
            }
            float dr = com.ember.duality.boss.ascension.AscensionMath.scaleIncomingDamage(
                    INTACT_DR_MULT, com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this));
            return super.hurt(source, amount * dr);
        }
        float shatteredDr = com.ember.duality.boss.ascension.AscensionMath.scaleIncomingDamage(
                SHATTERED_DR_MULT, com.ember.duality.boss.ascension.AscensionBossHandler.isAscended(this));
        return super.hurt(source, amount * shatteredDr);
    }

    @Override
    public void die(DamageSource cause) {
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
        controllers.add(new AnimationController<>(this, "main", 4,
                state -> state.setAndContinue(isAegisShattered() ? STAGGER : IDLE))
                .triggerableAnim("sweep", SWEEP)
                .triggerableAnim("thrust", THRUST)
                .triggerableAnim("judgment", JUDGMENT)
                .triggerableAnim("pillar_cast", PILLAR_CAST)
                .triggerableAnim("stagger", STAGGER));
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
