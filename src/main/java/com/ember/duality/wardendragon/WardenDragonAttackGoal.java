package com.ember.duality.wardendragon;

import com.ember.duality.element.skill.target.SkillTargetSelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * The one goal that closes distance and starts attacks. Vanilla {@link Goal}, because the project has no
 * goal framework of its own to extend and inventing one would be a second AI framework.
 *
 * <p>WHY ONE GOAL AND NOT TWO. Approach and attack are the same decision here: the dragon must stop
 * walking the instant a clip owns its body, or it walks out of its own swing and the attack misses
 * something that was standing in it. Two goals would have to agree about that through the {@code MOVE}
 * flag; one goal simply knows.
 *
 * <p>WHAT IT DOES NOT DO. It contains no animation timing of any kind - no tick counts, no marker ticks,
 * no "wait N then damage". It calls {@link WardenDragonEntity#startAttack} and stops. Everything after
 * that is {@link WardenDragonCombat#tick()} reporting authored markers and
 * {@link WardenDragonImpact} acting on them. Nor does it score: {@link WardenDragonAttack#select} walks the
 * four attacks in order and takes the first that reaches and is off cooldown, which is deterministic,
 * testable without a world, and enough for every requirement this phase has. Scoring belongs with
 * {@code CombatAPI}, which needs an encounter id the dragon does not have until Phase 7.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/PHASE5_FIRST_COMBAT_SLICE.md (§3 selection architecture, §8 cooldown behaviour)
 */
public class WardenDragonAttackGoal extends Goal {

    /**
     * Degrees of yaw and pitch the dragon may turn in one tick while aiming. Vanilla's own aiming rate -
     * {@code RangedBowAttackGoal}, {@code MeleeAttackGoal} and {@code LookAtPlayerGoal} all use 30 - rather
     * than a number chosen here.
     */
    private static final float TURN_DEGREES_PER_TICK = 30.0F;

    /**
     * Ticks between path recalculations while closing. Fixed rather than {@code MeleeAttackGoal}'s randomised
     * 4-to-20, because a deterministic goal is one a test can reason about and the randomisation only exists
     * there to spread pathfinding cost across a crowd of mobs. There is one Warden Dragon.
     */
    private static final int REPATH_INTERVAL_TICKS = 10;

    private final WardenDragonEntity dragon;

    /** The previous attack, so {@link WardenDragonAttack#select} starts one past it. Survives retargeting. */
    private WardenDragonAttack lastUsed;

    /**
     * The {@link WardenDragonCombat#age()} at which any attack may next begin.
     *
     * <p>This is the cross-attack cadence, and it is deliberately the gameplay layer's rather than the
     * machine's: the machine's cooldown is per clip, so without this the dragon would round-robin all four
     * attacks back to back and never be idle - which would delete the punish window that
     * {@link WardenDragonState#RECOVERY} exists to be. Measured against the machine's own clock rather than
     * a private tick counter, so there is one clock in the system.
     */
    private int nextAttackAge;

    private int repathCooldown;

    public WardenDragonAttackGoal(WardenDragonEntity dragon) {
        this.dragon = dragon;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return isValid(this.dragon.getTarget()) && !this.dragon.getCombat().state().isTerminal();
    }

    /**
     * Keeps running while the target is worth attacking - or, whatever the target is doing, while the dragon
     * is committed to a swing. A clip past its {@code CHARGE} marker finishes because the machine says so;
     * a goal releasing the {@code MOVE} flag mid-swing would let something else move the body.
     */
    @Override
    public boolean canContinueToUse() {
        WardenDragonCombat combat = this.dragon.getCombat();
        if (combat.state().isTerminal()) {
            return false;
        }
        return isValid(this.dragon.getTarget()) || !combat.isInterruptible();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.dragon.setAggressive(true);
        this.repathCooldown = 0;
    }

    @Override
    public void stop() {
        this.dragon.setAggressive(false);
        this.dragon.getNavigation().stop();
        // lastUsed is kept on purpose: re-acquiring a target should carry on round the rotation rather
        // than open with a bite every time a player steps out of range and back in.
    }

    @Override
    public void tick() {
        LivingEntity target = this.dragon.getTarget();
        if (target == null) {
            return;
        }
        WardenDragonCombat combat = this.dragon.getCombat();

        // Aim only while the swing can still be re-pointed. Past CHARGE the arc is frozen where the body
        // faces, which is what makes a telegraph worth reading and a sidestep worth making.
        if (combat.isInterruptible()) {
            this.dragon.getLookControl().setLookAt(target, TURN_DEGREES_PER_TICK, TURN_DEGREES_PER_TICK);
            this.dragon.lookAt(target, TURN_DEGREES_PER_TICK, TURN_DEGREES_PER_TICK);
        }

        WardenDragonState state = combat.state();
        if (state.isBusy() || state.isTerminal()) {
            this.dragon.getNavigation().stop();
            return;
        }

        if (combat.age() >= this.nextAttackAge) {
            double distanceSqr = SkillTargetSelector.horizontalDistanceSqr(
                    target.getBoundingBox(), this.dragon.position());
            WardenDragonAttack attack = WardenDragonAttack.select(distanceSqr, this.dragon.getBbWidth(),
                    this.lastUsed, candidate -> combat.isReady(candidate.clipName()));
            if (attack != null && begin(attack)) {
                return;
            }
        }
        approach(target);
    }

    private boolean begin(WardenDragonAttack attack) {
        if (!this.dragon.startAttack(attack)) {
            return false;
        }
        this.lastUsed = attack;
        this.nextAttackAge = this.dragon.getCombat().age() + attack.cooldownTicks();
        this.dragon.getNavigation().stop();
        return true;
    }

    private void approach(LivingEntity target) {
        if (--this.repathCooldown <= 0) {
            this.repathCooldown = REPATH_INTERVAL_TICKS;
            this.dragon.getNavigation().moveTo(target, 1.0D);
        }
    }

    /** The project's own liveness test for a candidate, as {@code SkillTargetSelector} spells it. */
    private static boolean isValid(LivingEntity target) {
        return target != null && target.isAlive() && !target.isSpectator();
    }
}
