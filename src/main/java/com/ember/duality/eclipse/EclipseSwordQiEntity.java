package com.ember.duality.eclipse;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.item.EclipseBladeEvents;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.item.WeaponTargeting;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.state.DualityState;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Real traveling horizontal Sword-Qi slash projectile fired by the v3.1.0 Eclipse Blade.
 *
 * <ul>
 *   <li><b>Tier 1:</b> slim, stops on solid blocks, linear damage falloff {@code 1.00 -> 0.45}.</li>
 *   <li><b>Tier 2:</b> wide crescent, stops on solid blocks, linear damage falloff {@code 1.00 -> 0.55},
 *       triggers Tier 2 Trảm Thanh Ba vs Warden Dragon Sonic Roar.</li>
 *   <li><b>Tier 3:</b> monumental 8.8-block razor crescent, <b>pierces solid blocks</b> (leaving wall-cleave
 *       sparks and fiery ground trenches), <b>zero distance falloff</b> across the full 40-block flight,
 *       and completely bisects Warden Dragon Sonic Roar.</li>
 * </ul>
 *
 * <p>Uses swept horizontal ribbon collision so high-speed slashes never tunnel through targets, and
 * tracks {@code hitEntityIds} so every entity along the flight path is struck exactly once at the
 * exact moment the blade passes through it.
 */
public class EclipseSwordQiEntity extends Entity {

    private static final EntityDataAccessor<Integer> DATA_TIER =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STAGE =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_BRANCH =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_ECHO =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_MAX_RANGE =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_HALF_WIDTH =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_HALF_HEIGHT =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DIR_YAW =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DIR_PITCH =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ROLL_DEG =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TRAVELED_DIST =
            SynchedEntityData.defineId(EclipseSwordQiEntity.class, EntityDataSerializers.FLOAT);

    // Server-only flight & combat state
    @Nullable
    private UUID ownerUuid;
    private float baseDamage;
    private float armorPierce;
    private float traveledDist;
    private int maxLifeTicks = 24;
    private int lastWallSlashTick = -10;
    private int solarHitsCount;
    private float lunarHealAccumulated;
    private final Set<Integer> hitEntityIds = new HashSet<>();

