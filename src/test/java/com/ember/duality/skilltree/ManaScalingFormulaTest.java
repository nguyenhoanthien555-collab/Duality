package com.ember.duality.skilltree;

import com.ember.duality.skilltree.skill.ManaScalingFormula;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit coverage for {@link ManaScalingFormula} and its wiring into
 * {@link SkillTreeManager} and {@code AnimeCapstoneExecutor}.
 */
class ManaScalingFormulaTest {

    private static final double EPS = 1.0e-6;

    @Test
    @DisplayName("capScale and dotCapScale follow sqrt(max(100, maxMana)/100) with 2.0 and 1.75 caps")
    void maxManaCapScalesAndCaps() {
        // Below or at anchor -> 1.0
        assertEquals(1.0, ManaScalingFormula.capScale(0.0), EPS);
        assertEquals(1.0, ManaScalingFormula.capScale(50.0), EPS);
        assertEquals(1.0, ManaScalingFormula.capScale(100.0), EPS);
        assertEquals(1.0, ManaScalingFormula.capScale(-25.0), EPS);
        assertEquals(1.0, ManaScalingFormula.capScale(Double.NaN), EPS);

        assertEquals(1.0, ManaScalingFormula.dotCapScale(0.0), EPS);
        assertEquals(1.0, ManaScalingFormula.dotCapScale(100.0), EPS);
        assertEquals(1.0, ManaScalingFormula.dotCapScale(Double.NaN), EPS);

        // Midpoints from plan table
        assertEquals(Math.sqrt(1.5), ManaScalingFormula.capScale(150.0), EPS);
        assertEquals(Math.sqrt(2.0), ManaScalingFormula.capScale(200.0), EPS);
        assertEquals(Math.sqrt(2.5), ManaScalingFormula.capScale(250.0), EPS);
        assertEquals(Math.sqrt(3.0), ManaScalingFormula.capScale(300.0), EPS);

        assertEquals(Math.sqrt(2.0), ManaScalingFormula.dotCapScale(200.0), EPS);

        // Soft caps
        assertEquals(2.0, ManaScalingFormula.capScale(400.0), EPS);
        assertEquals(2.0, ManaScalingFormula.capScale(900.0), EPS);
        assertEquals(1.75, ManaScalingFormula.dotCapScale(306.25), EPS);
        assertEquals(1.75, ManaScalingFormula.dotCapScale(500.0), EPS);
    }

    @Test
    @DisplayName("instantMinRequired enforces max(30, 0.35 * maxMana)")
    void instantMinRequiredBoundaries() {
        assertEquals(30.0, ManaScalingFormula.instantMinRequired(0.0), EPS);
        assertEquals(30.0, ManaScalingFormula.instantMinRequired(50.0), EPS);
        assertEquals(30.0, ManaScalingFormula.instantMinRequired(80.0), EPS);
        assertEquals(35.0, ManaScalingFormula.instantMinRequired(100.0), EPS);
        assertEquals(56.0, ManaScalingFormula.instantMinRequired(160.0), EPS);
        assertEquals(70.0, ManaScalingFormula.instantMinRequired(200.0), EPS);
        assertEquals(140.0, ManaScalingFormula.instantMinRequired(400.0), EPS);
        assertEquals(30.0, ManaScalingFormula.instantMinRequired(-10.0), EPS);
        assertEquals(30.0, ManaScalingFormula.instantMinRequired(Double.NaN), EPS);
    }

