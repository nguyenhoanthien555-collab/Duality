package com.ember.duality.mastery;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit coverage for {@link CodexMasteryBlessings} tier thresholds (0, 2, 3, 5, 6, 8, 9, 10, 11, 20)
 * and harmful duration reduction edge cases.
 */
class CodexMasteryBlessingsTest {

    private static final double EPS = 1.0e-9;

    @Test
    @DisplayName("Below 3 Masteries (0, 2, negative) yields zero passive blessings")
    void belowTierOneReturnsNone() {
        assertProfile(CodexMasteryBlessings.computeBlessings(-3), 1.0, 0.0, 1.0, 0.0);
        assertProfile(CodexMasteryBlessings.computeBlessings(0), 1.0, 0.0, 1.0, 0.0);
        assertProfile(CodexMasteryBlessings.computeBlessings(2), 1.0, 0.0, 1.0, 0.0);
        assertEquals(CodexMasteryBlessings.BlessingProfile.NONE, CodexMasteryBlessings.computeBlessings(0));
    }

    @Test
    @DisplayName("Thresholds 3, 5 unlock +8% mana regen only")
    void tierOneThresholds() {
        assertProfile(CodexMasteryBlessings.computeBlessings(3), 1.08, 0.0, 1.0, 0.0);
        assertProfile(CodexMasteryBlessings.computeBlessings(5), 1.08, 0.0, 1.0, 0.0);
    }

    @Test
    @DisplayName("Thresholds 6, 8 unlock +8% mana regen and +5% move speed")
    void tierTwoThresholds() {
        assertProfile(CodexMasteryBlessings.computeBlessings(6), 1.08, 0.05, 1.0, 0.0);
        assertProfile(CodexMasteryBlessings.computeBlessings(8), 1.08, 0.05, 1.0, 0.0);
    }

    @Test
    @DisplayName("Thresholds 9, 10 unlock +8% mana regen, +5% move speed, and -20% harmful duration")
    void tierThreeThresholds() {
        assertProfile(CodexMasteryBlessings.computeBlessings(9), 1.08, 0.05, 0.80, 0.0);
        assertProfile(CodexMasteryBlessings.computeBlessings(10), 1.08, 0.05, 0.80, 0.0);
    }

    @Test
    @DisplayName("Thresholds 11, 20 unlock all four Codex Mastery tiers including +12% reaction damage")
    void tierFourThresholds() {
        assertProfile(CodexMasteryBlessings.computeBlessings(11), 1.08, 0.05, 0.80, 0.12);
        assertProfile(CodexMasteryBlessings.computeBlessings(20), 1.08, 0.05, 0.80, 0.12);
    }

    @Test
    @DisplayName("Harmful duration reduction preserves infinite (-1) and clamps positive ticks cleanly")
    void harmfulDurationReductionEdgeCases() {
        assertEquals(-1, CodexMasteryBlessings.computeReducedHarmfulDuration(-1, 0.80));
        assertEquals(0, CodexMasteryBlessings.computeReducedHarmfulDuration(0, 0.80));
        assertEquals(80, CodexMasteryBlessings.computeReducedHarmfulDuration(100, 0.80));
        assertEquals(160, CodexMasteryBlessings.computeReducedHarmfulDuration(200, 0.80));
        assertEquals(1, CodexMasteryBlessings.computeReducedHarmfulDuration(1, 0.80));
        assertEquals(100, CodexMasteryBlessings.computeReducedHarmfulDuration(100, 1.0));
        assertEquals(100, CodexMasteryBlessings.computeReducedHarmfulDuration(100, Double.NaN));
    }

    @Test
    @DisplayName("Move speed transient UUID is pinned to d0a11751-a121-4000-8000-000000000005")
    void moveSpeedModifierUuidPinned() {
        assertEquals("d0a11751-a121-4000-8000-000000000005",
                CodexMasteryBlessings.MASTERY_MOVE_SPEED_ID.toString());
    }

    private static void assertProfile(CodexMasteryBlessings.BlessingProfile actual,
                                      double manaRegenMult, double moveSpeed,
                                      double negFactor, double reactionDmg) {
        assertEquals(manaRegenMult, actual.manaRegenMultiplier(), EPS, "manaRegenMultiplier");
        assertEquals(moveSpeed, actual.moveSpeedBonus(), EPS, "moveSpeedBonus");
        assertEquals(negFactor, actual.negativeEffectDurationFactor(), EPS, "negativeEffectDurationFactor");
        assertEquals(reactionDmg, actual.reactionDamageBonus(), EPS, "reactionDamageBonus");
    }
}
