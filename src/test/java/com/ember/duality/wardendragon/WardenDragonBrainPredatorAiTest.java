package com.ember.duality.wardendragon;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies the v3.1.0 Warden Dragon Predator AI overhaul:
 * strict melee lockout of ranged punishers, pursuit gap-closers without ranged spam,
 * ranged unlock only when fleeing/elevated/stuck/far, no orbit/standoff circling, and
 * melee reach exceeding {@link WardenDragonAttackGoal#MELEE_ENGAGE_DISTANCE}.
 */
final class WardenDragonBrainPredatorAiTest {

    private static final double BB_WIDTH = 7.5;

    @Test
    void meleeReachesExceedEngageDistanceSoBossNeverStallsOutsideRange() {
        double engage = 4.6;
        assertTrue(WardenDragonAttack.BITE.horizontalReach(BB_WIDTH) > engage,
                "BITE reach must exceed melee engage distance");
        assertTrue(WardenDragonAttack.CLAW_L.horizontalReach(BB_WIDTH) > engage,
                "CLAW_L reach must exceed melee engage distance");
        assertTrue(WardenDragonAttack.CLAW_R.horizontalReach(BB_WIDTH) > engage,
                "CLAW_R reach must exceed melee engage distance");
        assertTrue(WardenDragonAttack.STONE_GRAB.horizontalReach(BB_WIDTH) > engage,
                "STONE_GRAB reach must exceed melee engage distance");
    }

    @Test
    void meleeModeHardBlocksAllRangedPunishers() {
        WardenDragonBrain brain = new WardenDragonBrain();
        WardenDragonBossPhase[] phases = WardenDragonBossPhase.values();
        for (WardenDragonBossPhase phase : phases) {
            // Even when ONLY ranged attacks are ready, melee mode must NEVER fire them.
            WardenDragonAttack chosen = brain.decide(
                    phase, 5.0 * 5.0, 0.0, 0.0, 0.0, BB_WIDTH, 1, 100,
                    WardenDragonAttack::isRangedPunish,
                    WardenDragonBrain.TargetBehavior.MELEE_ENGAGED);
            assertNull(chosen, "Melee mode must hard-block ranged punishers in phase " + phase);
        }
    }

    @Test
    void activePursuitBetween8And16BlocksUsesGapCloserAndNeverRanged() {
        WardenDragonBrain brain = new WardenDragonBrain();
        // Only ranged ready -> returns null so dragon sprints straight in!
        WardenDragonAttack rangedOnly = brain.decide(
                WardenDragonBossPhase.WARDENS_FURY, 12.0 * 12.0, 0.0, 7.0 * 7.0, 0.0, BB_WIDTH, 0, 100,
                WardenDragonAttack::isRangedPunish,
                new WardenDragonBrain.TargetBehavior(false, false, false, 0));
        assertNull(rangedOnly, "Active pursuit must not stop to cast ranged when player is not fleeing");

        // Gap closer ready -> picks DASH or DIVE_RISE!
        WardenDragonAttack withGap = brain.decide(
                WardenDragonBossPhase.WRATH, 12.0 * 12.0, 0.0, 7.0 * 7.0, 0.0, BB_WIDTH, 0, 100,
                a -> true,
                new WardenDragonBrain.TargetBehavior(false, false, false, 0));
        assertNotNull(withGap);
        assertTrue(withGap.isGapCloser(), "Active pursuit should prioritize gap-closers, got " + withGap);
    }

    @Test
    void fleeingOrElevatedUnlocksRangedPunishers() {
        WardenDragonBrain brain = new WardenDragonBrain();

        // Fleeing beyond gap-closer range -> ranged punisher fires!
        WardenDragonAttack farFlee = brain.decide(
                WardenDragonBossPhase.AWAKENED, 19.0 * 19.0, 0.0, 14.0 * 14.0, 0.0, BB_WIDTH, 0, 100,
                a -> true,
                new WardenDragonBrain.TargetBehavior(true, false, false, 40));
        assertEquals(WardenDragonAttack.SONIC_ROAR, farFlee);

        // Elevated pillar-cheese -> skips ground gap-closers and fires ranged punisher!
        WardenDragonAttack elevated = brain.decide(
                WardenDragonBossPhase.WARDENS_FURY, 10.0 * 10.0, 0.0, 6.0 * 6.0, 0.0, BB_WIDTH, 0, 100,
                a -> true,
                new WardenDragonBrain.TargetBehavior(true, true, false, 35));
        assertNotNull(elevated);
        assertTrue(elevated.isRangedPunish(), "Elevated target should unlock ranged punishers, got " + elevated);
    }

    @Test
    void attackGoalContainsNoOrbitOrStandoffRing() throws Exception {
        String src = Files.readString(Path.of(
                "src/main/java/com/ember/duality/wardendragon/WardenDragonAttackGoal.java"),
                StandardCharsets.UTF_8);
        assertFalse(src.contains("STANDOFF_BLOCKS"), "Old standoff ring must be removed");
        assertFalse(src.contains("ORBIT_STEP_DEGREES"), "Old orbit stepping must be removed");
        assertFalse(src.contains("standoffPoint"), "Old standoffPoint method must be removed");
        assertTrue(src.contains("MELEE_ENGAGE_DISTANCE"), "Direct melee engage distance required");
        assertFalse(src.contains("pullBack = MELEE_ENGAGE_DISTANCE"), "PathNavigation must not stall at 4.6 + 3.75 = 8.35b");
    }

    @Test
    void stuckPursuingInsideMeleeFallsBackToMeleeWhenRangedUnavailable() {
        WardenDragonBrain brain = new WardenDragonBrain();
        WardenDragonAttack chosen = brain.decide(
                WardenDragonBossPhase.AWAKENED, 7.0 * 7.0, 0.0, 0.0, 0.0, BB_WIDTH, 1, 100,
                a -> !a.isRangedPunish() && !a.isGapCloser(),
                new WardenDragonBrain.TargetBehavior(false, false, true, 0));
        assertNotNull(chosen, "Must fall back to melee when stuck inside 8.0b and ranged/gap-closers are unavailable");
        assertFalse(chosen.isRangedPunish());
    }

    @Test
    void balancedBuffValuesMatchV310Contract() {
        assertEquals(0.30F, WardenDragonPoise.DEFAULT_DAMAGE_MULTIPLIER, 1e-4f);
        assertEquals(0.62F, WardenDragonPoise.SHATTER_DAMAGE_MULTIPLIER, 1e-4f);
        assertEquals(11.0F, WardenDragonAttack.SONIC_DAMAGE, 1e-4f);
        assertEquals(1.08D, WardenDragonBossPhase.AWAKENED.approachSpeed(), 1e-4);
        assertEquals(1.32D, WardenDragonBossPhase.ENRAGED.approachSpeed(), 1e-4);
    }
}