    public EclipseSwordQiEntity(EntityType<? extends EclipseSwordQiEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static EclipseSwordQiEntity spawn(ServerLevel level, ServerPlayer owner,
                                             Vec3 origin, float yawDeg, float pitchDeg,
                                             int tier, int stage, int branch, boolean isEcho,
                                             float baseDamage, float armorPierce, float rollDeg) {
        EclipseSwordQiEntity qi = new EclipseSwordQiEntity(ModEntities.ECLIPSE_SWORD_QI.get(), level);
        int clampedTier = Math.max(EclipseMartialState.TIER_1, Math.min(EclipseMartialState.TIER_3, tier));
        float maxRange = EclipseMartialState.swordQiMaxRange(clampedTier);
        float halfWidth = EclipseMartialState.swordQiHalfWidth(clampedTier)
                * (isEcho ? EclipseMartialState.STAGE3_ECHO_WIDTH_SCALE : 1.0f);
        float halfHeight = EclipseMartialState.swordQiHalfHeight(clampedTier)
                * (isEcho ? 0.85f : 1.0f);
        double speed = EclipseMartialState.swordQiSpeed(clampedTier);

        Vec3 dir = directionFromYawPitch(yawDeg, pitchDeg);
        qi.setPos(origin.x, origin.y, origin.z);
        qi.setDeltaMovement(dir.scale(speed));
        qi.setYRot(yawDeg);
        qi.setXRot(pitchDeg);

        qi.entityData.set(DATA_TIER, clampedTier);
        qi.entityData.set(DATA_STAGE, Math.max(1, Math.min(3, stage)));
        qi.entityData.set(DATA_BRANCH, branch);
        qi.entityData.set(DATA_IS_ECHO, isEcho);
        qi.entityData.set(DATA_MAX_RANGE, maxRange);
        qi.entityData.set(DATA_HALF_WIDTH, halfWidth);
        qi.entityData.set(DATA_HALF_HEIGHT, halfHeight);
        qi.entityData.set(DATA_DIR_YAW, yawDeg);
        qi.entityData.set(DATA_DIR_PITCH, pitchDeg);
        qi.entityData.set(DATA_ROLL_DEG, rollDeg);
        qi.entityData.set(DATA_TRAVELED_DIST, 0.0f);

        qi.ownerUuid = owner.getUUID();
        qi.baseDamage = baseDamage;
        qi.armorPierce = armorPierce;
        qi.maxLifeTicks = Math.max(8, (int) Math.ceil(maxRange / speed) + 4);

        level.addFreshEntity(qi);
        return qi;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_TIER, 1);
        this.entityData.define(DATA_STAGE, 1);
        this.entityData.define(DATA_BRANCH, 0);
        this.entityData.define(DATA_IS_ECHO, false);
        this.entityData.define(DATA_MAX_RANGE, EclipseMartialState.TIER1_MAX_RANGE);
        this.entityData.define(DATA_HALF_WIDTH, EclipseMartialState.TIER1_HALF_WIDTH);
        this.entityData.define(DATA_HALF_HEIGHT, EclipseMartialState.TIER1_HALF_HEIGHT);
        this.entityData.define(DATA_DIR_YAW, 0.0f);
        this.entityData.define(DATA_DIR_PITCH, 0.0f);
        this.entityData.define(DATA_ROLL_DEG, 0.0f);
        this.entityData.define(DATA_TRAVELED_DIST, 0.0f);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void tick() {
        super.tick();

        Vec3 prevPos = this.position();
        Vec3 step = this.getDeltaMovement();
        this.xo = prevPos.x;
        this.yo = prevPos.y;
        this.zo = prevPos.z;

        if (this.level().isClientSide) {
            Vec3 next = prevPos.add(step);
            this.setPos(next.x, next.y, next.z);
            if (getTier() >= EclipseMartialState.TIER_3 && this.tickCount % 2 == 0) {
                emitClientGroundDust(next);
            }
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        int tier = getTier();
        float maxRange = getMaxRange();
        float halfWidth = getHalfWidth();
        float halfHeight = getHalfHeight();
        boolean pierceBlocks = EclipseMartialState.swordQiPiercesBlocks(tier);

        double stepLen = step.length();
        Vec3 dir = stepLen > 1.0e-5
                ? step.scale(1.0 / stepLen)
                : directionFromYawPitch(getDirYaw(), getDirPitch());
        Vec3 right = horizontalRight(dir);
        Vec3 nextPos = prevPos.add(step);

        boolean stoppedByBlock = false;
        Vec3 sweepEnd = nextPos;
        Vec3 blockHitPos = null;

        if (!pierceBlocks) {
            // Tier 1 & Tier 2: clip center + narrower left/right wing rays against solid colliders.
            BlockHitResult hit = findWingBlockHit(serverLevel, prevPos, nextPos, right, halfWidth * 0.45);
            if (hit != null) {
                stoppedByBlock = true;
                blockHitPos = hit.getLocation();
                // Project onto forward axis so lateral wing hits never over-extend segLen past a wall.
                double fwdDist = Math.max(0.0, blockHitPos.subtract(prevPos).dot(dir));
                sweepEnd = prevPos.add(dir.scale(Math.min(stepLen, fwdDist)));
            }
        } else {
            // Tier 3: pierces every solid block, leaving crisp cleave sparks & fiery ground trench trail.
            emitTier3WallAndGroundFx(serverLevel, nextPos, right, halfWidth);
        }

        if (tier >= EclipseMartialState.TIER_2) {
            emitFlightWakeParticles(serverLevel, nextPos, dir, right, tier, halfWidth);
        }

        double segLen = prevPos.distanceTo(sweepEnd);
        if (segLen > 1.0e-4 || this.tickCount == 1) {
            sweepHitEntities(serverLevel, prevPos, sweepEnd, dir, right, segLen,
                    tier, maxRange, halfWidth, halfHeight);
        }

        if (stoppedByBlock && blockHitPos != null) {
            onBlockImpact(serverLevel, blockHitPos, tier);
            this.discard();
            return;
        }

        this.setPos(nextPos.x, nextPos.y, nextPos.z);
        this.traveledDist += (float) stepLen;
        this.entityData.set(DATA_TRAVELED_DIST, this.traveledDist);

        if (this.traveledDist >= maxRange || this.tickCount >= this.maxLifeTicks) {
            this.discard();
        }
    }

    @Nullable
    private BlockHitResult findWingBlockHit(ServerLevel level, Vec3 prevPos, Vec3 nextPos,
                                            Vec3 right, double wingOffset) {
        double[] offsets = {0.0, -wingOffset, wingOffset};
        BlockHitResult closest = null;
        double closestDistSqr = Double.MAX_VALUE;
        for (double off : offsets) {
            Vec3 a = prevPos.add(right.scale(off));
            Vec3 b = nextPos.add(right.scale(off));
            BlockHitResult hit = level.clip(new ClipContext(
                    a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hit.getType() == HitResult.Type.BLOCK) {
                double d = a.distanceToSqr(hit.getLocation());
                if (d < closestDistSqr) {
                    closestDistSqr = d;
                    closest = hit;
                }
            }
        }
        return closest;
    }

    private void onBlockImpact(ServerLevel level, Vec3 hitPos, int tier) {
        int count = tier >= EclipseMartialState.TIER_2 ? 10 : 6;
        level.sendParticles(ParticleTypes.CRIT, hitPos.x, hitPos.y, hitPos.z,
                count, 0.25, 0.15, 0.25, 0.16);
        level.sendParticles(getBranch() == 2 ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.END_ROD,
                hitPos.x, hitPos.y, hitPos.z,
                tier >= 2 ? 6 : 3, 0.22, 0.12, 0.22, 0.06);
        level.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                SoundEvents.STONE_HIT, SoundSource.PLAYERS, tier >= 2 ? 0.85f : 0.65f, 1.35f);
    }

    private void emitFlightWakeParticles(ServerLevel level, Vec3 pos, Vec3 dir, Vec3 right,
                                         int tier, float halfWidth) {
        int count = tier >= EclipseMartialState.TIER_3 ? 5 : 3;
        int branch = getBranch();
        for (int i = 0; i < count; i++) {
            float u = count == 1 ? 0.0f : (i / (float) (count - 1)) * 2.0f - 1.0f;
            float archBack = -(u * u) * (tier >= 3 ? 3.5f : 2.0f);
            float verticalJitter = (this.random.nextFloat() - 0.5f) * (tier >= 3 ? 0.28f : 0.18f);
            Vec3 p = pos.add(right.scale(u * halfWidth * 0.90))
                    .add(dir.scale(archBack))
                    .add(0.0, verticalJitter, 0.0);
            if (tier >= EclipseMartialState.TIER_3 && (i + this.tickCount) % 3 == 0) {
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            } else {
                var mainType = (branch == 2) ? ParticleTypes.SOUL_FIRE_FLAME
                        : (branch == 1 ? ParticleTypes.FLAME : ParticleTypes.END_ROD);
                level.sendParticles(mainType, p.x, p.y, p.z, 1, 0.14, 0.12, 0.14, 0.03);
            }
            if (tier >= EclipseMartialState.TIER_3 && (i & 1) == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.22, 0.18, 0.22, 0.08);
            }
        }
    }

    private void emitTier3WallAndGroundFx(ServerLevel level, Vec3 pos, Vec3 right, float halfWidth) {
        if (this.tickCount - this.lastWallSlashTick >= 2) {
            BlockPos centerPos = BlockPos.containing(pos);
            BlockState centerState = level.getBlockState(centerPos);
            if (!centerState.isAir() && !centerState.getCollisionShape(level, centerPos).isEmpty()) {
                this.lastWallSlashTick = this.tickCount;
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y, pos.z,
                        8, Math.min(2.2, halfWidth * 0.45), 0.28, Math.min(2.2, halfWidth * 0.45), 0.16);
                level.sendParticles(getBranch() == 2 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.END_ROD,
                        pos.x, pos.y, pos.z,
                        6, Math.min(1.8, halfWidth * 0.40), 0.18, Math.min(1.8, halfWidth * 0.40), 0.05);
                level.playSound(null, pos.x, pos.y, pos.z,
                        SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.70f, 1.35f);
            }
        }
        // Fiery ground-trench trail when flying within 2.4 blocks of solid terrain
        BlockPos feet = BlockPos.containing(pos.x, pos.y - 2.4, pos.z);
        BlockPos mid = BlockPos.containing(pos.x, pos.y - 1.2, pos.z);
        if (!level.getBlockState(feet).isAir() || !level.getBlockState(mid).isAir()) {
            for (int k = 0; k < 3; k++) {
                double lat = (this.random.nextDouble() - 0.5) * halfWidth * 1.4;
                Vec3 gx = pos.add(right.scale(lat));
                level.sendParticles(getBranch() == 2 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
                        gx.x, Math.floor(pos.y) + 0.08, gx.z,
                        2, 0.40, 0.08, 0.40, 0.04);
            }
        }
    }

