package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

/**
 * The boss's decision surface, tested without a world because the brain holds none.
 *
 * <p>Every property that makes the rotation fair lives here: the cadence that guarantees idle the
 * player can punish, the chains that only fire while the cadence is still counting, the crowd and
 * rear answers that fire for what they claim to answer, the follow-up half that nothing may select,
 * the rotation walk that reaches every attack rather than camp on the first usable one, and the two
 * honesty rules of the AI pass - the arc test that keeps selection from swinging at a target the
 * attack cannot contain, and the recent memory that keeps the claw course from becoming the whole
 * fight.
 */
class WardenDragonBrainTest {

    private static final double BB_WIDTH = 7.5;

    /** Everything off cooldown. */
    private static final Predicate<WardenDragonAttack> ALWAYS_READY = attack -> true;

    @Test
    void firstDecisionIsTheBiteAndTheRotationWalksTheDeclaration() {
        WardenDragonBrain brain = new WardenDragonBrain();
        assertSame(WardenDragonAttack.BITE, decide(brain, WardenDragonBossPhase.AWAKENED, 0.0, 100));
        // Pure function of its inputs: the same situation decides the same way twice.
        assertSame(WardenDragonAttack.BITE, decide(brain, WardenDragonBossPhase.AWAKENED, 0.0, 100));

        brain.onAttackBegan(WardenDragonAttack.BITE, 100, WardenDragonBossPhase.AWAKENED);
        assertSame(WardenDragonAttack.BITE, brain.lastUsed());
        assertEquals(100 + 48 + 1 + (18 - 2), brain.nextDecisionAge(),
                "The bite's clip plus its relieved gap (18 - 2), from the machine's clock");
        assertNull(brain.pendingFollowUpClip());
        assertSame(WardenDragonAttack.CLAW_L,
                decide(brain, WardenDragonBossPhase.AWAKENED, 0.0, 165),
                "The rotation resumes one past the last attack used");
    }

    @Test
    void cadenceGatesNonChainDecisionsUntilTheClipAndGapArePaid() {
        WardenDragonBrain brain = new WardenDragonBrain();
        brain.onAttackBegan(WardenDragonAttack.BITE, 100, WardenDragonBossPhase.AWAKENED);

        assertNull(decide(brain, WardenDragonBossPhase.AWAKENED, 0.0, 164),
                "The bite has no chain, so nothing may be decided before the cadence elapses");
        assertFalse(brain.mayDecideOrChain(164));
        assertTrue(brain.mayDecideOrChain(165));
        assertNotNull(decide(brain, WardenDragonBossPhase.AWAKENED, 0.0, 165));
    }

    @Test
    void chainsFireInsideTheCadenceOnlyWhileThePartnerIsUsable() {
        WardenDragonBrain brain = new WardenDragonBrain();
        brain.onAttackBegan(WardenDragonAttack.CLAW_L, 0, WardenDragonBossPhase.AWAKENED);
        assertEquals(0 + 56 + 1 + (18 - 2), brain.nextDecisionAge());
        assertTrue(brain.mayDecideOrChain(10), "A chain is worth gathering the situation for");

        assertSame(WardenDragonAttack.CLAW_R,
                decide(brain, WardenDragonBossPhase.AWAKENED, 1.0, 10),
                "The claw chain fires without waiting out the cadence");

        // The same brain, the same tick, but the partner is cooling: the chain does not fire and the
        // cadence still blocks everything else.
        Set<WardenDragonAttack> withoutClawR =
                EnumSet.complementOf(EnumSet.of(WardenDragonAttack.CLAW_R));
        assertNull(brain.decide(WardenDragonBossPhase.AWAKENED, 1.0, BB_WIDTH, 0, 0.0, 10,
                withoutClawR::contains));

        // The partner is ready but out of its reach: still no chain, and still no decision.
        assertNull(decide(brain, WardenDragonBossPhase.AWAKENED, 8.0 * 8.0, 10));

        // And once the cadence has elapsed, the chain loses its privilege to the rotation: the same
        // cooling claw that made the chain impossible at tick 10 does not stop the brain deciding at
        // all - the walk simply resumes past it, and past the rear arcs a frontal target does not
        // stand in, to the first honest frontal answer.
        assertSame(WardenDragonAttack.GROUND_POUND,
                brain.decide(WardenDragonBossPhase.AWAKENED, 1.0, BB_WIDTH, 0, 0.0, 75,
                        withoutClawR::contains),
                "A chain is a rhythm inside the cadence, not a right that outlives it");
    }

