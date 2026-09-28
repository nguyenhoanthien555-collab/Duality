package com.ember.duality.saber;

import com.ember.duality.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nonnull;

/**
 * The Secret Saber's combo beam — a forward energy slash fired by the fifth swing of an unbroken combo
 * ({@link SaberComboState}). It is the saber's one and only projectile, and it is deliberately a
 * <em>melee</em> payoff at range: it flies straight with no gravity, hits the first living thing in its
 * path once, and deals its damage as {@code playerAttack} so armour, kill credit and the balance gauge
 * read it as this player's own hit — never an element, never a status. It is short-lived and range-capped
 * ({@link SaberRules#BEAM_LIFETIME_TICKS} / {@link SaberRules#BEAM_RANGE}) so it reads as a sword wave, not
 * a ranged weapon.
 *
 * <p>The colour is the tier's {@link SaberTier#beamColor()} — green for Z, black-purple for ZX — synched so
 * the renderer draws the right wave; damage is authored by the firing combat code and carried on the entity.
 */
public class SaberBeamProjectile extends Projectile {

    /** Tier ordinal (0 = GREEN / Z, 1 = BLACK / ZX), synched so the client renderer picks the beam colour. */
    private static final EntityDataAccessor<Integer> DATA_TIER =
            SynchedEntityData.defineId(SaberBeamProjectile.class, EntityDataSerializers.INT);

    private float damage;
    private int life;
    private double traveled;

    public SaberBeamProjectile(EntityType<? extends SaberBeamProjectile> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /**
     * Server-side launch: fired from {@code owner}'s eye along their look, carrying the tier (for colour)
     * and the pre-computed damage (50% of the base slash line, tier multiplier already folded in).
     */
    public SaberBeamProjectile(Level level, LivingEntity owner, SaberTier tier, float damage) {
        this(ModEntities.SABER_BEAM.get(), level);
        setOwner(owner);
        this.damage = damage;
        this.entityData.set(DATA_TIER, tier == SaberTier.BLACK ? 1 : 0);

        Vec3 look = owner.getLookAngle();
        Vec3 start = owner.getEyePosition().add(look.scale(0.6));
        setPos(start.x, start.y, start.z);
        setDeltaMovement(look.scale(SaberRules.BEAM_SPEED));

        double horizontal = look.horizontalDistance();
        setYRot((float) (Mth.atan2(look.x, look.z) * (180D / Math.PI)));
        setXRot((float) (Mth.atan2(look.y, horizontal) * (180D / Math.PI)));
        this.yRotO = getYRot();
        this.xRotO = getXRot();
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_TIER, 0);
    }

    /** The tier this beam was fired at — GREEN unless synched to BLACK. Drives the render colour. */
    public SaberTier tier() {
        return this.entityData.get(DATA_TIER) == 1 ? SaberTier.BLACK : SaberTier.GREEN;
    }

    /** The beam's energy colour as 0xRRGGBB, from its tier — the single source the renderer reads. */
    public int beamColor() {
        return tier().beamColor();
    }

    @Override
    public void tick() {
        super.tick();

        Vec3 movement = getDeltaMovement();

        if (!level().isClientSide()) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                onHit(hit);
            }
            if (isRemoved()) {
                return;
            }
        }

        Vec3 next = position().add(movement);
        setPos(next.x, next.y, next.z);

        if (!level().isClientSide()) {
            traveled += movement.length();
            life++;
            if (life > SaberRules.BEAM_LIFETIME_TICKS || traveled >= SaberRules.BEAM_RANGE) {
                discard();
            }
        }
    }

    @Override
    protected boolean canHitEntity(@Nonnull Entity entity) {
        return super.canHitEntity(entity) && entity instanceof LivingEntity && entity != getOwner();
    }

    @Override
    protected void onHitEntity(@Nonnull EntityHitResult result) {
        super.onHitEntity(result);
        if (level().isClientSide()) {
            return;
        }
        Entity owner = getOwner();
        DamageSource source = owner instanceof Player player
                ? level().damageSources().playerAttack(player)
                : level().damageSources().thrown(this, owner);
        result.getEntity().hurt(source, this.damage);
        discard();
    }

    @Override
    protected void onHitBlock(@Nonnull BlockHitResult result) {
        super.onHitBlock(result);
        if (!level().isClientSide()) {
            discard();
        }
    }

    @Override
    protected void readAdditionalSaveData(@Nonnull CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.damage = tag.getFloat("damage");
        this.life = tag.getInt("life");
        this.traveled = tag.getDouble("traveled");
        this.entityData.set(DATA_TIER, tag.getInt("tier"));
    }

    @Override
    protected void addAdditionalSaveData(@Nonnull CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("damage", this.damage);
        tag.putInt("life", this.life);
        tag.putDouble("traveled", this.traveled);
        tag.putInt("tier", this.entityData.get(DATA_TIER));
    }

    @Nonnull
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
