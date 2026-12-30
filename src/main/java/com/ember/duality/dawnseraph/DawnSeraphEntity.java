package com.ember.duality.dawnseraph;

import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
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
import net.minecraft.world.entity.Entity;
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

import java.util.List;

/**
 * Light-aligned endgame boss counterpart to {@code WardenDragonEntity}:
 * <b>Solariel, The Gilded Arbiter</b> (Dawn Seraph).
 *
 * <ul>
 *   <li><b>Radiant Aegis:</b> Poise shield (180F max) granting 0.26F damage reduction while intact;
 *       shattered rapidly by Eclipse Blade Stage II Lunar (×2.6), Stage III Absolute (×2.4),
 *       Darkness skills/reactions (×2.2), or heavy charged strikes (×1.8) for 140t stagger (0.62F dmg).</li>
 *   <li><b>3 Phases:</b> Gilded Duelist (100%), Armillary Judgment (65%, Solar Pylons + Zenith Rain),
 *       Supernova Arbiter (30%, Dawn Judgment safe-zone ring + Twin Cross-Lance).</li>
 * </ul>
 */
public class DawnSeraphEntity extends Monster implements GeoEntity {

    public static final float MAX_RADIANT_POISE = 180.0F;
    public static final float INTACT_DR_MULT = 0.26F;
    public static final float SHATTERED_DR_MULT = 0.62F;
    public static final int SHATTER_STAGGER_TICKS = 140;
    public static final float PHASE2_THRESHOLD = 0.65F;
    public static final float PHASE3_THRESHOLD = 0.30F;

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
    private static final RawAnimation STAGGER = RawAnimation.begin().thenLoop("stagger");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossEvent = new ServerBossEvent(
            Component.translatable("entity.duality.dawn_seraph"),
            BossEvent.BossBarColor.YELLOW,
            BossEvent.BossBarOverlay.NOTCHED_12);

    private int attackCooldown = 35;
    private int pylonCooldown = 260;
    private int staggerTicks = 0;
    private int judgmentTelegraph = 0;
    private Vec3 judgmentCenter = Vec3.ZERO;
    private int rainTelegraph = 0;
    private Vec3 rainCenter = Vec3.ZERO;
    private int barrageTelegraph = 0;
    private java.util.UUID barrageTargetId = null;
    private long sanctumKey = 0L;