    @Test
    @DisplayName("instantDrainRatio burns 100% only for hollow_collapse & equinox_fury_lotus, 85% for others")
    void instantDrainRatioByBranch() {
        assertEquals(1.00, ManaScalingFormula.instantDrainRatio("hollow_collapse"), EPS);
        assertEquals(1.00, ManaScalingFormula.instantDrainRatio("equinox_fury_lotus"), EPS);

        for (AnimeBranchId branch : AnimeBranchId.values()) {
            if (branch.castMode() != AnimeBranchId.CastMode.INSTANT) {
                continue;
            }
            double expected = (branch == AnimeBranchId.HOLLOW_COLLAPSE
                    || branch == AnimeBranchId.EQUINOX_FURY_LOTUS) ? 1.00 : 0.85;
            assertEquals(expected, ManaScalingFormula.instantDrainRatio(branch.id()), EPS,
                    "Unexpected drain ratio for " + branch.id());
        }

        assertEquals(0.85, ManaScalingFormula.instantDrainRatio(null), EPS);
        assertEquals(0.85, ManaScalingFormula.instantDrainRatio("unknown"), EPS);
    }

    @Test
    @DisplayName("computeInstantBurn matches min(cur, max(minBase, cur * drain)) and handles edge cases")
    void instantBurnEdgeCases() {
        // Full 100% drain at full mana
        assertEquals(100.0, ManaScalingFormula.computeInstantBurn(100.0, 100.0, 35.0, 1.00), EPS);
        assertEquals(250.0, ManaScalingFormula.computeInstantBurn(250.0, 250.0, 87.5, 1.00), EPS);

        // Standard 85% drain at full mana
        assertEquals(85.0, ManaScalingFormula.computeInstantBurn(100.0, 100.0, 35.0, 0.85), EPS);
        assertEquals(136.0, ManaScalingFormula.computeInstantBurn(160.0, 160.0, 56.0, 0.85), EPS);

        // When cur * drain < minBaseCost -> burns minBaseCost
        assertEquals(35.0, ManaScalingFormula.computeInstantBurn(40.0, 100.0, 35.0, 0.85), EPS);

        // When cur < minBaseCost -> capped at cur (never negative remaining mana)
        assertEquals(20.0, ManaScalingFormula.computeInstantBurn(20.0, 100.0, 35.0, 0.85), EPS);
        assertEquals(0.0, ManaScalingFormula.computeInstantBurn(0.0, 100.0, 35.0, 0.85), EPS);
        assertEquals(0.0, ManaScalingFormula.computeInstantBurn(-10.0, 100.0, 35.0, 0.85), EPS);
        assertEquals(0.0, ManaScalingFormula.computeInstantBurn(Double.NaN, 100.0, 35.0, 0.85), EPS);
    }

    @Test
    @DisplayName("computeInstantPowerMult matches plan simulation table and increases monotonically")
    void instantPowerMultTableAndMonotonicity() {
        // Plan table (BaseDMG = 60, drainRatio = 1.00)
        assertEquals(41.81, 60.0 * ManaScalingFormula.computeInstantPowerMult(40.0, 100.0), 0.15);
        assertEquals(78.00, 60.0 * ManaScalingFormula.computeInstantPowerMult(100.0, 100.0), 0.01);
        assertEquals(66.11, 60.0 * ManaScalingFormula.computeInstantPowerMult(100.0, 250.0), 0.15);
        assertEquals(123.33, 60.0 * ManaScalingFormula.computeInstantPowerMult(250.0, 250.0), 0.15);
        assertEquals(156.00, 60.0 * ManaScalingFormula.computeInstantPowerMult(400.0, 400.0), 0.01);

        // Clamps r below 0.35 and above 1.0
        assertEquals(ManaScalingFormula.computeInstantPowerMult(35.0, 100.0),
                ManaScalingFormula.computeInstantPowerMult(0.0, 100.0), EPS);
        assertEquals(ManaScalingFormula.computeInstantPowerMult(100.0, 100.0),
                ManaScalingFormula.computeInstantPowerMult(200.0, 100.0), EPS);

        // Strictly increasing with spentMana across [0.35 * max, max]
        double prev = ManaScalingFormula.computeInstantPowerMult(70.0, 200.0);
        for (int spent = 80; spent <= 200; spent += 10) {
            double next = ManaScalingFormula.computeInstantPowerMult(spent, 200.0);
            assertTrue(next > prev, "Power mult must strictly increase as spentMana rises");
            prev = next;
        }
    }