    private void emitClientGroundDust(Vec3 pos) {
        BlockPos below = BlockPos.containing(pos.x, pos.y - 2.4, pos.z);
        if (!this.level().getBlockState(below).isAir()) {
            for (int k = 0; k < 2; k++) {
                this.level().addParticle(ParticleTypes.SMOKE,
                        pos.x + (this.random.nextDouble() - 0.5) * getHalfWidth() * 1.1,
                        Math.floor(pos.y) + 0.14,
                        pos.z + (this.random.nextDouble() - 0.5) * getHalfWidth() * 1.1,
                        0.0, 0.06, 0.0);
            }
        }
    }

    private void sweepHitEntities(ServerLevel level, Vec3 start, Vec3 end,
                                  Vec3 dir, Vec3 right, double segLen,
                                  int tier, float maxRange, float halfWidth, float halfHeight) {
        ServerPlayer owner = resolveOwner(level);
        if (owner == null) return;

        // Current visual width narrows slightly on Tier 1/2 to match fading energy; Tier 3 stays full!
        float progress = maxRange > 0.0f ? Mth.clamp(this.traveledDist / maxRange, 0.0f, 1.0f) : 0.0f;
        double currentHalfWidth = tier >= EclipseMartialState.TIER_3
                ? halfWidth
                : halfWidth * Mth.lerp(progress, 1.0f, tier == 2 ? 0.72f : 0.60f);

        AABB searchBox = new AABB(start, end).inflate(currentHalfWidth + 0.8, halfHeight + 0.8, currentHalfWidth + 0.8);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, searchBox,
                e -> !this.hitEntityIds.contains(e.getId()) && WeaponTargeting.isHostile(owner, e));
        if (candidates.isEmpty()) return;

