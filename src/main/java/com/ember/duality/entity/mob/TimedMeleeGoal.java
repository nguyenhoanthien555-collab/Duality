package com.ember.duality.entity.mob;

import java.util.function.BooleanSupplier;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.phys.Vec3;

/**
 * Responsive, agile melee combat goal synced to authored animation contact frames.
 *
 * <p>Fixes vanilla {@link MeleeAttackGoal}'s sluggish repathing, narrow reach against wide foes
 * (like Iron Golems), and whiffing when knocked back: adds weapon-calibrated reach, continuous
 * body-yaw alignment ({@link MobCombatBrain#faceTarget}), brisk pursuit fallback if navigation
 * stalls after knockback, and configurable swing cadence.</p>
 */
final class TimedMeleeGoal extends MeleeAttackGoal {
    private final int contact;
    private final int swingCadence;
    private final double bonusReach;
    private final BooleanSupplier busy;
    private final Runnable windup;
    private LivingEntity lockedTarget;
    private int impactTick;
    private int nextSwingTick;
    private int repathTimer;

    TimedMeleeGoal(PathfinderMob mob, double speed, int contact, BooleanSupplier busy, Runnable windup) {
        this(mob, speed, contact, 15, 1.15, busy, windup);
    }

    TimedMeleeGoal(PathfinderMob mob, double speed, int contact, int swingCadence, double bonusReach,
                   BooleanSupplier busy, Runnable windup) {
        super(mob, speed, true);
        this.contact = contact;
        this.swingCadence = Math.max(contact + 4, swingCadence);
        this.bonusReach = Math.max(0.0, bonusReach);
        this.busy = busy;
        this.windup = windup;
    }

    @Override
    protected double getAttackReachSqr(LivingEntity target) {
        double reach = this.mob.getBbWidth() * 1.65 + target.getBbWidth() * 0.65 + this.bonusReach;
        return reach * reach;
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target != null && target.isAlive()) {
            MobCombatBrain.faceTarget(this.mob, target, 38.0F);
            // Fast pursuit repathing (every 3t) + active step-in recovery if vanilla navigation stalls
            if (!busy.getAsBoolean() && --repathTimer <= 0) {
                repathTimer = 3;
                this.mob.getNavigation().moveTo(target, this.mob instanceof UmbralStalkerEntity ? 1.32 : 1.18);
                if (!this.mob.getNavigation().isInProgress() && this.mob.onGround()) {
                    Vec3 to = target.position().subtract(this.mob.position()).multiply(1.0, 0.0, 1.0);
                    double distSq = to.lengthSqr();
                    if (distSq > 2.25) {
                        Vec3 dir = to.normalize();
                        this.mob.setDeltaMovement(this.mob.getDeltaMovement().lerp(
                                new Vec3(dir.x * 0.28, this.mob.getDeltaMovement().y, dir.z * 0.28), 0.35));
                        if (this.mob.horizontalCollision) {
                            this.mob.getJumpControl().jump();
                        }
                    }
                }
            }
        }
        super.tick();
    }

    @Override
    protected void checkAndPerformAttack(LivingEntity target, double distanceSqr) {
        double baseReachSqr = getAttackReachSqr(target);
        if (lockedTarget != null) {
            MobCombatBrain.faceTarget(this.mob, target, 45.0F);
            if (lockedTarget != target || !target.isAlive()) {
                lockedTarget = null;
            } else if (mob.tickCount >= impactTick) {
                lockedTarget = null;
                // Forgiving contact reach (+0.85b) prevents zero-damage whiffs on moving/knockback foes
                double hitReach = Math.sqrt(baseReachSqr) + 0.85;
                if (mob.isAlive() && mob.canAttack(target)
                        && distanceSqr <= hitReach * hitReach && mob.hasLineOfSight(target)) {
                    mob.swing(InteractionHand.MAIN_HAND);
                    mob.doHurtTarget(target);
                }
            }
            return;
        }
        if (mob.tickCount >= nextSwingTick && !busy.getAsBoolean()
                && distanceSqr <= baseReachSqr && mob.hasLineOfSight(target)) {
            nextSwingTick = mob.tickCount + swingCadence;
            resetAttackCooldown();
            lockedTarget = target;
            impactTick = mob.tickCount + contact;
            // Subtle aggressive forward step into the swing
            Vec3 flat = target.position().subtract(mob.position()).multiply(1.0, 0.0, 1.0);
            if (flat.lengthSqr() > 1e-4 && mob.onGround()) {
                Vec3 dir = flat.normalize();
                mob.setDeltaMovement(mob.getDeltaMovement().add(dir.x * 0.16, 0.0, dir.z * 0.16));
            }
            windup.run();
        }
    }

    @Override
    public void stop() {
        lockedTarget = null;
        super.stop();
    }
}
