package com.ember.duality.entity.mob;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.ElementCharmTier;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;

/**
 * Biome-adaptive floating Elemental Wisp (7 variants: Fire, Water, Ice, Lightning, Earth, Nature, Wind).
 * Organic farming source for Elemental Essences and Basic Element Charms (6% chance).
 */
public class ElementalWispEntity extends Monster implements GeoEntity {

    public static final int VARIANT_FIRE = 0;
    public static final int VARIANT_WATER = 1;
    public static final int VARIANT_ICE = 2;
    public static final int VARIANT_LIGHTNING = 3;
    public static final int VARIANT_EARTH = 4;
    public static final int VARIANT_NATURE = 5;
    public static final int VARIANT_WIND = 6;
    public static final int VARIANT_COUNT = 7;

    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(ElementalWispEntity.class, EntityDataSerializers.INT);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation FLY = RawAnimation.begin().thenLoop("fly");
    private static final RawAnimation CAST = RawAnimation.begin().thenPlay("cast");
    private static final RawAnimation NOVA = RawAnimation.begin().thenPlay("nova");
    private static final RawAnimation SIGNATURE = RawAnimation.begin().thenPlay("signature");
    private static final ResourceLocation ABILITY_ID = new ResourceLocation("duality", "elemental_wisp_bolt");
    private static final ResourceLocation NOVA_ABILITY_ID = new ResourceLocation("duality", "elemental_wisp_nova");

    public static final int GLOBAL_SKILL_COOLDOWN_TICKS = 68;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int globalSkillCooldown = 20;
    private int castCooldown = 36;
    private int signatureCooldown = 24;
    private int signatureCastTicks = 0;
    @Nullable
    private Vec3 signatureAimPos;
    @Nullable
    private Vec3 signatureDir;
    // Active per-variant signature state
    private int waterBubbleFlightTicks = 0;
    @Nullable
    private Vec3 waterBubblePos;
    @Nullable
    private LivingEntity waterBubbleTarget;
    private int iceSpikesRemaining = 0;
    private int iceSpikeTimer = 0;
    private int iceSpikeIndex = 0;
    @Nullable
    private Vec3 iceLineOrigin;
    @Nullable
    private Vec3 iceLineDir;
    private int earthShockTicks = 0;
    private int earthStaggerTicks = 0;
    private int natureBloomTicks = 0;
    @Nullable
    private Vec3 natureBloomOrigin;
    private int windVeilTicks = 0;
    private int boltTelegraphTicks = 0;
    @Nullable
    private Vec3 boltAimPos;
    private int boltFlightTicks;
    private LivingEntity boltTarget;
    private Vec3 boltDestination;
    private Vec3 novaOrigin;
    private int novaCooldown = 160;
    private int novaTelegraphTicks = 0;
    private int strafeDir = 1;
    private int strafeFlipTimer = 40;

