package com.ember.duality.eclipse;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies v3.1.0 Eclipse Sword-Qi physics rules:
 * distance falloff (Tier 1 & 2 fade, Tier 3 constant 1.0), block piercing (Tier 3 only),
 * hybrid charge thresholds from 0/1/2/3 existing stacks, stack spend preservation, and cooldowns.
 */
final class EclipseSwordQiPhysicsTest {

    @Test
    void tier1And2FallOffLinearlyWhileTier3NeverFallsOff() {
        assertEquals(1.00f, EclipseMartialState.computeSwordQiFalloff(1, 0.0, 16.0), 1e-4f);
        assertEquals(0.725f, EclipseMartialState.computeSwordQiFalloff(1, 8.0, 16.0), 1e-4f);
        assertEquals(0.45f, EclipseMartialState.computeSwordQiFalloff(1, 16.0, 16.0), 1e-4f);
        assertEquals(0.45f, EclipseMartialState.computeSwordQiFalloff(1, 26.0, 16.0), 1e-4f);

        assertEquals(1.00f, EclipseMartialState.computeSwordQiFalloff(2, 0.0, 24.0), 1e-4f);
        assertEquals(0.775f, EclipseMartialState.computeSwordQiFalloff(2, 12.0, 24.0), 1e-4f);
        assertEquals(0.55f, EclipseMartialState.computeSwordQiFalloff(2, 24.0, 24.0), 1e-4f);

        // Tier 3 stays at 100% power across entire 40-block flight (and even beyond).
        assertEquals(1.00f, EclipseMartialState.computeSwordQiFalloff(3, 0.0, 40.0), 1e-4f);
        assertEquals(1.00f, EclipseMartialState.computeSwordQiFalloff(3, 20.0, 40.0), 1e-4f);
        assertEquals(1.00f, EclipseMartialState.computeSwordQiFalloff(3, 40.0, 40.0), 1e-4f);
        assertEquals(1.00f, EclipseMartialState.computeSwordQiFalloff(3, 99.0, 40.0), 1e-4f);
    }

    @Test
    void onlyTier3PiercesSolidBlocks() {
        assertFalse(EclipseMartialState.swordQiPiercesBlocks(1));
        assertFalse(EclipseMartialState.swordQiPiercesBlocks(2));
        assertTrue(EclipseMartialState.swordQiPiercesBlocks(3));
    }

    @Test
    void swordQiScalesWidthRangeSpeedDamageAndPoiseMonotonically() {
        assertTrue(EclipseMartialState.swordQiHalfWidth(1) < EclipseMartialState.swordQiHalfWidth(2));
        assertTrue(EclipseMartialState.swordQiHalfWidth(2) < EclipseMartialState.swordQiHalfWidth(3));
        assertTrue(EclipseMartialState.swordQiMaxRange(1) < EclipseMartialState.swordQiMaxRange(2));
        assertTrue(EclipseMartialState.swordQiMaxRange(2) < EclipseMartialState.swordQiMaxRange(3));
        assertTrue(EclipseMartialState.swordQiSpeed(1) < EclipseMartialState.swordQiSpeed(2));
        assertTrue(EclipseMartialState.swordQiSpeed(2) < EclipseMartialState.swordQiSpeed(3));
        assertTrue(EclipseMartialState.swordQiDamageMultiplier(1) < EclipseMartialState.swordQiDamageMultiplier(2));
        assertTrue(EclipseMartialState.swordQiDamageMultiplier(2) < EclipseMartialState.swordQiDamageMultiplier(3));
        assertTrue(EclipseMartialState.swordQiPoise(1) < EclipseMartialState.swordQiPoise(2));
        assertTrue(EclipseMartialState.swordQiPoise(2) < EclipseMartialState.swordQiPoise(3));
        assertEquals(55.0f, EclipseMartialState.swordQiPoise(3), 1e-4f);
        assertTrue(EclipseMartialState.POISE_TIER3 + EclipseMartialState.SONIC_CLEAVE_TIER3_BONUS_POISE
                > EclipseMartialState.POISE_TIER2 + EclipseMartialState.SONIC_CLEAVE_TIER2_BONUS_POISE,
                "Tier 3 Sonic Cleave poise must exceed Tier 2 Sonic Cleave poise");
        assertTrue(EclipseMartialState.POISE_TIER3 + EclipseMartialState.SONIC_CLEAVE_TIER3_BONUS_POISE
                > EclipseMartialState.POISE_TIER3,
                "Tier 3 Sonic Cleave poise must exceed non-cleave Tier 3 poise");
    }

