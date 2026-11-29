package com.ember.duality.encounter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C1's ambush arithmetic, proven headless — the contract {@code ArbiterRules} and
 * {@code ParryRules} already have, extended to the hunters' gate.
 *
 * <p>The card's central promise is a conjunction: "hour-15 players meet them and hour-2 players
 * never do" is a claim about a Legendary-kill gate, an exploration condition, spacing, and the
 * never-both invariant all holding at once. Every one of those lives in
 * {@link HiddenHunterRules} as a pure function, so the claim is testable here without a world —
 * the tracker can only be wrong about <em>feeding</em> these functions (that wiring is pinned in
 * {@code HiddenHunterRegistrationTest}), never about the logic itself.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md — the mid-game bridge (the hunters as the hours-15–25 band)
 * tasks/plan.md C1 — the gate, the exploration condition, the spacing, never-both
 */
class HiddenHunterRulesTest {

    // ==================================================================
    // THE GATE
    // ==================================================================

    @Test
    @DisplayName("The gate is exactly the first-Legendary-kill milestone read")
    void gateIsExactlyTheMilestoneRead() {
        assertFalse(HiddenHunterRules.isGateOpen(false),
                "before the first Legendary kill the gate is shut — this is the card's "
                        + "hour-2-player promise");
        assertTrue(HiddenHunterRules.isGateOpen(true));
    }

    @Test
    @DisplayName("The gate's milestone id is the progression lane's own key")
    void gateMilestoneIsTheProgressionKey() {
        assertEquals("first_legendary_kill", HiddenHunterRules.GATE_MILESTONE,
                "the tracker hands this string to ProgressionManager.hasMilestone — a drift "
                        + "here silences the gate without failing anything at runtime");
    }

    // ==================================================================
    // THE EXPLORATION CONDITION (D6)
    // ==================================================================

    @Test
    @DisplayName("Night counts at any height; depth counts without night; neither alone fails")
    void explorationTruthTable() {
        // Night is the sky's word — it carries even far above the depth line.
        assertTrue(HiddenHunterRules.isExplorationConditionMet(true, 200.0, 0.0));
        assertTrue(HiddenHunterRules.isExplorationConditionMet(true, -30.0, 0.0));
        // Depth is the underground's word — it carries in daylight, which is what keeps the
        // ambush from gating on the clock alone: a miner meets the hunters, a sunwalker does not.
        assertTrue(HiddenHunterRules.isExplorationConditionMet(false, -0.5, 0.0));
        assertTrue(HiddenHunterRules.isExplorationConditionMet(false, -64.0, 0.0));
        // Day on the surface: neither branch.
        assertFalse(HiddenHunterRules.isExplorationConditionMet(false, 63.9, 0.0));
        // The depth line is "strictly below", not "at": standing exactly at depthY is the surface.
        assertFalse(HiddenHunterRules.isExplorationConditionMet(false, 0.0, 0.0));
        assertFalse(HiddenHunterRules.isExplorationConditionMet(false, 1.0, 0.0));
        // A configured depth line moves the boundary, not the semantics.
        assertTrue(HiddenHunterRules.isExplorationConditionMet(false, 31.9, 32.0));
        assertFalse(HiddenHunterRules.isExplorationConditionMet(false, 32.0, 32.0));
    }

    // ==================================================================
    // SPACING
    // ==================================================================

    @Test
    @DisplayName("Spacing is respected exactly at the interval, not one tick before")
    void spacingBoundaries() {
        long last = 10_000L;
        int spacing = HiddenHunterRules.DEFAULT_MIN_SPACING_TICKS;
        assertTrue(HiddenHunterRules.isSpacingRespected(last, last + spacing, spacing),
                "exactly minSpacing after the last ambush, the player is eligible again");
        assertFalse(HiddenHunterRules.isSpacingRespected(last, last + spacing - 1, spacing),
                "one tick early is still too soon — a lost duel must not chain");
        assertTrue(HiddenHunterRules.isSpacingRespected(last, last + 10L * spacing, spacing));
        // A clock running backwards (a stale stamp against a reset world time) is not consent.
        assertFalse(HiddenHunterRules.isSpacingRespected(last, last - 1, spacing));
    }

    @Test
    @DisplayName("The first ambush owes nothing: NEVER_AMBUSHED passes at any game time")
    void firstAmbushOwesNothing() {
        assertTrue(HiddenHunterRules.isSpacingRespected(
                HiddenHunterRules.NEVER_AMBUSHED, 0L, HiddenHunterRules.DEFAULT_MIN_SPACING_TICKS));
        assertTrue(HiddenHunterRules.isSpacingRespected(HiddenHunterRules.NEVER_AMBUSHED, 1_000_000L, 240_000));
        assertEquals(0L, HiddenHunterRules.NEVER_AMBUSHED,
                "the sentinel is game time 0 — safe because the gate requires a Legendary kill, "
                        + "and no player has one at world tick 0");
    }

