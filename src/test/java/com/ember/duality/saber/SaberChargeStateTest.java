package com.ember.duality.saber;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The charged-slash threshold: a hold shorter than the charge time fizzles; at or past it, it fires. */
class SaberChargeStateTest {

    @Test
    @DisplayName("a hold below the charge time is not releasable")
    void belowThresholdFizzles() {
        assertFalse(SaberChargeState.isReleasable(0));
        assertFalse(SaberChargeState.isReleasable(SaberRules.CHARGE_TICKS - 1));
    }

    @Test
    @DisplayName("a hold at or past the charge time is releasable")
    void atOrPastThresholdFires() {
        assertTrue(SaberChargeState.isReleasable(SaberRules.CHARGE_TICKS));
        assertTrue(SaberChargeState.isReleasable(SaberRules.CHARGE_TICKS + 40));
    }
}
