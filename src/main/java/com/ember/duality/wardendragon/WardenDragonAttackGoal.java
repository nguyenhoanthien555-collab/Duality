package com.ember.duality.wardendragon;

import com.ember.duality.element.skill.target.SkillTargetSelector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Predator close-quarters AI goal for the v3.1.0 Warden Dragon.
 *
 * <p>Replaces the old standoff/orbit ring (which caused endless circling outside {@code BITE} and
 * {@code CLAW} reach and fought {@code MoveControl} yaw) with:
 * <ul>
 *   <li><b>Direct Aggressive Pursuit + Lead Intercept:</b> sprints straight toward
 *       {@link #MELEE_ENGAGE_DISTANCE} (4.6b, comfortably inside {@code BITE=5.95b} and
 *       {@code CLAW=7.15b}), predicting moving players up to 4 blocks ahead.</li>
 *   <li><b>Single Yaw Authority:</b> during pursuit aligns {@code yBodyRot} smoothly along actual
 *       motion (never fighting navigation sideways); once inside melee range or winding up, stops
 *       navigation cleanly and turns smoothly onto the target with a deadzone.</li>
 *   <li><b>Target Behavior Tracking:</b> detects active fleeing, pillar-cheesing (elevation), and
 *       stuck pursuit to feed {@link WardenDragonBrain.TargetBehavior}.</li>
 * </ul>
 */
public class WardenDragonAttackGoal extends Goal {

    /** Straight-line engage distance inside both {@code BITE (5.95b)} and {@code CLAW (7.15b)}. */
    public static final double MELEE_ENGAGE_DISTANCE = 4.6D;

    private static final int REPATH_NEAR_TICKS = 4;
    private static final int REPATH_FAR_TICKS = 8;
    private static final float CHASE_TURN_MAX_DEG = 14.0F;
    private static final float MELEE_TURN_MAX_DEG = 20.0F;
    private static final float YAW_DEADZONE_DEG = 4.5F;
    private static final double MELEE_BAND_INFLATE = 5.5D;
    private static final double LEAD_SECONDS_TICKS = 7.0D; // 0.35s prediction
    private static final double LEAD_MAX_BLOCKS = 4.0D;
    private static final double ELEVATED_HEIGHT_BLOCKS = 2.4D;
    private static final double BURROWED_DEPTH_BLOCKS = 1.4D;

    private final WardenDragonEntity dragon;

    private int repathCooldown;
    private int lastTargetId = -1;
    private double prevTargetX;
    private double prevTargetZ;
    private double targetVelX;
    private double targetVelZ;

    private int fleeTicks;
    private int ticksOutOfMelee;
    private int elevatedTargetTicks;
    private int burrowedTargetTicks;
    private int stuckTicks;
    private double stuckCheckDist = Double.MAX_VALUE;
    private int stuckWindowTicks;
    private int tempoRecoveryTicks;
    private boolean wasBusyLastTick;