    @Test
    void hybridChargeWorksFromZeroStacksAndAcceleratesWithExistingStacks() {
        // 0 stacks: 12 / 24 / 36
        assertEquals(12, EclipseMartialState.chargeThresholdTicks(1, 0));
        assertEquals(24, EclipseMartialState.chargeThresholdTicks(2, 0));
        assertEquals(36, EclipseMartialState.chargeThresholdTicks(3, 0));
        assertEquals(0, EclipseMartialState.resolveChargeTier(11, 0));
        assertEquals(1, EclipseMartialState.resolveChargeTier(12, 0));
        assertEquals(2, EclipseMartialState.resolveChargeTier(24, 0));
        assertEquals(3, EclipseMartialState.resolveChargeTier(36, 0));

        // 1 stack: 6 / 18 / 30
        assertEquals(6, EclipseMartialState.chargeThresholdTicks(1, 1));
        assertEquals(18, EclipseMartialState.chargeThresholdTicks(2, 1));
        assertEquals(30, EclipseMartialState.chargeThresholdTicks(3, 1));

        // 2 stacks: 6 / 12 / 24
        assertEquals(6, EclipseMartialState.chargeThresholdTicks(1, 2));
        assertEquals(12, EclipseMartialState.chargeThresholdTicks(2, 2));
        assertEquals(24, EclipseMartialState.chargeThresholdTicks(3, 2));

        // 3 stacks: 6 / 12 / 18
        assertEquals(6, EclipseMartialState.chargeThresholdTicks(1, 3));
        assertEquals(12, EclipseMartialState.chargeThresholdTicks(2, 3));
        assertEquals(18, EclipseMartialState.chargeThresholdTicks(3, 3));
        assertEquals(3, EclipseMartialState.resolveChargeTier(18, 3));
    }

    @Test
    void stackConsumptionPreservesSurplusStacksAndZeroesSelfCharges() {
        assertEquals(200, EclipseMartialState.qiAfterHybridRelease(300, 1));
        assertEquals(100, EclipseMartialState.qiAfterHybridRelease(300, 2));
        assertEquals(0, EclipseMartialState.qiAfterHybridRelease(300, 3));
        assertEquals(0, EclipseMartialState.qiAfterHybridRelease(0, 1));
        assertEquals(0, EclipseMartialState.qiAfterHybridRelease(0, 2));
        assertEquals(0, EclipseMartialState.qiAfterHybridRelease(0, 3));
        assertEquals(150, EclipseMartialState.qiAfterHybridRelease(150, 0));
        assertEquals(0, EclipseMartialState.qiAfterHybridRelease(150, 2));
    }

    @Test
    void cooldownScalesWithTierAndReducesAtStage3() {
        assertEquals(20, EclipseMartialState.swordQiCooldownTicks(1, 1));
        assertEquals(50, EclipseMartialState.swordQiCooldownTicks(2, 1));
        assertEquals(120, EclipseMartialState.swordQiCooldownTicks(3, 1));
        assertEquals(16, EclipseMartialState.swordQiCooldownTicks(1, 3));
        assertEquals(40, EclipseMartialState.swordQiCooldownTicks(2, 3));
        assertEquals(100, EclipseMartialState.swordQiCooldownTicks(3, 3));
    }

    @Test
    void fourHitComboCycleGrantsExactlyOneFullStackWithoutRelic() {
        EclipseMartialState state = new EclipseMartialState();
        long now = 100;
        for (int i = 0; i < 4; i++) {
            assertEquals(i, state.recordMeleeComboHit(now + i * 10, false));
        }
        assertEquals(100, state.qi());
        assertEquals(1, EclipseMartialState.qiTiers(state.qi()));
    }

    @Test
    void swordQiHitsAllNonAlliedMobsIncludingIronGolems() throws Exception {
        String src = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/ember/duality/eclipse/EclipseSwordQiEntity.java"),
                java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(src.contains("EclipseBladeItem.isDetonatableTarget(owner, e)"));
        assertFalse(src.contains("WeaponTargeting.isHostile"));
    }
}
