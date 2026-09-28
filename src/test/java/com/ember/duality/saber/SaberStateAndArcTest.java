package com.ember.duality.saber;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Secret Saber's combat arithmetic, driven headlessly — {@link SaberAttackState} and
 * {@link SaberArc} are deliberately free of Minecraft classes precisely so this suite can
 * pin the contract the server's hit checks and the client's trail sampling both read.
 */
@DisplayName("Saber attack state and blade arc")
class SaberStateAndArcTest {

    // ---- SaberAttackState: phase boundaries and the half-open hit window ----

    @Test
    @DisplayName("phase constants sum to the total swing length")
    void phaseConstantsSumToTotal() {
        assertEquals(3, SaberAttackState.WINDUP_TICKS);
        assertEquals(6, SaberAttackState.ACTIVE_TICKS);
        assertEquals(5, SaberAttackState.RECOVERY_TICKS);
        assertEquals(
                SaberAttackState.WINDUP_TICKS + SaberAttackState.ACTIVE_TICKS + SaberAttackState.RECOVERY_TICKS,
                SaberAttackState.TOTAL_TICKS,
                "TOTAL_TICKS must stay windup + active + recovery — the animation is authored to it");
    }

    @Test
    @DisplayName("active window is exactly ACTIVE_TICKS wide and half-open on both edges")
    void activeWindowIsHalfOpen() {
        SaberAttackState swing = SaberAttackState.begin(SaberAttackState.SlashDirection.HORIZONTAL, 100L);

        // The window opens exactly at start + windup, not before.
        assertFalse(swing.isActiveAt(100L), "the swing's own tick is still wind-up");
        assertFalse(swing.isActiveAt(102L), "last wind-up tick cannot hit");
        assertTrue(swing.isActiveAt(103L), "window opens at start + WINDUP_TICKS");

        // The window closes exclusive: start + WINDUP + ACTIVE is recovery, not active.
        assertTrue(swing.isActiveAt(108L), "last active tick is start + WINDUP + ACTIVE - 1");
        assertFalse(swing.isActiveAt(109L), "window is half-open — the close tick is recovery");
    }