    public DawnSeraphEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 18, true);
        this.setNoGravity(true);
        this.xpReward = 2500;
        this.bossEvent.setDarkenScreen(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 360.0)
                .add(Attributes.ATTACK_DAMAGE, 32.0)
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

    @Override
    public void customServerAiStep() {
        super.customServerAiStep();
        if (!(this.level() instanceof ServerLevel sl)) return;
        this.bossEvent.setProgress(Math.max(0.0F, Math.min(1.0F, this.getHealth() / this.getMaxHealth())));

        // Phase transitions
        int prevPhase = getPhase();
        int expectedPhase = DawnSeraphMath.phaseForHealthFraction(this.getHealth() / this.getMaxHealth());
        if (expectedPhase > prevPhase) {
            this.entityData.set(PHASE, expectedPhase);
            this.entityData.set(POISE, MAX_RADIANT_POISE);
            this.entityData.set(SHATTERED, false);
            staggerTicks = 0;
            judgmentTelegraph = 0;
            rainTelegraph = 0;
            barrageTelegraph = 0;
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_PHASE.get(), SoundSource.HOSTILE, 1.5F, 1.0F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_PHASE_PUSH, getX(), getY() + 1.5, getZ(), getX(), getY() + 1.5, getZ(), 9.0F);
            pushBackPlayers(sl, 9.0, 1.35);
            if (prevPhase == 1 && expectedPhase >= 2) spawnSolarPylons(sl);
        }

        // Solar Pylon tether regen & shield restore
        if (this.tickCount % 20 == 0) {
            List<SolarPylonEntity> pylons = activePylons(sl);
            if (!pylons.isEmpty()) {
                this.heal(2.5F * pylons.size());
                if (!isAegisShattered()) {
                    this.entityData.set(POISE, Math.min(MAX_RADIANT_POISE, getPoise() + 4.0F * pylons.size()));
                }
                for (SolarPylonEntity p : pylons) {
                    SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_PYLON_BEAM,
                            p.getX(), p.getY() + 1.3, p.getZ(), getX(), getY() + 2.2, getZ(), 1.0F);
                }
            }
        }

        // Shattered stagger window
        if (staggerTicks > 0) {
            staggerTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.8));
            if (staggerTicks == 0) {
                this.entityData.set(SHATTERED, false);
                this.entityData.set(POISE, MAX_RADIANT_POISE);
            }
            return;
        }

        // Pending telegraphed detonations (cancelled cleanly if Aegis shatters!)
        if (judgmentTelegraph > 0 && --judgmentTelegraph == 0) {
            resolveDawnJudgment(sl);
        }
        if (rainTelegraph > 0 && --rainTelegraph == 0) {
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                    new AABB(rainCenter, rainCenter).inflate(3.5, 4.0, 3.5), cand -> cand instanceof Player && !cand.isSpectator())) {
                DualityDamageTypes.through(e, e.damageSources().indirectMagic(this, this), 18.0F);
            }
            sl.sendParticles(ParticleTypes.END_ROD, rainCenter.x, rainCenter.y + 1.0, rainCenter.z, 12, 1.5, 2.0, 1.5, 0.1);
        }
        if (barrageTelegraph > 0 && --barrageTelegraph == 0 && barrageTargetId != null) {
            var player = sl.getServer().getPlayerList().getPlayer(barrageTargetId);
            if (player != null && player.isAlive() && this.distanceToSqr(player) <= 40 * 40 && this.hasLineOfSight(player)) {
                DualityDamageTypes.through(player, player.damageSources().indirectMagic(this, this), 14.0F);
            }
            barrageTargetId = null;
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            this.setTarget(sl.getNearestPlayer(this, 42.0));
            return;
        }

        // Direct aggressive pursuit (no standoff stalling!)
        double dist = this.distanceTo(target);
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (dist > 6.5) {
            Vec3 dir = target.position().add(0, 1.4, 0).subtract(this.position()).normalize();
            double speed = getPhase() == 3 ? 0.42 : 0.34;
            this.setDeltaMovement(this.getDeltaMovement().lerp(dir.scale(speed), 0.25));
        } else {
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.85, 0.85, 0.85));
        }

        if (getPhase() >= 2 && --pylonCooldown <= 0) {
            pylonCooldown = 440;
            if (activePylons(sl).isEmpty()) {
                spawnSolarPylons(sl);
            }
        }

        if (--attackCooldown <= 0) {
            chooseAttack(sl, target, dist);
        }
    }

    private void chooseAttack(ServerLevel sl, LivingEntity target, double dist) {
        int phase = getPhase();
        int roll = this.random.nextInt(phase == 1 ? 3 : (phase == 2 ? 4 : 5));
        if (dist > 11.0 && roll == 1) roll = 2; // bias ranged barrage / rain when fleeing

        if (roll == 0) {
            // Sunlance Thrust
            triggerAnim("main", "thrust");
            Vec3 dash = target.position().subtract(this.position()).normalize();
            this.setDeltaMovement(dash.scale(1.25));
            this.hurtMarked = true;
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 1.2F, 1.0F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_THRUST, getX(), getY() + 1.6, getZ(),
                    target.getX(), target.getY() + 1.0, target.getZ(), 1.0F);
            if (dist < 8.5) {
                DualityDamageTypes.through(target, target.damageSources().mobAttack(this), 24.0F);
            }
            attackCooldown = phase == 3 ? 34 : 46;
        } else if (roll == 1) {
            // Seraphim Sweep
            triggerAnim("main", "sweep");
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 1.1F, 0.85F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_SWEEP, getX(), getY() + 1.5, getZ(),
                    target.getX(), target.getY() + 1.2, target.getZ(), 6.0F);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6.0),
                    cand -> cand instanceof Player && !cand.isSpectator())) {
                DualityDamageTypes.through(e, e.damageSources().mobAttack(this), 20.0F);
            }
            attackCooldown = phase == 3 ? 32 : 44;
        } else if (roll == 2) {
            // Halo Barrage (telegraphed 20t locking light-blades, range/LOS checked at impact)
            barrageTelegraph = 20;
            barrageTargetId = target.getUUID();
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_BARRAGE.get(), SoundSource.HOSTILE, 1.2F, 1.1F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_HALO_BARRAGE, getX(), getY() + 2.8, getZ(),
                    target.getX(), target.getY() + 1.0, target.getZ(), 6.0F);
            attackCooldown = phase == 3 ? 42 : 58;
        } else if (roll == 3) {
            // Zenith Lance Rain (telegraphed 24t vertical sky pillar!)
            rainCenter = target.position();
            rainTelegraph = 24;
            sl.playSound(null, rainCenter.x, rainCenter.y, rainCenter.z,
                    ModSounds.SOLARIEL_LANCE.get(), SoundSource.HOSTILE, 1.3F, 0.72F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_ZENITH_RAIN,
                    rainCenter.x, rainCenter.y, rainCenter.z,
                    rainCenter.x, rainCenter.y + 20.0, rainCenter.z, 3.8F);
            attackCooldown = 50;
        } else {
            // Phase 3: Dawn Judgment (ring anchored at arena ground Y!)
            triggerAnim("main", "judgment");
            judgmentCenter = new Vec3(getX(), Math.max(target.getY(), getY() - 2.5), getZ());
            judgmentTelegraph = 36;
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_JUDGMENT.get(), SoundSource.HOSTILE, 1.6F, 0.9F);
            SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_DAWN_JUDGMENT,
                    judgmentCenter.x, judgmentCenter.y, judgmentCenter.z,
                    judgmentCenter.x, judgmentCenter.y, judgmentCenter.z, 22.0F);
            attackCooldown = 95;
        }
    }

    private void resolveDawnJudgment(ServerLevel sl) {
        AABB box = new AABB(judgmentCenter, judgmentCenter).inflate(24.0);
        for (Player p : sl.getEntitiesOfClass(Player.class, box, cand -> !cand.isSpectator())) {
            double d = Math.hypot(p.getX() - judgmentCenter.x, p.getZ() - judgmentCenter.z);
            // Safe ring between 5.5m and 9.0m, or outside 18.0m.
            if (d < 5.5 || (d > 9.0 && d < 18.0)) {
                DualityDamageTypes.through(p, p.damageSources().indirectMagic(this, this), 28.0F);
            }
        }
        sl.sendParticles(ParticleTypes.END_ROD, judgmentCenter.x, judgmentCenter.y + 1.0, judgmentCenter.z,
                24, 6.0, 1.0, 6.0, 0.12);
    }

    private void pushBackPlayers(ServerLevel sl, double radius, double strength) {
        for (Player p : sl.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(radius))) {
            Vec3 away = p.position().subtract(this.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
            away = away.normalize().scale(strength);
            p.setDeltaMovement(p.getDeltaMovement().add(away.x, 0.45, away.z));
            p.hurtMarked = true;
        }
    }

    private void spawnSolarPylons(ServerLevel sl) {
        for (int i = 0; i < 3; i++) {
            double ang = i * Math.PI * 2.0 / 3.0;
            SolarPylonEntity pylon = ModEntities.SOLAR_PYLON.get().create(sl);
            if (pylon == null) continue;
            pylon.moveTo(getX() + Math.cos(ang) * 11.0, getY() + 0.5, getZ() + Math.sin(ang) * 11.0, 0, 0);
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
                judgmentTelegraph = 0; // cancel pending attacks on stagger
                rainTelegraph = 0;
                barrageTelegraph = 0;
                sl.playSound(null, getX(), getY(), getZ(), ModSounds.SOLARIEL_AEGIS_SHATTER.get(),
                        SoundSource.HOSTILE, 1.5F, 1.0F);
                SolarielVfxPacket.send(sl, SolarielVfxPacket.KIND_AEGIS_SHATTER,
                        getX(), getY() + 2.0, getZ(), getX(), getY() + 2.0, getZ(), 5.0F);
            }
            return super.hurt(source, amount * INTACT_DR_MULT);
        }
        return super.hurt(source, amount * SHATTERED_DR_MULT);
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
        tag.putLong("SanctumKey", sanctumKey);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Phase")) this.entityData.set(PHASE, Math.max(1, Math.min(3, tag.getInt("Phase"))));
        if (tag.contains("Poise")) this.entityData.set(POISE, Math.max(0.0F, Math.min(MAX_RADIANT_POISE, tag.getFloat("Poise"))));
        if (tag.contains("StaggerTicks")) staggerTicks = Math.max(0, tag.getInt("StaggerTicks"));
        if (tag.contains("PylonCooldown")) pylonCooldown = Math.max(0, tag.getInt("PylonCooldown"));
        if (tag.contains("SanctumKey")) sanctumKey = tag.getLong("SanctumKey");
        if (tag.contains("Shattered")) {
            boolean sh = tag.getBoolean("Shattered") && staggerTicks > 0;
            this.entityData.set(SHATTERED, sh);
            if (!sh && tag.getBoolean("Shattered")) {
                this.entityData.set(POISE, MAX_RADIANT_POISE);
            }
        }
        if (this.hasCustomName()) this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4,
                state -> state.setAndContinue(isAegisShattered() ? STAGGER : IDLE))
                .triggerableAnim("sweep", SWEEP)
                .triggerableAnim("thrust", THRUST)
                .triggerableAnim("judgment", JUDGMENT));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
