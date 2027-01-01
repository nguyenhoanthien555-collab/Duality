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
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Levitating gilded-robed spire priest inhabiting the Celestial Spire cloisters.
 * Channels an interruptible celestial ritual summoning Constellation Starfall and warding nearby Solar Sentinels.
 */
public class AstralAcolyteEntity extends Monster implements GeoEntity {

    private static final EntityDataAccessor<Boolean> CHANTING =
            SynchedEntityData.defineId(AstralAcolyteEntity.class, EntityDataSerializers.BOOLEAN);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation MOVE = RawAnimation.begin().thenLoop("move");
    private static final RawAnimation CHANT = RawAnimation.begin().thenLoop("chant");
    private static final RawAnimation STARFALL = RawAnimation.begin().thenPlay("starfall");
    private static final RawAnimation REPULSE = RawAnimation.begin().thenPlay("repulse");
    private static final RawAnimation STAR_ORBS = RawAnimation.begin().thenPlay("star_orbs");
    private static final RawAnimation GRAVITY_WELL = RawAnimation.begin().thenPlay("gravity_well");
    private static final ResourceLocation ABILITY_ID = new ResourceLocation("duality", "astral_acolyte_beam");
    private static final ResourceLocation ORB_ABILITY_ID = new ResourceLocation("duality", "astral_acolyte_star_orbs");
    private static final ResourceLocation GRAVITY_ABILITY_ID = new ResourceLocation("duality", "astral_acolyte_gravity_well");

    private static final int COLOR_SIGIL_GOLD = 0xFFFFE484;
    private static final int COLOR_STARFALL = 0xFFFFE68C;
    private static final int COLOR_WARD_TETHER = 0xFF9BE8FF;
    private static final int COLOR_REPULSE = 0xFFAEEBFF;
    private static final int COLOR_STAR_ORB = 0xFFFFE999;
    private static final int COLOR_GRAVITY_WELL = 0xFFB078FF;
    private static final int STARFALL_TELEGRAPH_TICKS = MobAttackTiming.STARFALL;
    private static final double STARFALL_RADIUS = 1.95;

    public static final int MIN_CAST_COOLDOWN_TICKS = 95;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int channelTicks = 0;
    private int castCooldown = 36;
    private int strafeDir = 1;
    private int strafeFlipTimer = 34;

    // 3 New Celestial Ritualist Skills
    private int repulseCooldown = 10;
    private int repulseCastTicks = 0;

    private int starOrbsCooldown = 18;
    private int starOrbsRemaining = 0;
    private int starOrbLaunchTimer = 0;
    private final int[] orbFlightTicks = new int[3];
    private final net.minecraft.world.phys.Vec3[] orbAimPos = new net.minecraft.world.phys.Vec3[3];
    private final LivingEntity[] orbTargets = new LivingEntity[3];

    private int gravityCooldown = 32;
    private int gravityCastTicks = 0;
    private int gravityActiveTicks = 0;
    private double gravityX, gravityY, gravityZ;

    // Anchor captured at chant start for Constellation Starfall (3 staggered pillars)
    private double anchorX, anchorY, anchorZ;
    private final double[] pillarX = new double[3];
    private final double[] pillarY = new double[3];
    private final double[] pillarZ = new double[3];
    private final int[] pillarStartDelay = new int[3];
    private final int[] pillarImpactTimer = new int[3];
    private boolean starfallActive = false;

