package com.ember.duality.element.monster;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The §14 distance-scaling curve: a bounded, stepped function of horizontal distance from a configured
 * origin.
 *
 * <p>Only the pure function is asserted. Applying it needs a live entity's attribute map, and the applying
 * side reuses the mod's existing attribute-modifier and {@code ResistanceProfile} mechanisms rather than
 * introducing a second world-difficulty system.
 */
class MonsterDistanceScalingTest {

    /** The shipped defaults: every 1000 blocks adds 0.10, capped at 3.0. */
    private static final int STEP = 1000;
    private static final double AMOUNT = 0.10;
    private static final double MAX = 3.0;

    @Test
    @DisplayName("At the origin the multiplier is exactly 1.0")
    void originIsUnscaled() {
        assertEquals(1.0, MonsterDistanceScaling.multiplier(0.0, STEP, AMOUNT, MAX));
    }

    @Test
    @DisplayName("The multiplier rises in flat plateaus, once per completed step")
    void risesInPlateaus() {
        // Anywhere inside the first 1000 blocks is still 1.0: a partial step is not a step.
        assertEquals(1.0, MonsterDistanceScaling.multiplier(1.0, STEP, AMOUNT, MAX));
        assertEquals(1.0, MonsterDistanceScaling.multiplier(500.0, STEP, AMOUNT, MAX));
        assertEquals(1.0, MonsterDistanceScaling.multiplier(999.9, STEP, AMOUNT, MAX));

        assertEquals(1.1, MonsterDistanceScaling.multiplier(1000.0, STEP, AMOUNT, MAX), 1.0e-9);
        assertEquals(1.1, MonsterDistanceScaling.multiplier(1999.0, STEP, AMOUNT, MAX), 1.0e-9);
        assertEquals(1.2, MonsterDistanceScaling.multiplier(2000.0, STEP, AMOUNT, MAX), 1.0e-9);
        assertEquals(1.5, MonsterDistanceScaling.multiplier(5000.0, STEP, AMOUNT, MAX), 1.0e-9);
        assertEquals(2.0, MonsterDistanceScaling.multiplier(10_000.0, STEP, AMOUNT, MAX), 1.0e-9);
    }

    @Test
    @DisplayName("Scaling is capped, so it is bounded rather than infinite")
    void cappedAtMaximum() {
        // The cap is reached at 20 steps (1.0 + 20 x 0.10 = 3.0) and never exceeded thereafter.
        assertEquals(MAX, MonsterDistanceScaling.multiplier(20_000.0, STEP, AMOUNT, MAX), 1.0e-9);
        assertEquals(MAX, MonsterDistanceScaling.multiplier(21_000.0, STEP, AMOUNT, MAX), 1.0e-9);
        assertEquals(MAX, MonsterDistanceScaling.multiplier(1_000_000.0, STEP, AMOUNT, MAX), 1.0e-9);
        assertEquals(MAX, MonsterDistanceScaling.multiplier(30_000_000.0, STEP, AMOUNT, MAX), 1.0e-9);
        assertEquals(MAX, MonsterDistanceScaling.multiplier(Double.MAX_VALUE, STEP, AMOUNT, MAX), 1.0e-9);
    }

    @Test
    @DisplayName("The multiplier never drops below 1.0, whatever the inputs")
    void neverWeakensAMonster() {
        double[] distances = {-5000.0, -1.0, 0.0, 1.0, 750.0, 12_345.0, 900_000.0};
        double[] maxima = {-3.0, 0.0, 0.5, 1.0, 3.0, 100.0};
        for (double distance : distances) {
            for (double max : maxima) {
                double result = MonsterDistanceScaling.multiplier(distance, STEP, AMOUNT, max);
                assertTrue(result >= 1.0,
                        "distance=" + distance + " max=" + max + " produced " + result);
            }
        }
    }

    @Test
    @DisplayName("A negative distance is treated as the origin, not as negative scaling")
    void negativeDistanceClampsToOrigin() {
        assertEquals(1.0, MonsterDistanceScaling.multiplier(-1.0, STEP, AMOUNT, MAX));
        assertEquals(1.0, MonsterDistanceScaling.multiplier(-50_000.0, STEP, AMOUNT, MAX));
    }

    @Test
    @DisplayName("A max below 1.0 is raised to 1.0 rather than weakening the monster")
    void maximumBelowUnitIsClamped() {
        assertEquals(1.0, MonsterDistanceScaling.multiplier(50_000.0, STEP, AMOUNT, 0.25));
        assertEquals(1.0, MonsterDistanceScaling.multiplier(50_000.0, STEP, AMOUNT, -10.0));
    }

