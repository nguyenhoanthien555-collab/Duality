package com.ember.duality.combat.dash;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit coverage for {@link PhantomDashMechanics} and dedicated-server safety contracts
 * of the Phantom Flash Dash networking layer.
 */
class PhantomDashMechanicsTest {

    private static final double EPS = 1.0e-6;
    private static final double INV_SQRT2 = Math.sqrt(0.5);

    @Test
    @DisplayName("Core balance & Perfect Flash constants match Wave 2 spec")
    void coreConstantsMatchSpec() {
        assertEquals(4.5, PhantomDashMechanics.BASE_RANGE, EPS);
        assertEquals(3, PhantomDashMechanics.DASH_DURATION_TICKS);
        assertEquals(5, PhantomDashMechanics.IFRAME_TICKS);
        assertEquals(12.0, PhantomDashMechanics.MANA_COST, EPS);
        assertEquals(50, PhantomDashMechanics.COOLDOWN_NORMAL_TICKS);
        assertEquals(80, PhantomDashMechanics.COOLDOWN_FALLBACK_TICKS);
        assertEquals(15.0, PhantomDashMechanics.PERFECT_FLASH_MANA_REFUND, EPS);
        assertEquals(30, PhantomDashMechanics.PERFECT_FLASH_WINDOW_TICKS);
        assertEquals(0.15, PhantomDashMechanics.PERFECT_FLASH_DAMAGE_BONUS, EPS);
    }

    @Test
    @DisplayName("All 8 WASD directions normalize cleanly at yaw=0 (+Z forward, +X left)")
    void eightDirectionalWasdAtYawZero() {
        assertDir(0.0, 1.0, PhantomDashMechanics.computeWorldDirection(1.0f, 0.0f, 0.0f));          // W
        assertDir(0.0, -1.0, PhantomDashMechanics.computeWorldDirection(-1.0f, 0.0f, 0.0f));        // S
        assertDir(1.0, 0.0, PhantomDashMechanics.computeWorldDirection(0.0f, 1.0f, 0.0f));          // A
        assertDir(-1.0, 0.0, PhantomDashMechanics.computeWorldDirection(0.0f, -1.0f, 0.0f));        // D
        assertDir(INV_SQRT2, INV_SQRT2, PhantomDashMechanics.computeWorldDirection(1.0f, 1.0f, 0.0f));    // W+A
        assertDir(-INV_SQRT2, INV_SQRT2, PhantomDashMechanics.computeWorldDirection(1.0f, -1.0f, 0.0f));  // W+D
        assertDir(INV_SQRT2, -INV_SQRT2, PhantomDashMechanics.computeWorldDirection(-1.0f, 1.0f, 0.0f));  // S+A
        assertDir(-INV_SQRT2, -INV_SQRT2, PhantomDashMechanics.computeWorldDirection(-1.0f, -1.0f, 0.0f));// S+D
    }

