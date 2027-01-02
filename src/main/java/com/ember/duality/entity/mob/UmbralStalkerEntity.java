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
    private static final RawAnimation CROSS_LUNGE = RawAnimation.begin().thenPlay("cross_lunge");
    private static final RawAnimation PHANTOM_DECOY = RawAnimation.begin().thenPlay("phantom_decoy");
    private static final RawAnimation VOID_GUILLOTINE = RawAnimation.begin().thenPlay("void_guillotine");

    private static final ResourceLocation BACKSTAB_ABILITY_ID =
            new ResourceLocation("duality", "umbral_stalker_backstab");
    private static final ResourceLocation REND_ABILITY_ID =
            new ResourceLocation("duality", "umbral_stalker_rend_wave");
    private static final ResourceLocation CROSS_LUNGE_ABILITY_ID =
            new ResourceLocation("duality", "umbral_stalker_cross_lunge");
    private static final ResourceLocation DECOY_ABILITY_ID =
            new ResourceLocation("duality", "umbral_stalker_phantom_decoy");
    private static final ResourceLocation GUILLOTINE_ABILITY_ID =
            new ResourceLocation("duality", "umbral_stalker_void_guillotine");

    private static final int COLOR_BLINK_VIOLET = 0xFF9C4BFF;
    private static final int COLOR_X_SLASH = 0xFFC8A2FF;
    private static final int COLOR_REND_WAVE = 0xFF7B2CFF;
    private static final int COLOR_GUILLOTINE = 0xFFE07AFF;

    public static final int GLOBAL_SKILL_COOLDOWN_TICKS = 52;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int nextActionTick;
    private int globalSkillCooldown = 18;
    private int blinkCooldown = 24;
    private int ambushBonusTicks = 0;

    private int rendCooldown = 36;
    private int rendTelegraphTicks = 0;
    private int rendTravelTicks = 0;
    private final java.util.Set<Integer> rendHits = new java.util.HashSet<>();
    private double rendOriginX, rendOriginY, rendOriginZ;
    private double rendDirX, rendDirZ;

    // Fluid predatory stalking movement + 3 new assassin skills (ZERO ground warning decals!)
    private int prowlDir = 1;
    private int prowlFlipTimer = 26;
    private int crossLungeCooldown = 20;
    private int crossLungeWindup = 0;
    private int crossLungeDashTicks = 0;
    private double lungeStartX, lungeStartY, lungeStartZ;
    private double lungeDirX, lungeDirZ;
    private final java.util.Set<Integer> lungeHits = new java.util.HashSet<>();

    private int decoyCooldown = 12;
    private int decoyBurstTicks = 0;
    private double decoyX, decoyY, decoyZ;

    private int guillotineCooldown = 28;
    private int guillotineLeapTicks = 0;
    private double guillotineDirX, guillotineDirZ;

    public UmbralStalkerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 112.0)
                .add(Attributes.ATTACK_DAMAGE, 12.0)
                .add(Attributes.MOVEMENT_SPEED, 0.38)
                .add(Attributes.ARMOR, 9.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35)
                .add(Attributes.FOLLOW_RANGE, 30.0);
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
        this.goalSelector.addGoal(2, new TimedMeleeGoal(this, 1.32, MobAttackTiming.SLASH, 12, 1.25,
                () -> tickCount < nextActionTick || crossLungeWindup > 0 || crossLungeDashTicks > 0 || guillotineLeapTicks > 0,
                () -> {
                    nextActionTick = tickCount + 10;
                    triggerAnim("main", "slash");
                }));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.90));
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

        if (ambushBonusTicks > 0) ambushBonusTicks--;
        if (globalSkillCooldown > 0) globalSkillCooldown--;
        if (blinkCooldown > 0) blinkCooldown--;
        if (rendCooldown > 0) rendCooldown--;
        if (crossLungeCooldown > 0) crossLungeCooldown--;
        if (decoyCooldown > 0) decoyCooldown--;
        if (guillotineCooldown > 0) guillotineCooldown--;

        // Resolve lingering Phantom Decoy burst independently of Stalker's current movement
        if (decoyBurstTicks > 0 && --decoyBurstTicks == 0) {
            detonatePhantomDecoy();
        }

        // Resolve traveling Abyssal Rend Wave hit check
        if (rendTravelTicks > 0) {
            rendTravelTicks--;
            resolveRendWaveHits();
        }

        LivingEntity target = this.getTarget();
        this.setAggressive(target != null && target.isAlive());
        if (target != null && target.isAlive()) {
            MobCombatBrain.faceTarget(this, target, 42.0F);
        }

        // Active Umbral Cross-Lunge coil (5t snappy fluid coil, keeps lateral tension & facing)
        if (crossLungeWindup > 0) {
            crossLungeWindup--;
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.75, 1.0, 0.75));
            if (target != null && target.isAlive()) {
                MobCombatBrain.faceTarget(this, target, 55.0F);
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (flat.lengthSqr() > 1e-4) {
                    Vec3 d = flat.normalize();
                    lungeDirX = d.x;
                    lungeDirZ = d.z;
                }
            }
            if (crossLungeWindup == 0) {
                lungeStartX = this.getX();
                lungeStartY = this.getY() + 1.0;
                lungeStartZ = this.getZ();
                crossLungeDashTicks = MobAttackTiming.STALKER_CROSS_LUNGE_DASH;
                lungeHits.clear();
                this.playSound(ModSounds.SOULREAPER_ARC.get(), 0.72F, 1.12F);
                if (this.level() instanceof ServerLevel sl) {
                    double len = MobAttackTiming.STALKER_CROSS_LUNGE_DASH * 0.95;
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_CROSS_LUNGE,
                            lungeStartX, lungeStartY, lungeStartZ,
                            lungeStartX + lungeDirX * len, lungeStartY, lungeStartZ + lungeDirZ * len,
                            COLOR_X_SLASH);
                }
            }
            return;
        }

        // Active Umbral Cross-Lunge high-speed scissor dash
        if (crossLungeDashTicks > 0) {
            crossLungeDashTicks--;
            this.setDeltaMovement(lungeDirX * 0.96, Math.min(0.06, this.getDeltaMovement().y), lungeDirZ * 0.96);
            this.hurtMarked = true;
            resolveCrossLungeHits();
            return;
        }

        // Active Void Guillotine acrobatic leap -> overhead cleave slam
        if (guillotineLeapTicks > 0) {
            guillotineLeapTicks--;
            if (target != null && target.isAlive()) {
                this.getLookControl().setLookAt(target, 45.0F, 35.0F);
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (flat.lengthSqr() > 1e-4) {
                    Vec3 d = flat.normalize();
                    guillotineDirX = d.x;
                    guillotineDirZ = d.z;
                }
            }
            if (guillotineLeapTicks == 3) {
                // Plunge aggressively downward into the overhead guillotine cleave
                this.setDeltaMovement(guillotineDirX * 0.55, -0.72, guillotineDirZ * 0.55);
                this.hurtMarked = true;
            }
            if (guillotineLeapTicks == 0) {
                executeVoidGuillotineImpact();
            }
            return;
        }

        // Active Abyssal Rend Wave cast (keeps agile strafing & body facing, never freezes dead!)
        if (rendTelegraphTicks > 0) {
            rendTelegraphTicks--;
            if (target != null && target.isAlive()) {
                MobCombatBrain.faceTarget(this, target, 48.0F);
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (flat.lengthSqr() > 1e-4) {
                    Vec3 d = flat.normalize();
                    this.rendDirX = d.x;
                    this.rendDirZ = d.z;
                }
            }
            if (rendTelegraphTicks == 0) {
                launchRendWave();
            }
            return;
        }

        if (target != null && target.isAlive()) {
            double distSq = this.distanceToSqr(target);

            // Predatory sinuous side-weave while stalking prey (never stands stiffly waiting!)
            if (--prowlFlipTimer <= 0) {
                prowlDir = -prowlDir;
                prowlFlipTimer = 20 + this.random.nextInt(16);
            }
            if (distSq > 6.25 && distSq < 100.0 && this.onGround()) {
                Vec3 toTarget = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (toTarget.lengthSqr() > 1e-4) {
                    Vec3 f = toTarget.normalize();
                    Vec3 strafe = new Vec3(-f.z * prowlDir, 0.0, f.x * prowlDir);
                    Vec3 cur = this.getDeltaMovement();
                    this.setDeltaMovement(cur.x + strafe.x * 0.065, cur.y, cur.z + strafe.z * 0.065);
                }
            }

            if (tickCount < nextActionTick) return;

            // New Skill: Void Guillotine (acrobatic finisher on wounded < 55% HP or Darkness-afflicted prey)
            boolean preyVulnerable = (target.getHealth() / Math.max(1.0F, target.getMaxHealth())) < 0.55F
                    || target.hasEffect(MobEffects.DARKNESS)
                    || ElementAPI.hasElement(target, ElementIds.DARKNESS);
            if (preyVulnerable && guillotineCooldown <= 0 && globalSkillCooldown <= 0
                    && distSq >= 9.0 && distSq <= 72.25 && this.hasLineOfSight(target)) {
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                Vec3 dir = flat.lengthSqr() > 1e-4 ? flat.normalize() : this.getLookAngle().multiply(1, 0, 1).normalize();
                guillotineDirX = dir.x;
                guillotineDirZ = dir.z;
                guillotineLeapTicks = MobAttackTiming.STALKER_GUILLOTINE_LEAP;
                nextActionTick = tickCount + guillotineLeapTicks + 8;
                guillotineCooldown = 135 + this.random.nextInt(30);
                globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                triggerAnim("main", "void_guillotine");
                this.setDeltaMovement(dir.x * 0.52, 0.62, dir.z * 0.52);
                this.hurtMarked = true;
                this.playSound(ModSounds.ABYSSAL_SUNDER.get(), 0.68F, 1.15F);
                return;
            }

            // New Skill: Umbral Cross-Lunge (fluid mid-range scissor dash 4.0..10.5b)
            if (crossLungeCooldown <= 0 && globalSkillCooldown <= 0
                    && distSq >= 16.0 && distSq <= 110.25 && this.hasLineOfSight(target)) {
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (flat.lengthSqr() > 1e-4) {
                    Vec3 dir = flat.normalize();
                    lungeDirX = dir.x;
                    lungeDirZ = dir.z;
                    crossLungeWindup = MobAttackTiming.STALKER_CROSS_LUNGE_WINDUP;
                    nextActionTick = tickCount + crossLungeWindup + MobAttackTiming.STALKER_CROSS_LUNGE_DASH + 6;
                    crossLungeCooldown = 85 + this.random.nextInt(25);
                    globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                    triggerAnim("main", "cross_lunge");
                    this.playSound(ModSounds.ANIME_FLASH_DASH.get(), 0.65F, 1.18F);
                    return;
                }
            }

            // Skill 1: Shadowstep Blink-Ambush (3.2..15b — teleports BEHIND target & snaps body facing!)
            if (blinkCooldown <= 0 && globalSkillCooldown <= 0 && distSq > 10.24 && distSq < 225.0 && this.hasLineOfSight(target)) {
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
                    blinkCooldown = 95 + this.random.nextInt(25);
                    globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                    double ox = this.getX();
                    double oy = this.getY() + 1.0;
                    double oz = this.getZ();
                    this.playSound(ModSounds.STALKER_BLINK.get(), 0.50F, 1.0F);
                    this.teleportTo(back.x, target.getY(), back.z);
                    MobCombatBrain.snapFaceTarget(this, target);
                    nextActionTick = tickCount + 2;
                    triggerAnim("main", "blink_strike");
                    this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 14, 0, false, false));
                    this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, true));
                    this.ambushBonusTicks = 42;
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

            // Skill 3: Abyssal Rend Wave (mid-range 5.5..13b)
            if (rendTravelTicks == 0 && rendCooldown <= 0 && globalSkillCooldown <= 0 && distSq >= 30.25 && distSq <= 169.0 && this.hasLineOfSight(target)) {
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (flat.lengthSqr() > 1e-4) {
                    Vec3 dir = flat.normalize();
                    this.rendDirX = dir.x;
                    this.rendDirZ = dir.z;
                    this.rendTelegraphTicks = MobAttackTiming.REND_RELEASE;
                    nextActionTick = tickCount + rendTelegraphTicks + 6;
                    this.rendCooldown = 115 + this.random.nextInt(25);
                    this.globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                    triggerAnim("main", "rend");
                    this.playSound(ModSounds.STALKER_BLINK.get(), 0.48F, 0.82F);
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
            if (!MobCombatBrain.isValidCombatVictim(this, hit)) continue;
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
                DualityDamageTypes.through(living, this.damageSources().mobAttack(this), 6.0F);
                ElementAPI.apply(ElementApplication.fromAbility(
                        living, ElementIds.DARKNESS, 1, 75, this, BACKSTAB_ABILITY_ID));
                living.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 55, 0));
                living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 65, 0));
            }
        }
        return hit;
    }

    private void resolveCrossLungeHits() {
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.15F;
        for (LivingEntity hit : this.level().getEntitiesOfClass(
                LivingEntity.class, this.getBoundingBox().inflate(1.5))) {
            if (lungeHits.contains(hit.getId()) || !MobCombatBrain.isValidCombatVictim(this, hit)) continue;
            lungeHits.add(hit.getId());
            DualityDamageTypes.through(hit, this.damageSources().mobAttack(this), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(
                    hit, ElementIds.DARKNESS, 1, 75, this, CROSS_LUNGE_ABILITY_ID));
            if (this.level() instanceof ServerLevel sl) {
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_X_SLASH,
                        hit.getX(), hit.getY() + hit.getBbHeight() * 0.55, hit.getZ(),
                        lungeDirX, 0.0, lungeDirZ, COLOR_X_SLASH);
            }
        }
    }

    private void executeVoidGuillotineImpact() {
        this.playSound(ModSounds.SOULREAPER_EXECUTE.get(), 0.78F, 1.02F);
        double fxX = this.getX() + guillotineDirX * 1.4;
        double fxY = this.getY() + 0.15;
        double fxZ = this.getZ() + guillotineDirZ * 1.4;
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_VOID_GUILLOTINE,
                    fxX, fxY, fxZ, guillotineDirX, 0.0, guillotineDirZ, COLOR_GUILLOTINE);
        }
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.25F;
        AABB cleaveBox = new AABB(fxX - 2.3, fxY - 1.2, fxZ - 2.3, fxX + 2.3, fxY + 2.8, fxZ + 2.3);
        for (LivingEntity hit : this.level().getEntitiesOfClass(LivingEntity.class, cleaveBox)) {
            if (!MobCombatBrain.isValidCombatVictim(this, hit)) continue;
            DualityDamageTypes.through(hit, this.damageSources().mobAttack(this), dmg);
            DualityDamageTypes.strike(hit, this, 2.0F);
            ElementAPI.apply(ElementApplication.fromAbility(
                    hit, ElementIds.DARKNESS, 2, 90, this, GUILLOTINE_ABILITY_ID));
            hit.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 55, 0));
        }
    }

    private void detonatePhantomDecoy() {
        this.playSound(ModSounds.UMBRAL_BLINK.get(), 0.65F, 0.85F);
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_PHANTOM_DECOY,
                    decoyX, decoyY, decoyZ, 1.0, Math.toRadians(this.yBodyRot), 0.0, COLOR_BLINK_VIOLET);
        }
        AABB box = new AABB(decoyX - 2.6, decoyY - 1.0, decoyZ - 2.6, decoyX + 2.6, decoyY + 2.6, decoyZ + 2.6);
        for (LivingEntity hit : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (hit == this || !hit.isAlive()) continue;
            if (hit instanceof Player pl && (pl.isSpectator() || pl.isCreative())) continue;
            if (!(hit instanceof Player) && hit != this.getTarget()) continue;
            DualityDamageTypes.through(hit, hit.damageSources().indirectMagic(this, this), 5.0F);
            ElementAPI.apply(ElementApplication.fromAbility(
                    hit, ElementIds.DARKNESS, 1, 70, this, DECOY_ABILITY_ID));
            hit.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0));
        }
    }

    private boolean tryTriggerPhantomDecoy(Entity attacker) {
        if (decoyCooldown > 0 || crossLungeDashTicks > 0 || guillotineLeapTicks > 0 || decoyBurstTicks > 0) {
            return false;
        }
        Vec3 away = this.position().subtract(attacker.position()).multiply(1.0, 0.0, 1.0);
        Vec3 base = away.lengthSqr() > 1e-4 ? away.normalize() : this.getLookAngle().multiply(-1, 0, -1).normalize();
        // Try left-flank, right-flank, and clean backstep so Stalker almost always finds a clear evade tile
        double s0 = this.random.nextBoolean() ? 1.0 : -1.0;
        Vec3[] dirs = {
                new Vec3(base.x * 0.55 - base.z * 0.83 * s0, 0.0, base.z * 0.55 + base.x * 0.83 * s0).normalize(),
                new Vec3(base.x * 0.55 + base.z * 0.83 * s0, 0.0, base.z * 0.55 - base.x * 0.83 * s0).normalize(),
                base
        };
        Vec3 destPos = null;
        for (Vec3 evadeDir : dirs) {
            Vec3 cand = this.position().add(evadeDir.scale(4.2));
            BlockPos destBlock = BlockPos.containing(cand.x, this.getY(), cand.z);
            boolean safe = this.level().getWorldBorder().isWithinBounds(destBlock)
                    && this.level().getFluidState(destBlock).isEmpty()
                    && (!this.level().getBlockState(destBlock.below()).isAir()
                        || !this.level().getBlockState(destBlock.below(2)).isAir())
                    && this.level().noCollision(this.getBoundingBox().move(cand.subtract(this.position())));
            if (safe) {
                destPos = cand;
                break;
            }
        }
        if (destPos == null) return false;

        decoyX = this.getX();
        decoyY = this.getY();
        decoyZ = this.getZ();
        decoyBurstTicks = MobAttackTiming.STALKER_DECOY_BURST;
        decoyCooldown = 75 + this.random.nextInt(20);
        nextActionTick = tickCount + 4;
        triggerAnim("main", "phantom_decoy");
        this.playSound(ModSounds.UMBRAL_VANISH.get(), 0.72F, 1.15F);
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_PHANTOM_DECOY,
                    decoyX, decoyY, decoyZ, 0.0, Math.toRadians(this.yBodyRot), 0.0, COLOR_BLINK_VIOLET);
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_STALKER_BLINK,
                    decoyX, decoyY + 1.0, decoyZ, destPos.x, this.getY() + 1.0, destPos.z, COLOR_BLINK_VIOLET);
        }
        this.teleportTo(destPos.x, this.getY(), destPos.z);
        if (attacker instanceof LivingEntity livingAttacker) {
            MobCombatBrain.snapFaceTarget(this, livingAttacker);
        }
        this.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 45, 1, false, false));
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide()) {
            if (ElementAPI.hasElement(this, ElementIds.LIGHT)) {
                amount *= 1.25F;
            }
            Entity direct = source.getDirectEntity();
            if (direct instanceof LivingEntity && this.distanceToSqr(direct) <= 20.25 && tryTriggerPhantomDecoy(direct)) {
                amount *= 0.45F;
            } else if (crossLungeDashTicks > 0 || guillotineLeapTicks > 0 || ambushBonusTicks > 28) {
                // Shadow Phase evasion while mid-dash, mid-leap, or immediately emerging from Shadowstep Blink
                amount *= 0.45F;
            }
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
                .triggerableAnim("blink_strike", BLINK_STRIKE)
                .triggerableAnim("cross_lunge", CROSS_LUNGE)
                .triggerableAnim("phantom_decoy", PHANTOM_DECOY)
                .triggerableAnim("void_guillotine", VOID_GUILLOTINE));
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
