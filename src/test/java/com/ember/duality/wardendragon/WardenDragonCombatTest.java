package com.ember.duality.wardendragon;

import com.ember.duality.wardendragon.WardenDragonTimings.Clip;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the Warden Dragon's state machine can be driven through every authored clip without lying,
 * sticking, or firing an event twice.
 *
 * <p>WHAT THIS COVERS THAT THE TIMING SUITE DOES NOT. {@code WardenDragonTimingsTest} proves the two
 * copies of the timing agree with each other. It says nothing about whether anything can be <em>run</em>
 * against them: a table can be perfectly self-consistent while the controller reading it deadlocks on the
 * three clips that carry no {@code IMPACT}, restarts a stagger on every tick of a fire tick, or applies
 * one attack's cooldown to another. Those are this suite's business.
 *
 * <p>WHY IT MATTERS MORE THAN USUAL HERE. This suite was written while blocker B1 stood - no
 * {@code warden_dragon.geo.json}, nothing to render, no runtime check possible - and the machine was
 * built without Minecraft in it precisely so that this suite could stand in for the runtime. B1 has
 * since closed and the boss has been played live, but the relationship holds: the live pass checks
 * behaviour, while every clip is still driven tick by tick here, against the generated tick numbers
 * rather than numbers restated in this file.
 *
 * <p>The one number this file does choose is a cooldown length, because cooldown length is the one thing
 * {@link WardenDragonCombat} takes from its caller rather than from the asset.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §9 (slice tick table), §12 (marker census and its implications)
 */
@DisplayName("Warden Dragon combat state machine")
class WardenDragonCombatTest {

    /** The eight cycling clips, which have no last tick and so can never own the state. */
    private static final Set<String> LOOPING = Set.of(
            "WD_IDLE", "WD_COMBAT_IDLE", "WD_ENRAGED_READY", "WD_WALK",
            "WD_HEAVY_WALK", "WD_RUN", "WD_TURN_LEFT", "WD_TURN_RIGHT");

    /** A clip with all six markers, used wherever a test needs a fully furnished attack. */
    private static final String BITE = "WD_BITE";

    /** A clip with no {@code TELEGRAPH} and no {@code CHARGE}: committed from its first tick. */
    private static final String STAGGER = "WD_HIT_LIGHT";

    @Test
    @DisplayName("every one-shot clip runs to completion and fires exactly the markers it carries")
    void everyOneShotClipCompletesWithoutDeadlock() {
        int checked = 0;
        for (Clip clip : WardenDragonTimings.all()) {
            if (clip.loop()) {
                continue;
            }
            WardenDragonCombat combat = new WardenDragonCombat();
            assertTrue(combat.beginAttack(clip.name(), 0), clip.name() + " should be startable");
            assertSame(WardenDragonState.ATTACKING, combat.state());
            assertEquals(clip.name(), combat.clipName());

            Map<WardenDragonMarker, Integer> firedAt = runToCompletion(combat, clip);

            Set<WardenDragonMarker> carried = EnumSet.noneOf(WardenDragonMarker.class);
            for (WardenDragonMarker marker : WardenDragonMarker.IN_ORDER) {
                if (marker.isPresentIn(clip)) {
                    carried.add(marker);
                }
            }
            assertEquals(carried, firedAt.keySet(), "markers fired for " + clip.name());
            for (WardenDragonMarker marker : carried) {
                assertEquals(marker.tickIn(clip), firedAt.get(marker).intValue(),
                        marker + " of " + clip.name() + " fired on the wrong tick");
            }
            assertSame(WardenDragonState.IDLE, combat.state(), clip.name() + " should release to IDLE");
            assertNull(combat.clip(), clip.name() + " should release its clip");
            checked++;
        }
        assertEquals(35, checked, "the 43 canonical clips less the eight cycling ones");
    }

    @Test
    @DisplayName("the eight cycling clips are refused as attacks, and so are names the asset does not have")
    void loopingAndUnknownClipsAreRefused() {
        WardenDragonCombat combat = new WardenDragonCombat();
        for (String name : LOOPING) {
            assertTrue(WardenDragonTimings.has(name), name + " should be one of the 43");
            assertFalse(combat.beginAttack(name, 0), name + " loops, so it has no tick to release on");
        }
        assertFalse(combat.beginAttack("WD_DEATH", 0), "the E4 asset carries no death clip");
        assertFalse(combat.beginAttack("", 0));
        assertSame(WardenDragonState.IDLE, combat.state());
        assertNull(combat.clip());
    }

