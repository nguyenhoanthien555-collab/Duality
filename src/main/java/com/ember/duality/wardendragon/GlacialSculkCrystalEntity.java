package com.ember.duality.wardendragon;

import com.ember.duality.boss.BossRageFormula;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Breakable, block-like Glacial Sculk Crystal Cage entity summoned by {@link WardenDragonEntity}.
 *
 * <ul>
 *   <li><b>Forming ({@link #FORM_TICKS} = 36t / 1.8s):</b> Frost rune &amp; rising ice tips warn the
 *       player in plenty of time to sprint/dash clear.</li>
 *   <li><b>Locked ({@link #LOCK_TICKS} = 40t / 2.0s):</b> Snaps shut into a solid breakable frost
 *       crystal cage, freezing caught targets inside for 2.0 seconds. Players can hit/mine the
 *       crystal (pickaxes deal {@code 2.5x} bonus damage) to shatter it early!</li>
 *   <li><b>Melting ({@link #MELT_TICKS} = 30t / 1.5s):</b> Once the 2.0s lock expires, releases all
 *       targets and smoothly melts down into frost &amp; water droplets.</li>
 * </ul>
 */
public class GlacialSculkCrystalEntity extends Mob implements Enemy {

    public static final int STATE_FORMING = 0;
    public static final int STATE_LOCKED = 1;
    public static final int STATE_MELTING = 2;

    public static final int FORM_TICKS = 36;    // 1.8s dodge window
    public static final int LOCK_TICKS = 40;    // 2.0s crystal freeze lock
    public static final int MELT_TICKS = 30;    // 1.5s gradual melt
    public static final int EMPTY_HOLD_TICKS = 14;
    public static final float MAX_HP = 24.0F;
    public static final float PICKAXE_DAMAGE_MULT = 2.5F;
    public static final double TRAP_RADIUS = 2.35D;

    private static final ResourceLocation ABILITY_ID =
            new ResourceLocation("duality", "glacial_sculk_crystal");

    private static final EntityDataAccessor<Integer> CRYSTAL_STATE =
            SynchedEntityData.defineId(GlacialSculkCrystalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE_TICKS =
            SynchedEntityData.defineId(GlacialSculkCrystalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(GlacialSculkCrystalEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private final List<UUID> trappedIds = new ArrayList<>(4);
    private int holdLimit = LOCK_TICKS;

    public GlacialSculkCrystalEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        this.setNoGravity(false);
        this.xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HP)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(CRYSTAL_STATE, STATE_FORMING);
        this.entityData.define(STATE_TICKS, 0);
        this.entityData.define(OWNER_UUID, Optional.empty());
    }

    public int getCrystalState() {
        return this.entityData.get(CRYSTAL_STATE);
    }

    public int getStateTicks() {
        return this.entityData.get(STATE_TICKS);
    }

    public void setOwnerUuid(@Nullable UUID uuid) {
        this.entityData.set(OWNER_UUID, Optional.ofNullable(uuid));
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.entityData.get(OWNER_UUID).orElse(null);
    }

    /** Normalized visual height scale for client rendering (0 -> 1 forming, 1 locked, 1 -> 0 melting). */
    public static float visualScaleFor(int state, float stateTicks) {
        return switch (state) {
            case STATE_FORMING -> 0.14F + 0.24F * Math.min(1.0F, Math.max(0.0F, stateTicks / FORM_TICKS));
            case STATE_LOCKED -> 1.0F;
            case STATE_MELTING -> Math.max(0.0F, 1.0F - (stateTicks / MELT_TICKS));
            default -> 0.0F;
        };
    }

    /** Normalized alpha for smooth crystal formation & melt dissolve. */
    public static float visualAlphaFor(int state, float stateTicks) {
        return switch (state) {
            case STATE_FORMING -> 0.35F + 0.35F * Math.min(1.0F, Math.max(0.0F, stateTicks / FORM_TICKS));
            case STATE_LOCKED -> 0.88F;
            case STATE_MELTING -> Math.max(0.0F, 0.85F * (1.0F - (stateTicks / MELT_TICKS)));
            default -> 0.0F;
        };
    }

    @Override
    public boolean canBeCollidedWith() {
        // Behaves like a physical solid block when snapped shut (unless player is trapped inside and mining out)
        return getCrystalState() == STATE_LOCKED;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide()) return super.hurt(source, amount);
        if (source.getEntity() instanceof LivingEntity attacker
                && attacker.getMainHandItem().getItem() instanceof PickaxeItem) {
            amount *= PICKAXE_DAMAGE_MULT;
        }
        boolean hit = super.hurt(source, amount);
        if (hit && this.level() instanceof ServerLevel sl) {
            sl.playSound(null, getX(), getY() + 1.0, getZ(), SoundEvents.GLASS_HIT,
                    SoundSource.BLOCKS, 1.0F, 1.25F);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 1.1, getZ(),
                    8, 0.55, 0.75, 0.55, 0.04);
        }
        return hit;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) {
            return;
        }
        this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);

        int state = getCrystalState();
        int ticks = getStateTicks() + 1;
        this.entityData.set(STATE_TICKS, ticks);

        if (state == STATE_FORMING) {
            if (ticks == 1) {
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.HOSTILE, 1.25F, 0.72F);
            }
            if (ticks % 4 == 0) {
                sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 0.25, getZ(),
                        5, 1.1, 0.25, 1.1, 0.02);
            }
            if (ticks >= FORM_TICKS) {
                snapFreeze(sl);
            }
            return;
        }

        if (state == STATE_LOCKED) {
            enforceCrystalLock(sl);
            if (ticks % 6 == 0) {
                sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 1.2, getZ(),
                        4, 0.75, 0.9, 0.75, 0.01);
            }
            if (ticks >= holdLimit) {
                beginMelting(sl);
            }
            return;
        }

        // STATE_MELTING
        if (ticks % 3 == 0) {
            sl.sendParticles(ParticleTypes.FALLING_WATER, getX(), getY() + 0.9 * visualScaleFor(STATE_MELTING, ticks), getZ(),
                    5, 0.65, 0.35, 0.65, 0.02);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 0.35, getZ(),
                    2, 0.55, 0.2, 0.55, 0.01);
        }
        if (ticks >= MELT_TICKS) {
            this.discard();
        }
    }

    private void snapFreeze(ServerLevel sl) {
        this.entityData.set(CRYSTAL_STATE, STATE_LOCKED);
        this.entityData.set(STATE_TICKS, 0);
        trappedIds.clear();

        WardenDragonEntity owner = resolveOwner(sl);
        LivingEntity attacker = owner != null ? owner : this;
        float rageMult = owner != null
                ? BossRageFormula.outgoingDamageMultiplier(owner.getHealth(), owner.getMaxHealth())
                : 1.0F;

        sl.playSound(null, getX(), getY() + 1.0, getZ(), ModSounds.ELEMENT_ICE_IMPACT.get(),
                SoundSource.HOSTILE, 1.55F, 0.85F);
        sl.playSound(null, getX(), getY() + 1.0, getZ(), SoundEvents.GLASS_PLACE,
                SoundSource.BLOCKS, 1.25F, 0.75F);
        sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 1.2, getZ(),
                22, 0.95, 1.1, 0.95, 0.08);

        AABB trapBox = new AABB(getX() - TRAP_RADIUS, getY() - 0.6, getZ() - TRAP_RADIUS,
                getX() + TRAP_RADIUS, getY() + 3.2, getZ() + TRAP_RADIUS);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, trapBox)) {
            if (!isTrappable(e, owner)) continue;
            if (Math.hypot(e.getX() - getX(), e.getZ() - getZ()) > TRAP_RADIUS + e.getBbWidth() * 0.35D) {
                continue;
            }
            trappedIds.add(e.getUUID());
            ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.ICE, 1, 90, attacker, ABILITY_ID));
            DualityDamageTypes.through(e, e.damageSources().freeze(), 9.5F * rageMult);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LOCK_TICKS, 4, false, true));
            e.setTicksFrozen(Math.max(e.getTicksFrozen(), 100));
        }
        this.holdLimit = trappedIds.isEmpty() ? EMPTY_HOLD_TICKS : LOCK_TICKS;
    }

    private void enforceCrystalLock(ServerLevel sl) {
        for (UUID id : trappedIds) {
            Entity raw = sl.getEntity(id);
            if (!(raw instanceof LivingEntity target) || !target.isAlive()) continue;
            if (target instanceof Player pl && (pl.isCreative() || pl.isSpectator())) continue;
            // Hold target firmly inside the crystal cage during the 2-second lock
            Vec3 center = new Vec3(getX(), Math.max(getY() + 0.05D, target.getY()), getZ());
            if (target.position().distanceToSqr(center) > 0.35D * 0.35D) {
                Vec3 pull = center.subtract(target.position()).scale(0.55D);
                target.setDeltaMovement(pull.x, Math.min(0.0D, target.getDeltaMovement().y * 0.2D), pull.z);
            } else {
                target.setDeltaMovement(0.0D, Math.min(0.0D, target.getDeltaMovement().y * 0.2D), 0.0D);
            }
            target.hurtMarked = true;
        }
    }

    private void beginMelting(ServerLevel sl) {
        this.entityData.set(CRYSTAL_STATE, STATE_MELTING);
        this.entityData.set(STATE_TICKS, 0);
        trappedIds.clear();
        sl.playSound(null, getX(), getY() + 0.8, getZ(), SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.55F, 1.45F);
    }

    @Override
    public void die(DamageSource cause) {
        trappedIds.clear();
        super.die(cause);
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, getX(), getY() + 1.0, getZ(), SoundEvents.GLASS_BREAK,
                    SoundSource.BLOCKS, 1.4F, 1.12F);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 1.2, getZ(),
                    28, 0.85, 1.0, 0.85, 0.10);
        }
    }

    @Nullable
    private WardenDragonEntity resolveOwner(ServerLevel sl) {
        UUID id = getOwnerUuid();
        if (id == null) return null;
        return sl.getEntity(id) instanceof WardenDragonEntity wd && wd.isAlive() ? wd : null;
    }

    private boolean isTrappable(LivingEntity e, @Nullable WardenDragonEntity owner) {
        if (e == this || !e.isAlive() || e instanceof GlacialSculkCrystalEntity || e instanceof SculkSonicResonatorEntity) {
            return false;
        }
        if (e instanceof WardenDragonEntity || (owner != null && (e == owner || e.isAlliedTo(owner)))) {
            return false;
        }
        return !(e instanceof Player pl && (pl.isCreative() || pl.isSpectator()));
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
        tag.putInt("CrystalState", getCrystalState());
        tag.putInt("StateTicks", getStateTicks());
        this.entityData.get(OWNER_UUID).ifPresent(u -> tag.putUUID("Owner", u));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.entityData.set(CRYSTAL_STATE, tag.getInt("CrystalState"));
        this.entityData.set(STATE_TICKS, tag.getInt("StateTicks"));
        if (tag.hasUUID("Owner")) setOwnerUuid(tag.getUUID("Owner"));
    }
}