    @Test
    @DisplayName("A non-positive step or amount disables scaling instead of dividing by zero")
    void degenerateParametersDisableScaling() {
        assertEquals(1.0, MonsterDistanceScaling.multiplier(50_000.0, 0, AMOUNT, MAX));
        assertEquals(1.0, MonsterDistanceScaling.multiplier(50_000.0, -1000, AMOUNT, MAX));
        assertEquals(1.0, MonsterDistanceScaling.multiplier(50_000.0, STEP, 0.0, MAX));
        assertEquals(1.0, MonsterDistanceScaling.multiplier(50_000.0, STEP, -0.5, MAX));
        assertDoesNotThrow(() -> MonsterDistanceScaling.multiplier(50_000.0, 0, 0.0, 0.0));
    }

    @Test
    @DisplayName("Scaling is monotonic in distance")
    void monotonicInDistance() {
        double previous = 0.0;
        for (double distance = 0.0; distance <= 40_000.0; distance += 250.0) {
            double result = MonsterDistanceScaling.multiplier(distance, STEP, AMOUNT, MAX);
            assertTrue(result >= previous, "Distance " + distance + " weakened the multiplier");
            previous = result;
        }
    }

    @Test
    @DisplayName("A configurable step and amount change the curve as expected")
    void stepAndAmountAreConfigurable() {
        // Half the step size doubles how fast difficulty climbs.
        assertEquals(1.2, MonsterDistanceScaling.multiplier(1000.0, 500, AMOUNT, MAX), 1.0e-9);
        // A larger per-step amount reaches the cap sooner.
        assertEquals(2.0, MonsterDistanceScaling.multiplier(1000.0, 1000, 1.0, MAX), 1.0e-9);
        assertEquals(MAX, MonsterDistanceScaling.multiplier(2000.0, 1000, 1.0, MAX), 1.0e-9);
    }

    @Test
    @DisplayName("Distance is horizontal: height never contributes")
    void distanceIgnoresHeight() {
        // The function takes no Y at all, which is the guarantee — a monster in a deep cave scales the same
        // as one on the surface directly above it.
        assertEquals(0.0, MonsterDistanceScaling.horizontalDistance(0.0, 0.0, 0.0, 0.0));
        assertEquals(1000.0, MonsterDistanceScaling.horizontalDistance(1000.0, 0.0, 0.0, 0.0), 1.0e-9);
        assertEquals(1000.0, MonsterDistanceScaling.horizontalDistance(0.0, 1000.0, 0.0, 0.0), 1.0e-9);
        assertEquals(5.0, MonsterDistanceScaling.horizontalDistance(3.0, 4.0, 0.0, 0.0), 1.0e-9);
    }

    @Test
    @DisplayName("Distance is measured from the configured origin, in every direction")
    void distanceIsRelativeToOrigin() {
        assertEquals(0.0, MonsterDistanceScaling.horizontalDistance(500.0, -500.0, 500.0, -500.0), 1.0e-9);
        assertEquals(1000.0, MonsterDistanceScaling.horizontalDistance(1500.0, 0.0, 500.0, 0.0), 1.0e-9);
        assertEquals(1000.0, MonsterDistanceScaling.horizontalDistance(-500.0, 0.0, 500.0, 0.0), 1.0e-9);
        assertEquals(
                MonsterDistanceScaling.horizontalDistance(1000.0, 0.0, 0.0, 0.0),
                MonsterDistanceScaling.horizontalDistance(-1000.0, 0.0, 0.0, 0.0),
                1.0e-9);
    }

    @Test
    @DisplayName("Without a registered config, scaling is inert rather than throwing")
    void configAbsentMeansNoScaling() {
        // ForgeConfigSpec fields are null in a unit-test JVM. The read path must degrade to 1.0.
        assertEquals(1.0, MonsterDistanceScaling.multiplierAt(0.0, 0.0));
        assertEquals(1.0, MonsterDistanceScaling.multiplierAt(500_000.0, 500_000.0));
        assertEquals(1.0, MonsterDistanceScaling.multiplierFor(null));
    }

    @Test
    @DisplayName("Armor is granted in points because a multiplied base of zero would be a no-op")
    void armorIsAdditive() {
        assertTrue(MonsterDistanceScaling.ARMOR_POINTS_PER_MULTIPLIER > 0.0);
        // At the shipped cap of 3.0 the monster gains (3.0 - 1.0) x 10 = 20 armor points.
        double atCap = (MAX - 1.0) * MonsterDistanceScaling.ARMOR_POINTS_PER_MULTIPLIER;
        assertEquals(20.0, atCap, 1.0e-9);
    }
}