    @Test
    @DisplayName("movement selects between the two locomotion states and never overrides a running clip")
    void movementOnlySelectsBetweenIdleAndMoving() {
        WardenDragonCombat combat = new WardenDragonCombat();
        assertSame(WardenDragonState.IDLE, combat.state());
        combat.setMoving(true);
        assertSame(WardenDragonState.MOVING, combat.state());
        combat.setMoving(false);
        assertSame(WardenDragonState.IDLE, combat.state());

        combat.setMoving(true);
        assertTrue(combat.beginAttack(BITE, 0));
        combat.setMoving(false);
        assertSame(WardenDragonState.ATTACKING, combat.state(), "movement must not cancel an attack");

        combat.setMoving(true);
        runToCompletion(combat, WardenDragonTimings.of(BITE));
        assertSame(WardenDragonState.MOVING, combat.state(), "a clip releases into the movement it finds");
    }

    @Test
    @DisplayName("an attack is interruptible before CHARGE, committed until RECOVERY, then interruptible again")
    void commitmentFollowsTheChargeAndRecoveryMarkers() {
        Clip bite = WardenDragonTimings.of(BITE);
        assertNotNull(bite);
        assertTrue(bite.hasCharge() && bite.hasRecovery(), BITE + " should carry both boundary markers");

        for (int arrivedAt = 0; arrivedAt <= bite.lengthTicks(); arrivedAt++) {
            WardenDragonCombat combat = new WardenDragonCombat();
            assertTrue(combat.beginAttack(BITE, 0));
            for (int i = 0; i < arrivedAt; i++) {
                combat.tick();
            }
            assertEquals(arrivedAt, combat.elapsed(), "the clip should sit on the tick it was driven to");

            boolean open = arrivedAt < bite.charge() || arrivedAt >= bite.recovery();
            assertEquals(open, combat.isInterruptible(), "interruptible at tick " + arrivedAt);
            assertEquals(open, combat.beginHitReaction(STAGGER),
                    "a stagger should land exactly when the attack is interruptible, at tick " + arrivedAt);
        }
    }

    @Test
    @DisplayName("a stagger absorbs further hits until its own recovery, so hitting every tick plays one clip")
    void aStaggerDoesNotRestartOnEveryHit() {
        Clip stagger = WardenDragonTimings.of(STAGGER);
        assertNotNull(stagger);
        assertFalse(stagger.hasCharge(), "a stagger has no CHARGE, so it is committed from its first tick");

        WardenDragonCombat combat = new WardenDragonCombat();
        assertTrue(combat.beginHitReaction(STAGGER));
        for (int arrivedAt = 0; arrivedAt < stagger.recovery(); arrivedAt++) {
            assertFalse(combat.beginHitReaction(STAGGER), "hit absorbed at tick " + arrivedAt);
            assertEquals(arrivedAt, combat.elapsed(), "an absorbed hit must not rewind the clip");
            combat.tick();
        }
        assertEquals(stagger.recovery(), combat.elapsed());
        assertSame(WardenDragonState.RECOVERY, combat.state());
        assertTrue(combat.beginHitReaction(STAGGER), "past its recovery a stagger may be re-triggered");
        assertSame(WardenDragonState.HIT, combat.state());
        assertEquals(0, combat.elapsed());
    }

    @Test
    @DisplayName("a cooldown blocks the clip it was set on and no other")
    void cooldownAppliesToOneClipAtATime() {
        Clip bite = WardenDragonTimings.of(BITE);
        int cooldown = 60;
        WardenDragonCombat combat = new WardenDragonCombat();
        assertTrue(combat.beginAttack(BITE, cooldown));
        runToCompletion(combat, bite);

        int spent = bite.lengthTicks() + 1;
        assertFalse(combat.isReady(BITE));
        assertEquals(cooldown - spent, combat.cooldownRemaining(BITE));
        assertFalse(combat.beginAttack(BITE, cooldown), "still cooling down");
        assertTrue(combat.isReady("WD_CLAW_L"), "a cooldown belongs to one clip, not to the dragon");
        assertTrue(combat.beginAttack("WD_CLAW_L", cooldown), "another attack is unaffected");
        assertTrue(combat.cancel(), "and it is still cancellable before its own CHARGE");

        while (!combat.isReady(BITE)) {
            combat.tick();
        }
        assertEquals(0, combat.cooldownRemaining(BITE));
        assertEquals(cooldown, combat.age(), "the cooldown should have run for exactly its length");
        assertTrue(combat.beginAttack(BITE, cooldown));
    }