    public ElementalWispEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 10, true);
        this.setNoGravity(true);
        this.xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 28.0)
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.MOVEMENT_SPEED, 0.20)
                .add(Attributes.FLYING_SPEED, 0.26)
                .add(Attributes.FOLLOW_RANGE, 14.0);
    }

    public static boolean checkWispSpawnRules(EntityType<ElementalWispEntity> type, LevelAccessor level,
                                              MobSpawnType spawnType, BlockPos pos, RandomSource rng) {
        float m = DualityConfig.customMobSpawnMultiplier();
        if (m <= 0.0F) return false;
        if (spawnType == MobSpawnType.NATURAL && m < 1.0F && rng.nextFloat() > m) {
            return false;
        }
        return checkMobSpawnRules(type, level, spawnType, pos, rng);
    }

    public static int variantForBiome(String biomeId, boolean thundering, int y) {
        return ElementalWispVariants.variantForBiome(biomeId, thundering, y);
    }

    public static ResourceLocation elementForVariant(int v) {
        return switch (Math.floorMod(v, VARIANT_COUNT)) {
            case VARIANT_FIRE -> ElementIds.FIRE;
            case VARIANT_WATER -> ElementIds.WATER;
            case VARIANT_ICE -> ElementIds.ICE;
            case VARIANT_LIGHTNING -> ElementIds.LIGHTNING;
            case VARIANT_EARTH -> ElementIds.EARTH;
            case VARIANT_NATURE -> ElementIds.NATURE;
            default -> ElementIds.WIND;
        };
    }

    public static int colorForVariant(int v) {
        return switch (Math.floorMod(v, VARIANT_COUNT)) {
            case VARIANT_FIRE -> 0xFFFF7A28;
            case VARIANT_WATER -> 0xFF34A8FF;
            case VARIANT_ICE -> 0xFF9CE8FF;
            case VARIANT_LIGHTNING -> 0xFFB45CFF;
            case VARIANT_EARTH -> 0xFFD29C42;
            case VARIANT_NATURE -> 0xFF4CE264;
            default -> 0xFF7EF0D8;
        };
    }

    public static String textureSuffixForVariant(int v) {
        return elementForVariant(v).getPath();
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        nav.setCanPassDoors(false);
        return nav;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(VARIANT, VARIANT_NATURE);
    }

    public int getVariant() {
        return Math.floorMod(this.entityData.get(VARIANT), VARIANT_COUNT);
    }

    public void setVariant(int variant) {
        this.entityData.set(VARIANT, Math.floorMod(variant, VARIANT_COUNT));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(4, new WaterAvoidingRandomFlyingGoal(this, 1.0));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, net.minecraft.world.entity.animal.IronGolem.class, false));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance diff, MobSpawnType type,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        SpawnGroupData out = super.finalizeSpawn(level, diff, type, data, tag);
        var holder = level.getBiome(this.blockPosition());
        String biomeId = holder.unwrapKey().map(k -> k.location().toString()).orElse("");
        boolean thunder = level.getLevel().isThundering() && !holder.is(BiomeTags.IS_NETHER);
        setVariant(variantForBiome(biomeId, thunder, this.blockPosition().getY()));
        return out;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            MobCombatBrain.syncClientCombatBodyYaw(this);
            return;
        }
        if (!isAlive()) return;

        // Interruptions cancel a windup only. The launched bolt keeps its original target.
        if (boltFlightTicks > 0 && --boltFlightTicks == 0) {
            if (boltTarget != null && boltDestination != null
                    && boltTarget.isAlive() && boltTarget.level() == level() && hasLineOfSight(boltTarget)
                    && !(boltTarget instanceof Player pl && (pl.isCreative() || pl.isSpectator()))) {
                resolveResonanceBolt(boltTarget, boltDestination);
            }
            boltTarget = null;
            boltDestination = null;
        }

        if (globalSkillCooldown > 0) {
            globalSkillCooldown--;
        }
        if (novaCooldown > 0) {
            novaCooldown--;
        }
        if (signatureCooldown > 0) {
            signatureCooldown--;
        }
        if (windVeilTicks > 0) {
            windVeilTicks--;
        }

        int argb = colorForVariant(getVariant());
        if (this.level() instanceof ServerLevel sl) {
            tickActiveSignatureEffects(sl, argb);
        }

        if (earthStaggerTicks > 0) {
            earthStaggerTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.6));
            return;
        }

        LivingEntity target = this.getTarget();
        if (target == null && this.level() instanceof ServerLevel sl) {
            Player nearest = sl.getNearestPlayer(this, 14.0);
            if (nearest != null && nearest.isAlive() && !nearest.isCreative() && !nearest.isSpectator()) {
                this.setTarget(nearest);
                target = nearest;
            }
        }
        this.setAggressive(target != null && target.isAlive());
        if (target != null && target.isAlive()) {
            MobCombatBrain.faceTarget(this, target, 42.0F);
        }
        enforceLowAltitudeCeiling(target);

        // Active Biome Signature cast (fluid 8t wing-flare release, zero ground warning clutter)
        if (signatureCastTicks > 0) {
            signatureCastTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.62));
            if (target != null && target.isAlive()) {
                this.getLookControl().setLookAt(target, 38.0F, 35.0F);
            }
            if (signatureCastTicks == 0 && this.level() instanceof ServerLevel sl) {
                releaseBiomeSignature(sl, target, argb);
            }
            return;
        }

        // Active Harmonic Nova telegraph -> detonation
        if (novaTelegraphTicks > 0) {
            novaTelegraphTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.55));
            if (target != null && target.isAlive()) {
                this.getLookControl().setLookAt(target, 30.0F, 30.0F);
                double sink = Math.max(-0.08, Math.min(0.0, (target.getY() + 0.75 - this.getY()) * 0.25));
                Vec3 vel = this.getDeltaMovement();
                this.setDeltaMovement(vel.x, Math.min(vel.y, sink), vel.z);
            }
            if (novaTelegraphTicks == 0) {
                detonateHarmonicNova(argb);
            }
            return;
        }

        // Active Resonance Bolt windup telegraph (16t) -> fire toward locked aim point
        if (boltTelegraphTicks > 0) {
            boltTelegraphTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.55));
            if (target != null && target.isAlive()) {
                this.getLookControl().setLookAt(target, 35.0F, 35.0F);
                double sink = Math.max(-0.08, Math.min(0.0, (target.getY() + 0.75 - this.getY()) * 0.25));
                Vec3 vel = this.getDeltaMovement();
                this.setDeltaMovement(vel.x, Math.min(vel.y, sink), vel.z);
                if (boltTelegraphTicks == 0) {
                    Vec3 aim = this.boltAimPos;
                    this.boltAimPos = null;
                    if (aim != null && this.distanceToSqr(target) < 169.0 && this.hasLineOfSight(target)) {
                        fireResonanceBolt(target, aim, argb);
                    }
                }
            } else if (boltTelegraphTicks == 0) {
                this.boltAimPos = null;
            }
            return;
        }

        if (target != null && target.isAlive() && this.distanceToSqr(target) < 256.0) {
            double distSq = this.distanceToSqr(target);
            double dist = Math.sqrt(distSq);
            this.getLookControl().setLookAt(target, 35.0F, 35.0F);

            // Agile chest-height orbiting & darting kiting (always melee-reachable, never sits still!)
            if (--strafeFlipTimer <= 0) {
                strafeDir = -strafeDir;
                strafeFlipTimer = 28 + this.random.nextInt(24);
            }
            double dx = this.getX() - target.getX();
            double dz = this.getZ() - target.getZ();
            double horiz = Math.max(0.05, Math.hypot(dx, dz));
            double radX = dx / horiz, radZ = dz / horiz;
            double desiredY = target.getY() + 0.85;
            double dy = desiredY - this.getY();
            double pushRadial = dist < 3.4 ? 0.16 : (dist > 7.2 ? -0.15 : 0.0);
            double tx = (radX * pushRadial - radZ * 0.11 * strafeDir);
            double tz = (radZ * pushRadial + radX * 0.11 * strafeDir);
            double ty = Math.max(-0.09, Math.min(0.08, dy * 0.16));
            this.setDeltaMovement(this.getDeltaMovement().lerp(new Vec3(tx, ty, tz), 0.30));

            // Biome-unique Signature Skill (2.5..12.5b, distinct per all 7 variants!)
            if (distSq >= 6.25 && distSq <= 156.25 && signatureCooldown <= 0
                    && globalSkillCooldown <= 0 && this.hasLineOfSight(target)) {
                signatureCooldown = 105 + this.random.nextInt(30);
                globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                signatureCastTicks = MobAttackTiming.WISP_SIGNATURE_CAST;
                signatureAimPos = target.position();
                Vec3 flat = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                signatureDir = flat.lengthSqr() > 1e-4 ? flat.normalize() : this.getLookAngle().multiply(1, 0, 1).normalize();
                triggerAnim("main", "signature");
                this.playSound(ElementalWispSignatureSkills.releaseSoundForVariant(getVariant()), 0.56F, 1.05F);
                if (getVariant() == VARIANT_FIRE) {
                    Vec3 side = new Vec3(-signatureDir.z * strafeDir, 0.08, signatureDir.x * strafeDir);
                    this.setDeltaMovement(side.scale(0.55));
                }
                return;
            }

            // Harmonic Nova when target gets close (< 3.4b)
            if (distSq < 11.56 && novaCooldown <= 0 && globalSkillCooldown <= 0 && this.hasLineOfSight(target)) {
                novaTelegraphTicks = MobAttackTiming.NOVA;
                novaOrigin = position();
                novaCooldown = 125 + this.random.nextInt(35);
                globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                triggerAnim("main", "nova");
                this.playSound(ModSounds.WISP_CAST.get(), 0.45F, 1.15F);
                if (this.level() instanceof ServerLevel sl) {
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                            this.getX(), this.getY() + 0.5, this.getZ(),
                            2.8, 0.0, getId(), argb);
                }
                return;
            }

            // Single Resonance Bolt (16t windup, dodgeable by sidestepping locked aim)
            if (globalSkillCooldown <= 0 && --castCooldown <= 0 && this.distanceToSqr(target) < 169.0 && this.hasLineOfSight(target)) {
                castCooldown = 95 + this.random.nextInt(30);
                globalSkillCooldown = GLOBAL_SKILL_COOLDOWN_TICKS;
                boltTelegraphTicks = MobAttackTiming.BOLT_RELEASE;
                boltAimPos = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ());
                triggerAnim("main", "cast");
                this.playSound(ModSounds.WISP_CAST.get(), 0.44F, 1.0F + this.random.nextFloat() * 0.12F);
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.END_ROD,
                            this.getX(), this.getEyeY(), this.getZ(), 3, 0.25, 0.2, 0.25, 0.02);
                }
            }
        } else if (castCooldown > 100) {
            castCooldown--;
        }
    }

    private void enforceLowAltitudeCeiling(@Nullable LivingEntity target) {
        int airBelow = 0;
        BlockPos pos = this.blockPosition();
        for (int dy = 1; dy <= 4; dy++) {
            if (this.level().getBlockState(pos.below(dy)).isAir()) {
                airBelow++;
            } else {
                break;
            }
        }
        boolean tooHigh = airBelow > 2 || (target != null && target.isAlive() && this.getY() > target.getY() + 1.4);
        if (tooHigh) {
            Vec3 vel = this.getDeltaMovement();
            this.setDeltaMovement(vel.x, Math.min(vel.y, -0.08), vel.z);
        }
    }

    @Override
    public void die(DamageSource cause) {
        if (!this.level().isClientSide() && novaTelegraphTicks > 0 && level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                    getX(), getY(), getZ(), 2.8, -1, getId(), colorForVariant(getVariant()));
            novaTelegraphTicks = 0;
        }
        boltTelegraphTicks = 0;
        boltAimPos = null;
        super.die(cause);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide() && windVeilTicks > 0
                && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow) {
            arrow.setDeltaMovement(arrow.getDeltaMovement().scale(-0.7).add(0.0, 0.25, 0.0));
            arrow.hurtMarked = true;
            this.playSound(ModSounds.ELEMENT_WIND_RELEASE.get(), 0.55F, 1.35F);
            return false;
        }
        float absorptionBefore = this.getAbsorptionAmount();
        boolean hit = super.hurt(source, amount);
        if (hit && !this.level().isClientSide()) {
            if (earthShockTicks > 0 && absorptionBefore > 0.0F && this.getAbsorptionAmount() <= 0.01F) {
                earthShockTicks = 0;
                earthStaggerTicks = 25;
                this.playSound(ModSounds.ELEMENT_EARTH_IMPACT.get(), 0.65F, 0.72F);
            }
            if (boltTelegraphTicks > 0) stopTriggeredAnimation("main", "cast");
            if (signatureCastTicks > 0) stopTriggeredAnimation("main", "signature");
            if (novaTelegraphTicks > 0 && level() instanceof ServerLevel sl) {
                stopTriggeredAnimation("main", "nova");
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                        getX(), getY(), getZ(), 2.8, -1, getId(), colorForVariant(getVariant()));
            }
            this.boltTelegraphTicks = 0;
            this.boltAimPos = null;
            this.signatureCastTicks = 0;
            this.novaTelegraphTicks = 0;
            Vec3 vel = this.getDeltaMovement();
            this.setDeltaMovement(vel.x, Math.min(vel.y, -0.08), vel.z);
        }
        return hit;
    }

    private void releaseBiomeSignature(ServerLevel sl, @Nullable LivingEntity target, int argb) {
        Vec3 aim = target != null && target.isAlive() ? target.position() : (signatureAimPos != null ? signatureAimPos : this.position());
        Vec3 dir = signatureDir != null ? signatureDir : this.getLookAngle().multiply(1, 0, 1).normalize();
        switch (getVariant()) {
            case VARIANT_FIRE -> ElementalWispSignatureSkills.executeFireRing(this, sl, aim, argb);
            case VARIANT_WATER -> {
                Vec3 start = new Vec3(this.getX(), this.getEyeY() - 0.1, this.getZ());
                Vec3 dest = aim.add(0.0, 0.85, 0.0);
                waterBubblePos = start;
                waterBubbleTarget = target;
                waterBubbleFlightTicks = MobAttackTiming.WISP_BUBBLE_FLIGHT;
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_WATER_BUBBLE,
                        start.x, start.y, start.z, dest.x, dest.y, dest.z, argb);
            }
            case VARIANT_ICE -> {
                iceLineOrigin = this.position();
                iceLineDir = dir;
                iceSpikesRemaining = 3;
                iceSpikeIndex = 0;
                iceSpikeTimer = 1;
            }
            case VARIANT_LIGHTNING -> {
                if (target != null && target.isAlive() && this.distanceToSqr(target) <= 225.0) {
                    ElementalWispSignatureSkills.executeLightningChain(this, sl, target, argb);
                }
            }
            case VARIANT_EARTH -> {
                this.setAbsorptionAmount(Math.max(this.getAbsorptionAmount(), 8.0F));
                this.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.ABSORPTION, MobAttackTiming.WISP_EARTH_SHIELD_TICKS, 1, false, true));
                earthShockTicks = MobAttackTiming.WISP_EARTH_SHOCK_DELAY;
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_EARTH_BULWARK,
                        this.getX(), this.getY() + 0.65, this.getZ(), 1.6, 0.0, 0.0, argb);
            }
            case VARIANT_NATURE -> {
                natureBloomOrigin = aim;
                natureBloomTicks = MobAttackTiming.WISP_SPORE_DURATION;
                this.playSound(ElementalWispSignatureSkills.impactSoundForVariant(VARIANT_NATURE), 0.62F, 1.08F);
                V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NATURE_BLOOM,
                        aim.x, aim.y + 0.2, aim.z, ElementalWispSignatureSkills.NATURE_BLOOM_RADIUS, 0.0, 0.0, argb);
                ElementalWispSignatureSkills.pulseNatureBloom(this, sl, aim, argb);
            }
            default -> {
                windVeilTicks = MobAttackTiming.WISP_WIND_VEIL_TICKS;
                ElementalWispSignatureSkills.executeWindUpdraft(this, sl, aim, argb);
            }
        }
    }

    private void tickActiveSignatureEffects(ServerLevel sl, int argb) {
        // Water Bubble Snare tracking flight
        if (waterBubbleFlightTicks > 0) {
            waterBubbleFlightTicks--;
            if (waterBubblePos != null && waterBubbleTarget != null && waterBubbleTarget.isAlive()) {
                Vec3 goal = waterBubbleTarget.position().add(0.0, 0.85, 0.0);
                waterBubblePos = waterBubblePos.lerp(goal, 1.0 / Math.max(1, waterBubbleFlightTicks + 1));
            }
            if (waterBubbleFlightTicks == 0) {
                if (waterBubblePos != null) {
                    ElementalWispSignatureSkills.resolveWaterBubble(this, sl, waterBubblePos, argb);
                }
                waterBubblePos = null;
                waterBubbleTarget = null;
            }
        }
        // Ice Glacial Spike Line (3 sequential spires)
        if (iceSpikesRemaining > 0 && --iceSpikeTimer <= 0) {
            iceSpikesRemaining--;
            if (iceLineOrigin != null && iceLineDir != null) {
                double dist = 2.3 * (iceSpikeIndex + 1);
                Vec3 spikePos = iceLineOrigin.add(iceLineDir.scale(dist));
                double yawRad = Math.atan2(iceLineDir.z, iceLineDir.x);
                ElementalWispSignatureSkills.eruptIceSpike(this, sl, spikePos, yawRad, argb);
                iceSpikeIndex++;
            }
            iceSpikeTimer = MobAttackTiming.WISP_ICE_SPIKE_STEP;
        }
        // Earth Bulwark delayed tremor release (cancelled if Absorption broken!)
        if (earthShockTicks > 0 && --earthShockTicks == 0) {
            ElementalWispSignatureSkills.executeEarthTremor(this, sl, argb);
        }
        // Nature Verdant Spore Bloom periodic heal/poison cloud
        if (natureBloomTicks > 0) {
            natureBloomTicks--;
            if (natureBloomOrigin != null && natureBloomTicks > 0 && natureBloomTicks % 20 == 0) {
                ElementalWispSignatureSkills.pulseNatureBloom(this, sl, natureBloomOrigin, argb);
            }
            if (natureBloomTicks == 0) {
                natureBloomOrigin = null;
            }
        }
    }

    private void applyBiomeDebuff(LivingEntity target) {
        if (target instanceof Player pl && (pl.isCreative() || pl.isSpectator())) return;
        switch (getVariant()) {
            case VARIANT_FIRE -> target.setSecondsOnFire(2);
            case VARIANT_ICE -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 35, 0));
            case VARIANT_LIGHTNING -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.WEAKNESS, 40, 0));
            case VARIANT_NATURE -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.POISON, 40, 0));
            case VARIANT_WIND -> {
                Vec3 push = target.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
                if (push.lengthSqr() > 1e-4) {
                    Vec3 n = push.normalize();
                    target.push(n.x * 0.18, 0.0, n.z * 0.18);
                    target.hurtMarked = true;
                }
            }
            case VARIANT_WATER -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 30, 0));
            default -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 30, 0));
        }
    }

    private void fireResonanceBolt(LivingEntity target, Vec3 aimPos, int argb) {
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_BOLT,
                    this.getX(), this.getEyeY() - 0.1, this.getZ(),
                    aimPos.x, aimPos.y, aimPos.z,
                    argb);
        }
        boltFlightTicks = MobAttackTiming.BOLT_FLIGHT;
        boltTarget = target;
        boltDestination = aimPos;
    }

    private void resolveResonanceBolt(LivingEntity target, Vec3 aimPos) {
        Vec3 targetCenter = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        if (targetCenter.distanceToSqr(aimPos) <= 4.84) {
            float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
            target.hurt(target.damageSources().indirectMagic(this, this), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(
                    target, elementForVariant(getVariant()), 1, 70, this, ABILITY_ID));
            if (this.random.nextFloat() < 0.45F) {
                applyBiomeDebuff(target);
            }
        }
    }

    private void detonateHarmonicNova(int argb) {
        double radius = 2.8;
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                    novaOrigin.x, novaOrigin.y + 0.5, novaOrigin.z,
                    radius, 1.0, getId(), argb);
        }
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.70F;
        for (LivingEntity nearby : this.level().getEntitiesOfClass(
                LivingEntity.class, this.getBoundingBox().move(novaOrigin.subtract(position())).inflate(radius))) {
            if (nearby == this || !nearby.isAlive()) continue;
            if (nearby instanceof Player pl && (pl.isSpectator() || pl.isCreative())) continue;
            if (!(nearby instanceof Player) && nearby != this.getTarget()) continue;
            if (novaOrigin.distanceToSqr(nearby.position()) > radius * radius || !this.hasLineOfSight(nearby)) continue;
            nearby.hurt(nearby.damageSources().indirectMagic(this, this), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(
                    nearby, elementForVariant(getVariant()), 1, 80, this, NOVA_ABILITY_ID));
            applyBiomeDebuff(nearby);
            Vec3 push = nearby.position().subtract(novaOrigin).multiply(1.0, 0.0, 1.0);
            if (push.lengthSqr() > 1e-4) {
                Vec3 n = push.normalize();
                nearby.push(n.x * 0.22, 0.08, n.z * 0.22);
                nearby.hurtMarked = true;
            }
        }
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        // Elemental Wisps spawn everywhere and intentionally drop XP only (zero items).
    }

    @Override
    public boolean causeFallDamage(float fallDist, float mult, DamageSource src) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.WISP_AMBIENT.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WispVariant", getVariant());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("WispVariant")) {
            setVariant(tag.getInt("WispVariant"));
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        AnimationController<ElementalWispEntity> controller = new AnimationController<>(this, "main", 4, state -> {
            state.getController().transitionLength(4);
            return state.setAndContinue(MobAttackTiming.isHorizontallyMoving(this, state.isMoving()) ? FLY : IDLE);
        }) {
            @Override
            public boolean tryTriggerAnimation(String key) {
                transitionLength(1);
                return super.tryTriggerAnimation(key);
            }
        };
        controllers.add(controller
                .triggerableAnim("cast", CAST)
                .triggerableAnim("nova", NOVA)
                .triggerableAnim("signature", SIGNATURE));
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