    public AstralAcolyteEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 16;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 86.0)
                .add(Attributes.ATTACK_DAMAGE, 11.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.25)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FOLLOW_RANGE, 30.0);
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

        // Tick any active Constellation Starfall pillars independently of target lock
        if (starfallActive) {
            tickStarfallPillars();
        }
        if (repulseCooldown > 0) repulseCooldown--;
        if (starOrbsCooldown > 0) starOrbsCooldown--;
        if (gravityCooldown > 0) gravityCooldown--;

        tickOrbitingStarOrbs();
        tickGravityWell();

        LivingEntity target = this.getTarget();
        this.setAggressive(target != null && target.isAlive() && isAlive());
        if (target == null || !target.isAlive() || !isAlive()) {
            if (channelTicks > 0) cancelSigil();
            channelTicks = 0;
            repulseCastTicks = 0;
            gravityCastTicks = 0;
            starOrbsRemaining = 0;
            this.entityData.set(CHANTING, false);
            return;
        }
        MobCombatBrain.faceTarget(this, target, 40.0F);

        // Active Singularity Step / Astral Repulse self-peel (6t)
        if (repulseCastTicks > 0) {
            repulseCastTicks--;
            this.getLookControl().setLookAt(target, 40.0F, 30.0F);
            if (repulseCastTicks == 0) {
                executeAstralRepulse(target);
            }
            return;
        }

        // Active Astral Gravity Well cast (10t)
        if (gravityCastTicks > 0) {
            gravityCastTicks--;
            this.getLookControl().setLookAt(target, 35.0F, 30.0F);
            if (gravityCastTicks == 0) {
                openGravityWell(target);
            }
            return;
        }

        if (channelTicks > 0) {
            this.entityData.set(CHANTING, true);
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            channelTicks++;

            if (this.level() instanceof ServerLevel sl) {
                if (channelTicks % 6 == 0) {
                    sl.sendParticles(ParticleTypes.END_ROD,
                            this.getX(), this.getEyeY() + 0.5, this.getZ(), 2, 0.3, 0.2, 0.3, 0.02);
                }
            }

            // Mid-chant Astral Ward Tether pulse to nearby Solar Sentinels
            if (channelTicks - 1 == MobAttackTiming.WARD_PULSE) {
                wardNearbySentinels();
            }

            if (channelTicks - 1 >= MobAttackTiming.CHANT) {
                channelTicks = 0;
                this.entityData.set(CHANTING, false);
                castCooldown = MIN_CAST_COOLDOWN_TICKS + this.random.nextInt(40);
                // Lock Starfall onto target's CURRENT position at chant completion!
                anchorX = target.getX();
                anchorY = target.getY();
                anchorZ = target.getZ();
                wardNearbySentinels();
                if (this.distanceToSqr(target) <= 400.0) {
                    summonConstellationStarfall();
                }
            }
        } else {
            // Smart tactical kiting/orbiting at 8..14b with auto-hop over obstacles (never gets pinned!)
            double distSq = this.distanceToSqr(target);
            double dist = Math.sqrt(distSq);
            if (--strafeFlipTimer <= 0) {
                strafeDir = -strafeDir;
                strafeFlipTimer = 28 + this.random.nextInt(24);
            }
            if (dist > 14.5) {
                this.getNavigation().moveTo(target, 1.12);
            } else {
                this.getNavigation().stop();
                double dx = this.getX() - target.getX();
                double dz = this.getZ() - target.getZ();
                double horiz = Math.max(0.05, Math.hypot(dx, dz));
                double radX = dx / horiz, radZ = dz / horiz;
                double pushRadial = dist < 8.0 ? 0.24 : (dist > 13.5 ? -0.20 : 0.0);
                double tx = radX * pushRadial - radZ * 0.15 * strafeDir;
                double tz = radZ * pushRadial + radX * 0.15 * strafeDir;
                this.setDeltaMovement(this.getDeltaMovement().lerp(new net.minecraft.world.phys.Vec3(tx, this.getDeltaMovement().y, tz), 0.30));
                if (this.horizontalCollision && this.onGround()) {
                    this.getJumpControl().jump();
                }
            }

            // New Skill 1: Singularity Step / Astral Repulse self-peel when rushed (< 4.4b)
            if (distSq < 19.36 && repulseCooldown <= 0 && starOrbsRemaining == 0) {
                repulseCastTicks = MobAttackTiming.ACOLYTE_REPULSE_IMPACT;
                repulseCooldown = 90 + this.random.nextInt(25);
                triggerAnim("main", "repulse");
                this.playSound(ModSounds.MILESTONE_GRAVITY_TUG.get(), 0.68F, 1.25F);
                return;
            }

            // New Skill 2: Astral Gravity Well (4.5..15b pull-in vortex)
            if (distSq >= 20.25 && distSq <= 225.0 && gravityCooldown <= 0 && gravityActiveTicks == 0
                    && starOrbsRemaining == 0 && this.hasLineOfSight(target)) {
                gravityCastTicks = MobAttackTiming.ACOLYTE_GRAVITY_CAST;
                gravityCooldown = 115 + this.random.nextInt(30);
                gravityX = target.getX();
                gravityY = target.getY();
                gravityZ = target.getZ();
                triggerAnim("main", "gravity_well");
                this.playSound(ModSounds.ELEMENT_RITUAL_UNDERTONE.get(), 0.65F, 1.15F);
                return;
            }

            // New Skill 3: Orbiting Star-Orbs (3 staggered celestial bolts 4.5..18b)
            if (distSq >= 20.25 && distSq <= 324.0 && starOrbsCooldown <= 0 && starOrbsRemaining == 0
                    && this.hasLineOfSight(target)) {
                starOrbsRemaining = 3;
                starOrbLaunchTimer = 6;
                starOrbsCooldown = 80 + this.random.nextInt(25);
                triggerAnim("main", "star_orbs");
                this.playSound(ModSounds.ELEMENT_SIGIL_CHIME.get(), 0.68F, 1.15F);
                return;
            }

            if (--castCooldown <= 0 && !starfallActive
                    && distSq < 324.0 && this.hasLineOfSight(target)) {
                channelTicks = 1;
                anchorX = target.getX();
                anchorY = target.getY();
                anchorZ = target.getZ();
                this.entityData.set(CHANTING, true);
                this.playSound(ModSounds.ACOLYTE_CHANT.get(), 0.50F, 1.0F);
                if (this.level() instanceof ServerLevel sl) {
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_ACOLYTE_SIGIL,
                            this.getX(), this.getY() + 0.06, this.getZ(),
                            2.1, 0.0, getId(), COLOR_SIGIL_GOLD);
                }
            }
        }
    }

    private void cancelSigil() {
        if (level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_ACOLYTE_SIGIL,
                    getX(), getY(), getZ(), 2.1, -1, getId(), COLOR_SIGIL_GOLD);
        }
    }

    private void wardNearbySentinels() {
        // Astral Benediction self-buff + ally ward (Absorption I + Resistance I, 5s)
        this.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 0));
        this.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 0));
        ServerLevel sl = this.level() instanceof ServerLevel s ? s : null;
        for (SolarSentinelEntity ally : this.level().getEntitiesOfClass(
                SolarSentinelEntity.class, this.getBoundingBox().inflate(10.0))) {
            if (!ally.isAlive()) continue;
            ally.heal(3.0F);
            ally.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 0));
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 0));
            if (sl != null) {
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_ACOLYTE_WARD_TETHER,
                        this.getX(), this.getY() + 1.2, this.getZ(),
                        ally.getX(), ally.getY() + 1.2, ally.getZ(),
                        COLOR_WARD_TETHER);
            }
        }
    }

    private void summonConstellationStarfall() {
        triggerAnim("main", "starfall");
        this.playSound(ModSounds.WISP_CAST.get(), 0.52F, 1.18F);

        double baseAngle = this.random.nextDouble() * Math.PI * 2.0;
        // Pillar 0 at target's chant-start anchor; Pillars 1 & 2 offset around it in a constellation triangle
        pillarX[0] = anchorX;
        pillarY[0] = anchorY;
        pillarZ[0] = anchorZ;
        pillarStartDelay[0] = 0;
        pillarImpactTimer[0] = STARFALL_TELEGRAPH_TICKS;

        for (int i = 1; i < 3; i++) {
            double ang = baseAngle + i * (Math.PI * 2.0 / 3.0);
            double r = 2.4;
            pillarX[i] = anchorX + Math.cos(ang) * r;
            pillarY[i] = anchorY;
            pillarZ[i] = anchorZ + Math.sin(ang) * r;
            pillarStartDelay[i] = i * MobAttackTiming.PILLAR_SPACING;
            pillarImpactTimer[i] = 0;
        }
        starfallActive = true;

        // Emit pillar 0 telegraph immediately
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_ACOLYTE_STARFALL,
                    pillarX[0], pillarY[0] + 0.06, pillarZ[0],
                    STARFALL_RADIUS, STARFALL_TELEGRAPH_TICKS, 0.0, COLOR_STARFALL);
        }
    }

    private void tickStarfallPillars() {
        boolean anyRemaining = false;
        ServerLevel sl = this.level() instanceof ServerLevel s ? s : null;

        for (int i = 0; i < 3; i++) {
            if (pillarStartDelay[i] > 0) {
                pillarStartDelay[i]--;
                anyRemaining = true;
                if (pillarStartDelay[i] == 0) {
                    pillarImpactTimer[i] = STARFALL_TELEGRAPH_TICKS;
                    if (sl != null) {
                        V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_ACOLYTE_STARFALL,
                                pillarX[i], pillarY[i] + 0.06, pillarZ[i],
                                STARFALL_RADIUS, STARFALL_TELEGRAPH_TICKS, 0.0, COLOR_STARFALL);
                    }
                }
            } else if (pillarImpactTimer[i] > 0) {
                pillarImpactTimer[i]--;
                if (pillarImpactTimer[i] == 0) {
                    detonateStarfallPillar(pillarX[i], pillarY[i], pillarZ[i]);
                } else {
                    anyRemaining = true;
                }
            }
        }
        starfallActive = anyRemaining;
    }

    private void detonateStarfallPillar(double px, double py, double pz) {
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, px, py + 0.6, pz, 5, 0.4, 0.6, 0.4, 0.04);
        }
        AABB box = new AABB(
                px - STARFALL_RADIUS, py - 1.5, pz - STARFALL_RADIUS,
                px + STARFALL_RADIUS, py + 3.5, pz + STARFALL_RADIUS);
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.9F;
        for (LivingEntity hit : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (hit == this || !hit.isAlive()) continue;
            if (hit instanceof Player pl && (pl.isSpectator() || pl.isCreative())) continue;
            if (!(hit instanceof Player) && hit != this.getTarget()) continue;
            double dx = hit.getX() - px;
            double dz = hit.getZ() - pz;
            if (dx * dx + dz * dz > STARFALL_RADIUS * STARFALL_RADIUS) continue;
            DualityDamageTypes.through(hit, hit.damageSources().indirectMagic(this, this), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(
                    hit, ElementIds.LIGHT, 1, 70, this, ABILITY_ID));
            hit.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
            hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
        }
    }

    private void executeAstralRepulse(LivingEntity target) {
        this.playSound(ModSounds.ELEMENT_LIGHT_IMPACT.get(), 0.72F, 1.22F);
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_ACOLYTE_REPULSE,
                    this.getX(), this.getY() + 0.9, this.getZ(), 3.8, 0.0, 0.0, COLOR_REPULSE);
        }
        for (LivingEntity hit : this.level().getEntitiesOfClass(
                LivingEntity.class, this.getBoundingBox().inflate(3.8))) {
            if (hit == this || !hit.isAlive()) continue;
            if (hit instanceof Player pl && (pl.isSpectator() || pl.isCreative())) continue;
            if (!(hit instanceof Player) && hit != this.getTarget()) continue;
            if (this.distanceToSqr(hit) > 3.8 * 3.8) continue;
            DualityDamageTypes.through(hit, hit.damageSources().indirectMagic(this, this), 4.0F);
            net.minecraft.world.phys.Vec3 away = hit.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
            if (away.lengthSqr() > 1e-4) {
                net.minecraft.world.phys.Vec3 n = away.normalize();
                hit.push(n.x * 0.72, 0.22, n.z * 0.72);
                hit.hurtMarked = true;
            }
        }
        // Graceful astral backward glide away from threat
        net.minecraft.world.phys.Vec3 back = this.position().subtract(target.position()).multiply(1.0, 0.0, 1.0);
        if (back.lengthSqr() > 1e-4) {
            net.minecraft.world.phys.Vec3 n = back.normalize();
            this.setDeltaMovement(n.x * 0.65, 0.22, n.z * 0.65);
            this.hurtMarked = true;
        }
    }

    private void tickOrbitingStarOrbs() {
        // Launch staggered orbs
        if (starOrbsRemaining > 0 && --starOrbLaunchTimer <= 0) {
            int idx = 3 - starOrbsRemaining;
            starOrbsRemaining--;
            starOrbLaunchTimer = MobAttackTiming.ACOLYTE_ORB_INTERVAL;
            LivingEntity target = this.getTarget();
            if (target != null && target.isAlive() && this.distanceToSqr(target) <= 324.0) {
                double ang = (idx - 1) * 0.85;
                double sx = this.getX() + Math.cos(ang) * 0.85;
                double sy = this.getEyeY() + 0.45;
                double sz = this.getZ() + Math.sin(ang) * 0.85;
                net.minecraft.world.phys.Vec3 aim = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
                orbFlightTicks[idx] = MobAttackTiming.ACOLYTE_ORB_FLIGHT;
                orbAimPos[idx] = aim;
                orbTargets[idx] = target;
                this.playSound(ModSounds.STAFF_SCYTHE_BOLT.get(), 0.62F, 1.25F + idx * 0.08F);
                if (this.level() instanceof ServerLevel sl) {
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_ACOLYTE_STAR_ORB,
                            sx, sy, sz, aim.x, aim.y, aim.z, COLOR_STAR_ORB);
                }
            }
        }
        // Resolve arriving orbs
        for (int i = 0; i < 3; i++) {
            if (orbFlightTicks[i] > 0 && --orbFlightTicks[i] == 0) {
                LivingEntity t = orbTargets[i];
                net.minecraft.world.phys.Vec3 aim = orbAimPos[i];
                if (t != null && aim != null && t.isAlive()
                        && !(t instanceof Player pl && (pl.isCreative() || pl.isSpectator()))) {
                    net.minecraft.world.phys.Vec3 center = t.position().add(0.0, t.getBbHeight() * 0.55, 0.0);
                    if (center.distanceToSqr(aim) <= 3.61 && this.hasLineOfSight(t)) {
                        DualityDamageTypes.through(t, t.damageSources().indirectMagic(this, this), 7.0F);
                        ElementAPI.apply(ElementApplication.fromAbility(t, ElementIds.LIGHT, 1, 70, this, ORB_ABILITY_ID));
                    }
                }
                orbTargets[i] = null;
                orbAimPos[i] = null;
            }
        }
    }

    private void openGravityWell(LivingEntity target) {
        gravityX = target.getX();
        gravityY = target.getY();
        gravityZ = target.getZ();
        gravityActiveTicks = MobAttackTiming.ACOLYTE_GRAVITY_DURATION;
        this.playSound(ModSounds.MILESTONE_GRAVITY_TUG.get(), 0.78F, 0.85F);
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_ACOLYTE_GRAVITY_WELL,
                    gravityX, gravityY + 0.12, gravityZ, 4.2, 0.0, 0.0, COLOR_GRAVITY_WELL);
        }
    }

    private void tickGravityWell() {
        if (gravityActiveTicks <= 0) return;
        gravityActiveTicks--;
        double r = 4.2;
        AABB box = new AABB(gravityX - r, gravityY - 1.5, gravityZ - r,
                gravityX + r, gravityY + 3.0, gravityZ + r);
        for (LivingEntity hit : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (hit == this || !hit.isAlive()) continue;
            if (hit instanceof Player pl && (pl.isSpectator() || pl.isCreative())) continue;
            if (!(hit instanceof Player) && hit != this.getTarget()) continue;
            double dx = gravityX - hit.getX();
            double dz = gravityZ - hit.getZ();
            double dist = Math.hypot(dx, dz);
            if (dist > r) continue;
            if (dist > 0.35) {
                hit.setDeltaMovement(hit.getDeltaMovement().add((dx / dist) * 0.065, 0.0, (dz / dist) * 0.065));
                hit.hurtMarked = true;
            }
            if (gravityActiveTicks == 0) {
                DualityDamageTypes.through(hit, hit.damageSources().indirectMagic(this, this), 5.5F);
                ElementAPI.apply(ElementApplication.fromAbility(hit, ElementIds.LIGHT, 1, 70, this, GRAVITY_ABILITY_ID));
                hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0));
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide() && amount >= 6.0F
                && source.getDirectEntity() instanceof LivingEntity) {
            if (channelTicks > 0) {
                cancelSigil();
                channelTicks = 0; // Interruptible by heavy melee hit (>= 6.0F)
                this.entityData.set(CHANTING, false);
                castCooldown = 160;
            }
            if (starOrbsRemaining > 0) {
                starOrbsRemaining = 0;
                stopTriggeredAnimation("main", "star_orbs");
            }
        }
        return super.hurt(source, amount);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<AstralAcolyteEntity> controller = new AnimationController<>(this, "main", 4, state -> {
            state.getController().transitionLength(4);
            if (this.entityData.get(CHANTING)) {
                return state.setAndContinue(CHANT);
            }
            return state.setAndContinue(MobAttackTiming.isHorizontallyMoving(this, state.isMoving()) ? MOVE : IDLE);
        }) {
            @Override
            public boolean tryTriggerAnimation(String key) {
                transitionLength(1);
                return super.tryTriggerAnimation(key);
            }
        };
        controllers.add(controller
                .triggerableAnim("starfall", STARFALL)
                .triggerableAnim("repulse", REPULSE)
                .triggerableAnim("star_orbs", STAR_ORBS)
                .triggerableAnim("gravity_well", GRAVITY_WELL));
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
