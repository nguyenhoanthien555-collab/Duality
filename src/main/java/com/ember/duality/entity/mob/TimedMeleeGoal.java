package com.ember.duality.entity.mob;

import java.util.function.BooleanSupplier;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

/**
 * Keep vanilla pursuit and attack cadence, but sample reach and line of sight
 * at the authored contact frame. Only this goal schedules a melee strike.
 */
final class TimedMeleeGoal extends MeleeAttackGoal {
    private final int contact;
    private final BooleanSupplier busy;
    private final Runnable windup;
    private LivingEntity lockedTarget;
    private int impactTick;

    TimedMeleeGoal(PathfinderMob mob, double speed, int contact, BooleanSupplier busy, Runnable windup) {
        super(mob, speed, true);
        this.contact = contact;
        this.busy = busy;
        this.windup = windup;
    }

    @Override
    protected void checkAndPerformAttack(LivingEntity target, double distanceSqr) {
        if (lockedTarget != null) {
            if (lockedTarget != target || !target.isAlive()) {
                lockedTarget = null;
            } else if (mob.tickCount >= impactTick) {
                lockedTarget = null;
                if (mob.isAlive() && mob.canAttack(target)
                        && distanceSqr <= getAttackReachSqr(target) && mob.hasLineOfSight(target)) {
                    mob.swing(InteractionHand.MAIN_HAND);
                    mob.doHurtTarget(target);
                }
            }
            return;
        }
        if (isTimeToAttack() && !busy.getAsBoolean() && distanceSqr <= getAttackReachSqr(target)
                && mob.hasLineOfSight(target)) {
            resetAttackCooldown();
            lockedTarget = target;
            impactTick = mob.tickCount + contact;
            windup.run();
        }
    }

    @Override
    public void stop() {
        lockedTarget = null;
        super.stop();
    }
}
