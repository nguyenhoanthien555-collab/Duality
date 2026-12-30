package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.BossEvent;
import org.junit.jupiter.api.Test;

/**
 * The four encounter phases as a data structure: contiguous sync ids, authored transition clips, and
 * escalation that only ever relieves cadence and quickens approach - never a number the fight's
 * balance could silently depend on.
 *
 * <p>What is deliberately NOT here: health fractions. Those live on the entity, pinned by
 * {@code WardenDragonBossContractTest}, because they are the encounter's contract with the player
 * rather than a property of a phase.
 */
class WardenDragonBossPhaseTest {

    @Test
    void syncIdsAreContiguousAndMatchTheOrdinals() {
        WardenDragonBossPhase[] phases = WardenDragonBossPhase.values();
        assertEquals(4, phases.length);
        for (int i = 0; i < phases.length; i++) {
            assertEquals(i, phases[i].syncId(), phases[i] + " must sync its own ordinal");
            assertSame(phases[i], WardenDragonBossPhase.bySyncId(i));
        }
    }

    @Test
    void bySyncIdClampsRatherThanThrows() {
        // The synched int is only ever written clamped, but a corrupted or hand-edited save must
        // still resolve to a real phase rather than crash the read.
        assertSame(WardenDragonBossPhase.AWAKENED, WardenDragonBossPhase.bySyncId(-5));
        assertSame(WardenDragonBossPhase.AWAKENED, WardenDragonBossPhase.bySyncId(0));
        assertSame(WardenDragonBossPhase.ENRAGED, WardenDragonBossPhase.bySyncId(3));
        assertSame(WardenDragonBossPhase.ENRAGED, WardenDragonBossPhase.bySyncId(99));
    }

    @Test
    void everyTransitionAfterTheFirstPlaysAnAuthoredRoarOrVent() {
        assertNull(WardenDragonBossPhase.AWAKENED.transitionClip(),
                "The first phase is where the fight starts, not a transition");

        for (WardenDragonBossPhase phase : WardenDragonBossPhase.values()) {
            String clip = phase.transitionClip();
            if (clip == null) {
                continue;
            }
            assertTrue(WardenDragonTimings.has(clip),
                    phase + " names a transition clip the table does not contain");
            assertFalse(WardenDragonTimings.of(clip).loop(),
                    phase + " cannot transition through a looping clip");
        }
        assertEquals("WD_TERRITORIAL_ROAR", WardenDragonBossPhase.WRATH.transitionClip());
        assertEquals("WD_PRIMORDIAL_ROAR", WardenDragonBossPhase.WARDENS_FURY.transitionClip());
        assertEquals("WD_CORE_VENT", WardenDragonBossPhase.ENRAGED.transitionClip());
        assertEquals(124, WardenDragonTimings.of("WD_CORE_VENT").lengthTicks(),
                "The final transition is the longest moment in the fight");
    }

    @Test
    void escalationRelievesCadenceAndQuickensApproachWithoutEnds() {
        int previousRelief = -1;
        double previousSpeed = 0.0;
        for (WardenDragonBossPhase phase : WardenDragonBossPhase.values()) {
            assertTrue(phase.cadenceReliefTicks() > previousRelief,
                    phase + " must relieve more cadence than the phase before it");
            assertTrue(phase.approachSpeed() > previousSpeed,
                    phase + " must close faster than the phase before it");
            assertTrue(phase.approachSpeed() >= 1.0,
                    phase + " never slows the dragon below its base speed");
            previousRelief = phase.cadenceReliefTicks();
            previousSpeed = phase.approachSpeed();
        }
        assertEquals(2, WardenDragonBossPhase.AWAKENED.cadenceReliefTicks());
        assertEquals(1.08D, WardenDragonBossPhase.AWAKENED.approachSpeed(), 1.0e-9);
        assertEquals(14, WardenDragonBossPhase.ENRAGED.cadenceReliefTicks());
        assertEquals(1.32D, WardenDragonBossPhase.ENRAGED.approachSpeed(), 1.0e-9);
    }

    @Test
    void atLeastOrdersThePhasesWithoutLeakingOrdinals() {
        assertTrue(WardenDragonBossPhase.ENRAGED.atLeast(WardenDragonBossPhase.AWAKENED));
        assertTrue(WardenDragonBossPhase.ENRAGED.atLeast(WardenDragonBossPhase.ENRAGED));
        assertTrue(WardenDragonBossPhase.WARDENS_FURY.atLeast(WardenDragonBossPhase.WRATH));
        assertFalse(WardenDragonBossPhase.WRATH.atLeast(WardenDragonBossPhase.WARDENS_FURY));
        assertFalse(WardenDragonBossPhase.AWAKENED.atLeast(WardenDragonBossPhase.WRATH));
    }

    @Test
    void eachPhaseOwnsItsOwnBarColour() {
        assertSame(BossEvent.BossBarColor.PURPLE, WardenDragonBossPhase.AWAKENED.barColor());
        assertSame(BossEvent.BossBarColor.PINK, WardenDragonBossPhase.WRATH.barColor());
        assertSame(BossEvent.BossBarColor.RED, WardenDragonBossPhase.WARDENS_FURY.barColor());
        assertSame(BossEvent.BossBarColor.WHITE, WardenDragonBossPhase.ENRAGED.barColor());
    }
}