    @Test
    @DisplayName("WASD rotates accurately across all 4 cardinal yaws (0, 90, 180, -90) including diagonals")
    void wasdRotatesWithYaw() {
        // Yaw 90 -> facing -X, left is +Z, right is -Z
        assertDir(-1.0, 0.0, PhantomDashMechanics.computeWorldDirection(1.0f, 0.0f, 90.0f));          // W
        assertDir(1.0, 0.0, PhantomDashMechanics.computeWorldDirection(-1.0f, 0.0f, 90.0f));          // S
        assertDir(0.0, 1.0, PhantomDashMechanics.computeWorldDirection(0.0f, 1.0f, 90.0f));           // A
        assertDir(0.0, -1.0, PhantomDashMechanics.computeWorldDirection(0.0f, -1.0f, 90.0f));         // D
        assertDir(-INV_SQRT2, INV_SQRT2, PhantomDashMechanics.computeWorldDirection(1.0f, 1.0f, 90.0f));   // W+A
        assertDir(-INV_SQRT2, -INV_SQRT2, PhantomDashMechanics.computeWorldDirection(1.0f, -1.0f, 90.0f)); // W+D
        assertDir(INV_SQRT2, INV_SQRT2, PhantomDashMechanics.computeWorldDirection(-1.0f, 1.0f, 90.0f));   // S+A
        assertDir(INV_SQRT2, -INV_SQRT2, PhantomDashMechanics.computeWorldDirection(-1.0f, -1.0f, 90.0f)); // S+D

        // Yaw -90 -> facing +X, left is -Z, right is +Z
        assertDir(1.0, 0.0, PhantomDashMechanics.computeWorldDirection(1.0f, 0.0f, -90.0f));          // W
        assertDir(-1.0, 0.0, PhantomDashMechanics.computeWorldDirection(-1.0f, 0.0f, -90.0f));        // S
        assertDir(0.0, -1.0, PhantomDashMechanics.computeWorldDirection(0.0f, 1.0f, -90.0f));         // A
        assertDir(0.0, 1.0, PhantomDashMechanics.computeWorldDirection(0.0f, -1.0f, -90.0f));         // D
        assertDir(INV_SQRT2, -INV_SQRT2, PhantomDashMechanics.computeWorldDirection(1.0f, 1.0f, -90.0f));  // W+A
        assertDir(INV_SQRT2, INV_SQRT2, PhantomDashMechanics.computeWorldDirection(1.0f, -1.0f, -90.0f));  // W+D

        // Yaw 180 -> facing -Z, left is -X, right is +X
        assertDir(0.0, -1.0, PhantomDashMechanics.computeWorldDirection(1.0f, 0.0f, 180.0f));         // W
        assertDir(0.0, 1.0, PhantomDashMechanics.computeWorldDirection(-1.0f, 0.0f, 180.0f));         // S
        assertDir(-1.0, 0.0, PhantomDashMechanics.computeWorldDirection(0.0f, 1.0f, 180.0f));         // A
        assertDir(1.0, 0.0, PhantomDashMechanics.computeWorldDirection(0.0f, -1.0f, 180.0f));         // D
        assertDir(-INV_SQRT2, -INV_SQRT2, PhantomDashMechanics.computeWorldDirection(1.0f, 1.0f, 180.0f)); // W+A
        assertDir(INV_SQRT2, -INV_SQRT2, PhantomDashMechanics.computeWorldDirection(1.0f, -1.0f, 180.0f)); // W+D
    }

    @Test
    @DisplayName("Zero or invalid WASD input falls back cleanly to horizontal look direction")
    void zeroInputFallsBackToLookDirection() {
        assertDir(0.0, 1.0, PhantomDashMechanics.computeWorldDirection(0.0f, 0.0f, 0.0f));
        assertDir(-1.0, 0.0, PhantomDashMechanics.computeWorldDirection(0.0f, 0.0f, 90.0f));
        assertDir(1.0, 0.0, PhantomDashMechanics.computeWorldDirection(0.0f, 0.0f, -90.0f));
        assertDir(0.0, -1.0, PhantomDashMechanics.computeWorldDirection(0.0f, 0.0f, 180.0f));

        // Non-finite input also falls back safely
        assertDir(-1.0, 0.0, PhantomDashMechanics.computeWorldDirection(Float.NaN, Float.POSITIVE_INFINITY, 90.0f));
        assertDir(0.0, 1.0, PhantomDashMechanics.normalizeDirectionOrFallback(0.0, 0.0, 0.0f));
        assertDir(-1.0, 0.0, PhantomDashMechanics.normalizeDirectionOrFallback(Double.NaN, 1.0, 90.0f));
    }

    @Test
    @DisplayName("Normal cooldown (50t) when mana >= 12 and fallback cooldown (80t) when mana < 12")
    void cooldownSelectionAndMultiplierScaling() {
        assertEquals(50, PhantomDashMechanics.selectCooldownTicks(12.0, 1.0));
        assertEquals(50, PhantomDashMechanics.selectCooldownTicks(160.0, 1.0));
        assertEquals(80, PhantomDashMechanics.selectCooldownTicks(11.99, 1.0));
        assertEquals(80, PhantomDashMechanics.selectCooldownTicks(0.0, 1.0));

        // Multiplier scaling with safety floor
        assertEquals(40, PhantomDashMechanics.selectCooldownTicks(20.0, 0.8));
        assertEquals(64, PhantomDashMechanics.selectCooldownTicks(5.0, 0.8));
        assertEquals(PhantomDashMechanics.MIN_COOLDOWN_TICKS,
                PhantomDashMechanics.selectCooldownTicks(50.0, 0.01));
        assertEquals(50, PhantomDashMechanics.selectCooldownTicks(50.0, Double.NaN));
    }