    @Test
    @DisplayName("death is terminal: nothing starts, nothing interrupts, and dying twice is not an event")
    void deathSwallowsEverything() {
        WardenDragonCombat combat = new WardenDragonCombat();
        assertTrue(combat.beginAttack(BITE, 0));
        for (int i = 0; i < 20; i++) {
            combat.tick();
        }
        assertTrue(combat.die());
        assertSame(WardenDragonState.DEAD, combat.state());
        assertNull(combat.clip(), "death takes the running clip with it");
        assertNull(combat.clipName());

        assertTrue(combat.tick().isEmpty());
        assertFalse(combat.die());
        assertFalse(combat.beginAttack(BITE, 0));
        assertFalse(combat.beginHitReaction(STAGGER));
        assertFalse(combat.beginPhaseTransition(BITE));
        assertFalse(combat.cancel());
        assertFalse(combat.isInterruptible());
        combat.setMoving(true);
        assertSame(WardenDragonState.DEAD, combat.state(), "a corpse does not walk");
    }

    @Test
    @DisplayName("a phase transition cuts through commitment and then refuses every interruption")
    void phaseTransitionOverridesCommitmentAndCannotBeInterrupted() {
        Clip bite = WardenDragonTimings.of(BITE);
        Clip roar = WardenDragonTimings.of("WD_TERRITORIAL_ROAR");
        assertNotNull(roar);

        WardenDragonCombat combat = new WardenDragonCombat();
        assertTrue(combat.beginAttack(BITE, 0));
        for (int i = 0; i < bite.charge(); i++) {
            combat.tick();
        }
        assertFalse(combat.isInterruptible(), "committed, so an ordinary interrupt would be refused");
        assertFalse(combat.beginHitReaction(STAGGER));

        assertTrue(combat.beginPhaseTransition(roar.name()), "a phase change is not negotiable");
        assertSame(WardenDragonState.PHASE_TRANSITION, combat.state());
        for (int arrivedAt = 0; arrivedAt < roar.lengthTicks(); arrivedAt++) {
            assertFalse(combat.isInterruptible(), "interruptible at tick " + arrivedAt);
            assertFalse(combat.beginHitReaction(STAGGER));
            assertFalse(combat.beginAttack(BITE, 0));
            assertFalse(combat.cancel());
            combat.tick();
            assertSame(WardenDragonState.PHASE_TRANSITION, combat.state(),
                    "a transition never enters RECOVERY, even though its clip carries the marker");
        }
        combat.tick();
        assertSame(WardenDragonState.IDLE, combat.state(), "and then it releases like any other clip");
    }

    @Test
    @DisplayName("the telegraph window opens at TELEGRAPH and closes at CHARGE")
    void telegraphWindowMatchesItsMarkers() {
        Clip bite = WardenDragonTimings.of(BITE);
        WardenDragonCombat combat = new WardenDragonCombat();
        assertTrue(combat.beginAttack(BITE, 0));
        for (int arrivedAt = 0; arrivedAt <= bite.lengthTicks(); arrivedAt++) {
            boolean readable = arrivedAt >= bite.telegraph() && arrivedAt < bite.charge();
            assertEquals(readable, combat.isTelegraphing(), "telegraphing at tick " + arrivedAt);
            assertEquals(bite.impact() - arrivedAt, combat.ticksUntil(WardenDragonMarker.IMPACT),
                    "countdown to IMPACT at tick " + arrivedAt);
            assertEquals(WardenDragonTimings.ABSENT, combat.ticksUntil(WardenDragonMarker.SECONDARY_IMPACT),
                    BITE + " carries no SECONDARY_IMPACT to count down to");
            combat.tick();
        }
        assertSame(WardenDragonState.IDLE, combat.state());
        assertFalse(combat.isTelegraphing());
        assertEquals(WardenDragonTimings.ABSENT, combat.ticksUntil(WardenDragonMarker.IMPACT),
                "with no clip running there is no impact to count down to");
    }

    @Test
    @DisplayName("cancel releases a wind-up but not a committed swing")
    void cancelObeysTheSameCommitmentRule() {
        Clip bite = WardenDragonTimings.of(BITE);
        WardenDragonCombat combat = new WardenDragonCombat();
        assertFalse(combat.cancel(), "there is nothing to cancel while idle");

        assertTrue(combat.beginAttack(BITE, 0));
        for (int i = 0; i < bite.charge() - 1; i++) {
            combat.tick();
        }
        assertTrue(combat.cancel(), "a wind-up may still be abandoned");
        assertSame(WardenDragonState.IDLE, combat.state());
        assertNull(combat.clip());

        assertTrue(combat.beginAttack(BITE, 0));
        for (int i = 0; i < bite.charge(); i++) {
            combat.tick();
        }
        assertFalse(combat.cancel(), "past CHARGE the swing has to land");
        assertSame(WardenDragonState.ATTACKING, combat.state());
    }