    @Test
    void theAuthoredChainsAreTheClawCourseAndTheRearCourse() {
        // The frontal course, decided for a target standing in front of the dragon.
        for (WardenDragonAttack[] chain : new WardenDragonAttack[][] {
                {WardenDragonAttack.CLAW_L, WardenDragonAttack.CLAW_R},
                {WardenDragonAttack.CLAW_R, WardenDragonAttack.BITE}}) {
            WardenDragonBrain brain = new WardenDragonBrain();
            brain.onAttackBegan(chain[0], 0, WardenDragonBossPhase.AWAKENED);
            assertSame(chain[1], decide(brain, WardenDragonBossPhase.AWAKENED, 0.0, 10),
                    chain[0] + " chains into " + chain[1]);
        }

        // The rear course, decided for a target standing behind the dragon: the partners are rear
        // arcs, so the chain only exists where the chain can actually land. One block out, not
        // point-zero - inside the no-direction epsilon every arc covers and the assertion would be
        // testing nothing.
        for (WardenDragonAttack[] chain : new WardenDragonAttack[][] {
                {WardenDragonAttack.HIND_CLAW_L, WardenDragonAttack.HIND_CLAW_R},
                {WardenDragonAttack.TAIL_SWEEP_L, WardenDragonAttack.TAIL_SWEEP_R}}) {
            WardenDragonBrain brain = new WardenDragonBrain();
            brain.onAttackBegan(chain[0], 0, WardenDragonBossPhase.AWAKENED);
            assertSame(chain[1], brain.decide(WardenDragonBossPhase.AWAKENED, 1.0, BB_WIDTH, 0,
                    180.0, 10, ALWAYS_READY),
                    chain[0] + " chains into " + chain[1] + " for a flanker");
        }

        // The bite and the ground pound end their courses: no chain loops and none is invented.
        for (WardenDragonAttack ender : new WardenDragonAttack[] {
                WardenDragonAttack.BITE, WardenDragonAttack.GROUND_POUND}) {
            WardenDragonBrain brain = new WardenDragonBrain();
            brain.onAttackBegan(ender, 0, WardenDragonBossPhase.AWAKENED);
            assertNull(decide(brain, WardenDragonBossPhase.AWAKENED, 0.0, 10),
                    ender + " has no successor to chain into");
        }
    }

    @Test
    void aCrowdEarnsTheWingSlamFromWrathOnwardAndOnlyForACrowd() {
        // Not before Wrath exists, and not for a single player's company.
        assertSame(WardenDragonAttack.BITE, decide(new WardenDragonBrain(),
                WardenDragonBossPhase.AWAKENED, 0.0, 100, 5, 0.0));
        assertSame(WardenDragonAttack.BITE, decide(new WardenDragonBrain(),
                WardenDragonBossPhase.WRATH, 0.0, 100, 1, 0.0));

        WardenDragonBrain brain = new WardenDragonBrain();
        assertSame(WardenDragonAttack.PUNISHMENT_SWEEP,
                decide(brain, WardenDragonBossPhase.WRATH, 0.0, 100, 2, 0.0),
                "Two in the melee band is a crowd");

        // Beyond melee band (10b), Predator AI opens with a gap-closer (DASH) when not fleeing.
        assertSame(WardenDragonAttack.DASH,
                decide(new WardenDragonBrain(), WardenDragonBossPhase.WRATH,
                        10.0 * 10.0, 100, 2, 0.0),
                "Beyond melee band Predator AI sprints/gap-closes rather than casting ranged");

        // And the crowd answer outranks the rotation: with the bite just used and the cadence paid,
        // a crowd gets the wing slam, not the next claw in line.
        WardenDragonBrain afterBite = new WardenDragonBrain();
        afterBite.onAttackBegan(WardenDragonAttack.BITE, 0, WardenDragonBossPhase.WRATH);
        assertSame(WardenDragonAttack.PUNISHMENT_SWEEP,
                decide(afterBite, WardenDragonBossPhase.WRATH, 0.0, 1_000, 2, 0.0));
    }