    @Test
    @DisplayName("active window width is exactly ACTIVE_TICKS, no drift")
    void activeWindowWidthIsExact() {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            SaberAttackState swing = SaberAttackState.begin(direction, -50L);
            int activeTicks = 0;
            for (long tick = -200L; tick <= 200L; tick++) {
                if (swing.isActiveAt(tick)) {
                    activeTicks++;
                }
            }
            assertEquals(SaberAttackState.ACTIVE_TICKS, activeTicks,
                    "direction " + direction + " must have an exactly ACTIVE_TICKS-wide window");
        }
    }

    @Test
    @DisplayName("recovery keeps the swing unfinished — recovery-frame hits stay impossible")
    void recoveryIsNotFinished() {
        SaberAttackState swing = SaberAttackState.begin(SaberAttackState.SlashDirection.VERTICAL, 0L);

        assertFalse(swing.isFinishedAt(13L), "last recovery tick is not finished");
        assertTrue(swing.isFinishedAt(14L), "finished exactly at start + TOTAL_TICKS");

        // The overlap the brief forbids: past the active window but still recovering,
        // isActiveAt is false AND isFinishedAt is false.
        assertFalse(swing.isActiveAt(12L));
        assertFalse(swing.isFinishedAt(12L));
    }

    @Test
    @DisplayName("next swing is gated by total swing length plus cooldown")
    void nextSwingAllowedAtIncludesCooldown() {
        SaberAttackState swing = SaberAttackState.begin(SaberAttackState.SlashDirection.DIAGONAL, 200L);
        assertEquals(
                200L + SaberAttackState.TOTAL_TICKS + SaberAttackState.COOLDOWN_TICKS,
                swing.nextSwingAllowedAt());
    }

    @Test
    @DisplayName("begin stores direction and start tick; boundaries report absolute ticks")
    void beginStoresStateAndReportsAbsoluteTicks() {
        SaberAttackState swing = SaberAttackState.begin(SaberAttackState.SlashDirection.REVERSE_DIAGONAL, 1234L);
        assertSame(SaberAttackState.SlashDirection.REVERSE_DIAGONAL, swing.direction());
        assertEquals(1234L, swing.startTick());
        assertEquals(1234L + SaberAttackState.WINDUP_TICKS, swing.activeFrom());
        assertEquals(1234L + SaberAttackState.WINDUP_TICKS + SaberAttackState.ACTIVE_TICKS, swing.activeUntil());
    }

    // ---- SaberArc: the trajectory the trail samples and the hit arc shares ----

    @Test
    @DisplayName("ease clamps outside [0,1] and hits exact endpoints and midpoint")
    void easeEndpoints() {
        assertEquals(0.0, SaberArc.ease(0.0), 1e-9);
        assertEquals(1.0, SaberArc.ease(1.0), 1e-9);
        assertEquals(0.5, SaberArc.ease(0.5), 1e-9);
        assertEquals(0.0, SaberArc.ease(-1.0), 1e-9, "before the window the blade has not left the start pose");
        assertEquals(1.0, SaberArc.ease(2.0), 1e-9, "past the window the blade holds the end pose");
    }

    @Test
    @DisplayName("every direction opens and closes at its authored endpoints")
    void arcEndpointsMatchSpec() {
        // The four arcs' start and end poses, in degrees — the authored spec the trail renders
        // and the hit arc share. Each opens wound-up on one side and closes through the other.
        assertEquals(75.0, SaberArc.yawAt(SaberAttackState.SlashDirection.HORIZONTAL, 0.0), 1e-9);
        assertEquals(-75.0, SaberArc.yawAt(SaberAttackState.SlashDirection.HORIZONTAL, 1.0), 1e-9);
        assertEquals(3.75, SaberArc.pitchAt(SaberAttackState.SlashDirection.HORIZONTAL, 0.0), 1e-9);
        assertEquals(-3.75, SaberArc.pitchAt(SaberAttackState.SlashDirection.HORIZONTAL, 1.0), 1e-9);

        assertEquals(-10.0, SaberArc.yawAt(SaberAttackState.SlashDirection.VERTICAL, 0.0), 1e-9);
        assertEquals(10.0, SaberArc.yawAt(SaberAttackState.SlashDirection.VERTICAL, 1.0), 1e-9);
        assertEquals(60.0, SaberArc.pitchAt(SaberAttackState.SlashDirection.VERTICAL, 0.0), 1e-9);
        assertEquals(-60.0, SaberArc.pitchAt(SaberAttackState.SlashDirection.VERTICAL, 1.0), 1e-9);

        assertEquals(55.0, SaberArc.yawAt(SaberAttackState.SlashDirection.DIAGONAL, 0.0), 1e-9);
        assertEquals(-55.0, SaberArc.yawAt(SaberAttackState.SlashDirection.DIAGONAL, 1.0), 1e-9);
        assertEquals(42.5, SaberArc.pitchAt(SaberAttackState.SlashDirection.DIAGONAL, 0.0), 1e-9);
        assertEquals(-42.5, SaberArc.pitchAt(SaberAttackState.SlashDirection.DIAGONAL, 1.0), 1e-9);

        assertEquals(-55.0, SaberArc.yawAt(SaberAttackState.SlashDirection.REVERSE_DIAGONAL, 0.0), 1e-9);
        assertEquals(55.0, SaberArc.yawAt(SaberAttackState.SlashDirection.REVERSE_DIAGONAL, 1.0), 1e-9);
        assertEquals(-42.5, SaberArc.pitchAt(SaberAttackState.SlashDirection.REVERSE_DIAGONAL, 0.0), 1e-9);
        assertEquals(42.5, SaberArc.pitchAt(SaberAttackState.SlashDirection.REVERSE_DIAGONAL, 1.0), 1e-9);
    }

    @Test
    @DisplayName("yaw travel spans the full sweep for every direction")
    void yawTravelSpansFullSweep() {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            double travel = Math.abs(SaberArc.yawAt(direction, 1.0) - SaberArc.yawAt(direction, 0.0));
            assertEquals(SaberArc.yawSweep(direction), travel, 1e-9,
                    "yaw endpoints sit at plus/minus half the sweep for " + direction);
        }
    }

    @Test
    @DisplayName("pitch travel spans the full sweep except the near-level lateral cut")
    void pitchTravelSpansFullSweep() {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            double travel = Math.abs(SaberArc.pitchAt(direction, 1.0) - SaberArc.pitchAt(direction, 0.0));
            if (direction == SaberAttackState.SlashDirection.HORIZONTAL) {
                assertEquals(SaberArc.pitchSweep(direction) * 0.5, travel, 1e-9,
                        "the lateral cut only tilts a quarter-sweep each way");
            } else {
                assertEquals(SaberArc.pitchSweep(direction), travel, 1e-9,
                        "pitch endpoints sit at plus/minus half the sweep for " + direction);
            }
        }
    }

    @Test
    @DisplayName("the two diagonals are mirrors: same sweep, opposite yaw and pitch travel")
    void diagonalsAreMirrorImages() {
        double dYaw0 = SaberArc.yawAt(SaberAttackState.SlashDirection.DIAGONAL, 0.0);
        double rYaw0 = SaberArc.yawAt(SaberAttackState.SlashDirection.REVERSE_DIAGONAL, 0.0);
        double dPitch0 = SaberArc.pitchAt(SaberAttackState.SlashDirection.DIAGONAL, 0.0);
        double rPitch0 = SaberArc.pitchAt(SaberAttackState.SlashDirection.REVERSE_DIAGONAL, 0.0);

        assertEquals(dYaw0, -rYaw0, 1e-9, "reverse diagonal opens where diagonal closes");
        assertEquals(dPitch0, -rPitch0, 1e-9, "one diagonal falls, the other rises");
        assertEquals(SaberArc.yawSweep(SaberAttackState.SlashDirection.DIAGONAL),
                SaberArc.yawSweep(SaberAttackState.SlashDirection.REVERSE_DIAGONAL), 1e-9);
    }

    @Test
    @DisplayName("horizontal is the widest lateral read; vertical owns the pitch extremes")
    void directionFamiliesAreDistinct() {
        double maxPitch = Double.MIN_VALUE;
        double maxYaw = Double.MIN_VALUE;
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            maxPitch = Math.max(maxPitch, SaberArc.pitchSweep(direction));
            maxYaw = Math.max(maxYaw, SaberArc.yawSweep(direction));
        }
        assertEquals(SaberArc.yawSweep(SaberAttackState.SlashDirection.HORIZONTAL), maxYaw, 1e-9,
                "horizontal is the widest yaw sweep in the moveset");
        assertEquals(SaberArc.pitchSweep(SaberAttackState.SlashDirection.VERTICAL), maxPitch, 1e-9,
                "vertical is the widest pitch sweep in the moveset");
    }

    @Test
    @DisplayName("all sweeps are positive travel magnitudes")
    void sweepsArePositive() {
        for (SaberAttackState.SlashDirection direction : SaberAttackState.SlashDirection.values()) {
            assertTrue(SaberArc.yawSweep(direction) > 0.0, "yaw sweep for " + direction);
            assertTrue(SaberArc.pitchSweep(direction) > 0.0, "pitch sweep for " + direction);
        }
    }

    @Test
    @DisplayName("blade and sample constants stay inside their designed envelope")
    void geometryConstants() {
        assertTrue(SaberArc.BLADE_LENGTH > 1.5 && SaberArc.BLADE_LENGTH < 3.5,
                "the blade reads long without swallowing the screen");
        assertTrue(SaberArc.SAMPLES >= 8,
                "below eight samples a fast slash shows polygonal stepping in the ribbon");
        assertTrue(SaberArc.SAMPLES <= 24,
                "the sample budget is bounded — per-slash vertex cost must stay trivial");
    }

    // ---- SaberTier: the variant contract (pure parts only; stack behaviour is vanilla NBT) ----

    @Test
    @DisplayName("tier ids round-trip and unknown or null ids read as the base form")
    void tierIdParsingIsTolerant() {
        assertSame(SaberTier.GREEN, SaberTier.fromId("green"));
        assertSame(SaberTier.BLACK, SaberTier.fromId("black"));
        assertSame(SaberTier.GREEN, SaberTier.fromId("darkness"), "BLACK is never 'darkness' — no faction word parses");
        assertSame(SaberTier.GREEN, SaberTier.fromId("garbage"));
        assertSame(SaberTier.GREEN, SaberTier.fromId(null));
        assertEquals("green", SaberTier.GREEN.id());
        assertEquals("black", SaberTier.BLACK.id());
        assertEquals("duality:saber_tier", SaberTier.TAG);
    }

    @Test
    @DisplayName("the upgrade is power only: BLACK multiplies, GREEN is the baseline")
    void tierDamageMultipliers() {
        assertEquals(1.0f, SaberTier.GREEN.damageMultiplier(), 1e-6f);
        assertEquals(1.5f, SaberTier.BLACK.damageMultiplier(), 1e-6f);
    }

    @Test
    @DisplayName("GREEN energy colour is saturated green — not cyan, not turquoise")
    void greenEnergyIsGreenNotCyan() {
        int color = SaberTier.GREEN.energyColor();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        assertTrue(g >= 200, "green channel must dominate: got " + g);
        assertTrue(r < g && b < g, "green must dominate both other channels");
        assertTrue(b < g - 100, "blue must be far below green — no cyan drift (g=" + g + ", b=" + b + ")");
        assertTrue(r > 0 && b > 0, "the colour keeps a trace of life, not a pure channel");
    }

    @Test
    @DisplayName("BLACK energy colour is near-black and neutral — not purple, not blue")
    void blackEnergyIsNeutralNearBlack() {
        int color = SaberTier.BLACK.energyColor();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        assertTrue(r < 24 && g < 24 && b < 24, "near-black body (r=" + r + ", g=" + g + ", b=" + b + ")");
        assertTrue(Math.abs(b - r) <= 8, "no purple/blue lean: blue-red gap must stay tiny");
        assertTrue(Math.abs(g - r) <= 8, "neutral tint, not green-black");
    }
}