    @Test
    @DisplayName("Air-step limits and charge gating enforce ground vs airborne rules")
    void airStepAndChargeGating() {
        assertTrue(PhantomDashMechanics.canDash(true, 0, 1, 1));
        assertTrue(PhantomDashMechanics.canDash(true, 5, 0, 1)); // Grounded always permitted with charge
        assertFalse(PhantomDashMechanics.canDash(true, 0, 1, 0)); // No charges left

        // Airborne gating
        assertTrue(PhantomDashMechanics.canDash(false, 0, 1, 1));
        assertFalse(PhantomDashMechanics.canDash(false, 1, 1, 1));
        assertFalse(PhantomDashMechanics.canDash(false, 0, 0, 1));
        assertTrue(PhantomDashMechanics.canDash(false, 1, 2, 2)); // Wave 3 double air-step hook
        assertFalse(PhantomDashMechanics.canDash(false, 2, 2, 2));
    }

    @Test
    @DisplayName("3-tick burst step math and sub-step slicing stay within 0.35b collision safety bound")
    void burstStepAndSubStepMath() {
        double perTick = PhantomDashMechanics.computePerTickDistance(1.0);
        assertEquals(1.5, perTick, EPS);
        int subSteps = PhantomDashMechanics.computeSubStepCount(perTick);
        assertTrue(subSteps >= 5);
        assertTrue(perTick / subSteps <= PhantomDashMechanics.MAX_SUBSTEP_DIST + EPS);

        double[] next = PhantomDashMechanics.computeBurstStepPosition(10.0, -4.0, 0.6, 0.8, 1.5);
        assertEquals(10.9, next[0], EPS);
        assertEquals(-2.8, next[1], EPS);

        assertEquals(0.0, PhantomDashMechanics.computeSafeStepProgress(0, 3), EPS);
        assertEquals(1.0 / 3.0, PhantomDashMechanics.computeSafeStepProgress(1, 3), EPS);
        assertEquals(1.0, PhantomDashMechanics.computeSafeStepProgress(3, 3), EPS);
        assertEquals(1.0, PhantomDashMechanics.computeSafeStepProgress(5, 3), EPS);
    }

    @Test
    @DisplayName("Dash S2C packets guard client calls via DistExecutor for dedicated-server safety")
    void packetsAreDedicatedServerSafe() throws Exception {
        String vfxPkt = Files.readString(Path.of(
                "src/main/java/com/ember/duality/combat/dash/S2CPhantomDashVfxPacket.java"), StandardCharsets.UTF_8);
        String hudPkt = Files.readString(Path.of(
                "src/main/java/com/ember/duality/combat/dash/S2CPhantomDashHudPacket.java"), StandardCharsets.UTF_8);
        String c2sPkt = Files.readString(Path.of(
                "src/main/java/com/ember/duality/combat/dash/C2SPhantomDashPacket.java"), StandardCharsets.UTF_8);

        assertTrue(vfxPkt.contains("DistExecutor.unsafeRunWhenOn(Dist.CLIENT"));
        assertFalse(vfxPkt.contains("import com.ember.duality.combat.dash.client."));
        assertTrue(hudPkt.contains("DistExecutor.unsafeRunWhenOn(Dist.CLIENT"));
        assertFalse(hudPkt.contains("import com.ember.duality.combat.dash.client."));
        assertFalse(c2sPkt.contains("net.minecraft.client"));
    }

    @Test
    @DisplayName("Perfect Flash eligibility blocks passive environmental/DoT damage and accepts combat/hazard hits")
    void perfectFlashEligibilityRules() {
        assertFalse(PhantomDashMechanics.isPerfectFlashEligible(false, false, false, false),
                "Passive fire/poison/wither/drowning/starving/fall damage must never grant Perfect Flash");
        assertTrue(PhantomDashMechanics.isPerfectFlashEligible(true, false, false, false));
        assertTrue(PhantomDashMechanics.isPerfectFlashEligible(false, true, false, false));
        assertTrue(PhantomDashMechanics.isPerfectFlashEligible(false, false, true, false));
        assertTrue(PhantomDashMechanics.isPerfectFlashEligible(false, false, false, true));
    }

