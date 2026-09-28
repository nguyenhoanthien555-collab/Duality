package com.ember.duality.relic.memory;

import com.ember.duality.relic.DialogueDB;
import com.ember.duality.relic.voice.VoicePriority;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C2's memory-revelation arithmetic, proven headless — the contract {@code HiddenHunterRulesTest}
 * and {@code ArbiterRulesTest} already hold, extended to the Relic's memories.
 *
 * <p>The card's central promise is a conjunction of vetoes (rare, never mid-combat, never
 * displacing a higher-priority line) plus the beat map itself (thresholds 40/60/80, the
 * boss-victory bands). Every one lives in {@link RelicMemoryRules}, the {@link DialogueDB}
 * pools, or the {@link VoicePriority} tier table — all plain Java, so all of it is asserted
 * here for real, not pinned against source. The Minecraft-bound wiring
 * ({@code RelicMemoryWhisper}) is pinned separately in {@code RelicMemoryWiringTest}.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 03_RELIC_PERSONALITY.md — §7 memory, §8 the Four Ages, §10.2 world-place memory, the Law
 * of Silence
 * tasks/plan.md C2 — thresholds, the 6000-tick spacing, combat suppression, priority yield
 */
class RelicMemoryRulesTest {

    /** The framework's own milestone thresholds — the band the memory beats must live between. */
    private static final int[] MILESTONES = {25, 50, 75, 100};

    private static final DialogueDB.Trigger[] MEMORY_TRIGGERS = {
            DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_40,
            DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_60,
            DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_80,
            DialogueDB.Trigger.RELIC_MEMORY_NETHER,
            DialogueDB.Trigger.RELIC_MEMORY_BOSS_EASY,
            DialogueDB.Trigger.RELIC_MEMORY_BOSS_HARD,
            DialogueDB.Trigger.RELIC_MEMORY_BOSS_EXTREME
    };

    // ==================================================================
    // THE THRESHOLDS
    // ==================================================================

    @Test
    @DisplayName("The thresholds are 40/60/80 — the band between the milestones, never on one")
    void thresholdsAreTheMidBandBetweenTheMilestones() {
        assertArrayEquals(new int[]{40, 60, 80}, RelicMemoryRules.MEMORY_THRESHOLDS,
                "the card's proposed band, ascending — the whole threshold set, in one place");
        for (int threshold : RelicMemoryRules.MEMORY_THRESHOLDS) {
            for (int milestone : MILESTONES) {
                assertNotEquals(milestone, threshold, "a memory threshold must never sit on a "
                        + "milestone — it would fire in the milestone's own breath");
            }
            assertTrue(threshold > MILESTONES[0] && threshold < MILESTONES[3],
                    "the memory band lives inside the bond, between the first and last milestones");
        }
    }

    @Test
    @DisplayName("A crossing owes the deepest unreached threshold; the mark covers what is spoken")
    void crossedThresholdTruthTable() {
        // Below the band nothing is owed.
        assertEquals(0, RelicMemoryRules.crossedThreshold(0, 0));
        assertEquals(0, RelicMemoryRules.crossedThreshold(39, 0));
        // At the boundary exactly, the boundary counts.
        assertEquals(40, RelicMemoryRules.crossedThreshold(40, 0));
        assertEquals(60, RelicMemoryRules.crossedThreshold(60, 0));
        assertEquals(80, RelicMemoryRules.crossedThreshold(80, 0));
        assertEquals(40, RelicMemoryRules.crossedThreshold(59, 0));
        assertEquals(60, RelicMemoryRules.crossedThreshold(79, 0));
        // The deepest unreached wins — a login at 85 owes ONE revelation (the 80 memory), not
        // three, the same single-line-per-lunge the milestone brackets give.
        assertEquals(80, RelicMemoryRules.crossedThreshold(85, 0));
        assertEquals(80, RelicMemoryRules.crossedThreshold(100, 0));
        // The mark covers what has been spoken.
        assertEquals(0, RelicMemoryRules.crossedThreshold(85, 80));
        assertEquals(80, RelicMemoryRules.crossedThreshold(100, 60));
        assertEquals(60, RelicMemoryRules.crossedThreshold(60, 40));
        assertEquals(0, RelicMemoryRules.crossedThreshold(45, 40));
        // Affinity below the mark — the counters only grow, but the rule must not run backwards
        // either.
        assertEquals(0, RelicMemoryRules.crossedThreshold(30, 40));
    }