    @Test
    void aFlankerMeetsTheTailAndHindClawsBeforeTheDragonTurns() {
        WardenDragonBrain brain = new WardenDragonBrain();
        assertSame(WardenDragonAttack.TAIL_SWEEP_L,
                brain.decide(WardenDragonBossPhase.AWAKENED, 5.0 * 5.0, BB_WIDTH, 0, 180.0, 100,
                        ALWAYS_READY),
                "A flanker meets the tail first");

        // The rear pool walks from one past the last rear answer used: with the left tail spent and
        // the right cooling, the hind claw is the answer rather than a repeat. Age 200 is past the
        // tail's own cadence (72 + 1 + 30), so this is the rear pool and not the tail's chain.
        WardenDragonBrain afterTail = new WardenDragonBrain();
        afterTail.onAttackBegan(WardenDragonAttack.TAIL_SWEEP_L, 0, WardenDragonBossPhase.AWAKENED);
        Set<WardenDragonAttack> withoutTailR =
                EnumSet.complementOf(EnumSet.of(WardenDragonAttack.TAIL_SWEEP_R));
        assertSame(WardenDragonAttack.HIND_CLAW_L,
                afterTail.decide(WardenDragonBossPhase.AWAKENED, 5.0 * 5.0, BB_WIDTH, 0, 180.0,
                        200, withoutTailR::contains));

        // With the whole rear pool cooling, the rotation takes over - and a frontal attack is not an
        // answer for a target standing behind the dragon, so what the rotation reaches for is the
        // radial slam while the goal turns the body. The kit does not lock because a flanker chose
        // the wrong side, and it does not swing at nothing either.
        Set<WardenDragonAttack> noRearAnswers = EnumSet.complementOf(EnumSet.of(
                WardenDragonAttack.TAIL_SWEEP_L, WardenDragonAttack.TAIL_SWEEP_R,
                WardenDragonAttack.HIND_CLAW_L, WardenDragonAttack.HIND_CLAW_R));
        assertSame(WardenDragonAttack.GROUND_POUND,
                new WardenDragonBrain().decide(WardenDragonBossPhase.AWAKENED, 3.0 * 3.0, BB_WIDTH,
                        0, 180.0, 100, noRearAnswers::contains),
                "Past the rear pool the radial is the honest answer for a flanker");
    }

    @Test
    void theDiveImpactIsNeverSelectedAndTheRotationStarvesNothing() {
        // Arc-honest selection splits the kit into two pools: a frontal target reaches everything
        // but the rear arcs, a rear target reaches the rear course through the rear answer. Together
        // the two walks must still cover every selectable attack exactly once - the Phase 5
        // contract, now with the arcs telling the truth.
        Set<WardenDragonAttack> frontal = rotationWalk(0.0);
        Set<WardenDragonAttack> rear = rotationWalk(180.0);

        assertEquals(EnumSet.of(WardenDragonAttack.HIND_CLAW_L, WardenDragonAttack.HIND_CLAW_R,
                WardenDragonAttack.TAIL_SWEEP_L, WardenDragonAttack.TAIL_SWEEP_R), rear,
                "The rear bearing reaches the rear course");
        // In v3.1.0 Predator AI, melee mode strictly locks out the 4 ranged punishers (SONIC_ROAR,
        // ELEMENTAL_BREATH, SCULK_TENDRIL_CAST, CRYSTAL_ERUPTION) -> 16 - 4 = 12 frontal melee attacks.
        assertEquals(12, frontal.size(),
                "Melee mode reaches the 12 non-rear non-ranged attacks");

        Set<WardenDragonAttack> everything = new HashSet<>(frontal);
        everything.addAll(rear);
        assertEquals(WardenDragonAttack.values().length - 5, everything.size(),
                "Melee + rear cover all 16 non-ranged selectable attacks (excluding DIVE_IMPACT and 4 ranged)");
    }