        long now = level.getGameTime();
        EclipseMartialState state = EclipseMartialData.read(owner);
        int stage = getStage();
        int branch = getBranch();
        boolean isEcho = isEcho();
        boolean holyAspect = (branch == 1) || (stage >= 3);
        boolean unholyAspect = (branch == 2) || (stage >= 3);
        boolean hasRelic = EclipseBladeItem.hasRelic(owner);

        for (LivingEntity target : candidates) {
            Vec3 center = target.getBoundingBox().getCenter();
            Vec3 rel = center.subtract(start);
            double proj = rel.dot(dir);
            if (proj < -0.4 || proj > segLen + 0.6) continue;

            Vec3 closestOnSeg = start.add(dir.scale(Mth.clamp(proj, 0.0, segLen)));
            Vec3 offset = center.subtract(closestOnSeg);
            double lateral = Math.abs(offset.dot(right));
            double vertical = Math.abs(offset.y);
            if (lateral > currentHalfWidth + target.getBbWidth() * 0.55) continue;
            if (vertical > halfHeight + target.getBbHeight() * 0.55) continue;

            this.hitEntityIds.add(target.getId());

            double distAtHit = this.traveledDist + Math.max(0.0, proj);
            float falloff = EclipseMartialState.computeSwordQiFalloff(tier, distAtHit, maxRange);
            float dmg = this.baseDamage * falloff;

            // Lunar / Stage III Execute (<40% HP -> +35% dmg + 3s Slowness II)
            if (unholyAspect && target.getMaxHealth() > 0.0f
                    && (target.getHealth() / target.getMaxHealth()) < EclipseMartialState.LUNAR_EXECUTE_HP_THRESHOLD) {
                dmg *= EclipseMartialState.LUNAR_EXECUTE_DMG_MULT;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                        EclipseMartialState.LUNAR_EXECUTE_SLOW_TICKS, 1, false, true));
            }

            // Sát Long (+20% vs Warden Dragon & Warden)
            if (state.isDragonSlayerActive(now)
                    && (target instanceof WardenDragonEntity || target instanceof Warden)) {
                dmg *= EclipseMartialState.DRAGON_SLAYER_DMG_MULT;
            }

            // Stage III Crit (+15% chance for 1.5x)
            if (stage >= 3 && owner.getRandom().nextFloat() < EclipseMartialState.ABSOLUTE_CRIT_CHANCE) {
                dmg *= EclipseMartialState.ABSOLUTE_CRIT_MULT;
                level.sendParticles(ParticleTypes.CRIT,
                        center.x, center.y, center.z, 6, 0.25, 0.25, 0.25, 0.14);
            }

            // Optional Relic Resonance: Corrupted Edge
            if (hasRelic) {
                var data = owner.getCapability(DualityCapability.PLAYER_DUALITY_DATA).orElse(null);
                if (data != null && data.getActiveState() != null) {
                    float scale = Mth.clamp(data.getSoulCorruption() / 100.0f, 0.0f, 1.0f);
                    if (data.getActiveState() == DualityState.UNHOLY) {
                        dmg *= (1.0f + EclipseBladeEvents.UNHOLY_MAX_BONUS * scale);
                    } else {
                        dmg *= (1.0f - EclipseBladeEvents.HOLY_MAX_PENALTY * scale);
                    }
                }
            }

            float dealt = EclipseBladeItem.dealSplitSkillDamage(owner, target, dmg, this.armorPierce);

            // Real-time slice impact spark & crisp hit sound right as the slash passes through
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 1, 0, 0, 0, 0);
            level.sendParticles(branch == 2 ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.END_ROD,
                    center.x, center.y, center.z, tier >= 3 ? 6 : 3, 0.28, 0.18, 0.28, 0.08);
            level.playSound(null, center.x, center.y, center.z,
                    ModSounds.ECLIPSE_WAVE.get(), SoundSource.PLAYERS,
                    tier >= 3 ? 0.65f : 0.45f, isEcho ? 1.38f : (tier >= 3 ? 0.85f : 1.15f));

            // Solar Scorch & Tier 3 Solar Self-Heal + Cleanse
            if (holyAspect && target.isAlive()) {
                EclipseMartialData.applySolarScorch(target, owner, now);
            }
            if (holyAspect && tier >= EclipseMartialState.TIER_3 && !isEcho && dealt > 0.0f) {
                this.solarHitsCount++;
                if (this.solarHitsCount == 1) {
                    EclipseBladeItem.cleanseOneNegativeDebuff(owner);
                    owner.heal(EclipseMartialState.SOLAR_HEAL_BASE);
                } else if (EclipseMartialState.computeSolarTier3Heal(this.solarHitsCount)
                        > EclipseMartialState.computeSolarTier3Heal(this.solarHitsCount - 1)) {
                    owner.heal(EclipseMartialState.SOLAR_HEAL_PER_EXTRA_HIT);
                }
            }

            // Lunar / Stage III Lifesteal (15% of Sword-Qi dmg, capped 8 HP per wave)
            if (unholyAspect && dealt > 0.0f && this.lunarHealAccumulated < EclipseMartialState.LUNAR_QI_LIFESTEAL_CAP) {
                float rawHeal = dealt * EclipseMartialState.LUNAR_QI_LIFESTEAL;
                float grant = Math.min(rawHeal, EclipseMartialState.LUNAR_QI_LIFESTEAL_CAP - this.lunarHealAccumulated);
                if (grant > 0.0f) {
                    owner.heal(grant);
                    this.lunarHealAccumulated += grant;
                }
            }

            // Warden Dragon Poise + Trảm Thanh Ba (Sonic Cleave on Tier 2 & 3!)
            if (target instanceof WardenDragonEntity dragon) {
                float poise = isEcho ? EclipseMartialState.POISE_ECHO : EclipseMartialState.swordQiPoise(tier);
                if (tier >= EclipseMartialState.TIER_2 && !isEcho && dragon.isSonicRoarImpactWindow()) {
                    float counter = tier >= EclipseMartialState.TIER_3
                            ? this.baseDamage * EclipseMartialState.SONIC_CLEAVE_TIER3_COUNTER_MULT
                            : this.baseDamage * 0.50f;
                    EclipseBladeItem.runInMartialSkill(() -> dragon.onSonicRoarCleaved(owner, tier, counter));
                    level.playSound(null, center.x, center.y, center.z,
                            ModSounds.ECLIPSE_PARRY.get(), SoundSource.PLAYERS, 1.0f, tier >= 3 ? 1.12f : 0.96f);
                    EclipseMartialVfxPacket.broadcast(level, center.x, center.y, center.z,
                            new EclipseMartialVfxPacket(
                                    EclipseMartialVfxPacket.KIND_SONIC_BISECT,
                                    owner.getX(), owner.getY() + 1.2, owner.getZ(),
                                    center.x, center.y, center.z,
                                    owner.getYRot(), owner.getXRot(),
                                    EclipseVisualState.BALANCED, tier, tier >= 3 ? 1.45f : 1.05f));
                } else {
                    dragon.applySonicPoiseDamage(poise, owner);
                }
            }

            // Slight horizontal pushback on regular mobs
            if (!(target instanceof WardenDragonEntity)) {
                double push = tier >= 3 ? 0.55 : (tier == 2 ? 0.35 : 0.18);
                target.push(dir.x * push, tier >= 3 ? 0.16 : 0.08, dir.z * push);
                target.hurtMarked = true;
            }
        }
    }

    @Nullable
    private ServerPlayer resolveOwner(ServerLevel level) {
        if (this.ownerUuid == null) return null;
        return level.getPlayerByUUID(this.ownerUuid) instanceof ServerPlayer sp ? sp : null;
    }

    public static Vec3 directionFromYawPitch(float yawDeg, float pitchDeg) {
        float yawRad = -yawDeg * Mth.DEG_TO_RAD - Mth.PI;
        float pitchRad = -pitchDeg * Mth.DEG_TO_RAD;
        float cosP = -Mth.cos(pitchRad);
        return new Vec3(
                Mth.sin(yawRad) * cosP,
                Mth.sin(pitchRad),
                Mth.cos(yawRad) * cosP).normalize();
    }

    private static Vec3 horizontalRight(Vec3 dir) {
        Vec3 r = new Vec3(-dir.z, 0.0, dir.x);
        return r.lengthSqr() > 1.0e-5 ? r.normalize() : new Vec3(1.0, 0.0, 0.0);
    }

    // ===== Synced Accessors for Renderer =====

    public int getTier() { return this.entityData.get(DATA_TIER); }
    public int getStage() { return this.entityData.get(DATA_STAGE); }
    public int getBranch() { return this.entityData.get(DATA_BRANCH); }
    public boolean isEcho() { return this.entityData.get(DATA_IS_ECHO); }
    public float getMaxRange() { return this.entityData.get(DATA_MAX_RANGE); }
    public float getHalfWidth() { return this.entityData.get(DATA_HALF_WIDTH); }
    public float getHalfHeight() { return this.entityData.get(DATA_HALF_HEIGHT); }
    public float getDirYaw() { return this.entityData.get(DATA_DIR_YAW); }
    public float getDirPitch() { return this.entityData.get(DATA_DIR_PITCH); }
    public float getRollDeg() { return this.entityData.get(DATA_ROLL_DEG); }
    public float getTraveledDist() { return this.entityData.get(DATA_TRAVELED_DIST); }
}
