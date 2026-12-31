package com.ember.duality.entity.mob;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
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
    private static final RawAnimation CAST = RawAnimation.begin().thenPlay("cast");
    private static final RawAnimation NOVA = RawAnimation.begin().thenPlay("nova");
    private static final ResourceLocation ABILITY_ID = new ResourceLocation("duality", "elemental_wisp_bolt");
    private static final ResourceLocation NOVA_ABILITY_ID = new ResourceLocation("duality", "elemental_wisp_nova");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int castCooldown = 12;
    private int boltTelegraphTicks = 0;
    private int secondBoltDelay = 0;
    private int novaCooldown = 24;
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
                .add(Attributes.MAX_HEALTH, 26.0)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FLYING_SPEED, 0.42)
                .add(Attributes.FOLLOW_RANGE, 20.0);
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
        if (this.level().isClientSide()) return;

        if (novaCooldown > 0) {
            novaCooldown--;
        }

        LivingEntity target = this.getTarget();
        if (target == null && this.level() instanceof ServerLevel sl) {
            Player nearest = sl.getNearestPlayer(this, 20.0);
            if (nearest != null && nearest.isAlive() && !nearest.isCreative() && !nearest.isSpectator()) {
                this.setTarget(nearest);
                target = nearest;
            }
        }
        int argb = colorForVariant(getVariant());

        // Active Harmonic Nova telegraph -> detonation
        if (novaTelegraphTicks > 0) {
            novaTelegraphTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.7));
            if (target != null && target.isAlive()) {
                this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            }
            if (novaTelegraphTicks == 0) {
                detonateHarmonicNova(argb);
            }
            return;
        }

        // Active Resonance Bolt windup telegraph (6t) -> fire
        if (boltTelegraphTicks > 0) {
            boltTelegraphTicks--;
            this.setDeltaMovement(this.getDeltaMovement().scale(0.78));
            if (target != null && target.isAlive()) {
                this.getLookControl().setLookAt(target, 35.0F, 35.0F);
                if (boltTelegraphTicks == 0 && this.distanceToSqr(target) < 289.0 && this.hasLineOfSight(target)) {
                    fireResonanceBolt(target, argb, 1.0F);
                    if (this.distanceToSqr(target) < 225.0 || this.random.nextFloat() < 0.70F) {
                        secondBoltDelay = 6;
                    }
                }
            }
            return;
        }

        // Staggered 2nd Resonance Orb follow-up
        if (secondBoltDelay > 0) {
            secondBoltDelay--;
            if (secondBoltDelay == 0 && target != null && target.isAlive()
                    && this.distanceToSqr(target) < 289.0 && this.hasLineOfSight(target)) {
                fireResonanceBolt(target, argb, 0.65F);
            }
        }

        if (target != null && target.isAlive() && this.distanceToSqr(target) < 400.0) {
            double distSq = this.distanceToSqr(target);
            double dist = Math.sqrt(distSq);
            this.getLookControl().setLookAt(target, 35.0F, 35.0F);

            // Agile combat orbit/kite hovering 1.6..2.8b above target at 6.5..10.5b range
            if (--strafeFlipTimer <= 0) {
                strafeDir = -strafeDir;
                strafeFlipTimer = 36 + this.random.nextInt(32);
            }
            double dx = this.getX() - target.getX();
            double dz = this.getZ() - target.getZ();
            double horiz = Math.max(0.05, Math.hypot(dx, dz));
            double radX = dx / horiz, radZ = dz / horiz;
            double desiredY = target.getY() + 2.1;
            double dy = desiredY - this.getY();
            double pushRadial = dist < 5.5 ? 0.14 : (dist > 11.5 ? -0.18 : 0.0);
            double tx = (radX * pushRadial - radZ * 0.11 * strafeDir);
            double tz = (radZ * pushRadial + radX * 0.11 * strafeDir);
            double ty = Math.max(-0.10, Math.min(0.10, dy * 0.12));
            this.setDeltaMovement(this.getDeltaMovement().lerp(new Vec3(tx, ty, tz), 0.25));

            // Harmonic Nova when target gets close (< 4.0b) — self-buffs Speed I
            if (distSq < 16.0 && novaCooldown <= 0 && secondBoltDelay == 0 && this.hasLineOfSight(target)) {
                novaTelegraphTicks = 14;
                novaCooldown = 85 + this.random.nextInt(20);
                triggerAnim("main", "nova");
                this.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 60, 0));
                this.playSound(ModSounds.WISP_CAST.get(), 0.48F, 1.15F);
                if (this.level() instanceof ServerLevel sl) {
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                            this.getX(), this.getY() + 0.5, this.getZ(),
                            3.8, 0.0, 0.0, argb);
                }
                return;
            }

            // Resonance Orb Volley (telegraphed 8t -> 1..2 colored elemental arcs, 1 sound per volley!)
            if (secondBoltDelay == 0 && --castCooldown <= 0 && this.hasLineOfSight(target)) {
                castCooldown = 42 + this.random.nextInt(15);
                boltTelegraphTicks = 8;
                triggerAnim("main", "cast");
                this.playSound(ModSounds.WISP_CAST.get(), 0.46F, 1.0F + this.random.nextFloat() * 0.14F);
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.END_ROD,
                            this.getX(), this.getEyeY(), this.getZ(), 3, 0.25, 0.2, 0.25, 0.02);
                }
            }
        } else if (castCooldown > 12) {
            castCooldown--;
        }
    }

    private void applyBiomeDebuff(LivingEntity target) {
        if (target instanceof Player pl && (pl.isCreative() || pl.isSpectator())) return;
        switch (getVariant()) {
            case VARIANT_FIRE -> target.setSecondsOnFire(3);
            case VARIANT_ICE -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            case VARIANT_LIGHTNING -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.WEAKNESS, 60, 0));
            case VARIANT_NATURE -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.POISON, 60, 0));
            case VARIANT_WIND -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.LEVITATION, 24, 0));
            case VARIANT_WATER -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 50, 0));
            default -> target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.BLINDNESS, 30, 0));
        }
    }

    private void fireResonanceBolt(LivingEntity target, int argb, float damageMult) {
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * damageMult;
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(this, this), dmg);
        ElementAPI.apply(ElementApplication.fromAbility(
                target, elementForVariant(getVariant()), 1, 70, this, ABILITY_ID));
        applyBiomeDebuff(target);
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_BOLT,
                    this.getX(), this.getEyeY() - 0.1, this.getZ(),
                    target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                    argb);
        }
    }

    private void detonateHarmonicNova(int argb) {
        double radius = 3.8;
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                    this.getX(), this.getY() + 0.5, this.getZ(),
                    radius, 1.0, 0.0, argb);
        }
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.85F;
        for (LivingEntity nearby : this.level().getEntitiesOfClass(
                LivingEntity.class, this.getBoundingBox().inflate(radius))) {
            if (nearby == this || !nearby.isAlive()) continue;
            if (nearby instanceof Player pl && (pl.isSpectator() || pl.isCreative())) continue;
            if (!(nearby instanceof Player) && nearby != this.getTarget()) continue;
            if (this.distanceToSqr(nearby) > radius * radius || !this.hasLineOfSight(nearby)) continue;
            DualityDamageTypes.through(nearby, nearby.damageSources().indirectMagic(this, this), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(
                    nearby, elementForVariant(getVariant()), 1, 80, this, NOVA_ABILITY_ID));
            applyBiomeDebuff(nearby);
            Vec3 push = nearby.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
            if (push.lengthSqr() > 1e-4) {
                Vec3 n = push.normalize();
                nearby.push(n.x * 0.50, 0.20, n.z * 0.50);
                nearby.hurtMarked = true;
            }
        }
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (!recentlyHit) return;
        float bonus = looting * 0.015F;
        if (this.random.nextFloat() < 0.06F + bonus) {
            Item charm = ModItems.getCharmVariant(elementForVariant(getVariant()), ElementCharmTier.BASIC);
            if (charm != null) {
                this.spawnAtLocation(new ItemStack(charm));
            }
        }
        if (this.random.nextFloat() < 0.45F + looting * 0.1F) {
            this.spawnAtLocation(new ItemStack(
                    getVariant() % 2 == 0 ? ModItems.LIGHT_PIECE.get() : ModItems.DARK_PIECE.get()));
        }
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
        controllers.add(new AnimationController<>(this, "main", 4, state -> state.setAndContinue(IDLE))
                .triggerableAnim("cast", CAST)
                .triggerableAnim("nova", NOVA));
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