    @Test
    @DisplayName("computeInstantArmorPierce clamps cleanly to [0.30, 0.85]")
    void instantArmorPierceFormulaAndClamps() {
        assertEquals(0.35 + 0.30 * 0.40, ManaScalingFormula.computeInstantArmorPierce(0.35, 40.0, 100.0), EPS);
        assertEquals(0.35 + 0.30 * 1.00, ManaScalingFormula.computeInstantArmorPierce(0.35, 100.0, 100.0), EPS);

        // Lower clamp
        assertEquals(0.30, ManaScalingFormula.computeInstantArmorPierce(0.05, 35.0, 100.0), EPS);
        // Upper clamp
        assertEquals(0.85, ManaScalingFormula.computeInstantArmorPierce(0.75, 100.0, 100.0), EPS);
        // Non-finite base falls back safely
        assertEquals(0.30 + 0.30 * 0.50, ManaScalingFormula.computeInstantArmorPierce(Double.NaN, 50.0, 100.0), EPS);
    }

    @Test
    @DisplayName("computeInstantDebuffTier and Duration match exact thresholds")
    void instantDebuffTierAndDuration() {
        assertEquals(0, ManaScalingFormula.computeInstantDebuffTier(35.0, 100.0));
        assertEquals(0, ManaScalingFormula.computeInstantDebuffTier(54.9, 100.0));
        assertEquals(1, ManaScalingFormula.computeInstantDebuffTier(55.0, 100.0));
        assertEquals(1, ManaScalingFormula.computeInstantDebuffTier(79.9, 100.0));
        assertEquals(2, ManaScalingFormula.computeInstantDebuffTier(80.0, 100.0));
        assertEquals(2, ManaScalingFormula.computeInstantDebuffTier(100.0, 100.0));

        assertEquals(0, ManaScalingFormula.computeInstantDebuffDuration(0, 100.0, 100.0));
        assertEquals(0, ManaScalingFormula.computeInstantDebuffDuration(-20, 100.0, 100.0));
        assertEquals(Math.round(100 * (0.70 + 0.60 * 0.35)),
                ManaScalingFormula.computeInstantDebuffDuration(100, 35.0, 100.0));
        assertEquals(130, ManaScalingFormula.computeInstantDebuffDuration(100, 100.0, 100.0));
        assertEquals(100, ManaScalingFormula.computeInstantDebuffDuration(100, 50.0, 100.0));
    }

    @Test
    @DisplayName("computeDotPowerMult tapers smoothly with 0.38 soft floor and never drops to 0")
    void dotPowerMultSoftFloorAndTable() {
        // Plan table (BaseTickDMG = 12, maxMana = 200 -> dotCapScale = sqrt(2))
        assertEquals(16.97, 12.0 * ManaScalingFormula.computeDotPowerMult(200.0, 200.0), 0.10);
        assertEquals(13.62, 12.0 * ManaScalingFormula.computeDotPowerMult(120.0, 200.0), 0.10);
        assertEquals(10.71, 12.0 * ManaScalingFormula.computeDotPowerMult(60.0, 200.0), 0.10);
        assertEquals(8.32, 12.0 * ManaScalingFormula.computeDotPowerMult(20.0, 200.0), 0.10);
        assertEquals(6.45, 12.0 * ManaScalingFormula.computeDotPowerMult(0.0, 200.0), 0.10);

        // Soft floor at 0 / negative / NaN is strictly positive
        assertEquals(0.38, ManaScalingFormula.computeDotPowerMult(0.0, 100.0), EPS);
        assertEquals(0.38, ManaScalingFormula.computeDotPowerMult(-50.0, 100.0), EPS);
        assertEquals(0.38, ManaScalingFormula.computeDotPowerMult(Double.NaN, 100.0), EPS);
        assertTrue(ManaScalingFormula.computeDotPowerMult(0.0, 100.0) > 0.0);

        // Strictly decreasing as mana drains
        double prev = ManaScalingFormula.computeDotPowerMult(200.0, 200.0);
        for (int cur = 180; cur >= 0; cur -= 20) {
            double next = ManaScalingFormula.computeDotPowerMult(cur, 200.0);
            assertTrue(next < prev, "DoT power mult must taper smoothly as mana drops");
            prev = next;
        }
    }