    /**
     * Runs the rotation as the fight's most permissive situation plays it: the given bearing,
     * Enraged, everything ready, point-blank, each decision after the last cadence has long elapsed -
     * the pure rotation walk. The dive's armed follow-up is consumed the way the entity consumes it
     * the tick the wind-up releases.
     */
    private static Set<WardenDragonAttack> rotationWalk(double bearingDegrees) {
        WardenDragonBrain brain = new WardenDragonBrain();
        Set<WardenDragonAttack> chosen = new HashSet<>();
        WardenDragonAttack previous = null;
        for (int i = 0; i < WardenDragonAttack.values().length; i++) {
            WardenDragonAttack decision = brain.decide(WardenDragonBossPhase.ENRAGED, 1.0, BB_WIDTH,
                    0, bearingDegrees, 10_000 + 1_000 * i, ALWAYS_READY);
            assertNotNull(decision, "The rotation never runs out of kit");
            assertNotSame(WardenDragonAttack.DIVE_IMPACT, decision,
                    "The dive impact exists only as its own wind-up's second half");
            if (previous != null) {
                assertNotSame(previous, decision, "No immediate repeat while anything else is usable");
            }
            chosen.add(decision);
            previous = decision;
            brain.onAttackBegan(decision, 10_000 + 1_000 * i, WardenDragonBossPhase.ENRAGED);
            if (brain.pendingFollowUpClip() != null) {
                brain.clearPendingFollowUp();
            }
        }
        return chosen;
    }

    @Test
    void theRotationNeverSelectsAnArcTheTargetIsNotStandingIn() {
        // The honesty rule as a property: for every bearing around the body, every decision the
        // brain can make - rear answer, crowd answer, chain or rotation walk - must be an attack
        // whose own arc contains that bearing. A whiffed selection is a two-second clip spent
        // swinging at nothing, and it is what "it just spams" actually was.
        for (int bearingDegrees = -180; bearingDegrees <= 180; bearingDegrees += 15) {
            WardenDragonBrain brain = new WardenDragonBrain();
            for (int i = 0; i < WardenDragonAttack.values().length; i++) {
                WardenDragonAttack decision = brain.decide(WardenDragonBossPhase.ENRAGED, 1.0,
                        BB_WIDTH, 0, bearingDegrees, 10_000 + 1_000 * i, ALWAYS_READY);
                assertNotNull(decision, "bearing " + bearingDegrees + " must still reach the kit");
                assertTrue(coversBearing(decision, bearingDegrees),
                        decision + " must not be selected for a target at bearing "
                                + bearingDegrees);
                brain.onAttackBegan(decision, 10_000 + 1_000 * i, WardenDragonBossPhase.ENRAGED);
                if (brain.pendingFollowUpClip() != null) {
                    brain.clearPendingFollowUp();
                }
            }
        }
    }

    /** The test's own statement of the impact volume's arc rule, independent of the brain's. */
    private static boolean coversBearing(WardenDragonAttack attack, double bearingDegrees) {
        if (attack.isRadial()) {
            return true;
        }
        double delta = Math.abs(bearingDegrees - attack.axisOffsetDegrees());
        if (delta > 180.0) {
            delta = 360.0 - delta;
        }
        return delta <= Math.toDegrees(Math.acos(attack.arcDot()));
    }

