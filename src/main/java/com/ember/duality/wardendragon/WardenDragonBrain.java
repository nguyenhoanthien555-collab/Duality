package com.ember.duality.wardendragon;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The boss's combat controller: which skill the dragon reaches for next, and when it is allowed to
 * reach at all.
 *
 * <p>WHAT THIS IS. One instance per dragon, holding the decision state that survives a single attack -
 * the last attack used, the few before it, and the earliest age the next decision may happen - plus the
 * armed follow-up of a two-clip skill. Every decision is a pure function of those fields and the
 * situation the goal hands it: phase, distance, crowd, the target's bearing, cooldowns, clock. No
 * randomness, no scoring, no per-tick bookkeeping. The same inputs always produce the same attack,
 * which is what makes the rotation testable without a world and reproducible when a fight needs
 * debugging.
 *
 * <p>WHAT REPLACED THE SLICE SELECTOR. Phase 5's {@code WardenDragonAttack.select} walked four attacks
 * in order and took the first that reached and was ready. The kit has twenty-one now, and "first in
 * declaration order" is no longer enough: it would open with the same bite every fight, answer a crowd
 * and a single player identically, and never reach the skills at the end of the declaration order. The
 * same walk survives here, wrapped in the rules the boss needs - chains, crowd priority, rear
 * priority, cadence, and the two honesty rules below - and the walk order is still the enum's
 * declaration order, so the Phase 5 contract ("no spam, no repetition, every attack exercised") is
 * preserved rather than replaced.
 *
 * <p>SELECTION NEVER SWINGS AT NOTHING. An attack is selectable only when the target actually stands
 * inside the attack's arc: {@link #usable} applies the same angular test {@link WardenDragonHitVolume}
 * applies at impact time, so a frontal target can no longer be answered with a hind claw the way it
 * once was, and a flanker can no longer be bitten. Selection and damage cannot disagree about shape,
 * because they read the same bearing and the same authored arc.
 *
 * <p>THE ROTATION REMEMBERS. The walk skips the last {@link #RECENT_MEMORY} attacks before it will
 * repeat one, so the melee loop the declaration-order walk used to fall into - claw, claw, bite, back
 * to the first claw, forever - now has to move through the kit to come back around. A second pass
 * ignoring the memory guarantees the walk never starves when fewer attacks than that are usable at
 * all; the chains, the crowd answer and the rear answers keep their authored policies, because a
 * combo is a rhythm, not a repetition.
 *
 * <p>THE THREE GATES, IN ORDER. A chain fires only while the cadence is still counting - the moment
 * the cadence elapses, the general rotation takes over and the chain's chance is gone, so a combo is a
 * rhythm, not a right. The cadence gate then blocks every non-chain decision until the last attack's
 * clip and gap have been paid: the dragon is deliberately idle sometimes, because the punish window
 * the machine's {@code RECOVERY} state opens is a promise to the player, not dead time. And a
 * follow-up-only attack is never selected at all - the dive impact exists solely as the second half of
 * its own wind-up, and the brain pretending otherwise would break the telegraph the wind-up just made.
 *
 * <p>PHASES GATE THE KIT, NOT THE DRAGON. An attack declares the first phase whose rotation may
 * select it ({@link WardenDragonAttack#minPhase}), and the brain compares against the current phase.
 * Phase escalation relieves cadence and quickens approach through {@link WardenDragonBossPhase}; it
 * never relaxes the per-clip cooldowns, which stay the machine's own and are never shortened.
 *
 * <p>NO MINECRAFT. Like {@link WardenDragonCombat}, this class is plain integers, enums and a
 * predicate, so the whole decision surface is unit-tested without a {@code Level}. The goal gathers
 * the situation; this class decides; the entity executes.
 */
public final class WardenDragonBrain {

    /**
     * The authored chains: attack to the attack that may follow it without waiting out the cadence. A
     * chain is the readable combo - claw, claw, bite - and the rear answer running its left-right
     * course. Each fires only while the cadence is still counting and only if the partner is off
     * cooldown and in range, so a chain is never a loop and never an infinite assault.
     */
    private static final Map<WardenDragonAttack, WardenDragonAttack> CHAIN_SUCCESSORS =
            buildChains();

    /**
     * Apex Phase-4 chain combos unlocked strictly at {@link WardenDragonBossPhase#PHASE_4},
     * preserving Phases 1–3 cadence &amp; chain behavior while making the final stand exhilarating.
     */
    private static final Map<WardenDragonAttack, WardenDragonAttack> APEX_PHASE4_CHAINS =
            buildApexPhase4Chains();

    /**
     * The rear answers, in the order the brain reaches for them when the target is behind the dragon.
     * A subset of the kit rather than a flag on every attack, because "answers a flank" is a selection
     * policy, not a property of the volume - the same tail sweep is a rotation attack when nothing is
     * behind the dragon.
     */
    private static final WardenDragonAttack[] REAR_ANSWERS = {
            WardenDragonAttack.TAIL_SWEEP_L, WardenDragonAttack.TAIL_SWEEP_R,
            WardenDragonAttack.HIND_CLAW_L, WardenDragonAttack.HIND_CLAW_R};

    /**
     * Attacks that exist only as the second half of another skill's chain. Built from the kit's own
     * declarations, so a new two-clip skill maintains the rule by existing.
     */
    private static final Set<WardenDragonAttack> FOLLOW_UP_ONLY = buildFollowUpOnly();

    /**
     * How many eligible targets in the melee band make the wing slam the answer. Two, not three: a
     * boss that only respects crowds once three players stand in it never respects a pair, which is
     * most of the pairs that will ever stand in it.
     */
    private static final int CROWD_THRESHOLD = 2;

    /**
     * The shortest cross-attack gap the cadence is ever allowed to pay, after phase relief. The floor
     * exists so a late phase's relief cannot reduce the decision gap to nothing - a dragon that
     * decides every tick is a dragon with no rhythm, whatever the phase.
     */
    private static final int MIN_DECISION_GAP_TICKS = 16;

    /** Inside this horizontal distance (and not elevated) the dragon fights strictly melee. */
    public static final double MELEE_ZONE_RADIUS = 8.0D;

    /** Beyond this horizontal distance ranged punishers unlock unconditionally. */
    public static final double RANGED_DISTANCE_THRESHOLD = 16.0D;

    /** Target movement/positioning snapshot supplied by {@link WardenDragonAttackGoal}. */
    public record TargetBehavior(
            boolean playerFleeing,
            boolean targetElevated,
            boolean stuckPursuing,
            int ticksOutOfMelee) {
        public static final TargetBehavior MELEE_ENGAGED = new TargetBehavior(false, false, false, 0);
    }

    private static final WardenDragonAttack[] GAP_CLOSERS = {
            WardenDragonAttack.DASH,
            WardenDragonAttack.DIVE_RISE
    };

    private static final WardenDragonAttack[] RANGED_PUNISHERS = {
            WardenDragonAttack.SCULK_TENDRIL_CAST,
            WardenDragonAttack.SONIC_ROAR,
            WardenDragonAttack.ELEMENTAL_BREATH,
            WardenDragonAttack.CRYSTAL_ERUPTION
    };

    /**
     * How far around the body, in degrees off the facing, a target still counts as a flanker for the
     * rear answers. The rear pool's own arcs begin at 120 degrees, but the <em>answer</em> gate is the
     * old rear dot threshold ({@code REAR_DOT = -0.25}, which is 104.48 degrees off the facing)
     * expressed as the bearing the goal already computes: a target merely off to the side is not the
     * tail's business, and the dragon turns for it instead.
     */
    static final double REAR_BEARING_DEGREES = 104.5;

    /**
     * Below this squared horizontal distance a target has no direction from the dragon at all, and
     * every arc covers it - the same epsilon {@link WardenDragonHitVolume} applies, so a target
     * standing inside the dragon's own box is selectable for and hit by every attack.
     */
    private static final double NO_DIRECTION_SQR = 1.0e-4;

    /**
     * How many of the most recent attacks the rotation walk skips before it will repeat one: one
     * authored combo course. Deep enough that the claw chain cannot orbit back to its own opening,
     * shallow enough that a kit with three usable attacks still works - and the second pass keeps even
     * that case from starving.
     */
    private static final int RECENT_MEMORY = 3;

    private WardenDragonAttack lastUsed;

    /**
     * The last {@link #RECENT_MEMORY} attacks that began, most recent first. The rotation's variety
     * rule: the walk's first pass skips anything in here. A fixed ring, not a growing list, because
     * memory that grows with the fight is a leak with a game-design justification.
     */
    private final WardenDragonAttack[] recent = new WardenDragonAttack[RECENT_MEMORY];

    /**
     * The {@link WardenDragonCombat#age()} at which the next non-chain decision may happen.
     *
     * <p>This is the cross-attack cadence. The machine's cooldown is per clip, so without this the
     * dragon would round-robin the whole kit back to back and never be idle - which would delete the
     * punish window that {@code WardenDragonState#RECOVERY} exists to be. Measured against the
     * machine's own clock rather than a private tick counter, so there is one clock in the system.
     */
    private int nextDecisionAge;

    /**
     * The clip the entity must start the tick the running attack's clip releases, or null. Armed by
     * {@link #onAttackBegan} from the attack's own declaration, consumed by the entity, and cleared by
     * anything that ends the sequence early - a phase transition cutting the wind-up short, or death.
     */
    private String pendingFollowUpClip;

    /**
     * The attack the dragon should start now, or null if it should not start one.
     *
     * @param phase              the encounter phase, which gates the kit and relieves the cadence
     * @param targetDistanceSqr  squared horizontal distance from the dragon to the target's box
     * @param bbWidth            the dragon's collision box width
     * @param targetsInMeleeBand eligible living things inside the wing slam's band, the dragon excluded
     * @param targetBearingDegrees where the target stands around the dragon's body, in degrees off its
     *                            facing: 0 dead ahead, negative to its left, positive to its right,
     *                            180 dead behind. The same convention {@code axisOffsetDegrees} uses,
     *                            so the two compare directly; wrapped to atan2's range by the gather.
     * @param age                the machine's clock, which the cadence gate reads
     * @param ready              whether an attack is off its per-clip cooldown
     */
    public WardenDragonAttack decide(WardenDragonBossPhase phase, double targetDistanceSqr,
                                     double bbWidth, int targetsInMeleeBand,
                                     double targetBearingDegrees, int age,
                                     Predicate<WardenDragonAttack> ready) {
        return this.decide(phase, targetDistanceSqr, targetBearingDegrees,
                targetDistanceSqr, targetBearingDegrees, bbWidth, targetsInMeleeBand, age, ready);
    }

    /**
     * Full decision entry point separating body-origin geometry from mouth-origin geometry so
     * {@link WardenDragonAttack#emitsFromMouth()} skills test reach and bearing from the snout
     * point where damage and beams actually originate.
     */
    public WardenDragonAttack decide(WardenDragonBossPhase phase,
                                     double targetDistanceSqr,
                                     double targetBearingDegrees,
                                     double mouthDistanceSqr,
                                     double mouthBearingDegrees,
                                     double bbWidth, int targetsInMeleeBand,
                                     int age,
                                     Predicate<WardenDragonAttack> ready) {
        return this.decide(phase, targetDistanceSqr, targetBearingDegrees,
                mouthDistanceSqr, mouthBearingDegrees, bbWidth, targetsInMeleeBand,
                age, ready, TargetBehavior.MELEE_ENGAGED);
    }

    /**
     * Full Predator AI decision entry point enforcing three explicit combat modes:
     * <ol>
     *   <li><b>Melee ({@code <= 8.0b} &amp; not elevated):</b> strictly locks out all ranged skills.</li>
     *   <li><b>Active Pursuit ({@code 8.0..16.0b} &amp; not fleeing/elevated/stuck):</b> sprints in
     *       and uses gap-closers only; ranged skills remain locked.</li>
     *   <li><b>Anti-Kite / Ranged Punish (fleeing, elevated, stuck, or {@code > 16.0b}):</b> prefers
     *       gap-closers first when reachable, then unlocks ranged punishers.</li>
     * </ol>
     */
    public WardenDragonAttack decide(WardenDragonBossPhase phase,
                                     double targetDistanceSqr,
                                     double targetBearingDegrees,
                                     double mouthDistanceSqr,
                                     double mouthBearingDegrees,
                                     double bbWidth, int targetsInMeleeBand,
                                     int age,
                                     Predicate<WardenDragonAttack> ready,
                                     TargetBehavior behavior) {
        TargetBehavior ctx = behavior != null ? behavior : TargetBehavior.MELEE_ENGAGED;
        if (this.pendingFollowUpClip != null) {
            return null;
        }

        double distance = Math.sqrt(Math.max(0.0D, targetDistanceSqr));
        boolean inMeleeMode = distance <= MELEE_ZONE_RADIUS && !ctx.targetElevated();
        boolean inPunishMode = ctx.playerFleeing() || distance > RANGED_DISTANCE_THRESHOLD
                || ctx.targetElevated() || ctx.stuckPursuing();

        WardenDragonAttack chained = chainedSuccessor(phase, targetDistanceSqr, targetBearingDegrees,
                mouthDistanceSqr, mouthBearingDegrees, bbWidth, age, ready);
        if (chained != null) {
            return chained;
        }

        if (age < this.nextDecisionAge) {
            return null;
        }

        // Mode 3: Anti-Kite / Fleeing / Elevated / Stuck -> Gap-closers first, then Ranged Punishers.
        if (inPunishMode) {
            if (!ctx.targetElevated() && distance <= 18.0D) {
                WardenDragonAttack gap = firstUsable(GAP_CLOSERS, phase, targetDistanceSqr,
                        targetBearingDegrees, mouthDistanceSqr, mouthBearingDegrees, bbWidth, ready);
                if (gap != null) {
                    return gap;
                }
            }
            WardenDragonAttack ranged = firstUsable(RANGED_PUNISHERS, phase, targetDistanceSqr,
                    targetBearingDegrees, mouthDistanceSqr, mouthBearingDegrees, bbWidth, ready);
            if (ranged != null) {
                return ranged;
            }
            if (!inMeleeMode) {
                return null;
            }
        }

        // Mode 2: Active Pursuit (8..16b, player NOT fleeing) -> ONLY gap-closers; NO ranged spam!
        if (!inMeleeMode) {
            return firstUsable(GAP_CLOSERS, phase, targetDistanceSqr, targetBearingDegrees,
                    mouthDistanceSqr, mouthBearingDegrees, bbWidth, ready);
        }

        // Mode 1: Strict Melee (<= 8.0b, not elevated) -> HARD BLOCK all ranged skills!
        if (phase.atLeast(WardenDragonBossPhase.WRATH) && targetsInMeleeBand >= CROWD_THRESHOLD) {
            WardenDragonAttack sweep = usable(WardenDragonAttack.PUNISHMENT_SWEEP, phase,
                    targetDistanceSqr, targetBearingDegrees, mouthDistanceSqr, mouthBearingDegrees,
                    bbWidth, ready)
                            ? WardenDragonAttack.PUNISHMENT_SWEEP : null;
            if (sweep != null) {
                return sweep;
            }
        }

        if (Math.abs(targetBearingDegrees) >= REAR_BEARING_DEGREES) {
            WardenDragonAttack rear = firstUsable(REAR_ANSWERS, phase, targetDistanceSqr,
                    targetBearingDegrees, mouthDistanceSqr, mouthBearingDegrees, bbWidth, ready);
            if (rear != null) {
                return rear;
            }
        }

        WardenDragonAttack[] all = WardenDragonAttack.values();
        int start = this.lastUsed == null ? 0 : (this.lastUsed.ordinal() + 1) % all.length;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < all.length; i++) {
                WardenDragonAttack candidate = all[(start + i) % all.length];
                if (candidate.isRangedPunish()) {
                    continue;
                }
                if (candidate == this.lastUsed
                        || (pass == 0 && this.isInRecentMemory(candidate))) {
                    continue;
                }
                if (usable(candidate, phase, targetDistanceSqr, targetBearingDegrees,
                        mouthDistanceSqr, mouthBearingDegrees, bbWidth, ready)) {
                    return candidate;
                }
            }
        }

        if (this.lastUsed != null
                && !this.lastUsed.isRangedPunish()
                && usable(this.lastUsed, phase, targetDistanceSqr, targetBearingDegrees,
                        mouthDistanceSqr, mouthBearingDegrees, bbWidth, ready)) {
            return this.lastUsed;
        }
        return null;
    }

    /**
     * Whether the goal should gather the decision situation at all this tick. The gather is one bounded
     * entity query; the gate keeps it off the per-tick path entirely on ticks where no decision and no
     * chain could possibly use it.
     */
    public boolean mayDecideOrChain(int age) {
        if (this.pendingFollowUpClip != null) {
            return false;
        }
        return age >= this.nextDecisionAge
                || (this.lastUsed != null && CHAIN_SUCCESSORS.containsKey(this.lastUsed));
    }

    /**
     * Records that {@code attack} began, which is the only writer of the brain's state: the cadence
     * restarts from the new attack's own clip and relieved gap, the rotation resumes one past it, and a
     * declared follow-up arms.
     *
     * <p>Cadence relief never shortens the per-clip cooldown the machine holds - only the idle between
     * different attacks - and never below {@link #MIN_DECISION_GAP_TICKS}.
     */
    public void onAttackBegan(WardenDragonAttack attack, int age, WardenDragonBossPhase phase) {
        this.lastUsed = attack;
        for (int i = this.recent.length - 1; i > 0; i--) {
            this.recent[i] = this.recent[i - 1];
        }
        this.recent[0] = attack;
        int gap = Math.max(MIN_DECISION_GAP_TICKS,
                attack.cooldownGapTicks() - phase.cadenceReliefTicks());
        this.nextDecisionAge = age + attack.clip().lengthTicks() + 1 + gap;
        this.pendingFollowUpClip = attack.followUpClip();
    }

    /** The armed follow-up clip, or null. Peek, not poll: the entity clears it when it consumes it. */
    public String pendingFollowUpClip() {
        return this.pendingFollowUpClip;
    }

    /**
     * Clears the armed follow-up. Called when the entity starts it, and by anything that ends the
     * sequence early - a phase transition that cuts the wind-up, a stagger that replaces it, or death -
     * because a follow-up that survives its own sequence is a dive impact waiting to fire out of nowhere.
     */
    public void clearPendingFollowUp() {
        this.pendingFollowUpClip = null;
    }

    /** The last attack that began. The rotation's resume point; it survives retargeting. */
    public WardenDragonAttack lastUsed() {
        return this.lastUsed;
    }

    /** The earliest age a non-chain decision may happen. Exposed for the cadence tests. */
    public int nextDecisionAge() {
        return this.nextDecisionAge;
    }

    /** Immutable snapshot of the recent-attack ring (most recent first) for NBT persistence. */
    public java.util.List<WardenDragonAttack> snapshotRecent() {
        java.util.List<WardenDragonAttack> out = new java.util.ArrayList<>(this.recent.length);
        for (WardenDragonAttack attack : this.recent) {
            if (attack != null) {
                out.add(attack);
            }
        }
        return java.util.List.copyOf(out);
    }

    /** Restores persisted brain memory on NBT load. Follow-ups are deliberately never restored. */
    public void restore(WardenDragonAttack savedLastUsed,
                        java.util.List<WardenDragonAttack> savedRecent,
                        int savedNextDecisionAge) {
        this.lastUsed = savedLastUsed;
        java.util.Arrays.fill(this.recent, null);
        if (savedRecent != null) {
            int limit = Math.min(this.recent.length, savedRecent.size());
            for (int i = 0; i < limit; i++) {
                this.recent[i] = savedRecent.get(i);
            }
        }
        this.nextDecisionAge = Math.max(0, savedNextDecisionAge);
        this.pendingFollowUpClip = null;
    }

    /**
     * The chain partner, or null. A chain only exists while the cadence is still counting - once it
     * elapses, the rotation takes over and the partner loses its privilege - and only if the partner
     * is usable right now: off cooldown, in selection range, legal in this phase, and aimed at a
     * target standing inside its arc.
     */
    private WardenDragonAttack chainedSuccessor(WardenDragonBossPhase phase, double targetDistanceSqr,
                                                double targetBearingDegrees, double mouthDistanceSqr,
                                                double mouthBearingDegrees, double bbWidth,
                                                int age, Predicate<WardenDragonAttack> ready) {
        if (this.lastUsed == null || age >= this.nextDecisionAge) {
            return null;
        }
        WardenDragonAttack partner = CHAIN_SUCCESSORS.get(this.lastUsed);
        if (partner == null && phase != null && phase.atLeast(WardenDragonBossPhase.ENRAGED)) {
            partner = APEX_PHASE4_CHAINS.get(this.lastUsed);
        }
        return partner != null
                && usable(partner, phase, targetDistanceSqr, targetBearingDegrees,
                        mouthDistanceSqr, mouthBearingDegrees, bbWidth, ready)
                ? partner : null;
    }

    /** The first usable attack of {@code pool}, walking from one past the last used. */
    private WardenDragonAttack firstUsable(WardenDragonAttack[] pool, WardenDragonBossPhase phase,
                                           double targetDistanceSqr, double targetBearingDegrees,
                                           double mouthDistanceSqr, double mouthBearingDegrees,
                                           double bbWidth, Predicate<WardenDragonAttack> ready) {
        int start = 0;
        if (this.lastUsed != null) {
            for (int i = 0; i < pool.length; i++) {
                if (pool[i] == this.lastUsed) {
                    start = (i + 1) % pool.length;
                    break;
                }
            }
        }
        for (int i = 0; i < pool.length; i++) {
            WardenDragonAttack candidate = pool[(start + i) % pool.length];
            if (usable(candidate, phase, targetDistanceSqr, targetBearingDegrees,
                    mouthDistanceSqr, mouthBearingDegrees, bbWidth, ready)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Whether an attack may be chosen right now: legal in this phase, not a follow-up-only half, off
     * its per-clip cooldown, within its own selection reach, and - the honesty rule - aimed at a
     * target standing inside its arc. Mouth-emitted attacks evaluate distance and bearing from the
     * snout origin so selection agrees with impact and VFX.
     */
    private static boolean usable(WardenDragonAttack attack, WardenDragonBossPhase phase,
                                  double targetDistanceSqr, double targetBearingDegrees,
                                  double mouthDistanceSqr, double mouthBearingDegrees,
                                  double bbWidth, Predicate<WardenDragonAttack> ready) {
        if (FOLLOW_UP_ONLY.contains(attack) || !phase.atLeast(attack.minPhase())) {
            return false;
        }
        if (!ready.test(attack)) {
            return false;
        }
        double effectiveDistanceSqr = attack.emitsFromMouth() ? mouthDistanceSqr : targetDistanceSqr;
        double effectiveBearing = attack.emitsFromMouth() ? mouthBearingDegrees : targetBearingDegrees;
        // A target with no direction from the origin is inside every arc, exactly as the impact
        // volume treats it; everything else must fit the attack's own arc.
        if (effectiveDistanceSqr > NO_DIRECTION_SQR && !arcCovers(attack, effectiveBearing)) {
            return false;
        }
        double reach = attack.selectionReach(bbWidth);
        return effectiveDistanceSqr <= reach * reach;
    }

    /**
     * Whether the attack's authored arc contains a target at {@code targetBearingDegrees} - the same
     * angular test {@link WardenDragonHitVolume} applies at impact time, so selection and damage
     * cannot disagree about shape. Plain math, no {@code Mth}: the brain stays Minecraft-free.
     */
    private static boolean arcCovers(WardenDragonAttack attack, double targetBearingDegrees) {
        if (attack.isRadial()) {
            return true;
        }
        double delta = Math.abs(targetBearingDegrees - attack.axisOffsetDegrees());
        if (delta > 180.0) {
            delta = 360.0 - delta;
        }
        // The dot threshold as an angle: the arc accepts bearings within acos(arcDot) of its axis.
        // Clamped because an author may tighten a lane past perfectly-forward, and acos must not
        // throw for it.
        double halfWidth = Math.toDegrees(Math.acos(Math.min(1.0, attack.arcDot())));
        return delta <= halfWidth;
    }

    /** Whether {@code attack} is one of the last {@link #RECENT_MEMORY} that began. */
    private boolean isInRecentMemory(WardenDragonAttack attack) {
        for (WardenDragonAttack remembered : this.recent) {
            if (remembered == attack) {
                return true;
            }
        }
        return false;
    }

    private static Map<WardenDragonAttack, WardenDragonAttack> buildChains() {
        Map<WardenDragonAttack, WardenDragonAttack> chains = new EnumMap<>(WardenDragonAttack.class);
        chains.put(WardenDragonAttack.CLAW_L, WardenDragonAttack.CLAW_R);
        chains.put(WardenDragonAttack.CLAW_R, WardenDragonAttack.BITE);
        chains.put(WardenDragonAttack.HIND_CLAW_L, WardenDragonAttack.HIND_CLAW_R);
        chains.put(WardenDragonAttack.TAIL_SWEEP_L, WardenDragonAttack.TAIL_SWEEP_R);
        return java.util.Collections.unmodifiableMap(chains);
    }

    private static Map<WardenDragonAttack, WardenDragonAttack> buildApexPhase4Chains() {
        Map<WardenDragonAttack, WardenDragonAttack> chains = new EnumMap<>(WardenDragonAttack.class);
        chains.put(WardenDragonAttack.DASH, WardenDragonAttack.GROUND_POUND);
        chains.put(WardenDragonAttack.TAIL_SWEEP_R, WardenDragonAttack.SONIC_ROAR);
        chains.put(WardenDragonAttack.CRYSTAL_ERUPTION, WardenDragonAttack.DIVE_RISE);
        return java.util.Collections.unmodifiableMap(chains);
    }

    private static Set<WardenDragonAttack> buildFollowUpOnly() {
        Set<WardenDragonAttack> followUps = EnumSet.noneOf(WardenDragonAttack.class);
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            WardenDragonAttack second = WardenDragonAttack.byClip(attack.followUpClip());
            if (second != null) {
                followUps.add(second);
            }
        }
        return java.util.Collections.unmodifiableSet(followUps);
    }
}
