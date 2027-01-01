package com.ember.duality.wardendragon;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WardenDragonHazardTest {

    @Test
    void hazardMechanicsGateStrictlyByEncounterPhase() {
        assertFalse(WardenDragonHazardManager.enablesSculkMines(WardenDragonBossPhase.AWAKENED));
        assertFalse(WardenDragonHazardManager.enablesAftershockWave(WardenDragonBossPhase.AWAKENED));
        assertFalse(WardenDragonHazardManager.enablesSonicRift(WardenDragonBossPhase.AWAKENED));
        assertFalse(WardenDragonHazardManager.enablesCrystalVolley(WardenDragonBossPhase.AWAKENED));

        assertTrue(WardenDragonHazardManager.enablesSculkMines(WardenDragonBossPhase.WRATH));
        assertTrue(WardenDragonHazardManager.enablesAftershockWave(WardenDragonBossPhase.WRATH));
        assertFalse(WardenDragonHazardManager.enablesSonicRift(WardenDragonBossPhase.WRATH));
        assertFalse(WardenDragonHazardManager.enablesCrystalVolley(WardenDragonBossPhase.WRATH));

        assertTrue(WardenDragonHazardManager.enablesSonicRift(WardenDragonBossPhase.WARDENS_FURY));
        assertTrue(WardenDragonHazardManager.enablesCrystalVolley(WardenDragonBossPhase.WARDENS_FURY));
        assertTrue(WardenDragonHazardManager.enablesCrystalVolley(WardenDragonBossPhase.ENRAGED));
    }

    @Test
    void tectonicAftershockExpandsSmoothlyAndIsCleanlyJumpable() {
        double r0 = WardenDragonHazardManager.aftershockRadiusAt(0);
        double rMid = WardenDragonHazardManager.aftershockRadiusAt(WardenDragonHazardManager.AFTERSHOCK_DURATION_TICKS / 2);
        double rEnd = WardenDragonHazardManager.aftershockRadiusAt(WardenDragonHazardManager.AFTERSHOCK_DURATION_TICKS);
        assertEquals(WardenDragonHazardManager.AFTERSHOCK_START_RADIUS, r0, 1e-6);
        assertTrue(rMid > r0 && rMid < rEnd);
        assertEquals(WardenDragonHazardManager.AFTERSHOCK_END_RADIUS, rEnd, 1e-6);

        // Grounded target on the ring is hit; jumping target > 0.95b above ring clears cleanly!
        assertTrue(WardenDragonHazardManager.aftershockHits(rMid, 64.0, 64.0, rMid));
        assertFalse(WardenDragonHazardManager.aftershockHits(rMid, 65.15, 64.0, rMid));
        assertFalse(WardenDragonHazardManager.aftershockHits(rMid + 3.0, 64.0, 64.0, rMid));
    }

    @Test
    void apexPhase4ChainFiresOnlyInEnragedPhase() {
        WardenDragonBrain brainWrath = new WardenDragonBrain();
        brainWrath.onAttackBegan(WardenDragonAttack.DASH, 100, WardenDragonBossPhase.WRATH);
        WardenDragonAttack wrathNext = brainWrath.decide(
                WardenDragonBossPhase.WRATH, 25.0, 4.5, 1, 0.0, 105, a -> true);
        assertNull(wrathNext, "DASH -> GROUND_POUND chain must stay locked in WRATH phase");

        WardenDragonBrain brainEnraged = new WardenDragonBrain();
        brainEnraged.onAttackBegan(WardenDragonAttack.DASH, 100, WardenDragonBossPhase.ENRAGED);
        WardenDragonAttack enragedNext = brainEnraged.decide(
                WardenDragonBossPhase.ENRAGED, 25.0, 4.5, 1, 0.0, 105, a -> true);
        assertEquals(WardenDragonAttack.GROUND_POUND, enragedNext,
                "ENRAGED phase should chain DASH into GROUND_POUND while cadence is active");
    }
}