    @Test
    @DisplayName("computeDotDebuffAmplifier upgrades from I (0) to II (1) at r >= 0.65")
    void dotDebuffAmplifierThreshold() {
        assertEquals(0, ManaScalingFormula.computeDotDebuffAmplifier(0.0, 100.0));
        assertEquals(0, ManaScalingFormula.computeDotDebuffAmplifier(30.0, 100.0));
        assertEquals(0, ManaScalingFormula.computeDotDebuffAmplifier(64.9, 100.0));
        assertEquals(1, ManaScalingFormula.computeDotDebuffAmplifier(65.0, 100.0));
        assertEquals(1, ManaScalingFormula.computeDotDebuffAmplifier(100.0, 100.0));
    }

    @Test
    @DisplayName("SkillTreeManager and AnimeCapstoneExecutor wire ManaScalingFormula cleanly")
    void managerAndExecutorWiringContract() throws Exception {
        String managerSrc = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/SkillTreeManager.java"), StandardCharsets.UTF_8);
        String executorSrc = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/skill/AnimeCapstoneExecutor.java"), StandardCharsets.UTF_8);

        assertTrue(managerSrc.contains("ManaScalingFormula.instantMinRequired"),
                "tryCastCapstone must enforce dynamic min mana threshold");
        assertTrue(managerSrc.contains("ManaScalingFormula.instantDrainRatio"),
                "tryCastCapstone must use per-branch drain ratio");
        assertTrue(managerSrc.contains("ManaScalingFormula.computeInstantBurn"),
                "tryCastCapstone must compute burned mana with computeInstantBurn");
        assertTrue(managerSrc.contains("AnimeCapstoneExecutor.scheduleCast(player, branch.id(), spentMana, maxMana)"),
                "tryCastCapstone must pass spentMana and maxMana into scheduleCast");

        assertTrue(executorSrc.contains("public static boolean scheduleCast(@Nullable ServerPlayer player, @Nullable String branchId)"),
                "2-arg scheduleCast overload must remain for backward compatibility");
        String normalizedExecutor = executorSrc.replaceAll("\\s+", " ");
        assertTrue(normalizedExecutor.contains("public static boolean scheduleCast(@Nullable ServerPlayer player, @Nullable String branchId, double spentMana, double maxMana)"),
                "4-arg scheduleCast overload must accept spentMana and maxMana");
        assertTrue(executorSrc.contains("ManaScalingFormula.computeInstantPowerMult"),
                "Executor must scale INSTANT burst damage with computeInstantPowerMult");
        assertTrue(executorSrc.contains("ManaScalingFormula.computeInstantArmorPierce"),
                "Executor must scale INSTANT armor pierce with computeInstantArmorPierce");
        assertTrue(executorSrc.contains("ManaScalingFormula.computeInstantDebuffTier"),
                "Executor must scale INSTANT debuff tier with computeInstantDebuffTier");
        assertTrue(executorSrc.contains("ManaScalingFormula.computeInstantDebuffDuration"),
                "Executor must scale INSTANT debuff duration with computeInstantDebuffDuration");
        assertTrue(executorSrc.contains("ManaScalingFormula.computeDotPowerMult"),
                "Executor must sample live DoT power multiplier each tick");
        assertTrue(executorSrc.contains("ManaScalingFormula.computeDotDebuffAmplifier"),
                "Executor must sample live DoT debuff amplifier each tick");
    }
}