    @Test
    @DisplayName("triggerForThreshold pins the three bond beats and fails loudly on the rest")
    void triggerForThresholdPinsTheThreeBeats() {
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_40, RelicMemoryRules.triggerForThreshold(40));
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_60, RelicMemoryRules.triggerForThreshold(60));
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_AFFINITY_80, RelicMemoryRules.triggerForThreshold(80));
        // A milestone or a zero is a wiring bug — the wrong memory must never be spoken softly.
        assertThrows(IllegalArgumentException.class, () -> RelicMemoryRules.triggerForThreshold(50));
        assertThrows(IllegalArgumentException.class, () -> RelicMemoryRules.triggerForThreshold(0));
        assertThrows(IllegalArgumentException.class, () -> RelicMemoryRules.triggerForThreshold(100));
    }

    // ==================================================================
    // COMBAT SUPPRESSION
    // ==================================================================

    @Test
    @DisplayName("Either side of a recent exchange holds the beat; five seconds ends the fight")
    void combatWindowTruthTable() {
        long now = 10_000L;
        int window = RelicMemoryRules.DEFAULT_COMBAT_WINDOW_TICKS;
        // Fresh wounds count — hurt by a mob, or the mob the player hurt, either side alone.
        assertTrue(RelicMemoryRules.isInCombat(now - (window - 1), RelicMemoryRules.NEVER_HURT, now));
        assertTrue(RelicMemoryRules.isInCombat(RelicMemoryRules.NEVER_HURT, now - (window - 1), now));
        assertTrue(RelicMemoryRules.isInCombat(now - (window - 1), now - 50, now));
        // At exactly the window the fight is over — the window is [0, window), so the boss
        // felled 100 ticks ago no longer holds the revelation.
        assertFalse(RelicMemoryRules.isInCombat(now - window, RelicMemoryRules.NEVER_HURT, now));
        assertFalse(RelicMemoryRules.isInCombat(RelicMemoryRules.NEVER_HURT, now - window, now));
        assertFalse(RelicMemoryRules.isInCombat(now - (window + 1), RelicMemoryRules.NEVER_HURT, now));
        // Old wounds never hold the beat forever.
        assertFalse(RelicMemoryRules.isInCombat(now - 100_000, RelicMemoryRules.NEVER_HURT, now));
        assertFalse(RelicMemoryRules.isInCombat(RelicMemoryRules.NEVER_HURT, now - 100_000, now));
        // A wielder who has exchanged nothing with anyone is quiet.
        assertFalse(RelicMemoryRules.isInCombat(RelicMemoryRules.NEVER_HURT, RelicMemoryRules.NEVER_HURT, now));
        // A stamp from the future is a clock running backwards — not consent, the same ruling
        // as the hunters' spacing.
        assertFalse(RelicMemoryRules.isInCombat(now + 1, RelicMemoryRules.NEVER_HURT, now));
        assertFalse(RelicMemoryRules.isInCombat(RelicMemoryRules.NEVER_HURT, now + 50, now));
    }

    // ==================================================================
    // THE SPACING
    // ==================================================================

    @Test
    @DisplayName("The spacing elapses exactly at the interval; the first beat owes nothing")
    void cooldownBoundaries() {
        long last = 10_000L;
        int cooldown = RelicMemoryRules.DEFAULT_MEMORY_COOLDOWN_TICKS;
        assertEquals(6000, cooldown, "the card's proposed spacing — 5 minutes between revelations");
        // The first beat of a server's life owes nothing, at any game time.
        assertTrue(RelicMemoryRules.isCooldownElapsed(RelicMemoryRules.NEVER_BEAT, 0L, cooldown));
        assertTrue(RelicMemoryRules.isCooldownElapsed(RelicMemoryRules.NEVER_BEAT, 1_000_000L, cooldown));
        // Exactly at the interval, not one tick before.
        assertTrue(RelicMemoryRules.isCooldownElapsed(last, last + cooldown, cooldown));
        assertFalse(RelicMemoryRules.isCooldownElapsed(last, last + cooldown - 1, cooldown));
        assertTrue(RelicMemoryRules.isCooldownElapsed(last, last + 100L * cooldown, cooldown));
        // A clock running backwards is not elapsed.
        assertFalse(RelicMemoryRules.isCooldownElapsed(last, last - 1, cooldown));
        // 0 is the server owner's spacing off-switch: the beats stay, the spacing drops.
        assertTrue(RelicMemoryRules.isCooldownElapsed(last, last, 0));
        assertTrue(RelicMemoryRules.isCooldownElapsed(last, last + 1, 0));
    }

    @Test
    @DisplayName("The login grace settles exactly at 100 ticks")
    void sessionGraceBoundaries() {
        long start = 10_000L;
        assertEquals(100, RelicMemoryRules.DEFAULT_LOGIN_GRACE_TICKS,
                "the grace covers the AFFINITY category's 80-tick cooldown plus margin — the "
                        + "milestone bracket fires on tick one, and the revelation must not die "
                        + "unseen on its category cooldown");
        assertFalse(RelicMemoryRules.isSessionSettled(start, start + 99));
        assertTrue(RelicMemoryRules.isSessionSettled(start, start + 100));
        assertTrue(RelicMemoryRules.isSessionSettled(start, start + 600_000));
        assertFalse(RelicMemoryRules.isSessionSettled(start, start - 1), "clock backwards is not settled");
    }

    @Test
    @DisplayName("Every condition can veto the revelation on its own")
    void everyConditionCanVetoTheBeat() {
        assertTrue(RelicMemoryRules.shouldFireMemoryBeat(true, false, true, true),
                "all four met — the revelation speaks");
        assertFalse(RelicMemoryRules.shouldFireMemoryBeat(false, false, true, true),
                "nothing owed");
        assertFalse(RelicMemoryRules.shouldFireMemoryBeat(true, true, true, true),
                "mid-combat: the card's own words, never during combat");
        assertFalse(RelicMemoryRules.shouldFireMemoryBeat(true, false, false, true),
                "too soon after the last revelation");
        assertFalse(RelicMemoryRules.shouldFireMemoryBeat(true, false, true, false),
                "the session has not settled — the login lines go first");
    }

    // ==================================================================
    // THE BOSS BANDS
    // ==================================================================

    @Test
    @DisplayName("The boss bands mirror RelicWhisper's victory lane, strictly greater at both floors")
    void bossBandsMirrorTheVictoryLane() {
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_BOSS_EASY, RelicMemoryRules.bossMomentTrigger(0.71f));
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_BOSS_EASY, RelicMemoryRules.bossMomentTrigger(1.0f));
        // Exactly at a floor belongs to the harder band — RelicWhisper's own convention.
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_BOSS_HARD, RelicMemoryRules.bossMomentTrigger(0.7f));
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_BOSS_HARD, RelicMemoryRules.bossMomentTrigger(0.31f));
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_BOSS_EXTREME, RelicMemoryRules.bossMomentTrigger(0.3f));
        assertEquals(DialogueDB.Trigger.RELIC_MEMORY_BOSS_EXTREME, RelicMemoryRules.bossMomentTrigger(0.0f));
        // The event ids are the worldmemory vocabulary, one per band, and agree with the triggers.
        assertEquals("relic_memory_boss_easy", RelicMemoryRules.bossMomentEventId(0.9f));
        assertEquals("relic_memory_boss_hard", RelicMemoryRules.bossMomentEventId(0.5f));
        assertEquals("relic_memory_boss_extreme", RelicMemoryRules.bossMomentEventId(0.1f));
        assertEquals("relic_memory_nether", RelicMemoryRules.NETHER_EVENT_ID);
        assertEquals("relic_memory_boss_easy", RelicMemoryRules.BOSS_EASY_EVENT_ID);
        assertEquals("relic_memory_boss_hard", RelicMemoryRules.BOSS_HARD_EVENT_ID);
        assertEquals("relic_memory_boss_extreme", RelicMemoryRules.BOSS_EXTREME_EVENT_ID);
    }

    // ==================================================================
    // THE POOLS — real DialogueDB behavior, drawn in this one method only
    // (getRandom keeps a per-trigger history; every other pool assertion is source-pinned in
    // RelicMemoryWiringTest so this method's guarantees stay deterministic)
    // ==================================================================

    @Test
    @DisplayName("The seven beats exist, draw distinct authored lines, and speak prose not keys")
    void theSevenBeatsExistWithAuthoredLines() {
        int[] expectedPoolSizes = {3, 3, 3, 2, 2, 2, 2};
        for (int i = 0; i < MEMORY_TRIGGERS.length; i++) {
            DialogueDB.Trigger trigger = MEMORY_TRIGGERS[i];
            assertTrue(DialogueDB.hasTrigger(trigger), trigger + " must have a pool — an "
                    + "unregistered pool makes every request for it a silent no-op");

            // Consecutive draws never repeat while the pool outnumbers the recent-history:
            // three pairwise-distinct draws pin the 3-line bond pools, two pin the 2-line
            // moment pools. This is the framework's no-immediate-substitute guarantee, not luck.
            String[] draws = new String[expectedPoolSizes[i]];
            for (int d = 0; d < draws.length; d++) {
                draws[d] = DialogueDB.getRandom(trigger);
                assertNotNull(draws[d], trigger + " drew a null line");
                // The AD8 localization record, made testable: the render path is literal, so a
                // line that looks like a lang key would display as the key text.
                assertFalse(draws[d].startsWith("duality."), trigger + " line is not display-ready "
                        + "prose: " + draws[d]);
                for (int e = 0; e < d; e++) {
                    assertNotEquals(draws[e], draws[d], trigger + " repeated a line within its "
                            + "first " + (d + 1) + " draws — the pool is smaller than authored");
                }
            }
        }
    }

    // ==================================================================
    // PRIORITY YIELD — the real VoicePriority tier table
    // ==================================================================

    @Test
    @DisplayName("The memory slot yields to every higher tier — it can interrupt nothing above it")
    void memoryBeatsYieldToEveryHigherTier() {
        // The affinity-milestone slot, per the card: the registration tier of AFFINITY_50/75.
        VoicePriority slot = VoicePriority.MEDIUM;
        assertFalse(slot.canInterrupt(VoicePriority.CRITICAL),
                "never displace a boss encounter, a death line, a Balance Break or an Arbiter beat");
        assertFalse(slot.canInterrupt(VoicePriority.HIGH),
                "never displace a boss kill, an overload, Perfect Balance or AFFINITY_100");
        assertFalse(slot.canInterrupt(VoicePriority.MEDIUM),
                "never displace a peer mid-line — a memory queues behind or waits");
        assertTrue(slot.canInterrupt(VoicePriority.LOW),
                "idle and ambient chatter yields to a revelation");
        // The interrupt direction itself is strictly greater — no tier interrupts its equal.
        assertTrue(VoicePriority.CRITICAL.canInterrupt(VoicePriority.MEDIUM));
        assertFalse(VoicePriority.MEDIUM.canInterrupt(VoicePriority.MEDIUM));
    }
}