    public WardenDragonAttackGoal(WardenDragonEntity dragon) {
        this.dragon = dragon;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return isValid(this.dragon.getTarget()) && !this.dragon.getCombat().state().isTerminal();
    }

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
        this.resetTracking();
    }

    @Override
    public void stop() {
        this.dragon.setAggressive(false);
        this.dragon.getNavigation().stop();
        this.resetTracking();
    }

    private void resetTracking() {
        this.lastTargetId = -1;
        this.targetVelX = 0.0D;
        this.targetVelZ = 0.0D;
        this.fleeTicks = 0;
        this.ticksOutOfMelee = 0;
        this.elevatedTargetTicks = 0;
        this.burrowedTargetTicks = 0;
        this.stuckTicks = 0;
        this.stuckCheckDist = Double.MAX_VALUE;
        this.stuckWindowTicks = 0;
        this.tempoRecoveryTicks = 0;
        this.wasBusyLastTick = false;
    }

    @Override
    public void tick() {
        LivingEntity target = this.dragon.getTarget();
        if (target == null) {
            return;
        }
        WardenDragonCombat combat = this.dragon.getCombat();
        double dx = target.getX() - this.dragon.getX();
        double dz = target.getZ() - this.dragon.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);

        WardenDragonBrain.TargetBehavior behavior = updateBehaviorTracking(target, dx, dz, dist, combat);

        WardenDragonState state = combat.state();
        if (state.isBusy() || state.isTerminal()) {
            this.wasBusyLastTick = true;
            this.dragon.getNavigation().stop();
            if (combat.isInterruptible()) {
                smoothFaceTarget(target, dx, dz, MELEE_TURN_MAX_DEG);
            }
            return;
        }
        if (this.wasBusyLastTick) {
            this.wasBusyLastTick = false;
            WardenDragonBossPhase phase = this.dragon.currentBossPhase();
            this.tempoRecoveryTicks = switch (phase) {
                case AWAKENED -> 24;
                case WRATH -> 20;
                case WARDENS_FURY -> 16;
                case ENRAGED -> 13;
            };
        }
        if (this.tempoRecoveryTicks > 0) {
            this.tempoRecoveryTicks--;
        }

        // Single Yaw Authority: never fight MoveControl sideways while sprinting in!
        boolean chasing = dist > 6.2D && this.dragon.getNavigation().isInProgress();
        if (chasing) {
            this.dragon.getLookControl().setLookAt(target, CHASE_TURN_MAX_DEG, CHASE_TURN_MAX_DEG);
            Vec3 vel = this.dragon.getDeltaMovement();
            double hSqr = vel.x * vel.x + vel.z * vel.z;
            if (hSqr > 0.004D) {
                float moveYaw = (float) (Mth.atan2(vel.z, vel.x) * Mth.RAD_TO_DEG) - 90.0F;
                applyDeadzonedBodyYaw(moveYaw, CHASE_TURN_MAX_DEG, 5.0F);
            }
        } else {
            this.dragon.getLookControl().setLookAt(target, MELEE_TURN_MAX_DEG, MELEE_TURN_MAX_DEG);
            smoothFaceTarget(target, dx, dz, MELEE_TURN_MAX_DEG);
        }

        WardenDragonBrain brain = this.dragon.combatBrain();
        if (this.tempoRecoveryTicks <= 0
                && brain.mayDecideOrChain(combat.age()) && this.decideAndBegin(target, combat, brain, behavior)) {
            return;
        }
        this.approach(target, dx, dz, dist);
    }

    private WardenDragonBrain.TargetBehavior updateBehaviorTracking(LivingEntity target,
                                                                      double dx, double dz, double dist,
                                                                      WardenDragonCombat combat) {
        if (target.getId() != this.lastTargetId) {
            this.lastTargetId = target.getId();
            this.prevTargetX = target.getX();
            this.prevTargetZ = target.getZ();
            this.targetVelX = 0.0D;
            this.targetVelZ = 0.0D;
            this.fleeTicks = 0;
            this.ticksOutOfMelee = 0;
            this.elevatedTargetTicks = 0;
            this.stuckTicks = 0;
            this.stuckCheckDist = dist;
            this.stuckWindowTicks = 0;
        } else {
            this.targetVelX = target.getX() - this.prevTargetX;
            this.targetVelZ = target.getZ() - this.prevTargetZ;
            this.prevTargetX = target.getX();
            this.prevTargetZ = target.getZ();
        }

        // Actively running away away from the dragon?
        if (dist > WardenDragonBrain.MELEE_ZONE_RADIUS && dist > 1.0E-4D) {
            double awayDot = (this.targetVelX * dx + this.targetVelZ * dz) / dist;
            if (awayDot > 0.08D) {
                this.fleeTicks = Math.min(40, this.fleeTicks + 1);
            } else {
                this.fleeTicks = Math.max(0, this.fleeTicks - 1);
            }
        } else {
            this.fleeTicks = Math.max(0, this.fleeTicks - 2);
        }

        if (dist > 10.5D) {
            this.ticksOutOfMelee++;
        } else if (dist <= WardenDragonBrain.MELEE_ZONE_RADIUS) {
            this.ticksOutOfMelee = 0;
        }

        // Aerial / pillar-cheese elevation detector (reacts promptly to hovering bosses & flying players!)
        if (target.getY() - this.dragon.getY() > ELEVATED_HEIGHT_BLOCKS) {
            this.elevatedTargetTicks = Math.min(80, this.elevatedTargetTicks + 1);
        } else {
            this.elevatedTargetTicks = Math.max(0, this.elevatedTargetTicks - 2);
        }

        // Underground / wall-burrow anti-cheese detector
        if (target.getY() < this.dragon.getY() - BURROWED_DEPTH_BLOCKS || !this.dragon.hasLineOfSight(target)) {
            this.burrowedTargetTicks = Math.min(80, this.burrowedTargetTicks + 1);
        } else {
            this.burrowedTargetTicks = Math.max(0, this.burrowedTargetTicks - 2);
        }

        // Anti-stuck tracker while pursuing
        boolean stuckPursuing = this.burrowedTargetTicks >= 12;
        if (!combat.state().isBusy() && dist > 6.5D) {
            this.stuckWindowTicks++;
            if (this.stuckWindowTicks >= 16) {
                if (this.stuckCheckDist - dist < 0.4D) {
                    this.stuckTicks += 16;
                    stuckPursuing = true;
                    // Gentle jump nudge to clear small slabs/steps
                    this.dragon.getJumpControl().jump();
                } else {
                    this.stuckTicks = 0;
                }
                this.stuckCheckDist = dist;
                this.stuckWindowTicks = 0;
            } else if (this.stuckTicks >= 16) {
                stuckPursuing = true;
            }
        } else {
            this.stuckWindowTicks = 0;
            this.stuckCheckDist = dist;
            this.stuckTicks = 0;
        }

        boolean targetElevated = this.elevatedTargetTicks >= 10;
        boolean playerFleeing = dist > WardenDragonBrain.MELEE_ZONE_RADIUS
                && (this.fleeTicks >= 10
                || this.ticksOutOfMelee >= 30
                || dist > WardenDragonBrain.RANGED_DISTANCE_THRESHOLD
                || targetElevated);

        return new WardenDragonBrain.TargetBehavior(
                playerFleeing, targetElevated, stuckPursuing, this.ticksOutOfMelee);
    }

    private void smoothFaceTarget(LivingEntity target, double dx, double dz, float maxTurnDeg) {
        this.dragon.lookAt(target, maxTurnDeg, maxTurnDeg);
        if (dx * dx + dz * dz > 1.0E-4D) {
            float desiredYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            applyDeadzonedBodyYaw(desiredYaw, maxTurnDeg, YAW_DEADZONE_DEG);
        }
    }

    private void applyDeadzonedBodyYaw(float desiredYaw, float maxTurnDeg, float deadzoneDeg) {
        float diff = Mth.wrapDegrees(desiredYaw - this.dragon.yBodyRot);
        if (Math.abs(diff) <= deadzoneDeg) {
            return;
        }
        float step = Mth.clamp(diff, -maxTurnDeg, maxTurnDeg);
        this.dragon.setYBodyRot(this.dragon.yBodyRot + step);
    }

    private boolean decideAndBegin(LivingEntity target, WardenDragonCombat combat,
                                   WardenDragonBrain brain,
                                   WardenDragonBrain.TargetBehavior behavior) {
        double distanceSqr = SkillTargetSelector.horizontalDistanceSqr(
                target.getBoundingBox(), this.dragon.position());
        double bodyBearing = this.bearingFrom(this.dragon.position(), target);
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
                candidate -> combat.isReady(candidate.clipName()),
                behavior);
        if (attack == null) {
            return false;
        }
        return this.begin(attack, target);
    }

    private boolean begin(WardenDragonAttack attack, LivingEntity target) {
        if (!this.dragon.startAttack(attack)) {
            return false;
        }
        if (attack.capturesTarget()) {
            this.dragon.captureImpactAnchor(target.position());
        }
        this.dragon.getNavigation().stop();
        return true;
    }

    private int countMeleeBand() {
        return this.dragon.level().getEntitiesOfClass(LivingEntity.class,
                this.dragon.getBoundingBox().inflate(MELEE_BAND_INFLATE),
                candidate -> candidate != this.dragon && candidate.isAlive()
                        && !candidate.isSpectator() && !candidate.isAlliedTo(this.dragon)).size();
    }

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

    /** Direct aggressive pursuit with lead intercept — ZERO orbiting or circling! */
    private void approach(LivingEntity target, double dx, double dz, double dist) {
        if (dist <= MELEE_ENGAGE_DISTANCE) {
            this.dragon.getNavigation().stop();
            return;
        }
        if (--this.repathCooldown > 0) {
            return;
        }
        this.repathCooldown = dist <= 18.0D ? REPATH_NEAR_TICKS : REPATH_FAR_TICKS;

        double destX = target.getX();
        double destZ = target.getZ();

        // Lead intercept when closing from > 6 blocks so the dragon cuts off fleeing players.
        if (dist > 6.0D) {
            double leadX = this.targetVelX * LEAD_SECONDS_TICKS;
            double leadZ = this.targetVelZ * LEAD_SECONDS_TICKS;
            double leadLen = Math.sqrt(leadX * leadX + leadZ * leadZ);
            if (leadLen > LEAD_MAX_BLOCKS) {
                double scale = LEAD_MAX_BLOCKS / leadLen;
                leadX *= scale;
                leadZ *= scale;
            }
            destX += leadX;
            destZ += leadZ;
        }

        // Pass the (predicted) target position directly to navigation because vanilla PathNavigation
        // completes paths at distance < bbWidth / 2 (3.75b). Early guard at line 287 halts pursuit at
        // MELEE_ENGAGE_DISTANCE (4.6b), avoiding stalling at 4.6 + 3.75 = 8.35b outside melee reach.
        this.dragon.getNavigation().moveTo(destX, target.getY(), destZ,
                this.dragon.currentBossPhase().approachSpeed());
    }

    private static boolean isValid(LivingEntity target) {
        return target != null && target.isAlive() && !target.isSpectator();
    }
}