    @Test
    void theClawCourseDoesNotLoopBackToItsOwnOpening() {
        WardenDragonBrain brain = new WardenDragonBrain();
        // The authored claw course, played the way the fight plays it: each link chains inside the
        // cadence, so the whole course runs in the space of one cadence.
        brain.onAttackBegan(WardenDragonAttack.CLAW_L, 0, WardenDragonBossPhase.AWAKENED);
        assertSame(WardenDragonAttack.CLAW_R,
                decide(brain, WardenDragonBossPhase.AWAKENED, 1.0, 10));
        brain.onAttackBegan(WardenDragonAttack.CLAW_R, 10, WardenDragonBossPhase.AWAKENED);
        assertSame(WardenDragonAttack.BITE,
                decide(brain, WardenDragonBossPhase.AWAKENED, 1.0, 20));
        brain.onAttackBegan(WardenDragonAttack.BITE, 20, WardenDragonBossPhase.AWAKENED);

        // The bite's cadence elapses with the left claw's cooldown long paid - the exact situation
        // that used to hand the course its own opening back, forever. The recent memory makes the
        // walk reach past the remembered course to the rest of the kit.
        int biteCadence = 20 + 48 + 1 + 18;
        WardenDragonAttack next = decide(brain, WardenDragonBossPhase.AWAKENED, 1.0, biteCadence);
        assertNotSame(WardenDragonAttack.CLAW_L, next,
                "The rotation must not hand the claw course back its own opening");
        assertSame(WardenDragonAttack.GROUND_POUND, next,
                "Past the remembered course and the rear arcs, the radial slam is next");
    }

    @Test
    void aTargetStandingInsideTheDragonIsEveryArcsBusiness() {
        // The impact volume's own epsilon, mirrored exactly: a candidate with no direction from the
        // origin is covered by every arc, because the dot product cannot say otherwise about a
        // zero-length vector. At point-zero distance even a rear claw is selectable for a frontal
        // bearing - and it hits, which is what keeps selection and damage from disagreeing at the
        // boundary.
        Set<WardenDragonAttack> onlyHindClawL = EnumSet.of(WardenDragonAttack.HIND_CLAW_L);
        assertSame(WardenDragonAttack.HIND_CLAW_L,
                new WardenDragonBrain().decide(WardenDragonBossPhase.AWAKENED, 0.0, BB_WIDTH, 0,
                        0.0, 100, onlyHindClawL::contains),
                "Inside the no-direction epsilon every arc covers, exactly as the volume rules");

        // One block away the same claw is a rear arc the frontal target is not standing in, and the
        // same situation decides nothing rather than whiff.
        assertNull(new WardenDragonBrain().decide(WardenDragonBossPhase.AWAKENED, 1.0, BB_WIDTH, 0,
                0.0, 100, onlyHindClawL::contains),
                "Outside the epsilon the arc test is the whole truth");
    }

    @Test
    void anArmedFollowUpSilencesDecisionsUntilItIsConsumed() {
        WardenDragonBrain brain = new WardenDragonBrain();
        brain.onAttackBegan(WardenDragonAttack.DIVE_RISE, 0, WardenDragonBossPhase.WRATH);
        assertEquals("WD_CHARGE_IMPACT", brain.pendingFollowUpClip());

        assertNull(decide(brain, WardenDragonBossPhase.ENRAGED, 0.0, 100),
                "A dive in flight is not a moment the brain may change its mind in");
        assertFalse(brain.mayDecideOrChain(1_000_000));

        brain.clearPendingFollowUp();
        assertNull(brain.pendingFollowUpClip());
        assertNotNull(decide(brain, WardenDragonBossPhase.ENRAGED, 0.0, 1_000_000));
    }

    @Test
    void onAttackBeganPaysTheClipAndTheRelievedGapWithAFloor() {
        // The same bite, paid in each phase: the clip is fixed, the gap is relieved by the phase, and
        // the relief never takes the gap below the floor.
        assertEquals(48 + 1 + 16, cadenceFor(WardenDragonBossPhase.AWAKENED), "2t relief in Phase I");
        assertEquals(48 + 1 + 16, cadenceFor(WardenDragonBossPhase.WRATH), "Clamped to anti-spam floor of 16t");
        assertEquals(48 + 1 + 16, cadenceFor(WardenDragonBossPhase.WARDENS_FURY), "Clamped to anti-spam floor of 16t");
        assertEquals(48 + 1 + 16, cadenceFor(WardenDragonBossPhase.ENRAGED),
                "Relief meets the anti-spam floor of 16 ticks");

        // The ultimate's rarity is the one number that controls it.
        WardenDragonBrain brain = new WardenDragonBrain();
        brain.onAttackBegan(WardenDragonAttack.WORLD_BREAK, 0, WardenDragonBossPhase.ENRAGED);
        assertEquals(152 + 1 + (320 - 14), brain.nextDecisionAge());
    }

