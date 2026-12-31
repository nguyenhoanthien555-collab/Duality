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
    private int castCooldown = 40;
    private int secondBoltDelay = 0;
    private int novaCooldown = 60;
    private int novaTelegraphTicks = 0;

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
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                p -> this.level().isNight() || this.getVariant() == VARIANT_FIRE));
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

        // Staggered 2nd Resonance Orb follow-up
        if (secondBoltDelay > 0) {
            secondBoltDelay--;
            if (secondBoltDelay == 0 && target != null && target.isAlive()
                    && this.distanceToSqr(target) < 256.0 && this.hasLineOfSight(target)) {
                fireResonanceBolt(target, argb, 0.65F);
            }
        }

        if (target != null && target.isAlive() && this.distanceToSqr(target) < 256.0) {
            double distSq = this.distanceToSqr(target);
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);

            // Harmonic Nova when target gets close (< 3.5b)
            if (distSq < 12.25 && novaCooldown <= 0 && this.hasLineOfSight(target)) {
                novaTelegraphTicks = 12;
                novaCooldown = 110 + this.random.nextInt(30);
                triggerAnim("main", "nova");
                this.playSound(ModSounds.WISP_CAST.get(), 0.85F, 1.45F);
                if (this.level() instanceof ServerLevel sl) {
                    V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                            this.getX(), this.getY() + 0.5, this.getZ(),
                            3.8, 0.0, 0.0, argb);
                }
                return;
            }

            // Resonance Orb Volley (1 -> 2 colored elemental arcs)
            if (--castCooldown <= 0 && this.hasLineOfSight(target)) {
                castCooldown = 55 + this.random.nextInt(25);
                triggerAnim("main", "cast");
                fireResonanceBolt(target, argb, 1.0F);
                if (distSq < 196.0 || this.random.nextFloat() < 0.65F) {
                    secondBoltDelay = 8;
                }
            }
        } else if (castCooldown > 20) {
            castCooldown--;
        }
    }

    private void fireResonanceBolt(LivingEntity target, int argb, float damageMult) {
        this.playSound(ModSounds.WISP_CAST.get(), 0.7F, 1.0F + this.random.nextFloat() * 0.2F);
        float dmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * damageMult;
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(this, this), dmg);
        ElementAPI.apply(ElementApplication.fromAbility(
                target, elementForVariant(getVariant()), 1, 70, this, ABILITY_ID));
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_BOLT,
                    this.getX(), this.getEyeY() - 0.1, this.getZ(),
                    target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                    argb);
            sl.sendParticles(ParticleTypes.END_ROD,
                    target.getX(), target.getEyeY(), target.getZ(), 4, 0.2, 0.2, 0.2, 0.04);
        }
    }

    private void detonateHarmonicNova(int argb) {
        double radius = 3.8;
        this.playSound(ModSounds.WISP_CAST.get(), 0.95F, 0.85F);
        if (this.level() instanceof ServerLevel sl) {
            V4MobVfxPacket.send(sl, V4MobVfxPacket.KIND_WISP_NOVA,
                    this.getX(), this.getY() + 0.5, this.getZ(),
                    radius, 1.0, 0.0, argb);
            sl.sendParticles(ParticleTypes.END_ROD,
                    this.getX(), this.getY() + 0.5, this.getZ(), 8, 0.6, 0.3, 0.6, 0.08);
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
            Vec3 push = nearby.position().subtract(this.position()).multiply(1.0, 0.0, 1.0);
            if (push.lengthSqr() > 1e-4) {
                Vec3 n = push.normalize();
                nearby.push(n.x * 0.55, 0.22, n.z * 0.55);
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
}
