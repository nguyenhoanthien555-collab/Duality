package com.ember.duality.wardendragon;

import com.ember.duality.element.skill.target.SkillTargetSelector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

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
 * <p>THE HUNT IS A RING, NOT A LINE. The old approach repathed to the target's own position, which
 * made the fight's locomotion a beeline into the player's face: a six-wide box shoving them around,
 * then a dead stop for the length of a clip, then the beeline again. The dragon now closes to a named
 * stand-off ring around the target and circles on it during the cadence idle, and every committed clip
 * flips the circle's direction - strike, then pace the other way. Far targets still get the beeline,
 * but it ends at the ring's near edge on the line the dragon already stands on, never at the player's
 * centre.
 *
 * <p>WHAT IT DOES NOT DO. It contains no animation timing of any kind - no tick counts, no marker ticks,
 * no "wait N then damage" - and it no longer selects attacks either. It gathers the situation and hands
 * it to {@link WardenDragonBrain#decide}, which owns the rotation, the chains, the crowd answer and the
 * cadence. The goal contributes the three things a decision cannot know without a world: the distance
 * to the target, how many eligible things stand in the melee band, and where the target stands around
 * the dragon's body.
 *
 * <p>THE QUERY IS GATED, NOT PER-TICK. The melee-band count is the one entity query the fight adds, and
 * it runs only on ticks the brain says a decision is possible - {@link WardenDragonBrain#mayDecideOrChain}
 * - through a single fixed box of {@link #MELEE_BAND_INFLATE} around the dragon. No O(players x skills x
 * ticks), no growing scan: one bounded query, on decision ticks, reusing the same gathering discipline
 * the impact volumes use.
 *
 * <p>THE ANCHOR. A skill that declares {@link WardenDragonAttack#capturesTarget()} gets the target's
 * position recorded the moment it is cast, and everything after that - the dash's direction, the
 * anchored zone's ground - reads the recording. The dragon does not re-acquire mid-attack, which is
 * both a performance rule and the counterplay rule: the dodge is to move, and moving works because the
 * attack already committed to where you stood.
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
     * Ticks between path recalculations while hunting. Fixed rather than {@code MeleeAttackGoal}'s randomised
     * 4-to-20, because a deterministic goal is one a test can reason about and the randomisation only exists
     * there to spread pathfinding cost across a crowd of mobs. There is one Warden Dragon.
     */
    private static final int REPATH_INTERVAL_TICKS = 10;

    /**
     * The radius of the ring the dragon fights from, measured from the target ({@code bbWidth / 2 + 3.0}
     * for the 7.5x7.5 registered box): outside the 3.75-block half-width so the boss threatens instead
     * of shoving the player, and well inside the sweep, slam, breath and sonic reaches.
     */
    private static final double STANDOFF_BLOCKS = 6.75D;

    /**
     * Degrees of ring the orbit advances per repath. With {@link #REPATH_INTERVAL_TICKS} that is a
     * 2.8-block chord every ten ticks - a walk-pace circle a player can read, not a spin, and a full
     * lap takes five seconds of the cadence idle the fight was already spending on standing still.
     */
    private static final double ORBIT_STEP_DEGREES = 36.0D;

    /**
     * Beyond twice the ring radius the dragon is closing, not circling: the orbit carrot would point
     * sideways across the arena, so the path goes to the ring's near edge instead.
     */
    private static final double CLOSING_DISTANCE_BLOCKS = STANDOFF_BLOCKS * 2.0D;

    /**
     * How far past the dragon's own 7.5x7.5 box the crowd query looks ({@code 3.75 + 5.5 = 9.25},
     * matching the wing slam's 8.75 reach plus margin).
     */
    private static final double MELEE_BAND_INFLATE = 5.5D;

    private final WardenDragonEntity dragon;

    private int repathCooldown;

    /** Which way the standoff ring is currently being circled: 1 or -1. Flips per committed clip. */
    private int orbitDirection = 1;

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
        // The brain's last attack is kept on purpose: re-acquiring a target should carry on round the
        // rotation rather than open with a bite every time a player steps out of range and back in.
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
            // Single yaw authority: align yBodyRot smoothly toward the target yaw during wind-up/commit
            // so gameplay volumes, mouthOrigin, brain bearing and rendered body agree on one heading.
            double dx = target.getX() - this.dragon.getX();
            double dz = target.getZ() - this.dragon.getZ();
            float desiredYaw = (dx * dx + dz * dz > 1.0E-4D)
                    ? (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F
                    : this.dragon.yBodyRot;
            this.dragon.setYBodyRot(Mth.rotateIfNecessary(this.dragon.yBodyRot, desiredYaw,
                    TURN_DEGREES_PER_TICK));
        }

        WardenDragonState state = combat.state();
        if (state.isBusy() || state.isTerminal()) {
            this.dragon.getNavigation().stop();
            return;
        }

        WardenDragonBrain brain = this.dragon.combatBrain();
        if (brain.mayDecideOrChain(combat.age()) && this.decideAndBegin(target, combat, brain)) {
            return;
        }
        this.approach(target);
    }

    /**
     * Gathers the decision situation and begins whatever the brain reaches for. Everything expensive in
     * this goal lives here, behind the brain's own may-decide gate.
     */
    private boolean decideAndBegin(LivingEntity target, WardenDragonCombat combat,
                                   WardenDragonBrain brain) {
        double distanceSqr = SkillTargetSelector.horizontalDistanceSqr(
                target.getBoundingBox(), this.dragon.position());
        double bodyBearing = this.targetBearing(target);
        Vec3 mouth = WardenDragonHitVolume.mouthOrigin(
                this.dragon.position(), this.dragon.getBbHeight(), this.dragon.yBodyRot);
        double mouthDistanceSqr = SkillTargetSelector.horizontalDistanceSqr(
                target.getBoundingBox(), mouth);
        double mouthBearing = this.bearingFrom(mouth, target);
        WardenDragonAttack attack = brain.decide(
                this.dragon.currentBossPhase(),
                distanceSqr,
                bodyBearing,
                mouthDistanceSqr,
                mouthBearing,
                this.dragon.getBbWidth(),
                this.countMeleeBand(),
                combat.age(),
                candidate -> combat.isReady(candidate.clipName()));
        if (attack == null) {
            return false;
        }
        return this.begin(attack, target);
    }

    private boolean begin(WardenDragonAttack attack, LivingEntity target) {
        if (!this.dragon.startAttack(attack)) {
            return false;
        }
        // The capture is the attack's contract with its own future: the dash, and any anchored volume,
        // read this position for the rest of the skill, and never the target's live one.
        if (attack.capturesTarget()) {
            this.dragon.captureImpactAnchor(target.position());
        }
        // Every committed clip flips the orbit: strike, then pace the ring the other way. A circle
        // that never changes direction is a conveyor belt; this is a predator making a pass.
        this.orbitDirection = -this.orbitDirection;
        this.dragon.getNavigation().stop();
        return true;
    }

    /**
     * Eligible living things inside the wing slam's band. One bounded query around the dragon's own
     * box, on decision ticks only; the eligibility test is the impact volume's own, so "counts as a
     * crowd" and "counts as a victim" cannot drift apart.
     */
    private int countMeleeBand() {
        return this.dragon.level().getEntitiesOfClass(LivingEntity.class,
                this.dragon.getBoundingBox().inflate(MELEE_BAND_INFLATE),
                candidate -> candidate != this.dragon && candidate.isAlive()
                        && !candidate.isSpectator() && !candidate.isAlliedTo(this.dragon)).size();
    }

    /**
     * Where the target stands around the dragon's body, in degrees off its facing: 0 dead ahead,
     * negative to its left, positive to its right, 180 dead behind. Signed rather than the old
     * behind-boolean because the brain's arc honesty needs the number the boolean flattened - and it
     * is the same convention the kit's {@code axisOffsetDegrees} uses, so the two compare directly.
     * Vector math, no query; the brain's {@code NO_DIRECTION_SQR} epsilon is matched here so a target
     * standing inside the dragon reads as dead ahead rather than as a bearing made of noise.
     */
    private double targetBearing(LivingEntity target) {
        return this.bearingFrom(this.dragon.position(), target);
    }

    /** Signed bearing from {@code origin} to {@code target} relative to {@code yBodyRot}. */
    private double bearingFrom(Vec3 origin, LivingEntity target) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.dragon.yBodyRot);
        double dx = target.getX() - origin.x;
        double dz = target.getZ() - origin.z;
        if (dx * dx + dz * dz <= 1.0e-4) {
            return 0.0D;
        }
        double length = Math.sqrt(dx * dx + dz * dz);
        double dot = (forward.x * dx + forward.z * dz) / length;
        double cross = (forward.x * dz - forward.z * dx) / length;
        return Math.toDegrees(Math.atan2(cross, dot));
    }

    private void approach(LivingEntity target) {
        if (--this.repathCooldown > 0) {
            return;
        }
        this.repathCooldown = REPATH_INTERVAL_TICKS;
        Vec3 point = this.standoffPoint(target);
        this.dragon.getNavigation().moveTo(point.x, point.y, point.z,
                this.dragon.currentBossPhase().approachSpeed());
    }

    /**
     * The point the dragon walks to: on the stand-off ring, never the target's own position. In the
     * band it is one orbit step ahead of wherever the dragon actually stands - so an obstacle that
     * slows the circle never leaves the carrot running away - and from far out it is the ring's near
     * edge on the line the dragon already stands on, so closing distance ends at the ring and not in
     * the player's face.
     */
    private Vec3 standoffPoint(LivingEntity target) {
        double dx = this.dragon.getX() - target.getX();
        double dz = this.dragon.getZ() - target.getZ();
        double horizontalSqr = dx * dx + dz * dz;
        if (horizontalSqr <= 1.0e-4) {
            // On top of the target there is no line to close along; step out to the ring toward the
            // current orbit side and let the next repath take over from a real position.
            return new Vec3(target.getX() + this.orbitDirection * STANDOFF_BLOCKS,
                    target.getY(), target.getZ());
        }
        double distance = Math.sqrt(horizontalSqr);
        if (distance > CLOSING_DISTANCE_BLOCKS) {
            double scale = STANDOFF_BLOCKS / distance;
            return new Vec3(target.getX() + dx * scale, target.getY(),
                    target.getZ() + dz * scale);
        }
        double angle = Math.atan2(dz, dx)
                + this.orbitDirection * Math.toRadians(ORBIT_STEP_DEGREES);
        return new Vec3(target.getX() + Math.cos(angle) * STANDOFF_BLOCKS, target.getY(),
                target.getZ() + Math.sin(angle) * STANDOFF_BLOCKS);
    }

    /** The project's own liveness test for a candidate, as {@code SkillTargetSelector} spells it. */
    private static boolean isValid(LivingEntity target) {
        return target != null && target.isAlive() && !target.isSpectator();
    }
}