    @Test
    @DisplayName("The defaults are the documented pacing: 1.5 Minecraft days, a 30% event, depth 0")
    void defaultsAreTheDocumentedPacing() {
        assertEquals(36_000, HiddenHunterRules.DEFAULT_MIN_SPACING_TICKS,
                "1.5 Minecraft days (24,000 ticks per day) — long enough to never chain, short "
                        + "enough that both hunters are met inside the hours-15-25 window");
        assertEquals(0.30, HiddenHunterRules.DEFAULT_AMBUSH_CHANCE, 1e-12,
                "below 1.0 on purpose — lawful conditions plus an unpredictable moment");
        assertEquals(0, HiddenHunterRules.DEFAULT_DEPTH_Y,
                "the deepslate boundary: depth that reads as caves, in every dimension");
    }

    // ==================================================================
    // NEVER BOTH
    // ==================================================================

    @Test
    @DisplayName("Both hunters never stalk at once")
    void neverBothInvariant() {
        assertTrue(HiddenHunterRules.neverBoth(false, false));
        assertTrue(HiddenHunterRules.neverBoth(true, false));
        assertTrue(HiddenHunterRules.neverBoth(false, true));
        assertFalse(HiddenHunterRules.neverBoth(true, true),
                "the card's own words: never both hunters at once");
    }

    @Test
    @DisplayName("The pick itself cannot violate never-both, even for a caller that skipped the gate")
    void pickIsDefensiveAboutTheInvariant() {
        // An active hunter is excluded from the pick outright, whatever the roll says.
        assertEquals(HiddenHunterRules.VESPER_ID, HiddenHunterRules.pickHunter(0.0, true, false));
        assertEquals(HiddenHunterRules.VESPER_ID, HiddenHunterRules.pickHunter(0.99, true, false));
        assertEquals(HiddenHunterRules.LUCEN_ID, HiddenHunterRules.pickHunter(0.99, false, true));
        assertEquals(HiddenHunterRules.LUCEN_ID, HiddenHunterRules.pickHunter(0.0, false, true));
        // The impossible input (both active — canAmbush was skipped twice) still picks one, not
        // a crash and not a second Lucen.
        assertEquals(HiddenHunterRules.VESPER_ID, HiddenHunterRules.pickHunter(0.0, true, true));
    }

    @Test
    @DisplayName("With both free, the roll splits the hunters evenly at 0.5")
    void pickSplitsEvenlyWhenBothAreFree() {
        assertEquals(HiddenHunterRules.LUCEN_ID, HiddenHunterRules.pickHunter(0.0, false, false));
        assertEquals(HiddenHunterRules.LUCEN_ID, HiddenHunterRules.pickHunter(0.4999, false, false));
        assertEquals(HiddenHunterRules.VESPER_ID, HiddenHunterRules.pickHunter(0.5, false, false));
        assertEquals(HiddenHunterRules.VESPER_ID, HiddenHunterRules.pickHunter(0.9999, false, false));
    }

    // ==================================================================
    // THE CONJUNCTION
    // ==================================================================

    @Test
    @DisplayName("Every condition can veto the ambush on its own")
    void everyConditionCanVetoTheAmbush() {
        assertTrue(HiddenHunterRules.canAmbush(true, true, true, true, true),
                "all five conditions met — the ambush is allowed");
        assertFalse(HiddenHunterRules.canAmbush(false, true, true, true, true),
                "gate closed: no first Legendary kill yet");
        assertFalse(HiddenHunterRules.canAmbush(true, false, true, true, true),
                "day on the surface: the hunters' hour has not come");
        assertFalse(HiddenHunterRules.canAmbush(true, true, false, true, true),
                "too soon after the last ambush");
        assertFalse(HiddenHunterRules.canAmbush(true, true, true, false, true),
                "the quarry is not free — mid-boss, mid-room, or already ambushed");
        assertFalse(HiddenHunterRules.canAmbush(true, true, true, true, false),
                "a hunter already stalks someone: never both at once");
    }

    // ==================================================================
    // THE ROLL
    // ==================================================================

    @Test
    @DisplayName("The roll is strictly under the chance; 0 is an off switch, 1 always fires")
    void chanceRollBoundaries() {
        assertTrue(HiddenHunterRules.passesAmbushRoll(0.0, 0.30));
        assertTrue(HiddenHunterRules.passesAmbushRoll(0.299999, 0.30));
        assertFalse(HiddenHunterRules.passesAmbushRoll(0.30, 0.30),
                "a roll equal to the chance is not under it — [0,1) meets a 30% chance at 30%");
        assertFalse(HiddenHunterRules.passesAmbushRoll(0.9999, 0.30));
        assertFalse(HiddenHunterRules.passesAmbushRoll(0.0, 0.0),
                "chance 0 is a server owner's off switch");
        assertTrue(HiddenHunterRules.passesAmbushRoll(0.999999, 1.0),
                "chance 1 always fires — the roll is [0,1), so it is always under 1");
    }

