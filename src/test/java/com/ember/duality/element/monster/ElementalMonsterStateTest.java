package com.ember.duality.element.monster;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Proves the monster status machine is deterministic and cannot stack indefinitely (§13).
 */
class ElementalMonsterStateTest {

    @Test
    @DisplayName("The six specified states exist and nothing else does")
    void statesMatchSpecification() {
        assertEquals(6, ElementalMonsterState.values().length);
        assertEquals(
                EnumSet.of(ElementalMonsterState.NORMAL, ElementalMonsterState.ENRAGED,
                        ElementalMonsterState.ARMORED, ElementalMonsterState.EXPOSED,
                        ElementalMonsterState.CORRUPTED, ElementalMonsterState.STAGGERED),
                EnumSet.allOf(ElementalMonsterState.class));
        assertTrue(ElementalMonsterState.NORMAL.isBaseline());
        for (ElementalMonsterState state : ElementalMonsterState.values()) {
            if (state != ElementalMonsterState.NORMAL) {
                assertFalse(state.isBaseline(), state + " must not be baseline");
            }
        }
    }

    @Test
    @DisplayName("Transitions are deterministic: the same query always gives the same answer")
    void transitionsAreDeterministic() {
        for (ElementalMonsterState from : ElementalMonsterState.values()) {
            for (ElementalMonsterState to : ElementalMonsterState.values()) {
                boolean first = from.canTransitionTo(to);
                for (int i = 0; i < 5; i++) {
                    assertEquals(first, from.canTransitionTo(to),
                            from + " -> " + to + " must be a stable answer");
                }
            }
        }
    }

    @Test
    @DisplayName("Every state can recover to NORMAL, and no state may re-enter itself")
    void recoveryAlwaysLegalAndSelfTransitionNever() {
        for (ElementalMonsterState state : ElementalMonsterState.values()) {
            assertTrue(state.canTransitionTo(ElementalMonsterState.NORMAL),
                    state + " must be able to recover to NORMAL");
            if (state != ElementalMonsterState.NORMAL) {
                assertFalse(state.canTransitionTo(state), state + " must not re-enter itself");
            }
        }
        // NORMAL -> NORMAL is the recovery rule, not a self-loop that changes anything.
        assertTrue(ElementalMonsterState.NORMAL.canTransitionTo(ElementalMonsterState.NORMAL));
    }

    @Test
    @DisplayName("A null target state is never a legal transition")
    void nullTargetRejected() {
        for (ElementalMonsterState state : ElementalMonsterState.values()) {
            assertFalse(state.canTransitionTo(null));
        }
    }

    @Test
    @DisplayName("STAGGERED cannot be chained: its only exit is recovery to NORMAL")
    void staggerCannotBeChained() {
        for (ElementalMonsterState to : ElementalMonsterState.values()) {
            boolean legal = ElementalMonsterState.STAGGERED.canTransitionTo(to);
            assertEquals(to == ElementalMonsterState.NORMAL, legal,
                    "STAGGERED -> " + to + " must only be legal for NORMAL");
        }
    }

    @Test
    @DisplayName("No state can refresh itself, so a state's timer can never be extended in place")
    void noStateCanRefreshItself() {
        // This, not acyclicity, is what bounds a status. ENRAGED -> EXPOSED -> ENRAGED is a legitimate
        // escalation loop and is deliberately legal; what would make a status indefinite is re-entering the
        // state you are already in, because that is the only way to reset its remaining ticks without first
        // expiring to baseline. Every non-baseline state therefore refuses itself, and tick() carries it back
        // to NORMAL in bounded time (see ElementalMonsterCapabilityTest).
        for (ElementalMonsterState state : ElementalMonsterState.values()) {
            if (state == ElementalMonsterState.NORMAL) continue;
            assertFalse(state.canTransitionTo(state),
                    state + " must refuse itself so its duration cannot be refreshed");
        }
    }

    @Test
    @DisplayName("Every non-baseline state has a path back to NORMAL in one step")
    void everyStateExitsToBaselineImmediately() {
        for (ElementalMonsterState state : ElementalMonsterState.values()) {
            assertTrue(state.canTransitionTo(ElementalMonsterState.NORMAL),
                    state + " must have a one-step exit to baseline");
        }
    }

    @Test
    @DisplayName("NORMAL is the only hub: it reaches every state, and no other state does")
    void normalIsTheOnlyHub() {
        for (ElementalMonsterState to : ElementalMonsterState.values()) {
            assertTrue(ElementalMonsterState.NORMAL.canTransitionTo(to),
                    "NORMAL must reach " + to);
        }
        for (ElementalMonsterState from : ElementalMonsterState.values()) {
            if (from == ElementalMonsterState.NORMAL) continue;
            long reachable = EnumSet.allOf(ElementalMonsterState.class).stream()
                    .filter(from::canTransitionTo)
                    .count();
            assertTrue(reachable < ElementalMonsterState.values().length,
                    from + " must not reach every state");
        }
    }

    @Test
    @DisplayName("fromName round-trips every state and falls back to NORMAL, never throwing")
    void fromNameIsTotal() {
        for (ElementalMonsterState state : ElementalMonsterState.values()) {
            assertSame(state, ElementalMonsterState.fromName(state.name()));
        }
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterState.fromName(null));
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterState.fromName(""));
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterState.fromName("ELITE"));
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterState.fromName("enraged"));
    }

    @Test
    @DisplayName("byOrdinal round-trips every state and clamps out-of-range indices to NORMAL")
    void byOrdinalIsTotal() {
        for (ElementalMonsterState state : ElementalMonsterState.values()) {
            assertSame(state, ElementalMonsterState.byOrdinal(state.ordinal()));
        }
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterState.byOrdinal(-1));
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterState.byOrdinal(6));
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterState.byOrdinal(Integer.MAX_VALUE));
    }
}