    @Test
    void theRotationRespectsPhaseGatingAndRange() {
        // Nothing past Phase I is reachable in Phase I, whatever the range.
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            if (attack.minPhase() == WardenDragonBossPhase.AWAKENED) {
                continue;
            }
            WardenDragonBrain brain = new WardenDragonBrain();
            brain.onAttackBegan(WardenDragonAttack.GROUND_POUND, 0, WardenDragonBossPhase.AWAKENED);
            Set<WardenDragonAttack> onlyIt = EnumSet.of(attack);
            WardenDragonAttack decision = brain.decide(WardenDragonBossPhase.AWAKENED, 0.0, BB_WIDTH,
                    0, 0.0, 1_000, onlyIt::contains);
            assertNull(decision, attack + " must not be selectable before " + attack.minPhase());
        }

        // At 17b (> 16b ranged threshold), DASH is prioritized first as gap-closer while off cooldown.
        WardenDragonBrain brain = new WardenDragonBrain();
        assertSame(WardenDragonAttack.DASH,
                decide(brain, WardenDragonBossPhase.WRATH, 17.0 * 17.0, 100));
        assertNull(decide(new WardenDragonBrain(), WardenDragonBossPhase.ENRAGED,
                30.0 * 30.0, 100),
                "Beyond every selection reach the dragon approaches rather than swings at air");
    }

    @Test
    void mouthEmittedAttacksUseMouthDistanceAndBearing() {
        WardenDragonBrain brain = new WardenDragonBrain();
        Set<WardenDragonAttack> onlySonic = EnumSet.of(WardenDragonAttack.SONIC_ROAR);
        // Body distance 20 is out of reach (15), but mouth distance 14 is in reach and straight ahead.
        assertSame(WardenDragonAttack.SONIC_ROAR,
                brain.decide(WardenDragonBossPhase.AWAKENED,
                        20.0 * 20.0, 120.0,
                        14.0 * 14.0, 0.0,
                        BB_WIDTH, 0, 100, onlySonic::contains));
        // Body is in reach and ahead, but mouth is past reach -> must reject.
        assertNull(brain.decide(WardenDragonBossPhase.AWAKENED,
                10.0 * 10.0, 0.0,
                16.0 * 16.0, 0.0,
                BB_WIDTH, 0, 100, onlySonic::contains));
    }

    @Test
    void restorePersistsRecentMemoryAndClearsFollowUp() {
        WardenDragonBrain brain = new WardenDragonBrain();
        brain.onAttackBegan(WardenDragonAttack.DIVE_RISE, 10, WardenDragonBossPhase.WRATH);
        brain.restore(WardenDragonAttack.CLAW_L,
                java.util.List.of(WardenDragonAttack.CLAW_L, WardenDragonAttack.BITE), 200);
        assertSame(WardenDragonAttack.CLAW_L, brain.lastUsed());
        assertEquals(java.util.List.of(WardenDragonAttack.CLAW_L, WardenDragonAttack.BITE),
                brain.snapshotRecent());
        assertEquals(200, brain.nextDecisionAge());
        assertNull(brain.pendingFollowUpClip());
    }

    private static int cadenceFor(WardenDragonBossPhase phase) {
        WardenDragonBrain brain = new WardenDragonBrain();
        brain.onAttackBegan(WardenDragonAttack.BITE, 0, phase);
        return brain.nextDecisionAge();
    }

    private static WardenDragonAttack decide(WardenDragonBrain brain,
                                             WardenDragonBossPhase phase,
                                             double targetDistanceSqr, int age) {
        return brain.decide(phase, targetDistanceSqr, BB_WIDTH, 0, 0.0, age, ALWAYS_READY);
    }

    private static WardenDragonAttack decide(WardenDragonBrain brain,
                                             WardenDragonBossPhase phase,
                                             double targetDistanceSqr, int age,
                                             int targetsInMeleeBand, double targetBearingDegrees) {
        return brain.decide(phase, targetDistanceSqr, BB_WIDTH, targetsInMeleeBand,
                targetBearingDegrees, age, ALWAYS_READY);
    }
}
