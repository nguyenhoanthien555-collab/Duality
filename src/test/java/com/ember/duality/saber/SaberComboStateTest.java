package com.ember.duality.saber;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The combo counter that arms the beam finisher: five swings performed inside the window, not five landed
 * hits, and a lapse restarts the count. Pure arithmetic, so this is the exact contract the server runs.
 */
class SaberComboStateTest {

    @Test
    @DisplayName("a fresh combo has counted nothing and is not a finisher")
    void freshIsEmpty() {
        SaberComboState combo = SaberComboState.fresh();
        assertEquals(0, combo.count());
        assertFalse(combo.isFinisher());
    }

    @Test
    @DisplayName("the first swing counts one")
    void firstSwingCountsOne() {
        SaberComboState combo = SaberComboState.fresh();
        combo.registerSwing(0L);
        assertEquals(1, combo.count());
        assertFalse(combo.isFinisher());
    }

    @Test
    @DisplayName("five swings inside the window reach the finisher on the fifth")
    void fiveSwingsInsideWindowFinish() {
        SaberComboState combo = SaberComboState.fresh();
        long t = 0L;
        for (int i = 1; i <= SaberRules.COMBO_FINISHER_COUNT; i++) {
            combo.registerSwing(t);
            assertEquals(i, combo.count());
            assertEquals(i == SaberRules.COMBO_FINISHER_COUNT, combo.isFinisher(),
                    "finisher must arm exactly on swing " + SaberRules.COMBO_FINISHER_COUNT);
            t += 16L; // normal swing cadence, well inside COMBO_WINDOW_TICKS
        }
    }

    @Test
    @DisplayName("counting is by swings performed, not landed hits (air swings still advance)")
    void countsSwingsNotHits() {
        // No hit information is passed at all — the state only ever sees swing starts. Reaching the
        // finisher from five registerSwing calls is the proof that connecting is not required.
        SaberComboState combo = SaberComboState.fresh();
        for (int i = 0; i < SaberRules.COMBO_FINISHER_COUNT; i++) {
            combo.registerSwing(i * 10L);
        }
        assertTrue(combo.isFinisher());
    }

    @Test
    @DisplayName("a swing after the window lapses restarts the count at one")
    void lapseResetsToOne() {
        SaberComboState combo = SaberComboState.fresh();
        combo.registerSwing(0L);
        combo.registerSwing(10L);
        assertEquals(2, combo.count());

        combo.registerSwing(10L + SaberRules.COMBO_WINDOW_TICKS + 1L); // just past the window
        assertEquals(1, combo.count(), "a lapsed combo must restart, not continue");
        assertFalse(combo.isFinisher());
    }

    @Test
    @DisplayName("a swing exactly on the window boundary still continues the combo")
    void boundaryIsInclusive() {
        SaberComboState combo = SaberComboState.fresh();
        combo.registerSwing(0L);
        combo.registerSwing(SaberRules.COMBO_WINDOW_TICKS); // exactly the window edge
        assertEquals(2, combo.count(), "the window edge is inside the window, not past it");
    }

    @Test
    @DisplayName("a lapse before the fifth swing prevents the finisher")
    void lapseBeforeFiveDeniesFinisher() {
        SaberComboState combo = SaberComboState.fresh();
        long t = 0L;
        for (int i = 0; i < 4; i++) { // four swings, combo at 4
            combo.registerSwing(t);
            t += 16L;
        }
        assertEquals(4, combo.count());

        combo.registerSwing(t + SaberRules.COMBO_WINDOW_TICKS + 5L); // fifth swing, but after a lapse
        assertEquals(1, combo.count());
        assertFalse(combo.isFinisher(), "a paused flurry does not carry its count into the next combo");
    }

    @Test
    @DisplayName("resetAfterFinisher clears the count so the next swing opens a fresh combo")
    void resetAfterFinisherClears() {
        SaberComboState combo = SaberComboState.fresh();
        for (int i = 0; i < SaberRules.COMBO_FINISHER_COUNT; i++) {
            combo.registerSwing(i * 16L);
        }
        assertTrue(combo.isFinisher());

        combo.resetAfterFinisher();
        assertEquals(0, combo.count());
        assertFalse(combo.isFinisher());

        combo.registerSwing(SaberRules.COMBO_FINISHER_COUNT * 16L); // next swing within window of the last
        assertEquals(1, combo.count(), "the spent combo must not extend; the sixth swing opens a new one");
    }
}