    @Test
    @DisplayName("chaining an attack out of the recovery window restarts the clock rather than continuing it")
    void chainingResetsTheClip() {
        Clip claw = WardenDragonTimings.of("WD_CLAW_L");
        Clip bite = WardenDragonTimings.of(BITE);
        assertNotNull(claw);

        WardenDragonCombat combat = new WardenDragonCombat();
        assertTrue(combat.beginAttack(claw.name(), 0));
        for (int i = 0; i < claw.recovery(); i++) {
            combat.tick();
        }
        assertSame(WardenDragonState.RECOVERY, combat.state());

        assertTrue(combat.beginAttack(BITE, 0), "a chain out of the recovery window is legal");
        assertSame(WardenDragonState.ATTACKING, combat.state());
        assertEquals(BITE, combat.clipName());
        assertEquals(0, combat.elapsed(), "the new clip starts at its own first tick");
        assertEquals(bite.lengthTicks(), combat.remaining());

        Map<WardenDragonMarker, Integer> firedAt = runToCompletion(combat, bite);
        assertEquals(bite.impact(), firedAt.get(WardenDragonMarker.IMPACT).intValue(),
                "the chained attack's IMPACT is placed from its own start, not from the first attack's");
    }

    @Test
    @DisplayName("the transition table is closed at DEAD and refuses a stagger straight into an attack")
    void theTransitionTableIsClosedWhereItClaimsToBe() {
        for (WardenDragonState from : WardenDragonState.values()) {
            assertEquals(from != WardenDragonState.DEAD, from.canTransitionTo(WardenDragonState.DEAD),
                    from + " -> DEAD");
            assertFalse(WardenDragonState.DEAD.canTransitionTo(from), "DEAD -> " + from);
            assertEquals(from == WardenDragonState.DEAD, from.isTerminal());
            assertFalse(from.isLocomotion() && from.isBusy(), from + " cannot be both busy and locomotion");
        }

        assertFalse(WardenDragonState.HIT.canTransitionTo(WardenDragonState.ATTACKING),
                "a dragon attacks out of the recovery that follows a stagger, not out of the stagger");
        assertFalse(WardenDragonState.PHASE_TRANSITION.canTransitionTo(WardenDragonState.ATTACKING));
        assertFalse(WardenDragonState.PHASE_TRANSITION.canTransitionTo(WardenDragonState.HIT));
        assertFalse(WardenDragonState.RECOVERY.canTransitionTo(WardenDragonState.RECOVERY),
                "recovery is entered once per clip");
        assertTrue(WardenDragonState.ATTACKING.canTransitionTo(WardenDragonState.RECOVERY));
        assertTrue(WardenDragonState.ATTACKING.canTransitionTo(WardenDragonState.IDLE),
                "a cancel before CHARGE, and the two clips that carry no markers, release straight to idle");
        assertTrue(WardenDragonState.RECOVERY.canTransitionTo(WardenDragonState.ATTACKING));
        assertTrue(WardenDragonState.IDLE.canTransitionTo(WardenDragonState.IDLE));
        assertTrue(WardenDragonState.MOVING.canTransitionTo(WardenDragonState.MOVING));
    }

    /**
     * Drives a running clip until it releases, returning the tick each marker fired on. Fails rather than
     * hanging if the clip never releases, which is the deadlock this suite exists to rule out.
     */
    private static Map<WardenDragonMarker, Integer> runToCompletion(WardenDragonCombat combat, Clip clip) {
        Map<WardenDragonMarker, Integer> firedAt = new EnumMap<>(WardenDragonMarker.class);
        int limit = clip.lengthTicks() + 8;
        int calls = 0;
        while (!combat.state().isLocomotion()) {
            List<WardenDragonMarker> fired = combat.tick();
            int on = calls;
            for (WardenDragonMarker marker : fired) {
                assertNull(firedAt.put(marker, on), marker + " fired twice in " + clip.name());
            }
            calls++;
            assertTrue(calls <= limit,
                    clip.name() + " never released; stuck in " + combat.state() + " after " + calls + " ticks");
        }
        assertEquals(clip.lengthTicks() + 1, calls,
                clip.name() + " should occupy its authored length plus the tick that closes it");
        return firedAt;
    }
}