    // ==================================================================
    // THE SPAWN RING
    // ==================================================================

    @Test
    @DisplayName("Ring radius spans [14, 22] inclusive — the upper end is reachable")
    void ringRadiusIsInclusiveAtBothEnds() {
        assertEquals(HiddenHunterRules.SPAWN_RING_MIN_BLOCKS,
                HiddenHunterRules.ringRadius(0.0, 14, 22));
        assertEquals(14, HiddenHunterRules.ringRadius(0.04, 14, 22));
        // roll ~1 must be able to produce max — the % (max - min) bug this function exists to
        // avoid silently never returns it.
        assertEquals(22, HiddenHunterRules.ringRadius(0.999999, 14, 22));
        // Every roll the tracker can actually make (RandomSource.nextDouble is [0,1)) lands in
        // the band — the loop's bound is <, not <=, because 1.0 is not a producible roll.
        for (int i = 0; i < 10_000; i++) {
            int r = HiddenHunterRules.ringRadius(i / 10_000.0,
                    HiddenHunterRules.SPAWN_RING_MIN_BLOCKS, HiddenHunterRules.SPAWN_RING_MAX_BLOCKS);
            assertTrue(r >= HiddenHunterRules.SPAWN_RING_MIN_BLOCKS
                            && r <= HiddenHunterRules.SPAWN_RING_MAX_BLOCKS,
                    "roll " + i + " produced radius " + r + " outside the ring");
        }
        // Degenerate bands collapse to min rather than dividing by zero or inverting.
        assertEquals(7, HiddenHunterRules.ringRadius(0.5, 7, 7));
        assertEquals(7, HiddenHunterRules.ringRadius(0.999, 7, 5));
    }

    @Test
    @DisplayName("The ring offset is pure trigonometry — the radius is preserved at any angle")
    void ringOffsetIsPureTrigonometry() {
        assertEquals(22.0, HiddenHunterRules.ringOffset(0.0, 22).x(), 1e-9);
        assertEquals(0.0, HiddenHunterRules.ringOffset(0.0, 22).z(), 1e-9);
        assertEquals(0.0, HiddenHunterRules.ringOffset(Math.PI / 2, 14).x(), 1e-9);
        assertEquals(14.0, HiddenHunterRules.ringOffset(Math.PI / 2, 14).z(), 1e-9);
        assertEquals(-14.0, HiddenHunterRules.ringOffset(Math.PI, 14).x(), 1e-9);
        assertEquals(0.0, HiddenHunterRules.ringOffset(Math.PI, 14).z(), 1e-9);
        // The ring stays a ring: every angle sits at exactly the radius asked for.
        for (int deg = 0; deg < 360; deg += 15) {
            HiddenHunterRules.RingOffset off =
                    HiddenHunterRules.ringOffset(Math.toRadians(deg), 18);
            assertEquals(18.0, Math.hypot(off.x(), off.z()), 1e-9, "angle " + deg + "degrees");
        }
    }

    // ==================================================================
    // THE IDENTITY HAND-OFF
    // ==================================================================

    @Test
    @DisplayName("The identity constants pin the cross-file hand-off on both sides")
    void identityConstantsPinTheCrossFileHandOff() {
        // Registry ids — EliteRegistry, CodexRegistry and the tracker's marker all read these.
        assertEquals("duality:lucen_the_dawnblade", HiddenHunterRules.LUCEN_ID);
        assertEquals("duality:vesper_the_duskbow", HiddenHunterRules.VESPER_ID);
        // Tiers, as the threat enums serialize them — the registration lane turns these into
        // ThreatTier.LEGENDARY / ThreatTier.EPIC, the tests pin that conversion.
        assertEquals("LEGENDARY", HiddenHunterRules.LUCEN_TIER);
        assertEquals("EPIC", HiddenHunterRules.VESPER_TIER);
        // The bodies the hunters wear — vindicator and pillager, the illigers that do not burn
        // in daylight and can be handed a target.
        assertEquals("minecraft:vindicator", HiddenHunterRules.LUCEN_TYPE);
        assertEquals("minecraft:pillager", HiddenHunterRules.VESPER_TYPE);
        // The signature materials, as ModItems registry names.
        assertEquals("duality:dawnblade_sigil", HiddenHunterRules.LUCEN_ITEM);
        assertEquals("duality:dusk_fletching", HiddenHunterRules.VESPER_ITEM);
        // What the frameworks see: the loot tag on both definitions, the encounter type on the
        // ambush's context.
        assertEquals("hidden_hunter", HiddenHunterRules.LOOT_TAG);
        assertEquals("duality:hidden", HiddenHunterRules.ENCOUNTER_TYPE);
        // The cadence the tracker gates on — 100 ticks, not per-tick, so the chance means
        // "per window".
        assertEquals(100, HiddenHunterRules.CHECK_INTERVAL_TICKS);
    }
}