    @Test
    @DisplayName("Fall distance softens by 10 blocks without negating extreme cliff drops")
    void fallDistanceReductionForgivesJumpsOnly() {
        assertEquals(0.0f, PhantomDashMechanics.reduceFallDistance(0.0f), 1e-6f);
        assertEquals(0.0f, PhantomDashMechanics.reduceFallDistance(6.5f), 1e-6f);
        assertEquals(0.0f, PhantomDashMechanics.reduceFallDistance(10.0f), 1e-6f);
        assertEquals(15.0f, PhantomDashMechanics.reduceFallDistance(25.0f), 1e-6f);
        assertEquals(90.0f, PhantomDashMechanics.reduceFallDistance(100.0f), 1e-6f);
        assertEquals(0.0f, PhantomDashMechanics.reduceFallDistance(-4.0f), 1e-6f);
        assertEquals(0.0f, PhantomDashMechanics.reduceFallDistance(Float.NaN), 1e-6f);
    }

    @Test
    @DisplayName("PhantomDashHandler enforces source eligibility, single Perfect Flash SFX, soft fall reduction, and zero camera snap")
    void handlerAuditRegressionsPinned() throws Exception {
        String handler = Files.readString(Path.of(
                "src/main/java/com/ember/duality/combat/dash/PhantomDashHandler.java"), StandardCharsets.UTF_8);
        String executor = Files.readString(Path.of(
                "src/main/java/com/ember/duality/skilltree/skill/AnimeCapstoneExecutor.java"), StandardCharsets.UTF_8);
        String keybind = Files.readString(Path.of(
                "src/main/java/com/ember/duality/keybind/KeybindHandler.java"), StandardCharsets.UTF_8);

        assertTrue(handler.contains("isPerfectFlashEligibleSource(source)"));
        assertTrue(handler.contains("PhantomDashMechanics.reduceFallDistance("));
        assertFalse(handler.contains("AMETHYST_BLOCK_CHIME"),
                "Perfect Flash chime SFX must only play once on client VFX receipt, not duplicated server-side");
        assertFalse(handler.contains("TRIDENT_THUNDER"),
                "Perfect Flash thunder SFX must only play once on client VFX receipt, not duplicated server-side");

        // Camera-snap regression guard: NEVER pass 0.0f, 0.0f with RelativeMovement.ROTATION
        assertFalse(handler.contains("0.0f, 0.0f, RelativeMovement.ROTATION"),
                "PhantomDashHandler must never snap camera to (0, 0) via RelativeMovement.ROTATION");
        assertTrue(handler.contains("player.getYRot(), player.getXRot(), RelativeMovement.ROTATION"),
                "PhantomDashHandler must preserve player yaw/pitch when teleporting with RelativeMovement.ROTATION");

        assertFalse(executor.contains("0.0f, 0.0f, RelativeMovement.ROTATION"),
                "AnimeCapstoneExecutor must never snap camera to (0, 0) via RelativeMovement.ROTATION");
        assertTrue(executor.contains("player.getYRot(), player.getXRot(), RelativeMovement.ROTATION"),
                "AnimeCapstoneExecutor must preserve player yaw/pitch when teleporting with RelativeMovement.ROTATION");

        // Live WASD read from mc.options in KeybindHandler
        assertTrue(keybind.contains("mc.options.keyUp.isDown()") && keybind.contains("mc.options.keyLeft.isDown()"),
                "KeybindHandler must read live WASD keys from mc.options for zero-lag 8-directional dash");
    }

    private static void assertDir(double expectedX, double expectedZ, double[] actual) {
        assertEquals(2, actual.length);
        assertEquals(expectedX, actual[0], EPS, "dx mismatch");
        assertEquals(expectedZ, actual[1], EPS, "dz mismatch");
        assertEquals(1.0, Math.hypot(actual[0], actual[1]), EPS, "direction must be unit length");
    }
}
