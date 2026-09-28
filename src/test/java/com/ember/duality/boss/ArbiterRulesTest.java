package com.ember.duality.boss;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Arbiter's fight contracts: the fairness table, the state-matching arithmetic, the Equinox
 * Annihilation's reachability bar, the Balance Inversion's counterplay package, and B4's arena
 * evolution — the phase radii, the rim-break fairness window, the final moment's timeline, and
 * the remembrance site's geometry.
 *
 * <p>{@link ArbiterRules} is Minecraft-free on purpose, so its whole table is asserted for real
 * in a plain JVM — every telegraph, every multiplier, every geometry number. The pieces that
 * cannot be loaded headlessly ({@code ArbiterAttackEngine}, {@code BalanceManager}'s hook, the
 * handler's stamps) are pinned as source-greps, the house way: string literals survive comment
 * stripping, so the spoken §8.2 lines and the call forms are pinned verbatim.
 *
 * <p>=== DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md §4.3 — Arena Evolution (the cracks, the rim breaks, the remembrance disc)
 * 09_THE_ARBITER.md §6 — Phase Design (the moveset, the ultimates)
 * 09_THE_ARBITER.md §6.4 — the final moment's stage timeline
 * 09_THE_ARBITER.md §7 — Combat Mechanics (drift 1.5×, state matching, overload, break)
 * 09_THE_ARBITER.md §8.2 — the adaptive response table (the five spoken lines)
 * 09_THE_ARBITER.md §13.3 — the remembrance site and the rare reflection
 * 09_THE_ARBITER.md §17 — Non-Negotiable Rules (rule #3 no sponge, rule #4 no unavoidable damage)
 */
class ArbiterRulesTest {

    private static final Path MAIN_JAVA = Path.of("src", "main", "java");

    /** The verbs fairness is allowed to ask of the player (§17 rule #4). Raw stats never answer. */
    private static final Set<String> ALLOWED_COUNTER_VERBS = Set.of(
            "move", "reach-anchor", "parry/state-switch");

    // ------------------------------------------------------------------
    // Reading production source, the house way
    // ------------------------------------------------------------------

    private static String javaSource(String relativePath) throws IOException {
        Path file = MAIN_JAVA.resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "No such source file: " + file.toAbsolutePath());
        return stripComments(Files.readString(file, StandardCharsets.UTF_8));
    }

    private static int countOccurrences(String source, String needle) {
        int count = 0;
        int at = source.indexOf(needle);
        while (at >= 0) {
            count++;
            at = source.indexOf(needle, at + 1);
        }
        return count;
    }

    /** Source with comments blanked out, string and character literals left intact. */
    private static String stripComments(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '"' || c == '\'') {
                int end = skipLiteral(source, i);
                out.append(source, i, end);
                i = end;
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
                while (i < source.length() && source.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? source.length() : end + 2;
                out.append('\n');
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    private static int skipLiteral(String source, int from) {
        char quote = source.charAt(from);
        int i = from + 1;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == quote) return i + 1;
            i++;
        }
        return source.length();
    }

    // ==================================================================
    // RULE #4: NO UNAVOIDABLE DAMAGE — telegraphs and counters
    // ==================================================================

    @Test
    @DisplayName("Every attack telegraphs at least MIN_TELEGRAPH_TICKS, in every phase")
    void everyTelegraphMeetsTheFloor() {
        for (ArbiterRules.Attack attack : ArbiterRules.Attack.values()) {
            for (int phase = 1; phase <= 3; phase++) {
                int telegraph = ArbiterRules.telegraphTicks(attack, phase);
                assertTrue(telegraph >= ArbiterRules.MIN_TELEGRAPH_TICKS,
                        attack + " in phase " + phase + " telegraphs " + telegraph
                                + " ticks — under the " + ArbiterRules.MIN_TELEGRAPH_TICKS
                                + "-tick read-and-answer floor");
            }
        }
    }

    @Test
    @DisplayName("Every attack's counter is a verb the player can perform, never raw stats")
    void everyCounterIsPlayable() {
        for (ArbiterRules.Attack attack : ArbiterRules.Attack.values()) {
            assertFalse(attack.counterVerb.isBlank(), attack + " has no counter verb");
            assertTrue(ALLOWED_COUNTER_VERBS.contains(attack.counterVerb),
                    attack + " answers with \"" + attack.counterVerb
                            + "\" — the fairness table only allows " + ALLOWED_COUNTER_VERBS
                            + " (never heal-through or out-stat the hit)");
        }
    }

    @Test
    @DisplayName("Phase telegraphs scale 1.0 / 0.75 / 0.5, and the pinned table values match")
    void telegraphScaleAndPinnedValues() {
        assertEquals(1.0, ArbiterRules.phaseTelegraphScale(1), 1e-9);
        assertEquals(0.75, ArbiterRules.phaseTelegraphScale(2), 1e-9);
        assertEquals(0.5, ArbiterRules.phaseTelegraphScale(3), 1e-9);

        // The fairness table in ArbiterRules' javadoc, one row at a time (p1/p2/p3).
        assertEquals(30, ArbiterRules.telegraphTicks(ArbiterRules.Attack.SWEEPING_BEAM, 1));
        assertEquals(23, ArbiterRules.telegraphTicks(ArbiterRules.Attack.SWEEPING_BEAM, 2));
        assertEquals(15, ArbiterRules.telegraphTicks(ArbiterRules.Attack.SWEEPING_BEAM, 3));
        assertEquals(25, ArbiterRules.telegraphTicks(ArbiterRules.Attack.GROUND_SLAM, 1));
        assertEquals(19, ArbiterRules.telegraphTicks(ArbiterRules.Attack.GROUND_SLAM, 2));
        assertEquals(13, ArbiterRules.telegraphTicks(ArbiterRules.Attack.GROUND_SLAM, 3));
        assertEquals(20, ArbiterRules.telegraphTicks(ArbiterRules.Attack.TELEPORT_STRIKE, 1));
        assertEquals(15, ArbiterRules.telegraphTicks(ArbiterRules.Attack.TELEPORT_STRIKE, 2));
        assertEquals(10, ArbiterRules.telegraphTicks(ArbiterRules.Attack.TELEPORT_STRIKE, 3),
                "phase-3 teleport strike sits exactly on the floor — that is the designed minimum");
        assertEquals(35, ArbiterRules.telegraphTicks(ArbiterRules.Attack.LIGHT_DARK_BEAM, 1));
        assertEquals(26, ArbiterRules.telegraphTicks(ArbiterRules.Attack.LIGHT_DARK_BEAM, 2));
        assertEquals(18, ArbiterRules.telegraphTicks(ArbiterRules.Attack.LIGHT_DARK_BEAM, 3));
        assertEquals(30, ArbiterRules.telegraphTicks(ArbiterRules.Attack.CORRUPTION_PULSE, 1));
        assertEquals(23, ArbiterRules.telegraphTicks(ArbiterRules.Attack.CORRUPTION_PULSE, 2));
        assertEquals(15, ArbiterRules.telegraphTicks(ArbiterRules.Attack.CORRUPTION_PULSE, 3));
    }

    @Test
    @DisplayName("The ultimates are exempt from phase scaling — their windows are fairness arithmetic")
    void ultimatesDoNotScale() {
        for (int phase = 1; phase <= 3; phase++) {
            assertEquals(ArbiterRules.Attack.EQUINOX_ANNIHILATION.baseTelegraphTicks,
                    ArbiterRules.telegraphTicks(ArbiterRules.Attack.EQUINOX_ANNIHILATION, phase),
                    "the channel cannot shorten in phase " + phase);
            assertEquals(ArbiterRules.Attack.BALANCE_INVERSION.baseTelegraphTicks,
                    ArbiterRules.telegraphTicks(ArbiterRules.Attack.BALANCE_INVERSION, phase),
                    "the inversion tell cannot shorten in phase " + phase);
        }
        assertEquals(100, ArbiterRules.ANNIHILATION_CHANNEL_TICKS);
        assertEquals(60, ArbiterRules.INVERSION_TELEGRAPH_TICKS);
    }

    @Test
    @DisplayName("The moveset unlocks by phase: 1-3 basics, 2-3 movement tests, 3-only ultimates")
    void phaseAvailability() {
        for (ArbiterRules.Attack attack : List.of(ArbiterRules.Attack.SWEEPING_BEAM,
                ArbiterRules.Attack.GROUND_SLAM, ArbiterRules.Attack.SLOW_PROJECTILE)) {
            for (int phase = 1; phase <= 3; phase++) {
                assertTrue(attack.availableIn(phase), attack + " must be available in phase " + phase);
            }
        }
        for (ArbiterRules.Attack attack : List.of(ArbiterRules.Attack.LIGHT_DARK_BEAM,
                ArbiterRules.Attack.TELEPORT_STRIKE, ArbiterRules.Attack.CORRUPTION_PULSE)) {
            assertFalse(attack.availableIn(1), attack + " is doc §6.2's phase-2 addition");
            assertTrue(attack.availableIn(2) && attack.availableIn(3));
        }
        for (ArbiterRules.Attack attack : List.of(ArbiterRules.Attack.EQUINOX_ANNIHILATION,
                ArbiterRules.Attack.BALANCE_INVERSION)) {
            assertFalse(attack.availableIn(1), attack + " is doc §6.3's phase-3 ultimate");
            assertFalse(attack.availableIn(2), attack + " is doc §6.3's phase-3 ultimate");
            assertTrue(attack.availableIn(3));
        }
    }

    @Test
    @DisplayName("Breathing room between attacks: 60 / 40 / 25, and Overload presses the pace")
    void pacingPinned() {
        assertEquals(60, ArbiterRules.attackCooldownTicks(1));
        assertEquals(40, ArbiterRules.attackCooldownTicks(2));
        assertEquals(25, ArbiterRules.attackCooldownTicks(3));
        assertTrue(ArbiterRules.OVERLOAD_HASTE_MULTIPLIER < 1.0,
                "the Overload response is faster pacing, not bigger numbers");
        assertEquals(20, ArbiterRules.SWEEP_REHIT_COOLDOWN_TICKS,
                "sweeping attacks herd — they do not blender");
    }

    // ==================================================================
    // §7.2 STATE MATCHING + §7.1 OVERLOAD
    // ==================================================================

    @Test
    @DisplayName("§7.2 state matching: matching element halves, everything else lands whole")
    void stateMatchingTable() {
        assertEquals(ArbiterRules.STATE_MATCHED_MULTIPLIER,
                ArbiterRules.stateMultiplier(ArbiterRules.Element.LIGHT, ArbiterRules.PlayerLean.HOLY),
                1e-9, "Light into Holy is the halved hit");
        assertEquals(ArbiterRules.STATE_MATCHED_MULTIPLIER,
                ArbiterRules.stateMultiplier(ArbiterRules.Element.DARK, ArbiterRules.PlayerLean.UNHOLY),
                1e-9, "Dark into Unholy is the halved hit");
        assertEquals(1.0, ArbiterRules.stateMultiplier(ArbiterRules.Element.LIGHT,
                ArbiterRules.PlayerLean.UNHOLY), 1e-9, "cross-state is not punished");
        assertEquals(1.0, ArbiterRules.stateMultiplier(ArbiterRules.Element.DARK,
                ArbiterRules.PlayerLean.HOLY), 1e-9, "cross-state is not punished");
        for (ArbiterRules.PlayerLean lean : ArbiterRules.PlayerLean.values()) {
            assertEquals(1.0, ArbiterRules.stateMultiplier(ArbiterRules.Element.NEUTRAL, lean), 1e-9,
                    "neutral attacks never state-match");
        }
        for (ArbiterRules.Element element : ArbiterRules.Element.values()) {
            assertEquals(1.0, ArbiterRules.stateMultiplier(element, ArbiterRules.PlayerLean.NONE), 1e-9,
                    "a stateless player takes everything whole — matching is a stance reward");
        }
        assertEquals(0.5, ArbiterRules.STATE_MATCHED_MULTIPLIER, 1e-9);
    }

    @Test
    @DisplayName("§7.1 Overload composes after matching: matched 0.65, plain 1.3")
    void overloadComposition() {
        assertEquals(1.3, ArbiterRules.OVERLOAD_INCOMING_MULTIPLIER, 1e-9);
        assertEquals(0.65, ArbiterRules.incomingMultiplier(ArbiterRules.Element.LIGHT,
                ArbiterRules.PlayerLean.HOLY, true), 1e-9, "0.5 × 1.3");
        assertEquals(1.3, ArbiterRules.incomingMultiplier(ArbiterRules.Element.LIGHT,
                ArbiterRules.PlayerLean.NONE, true), 1e-9);
        assertEquals(0.5, ArbiterRules.incomingMultiplier(ArbiterRules.Element.LIGHT,
                ArbiterRules.PlayerLean.HOLY, false), 1e-9,
                "matching alone halves — the Overload penalty is simply not stacked on top");
        assertEquals(1.0, ArbiterRules.incomingMultiplier(ArbiterRules.Element.LIGHT,
                ArbiterRules.PlayerLean.UNHOLY, false), 1e-9,
                "no match and no penalty: whole damage");
    }

    @Test
    @DisplayName("damageFor composes base × phase modifier × the incoming rule")
    void damageForComposition() {
        assertEquals(48.0, ArbiterRules.damageFor(ArbiterRules.Attack.EQUINOX_ANNIHILATION, 1.6,
                ArbiterRules.Element.NEUTRAL, ArbiterRules.PlayerLean.NONE, false), 1e-9,
                "the phase-3 blast at full modifier to a prepared, stateless player");
        assertEquals(3.0, ArbiterRules.damageFor(ArbiterRules.Attack.SWEEPING_BEAM, 1.0,
                ArbiterRules.Element.LIGHT, ArbiterRules.PlayerLean.HOLY, false), 1e-9,
                "6.0 × 1.0 × 0.5 — the reward for reading a Light tell as Holy");
        assertEquals(9.1, ArbiterRules.damageFor(ArbiterRules.Attack.SLOW_PROJECTILE, 1.0,
                ArbiterRules.Element.DARK, ArbiterRules.PlayerLean.NONE, true), 1e-9,
                "7.0 × 1.0 × 1.3 — an un-read Dark tell punishes the Overloaded hardest");
    }

    @Test
    @DisplayName("§7.1 Break is the key to victory: 1.5× vulnerability, 40-tick stagger")
    void breakPackagePinned() {
        assertEquals(1.5, ArbiterRules.BREAK_VULNERABILITY_MULTIPLIER, 1e-9);
        assertEquals(40, ArbiterRules.BREAK_STAGGER_TICKS);
    }

    // ==================================================================
    // §7.1 DRIFT 1.5× — the engine hook, pinned in BalanceManager
    // ==================================================================

    @Test
    @DisplayName("§7.1 arena drift: 1.5× inside the Threshold, wired through the engine's query")
    void arenaDriftWired() throws IOException {
        assertEquals(1.5, ArbiterRules.ARENA_DRIFT_MULTIPLIER, 1e-9);

        String balanceManager = javaSource("com/ember/duality/balance/BalanceManager.java");
        assertTrue(balanceManager.contains("ArbiterAttackEngine.arenaDriftMultiplierFor(player)"),
                "drift perSecond must multiply by the arena query — the 1.5× has to be live, not assumed");
        assertTrue(balanceManager.contains("ArbiterAttackEngine.isInversionActive(player)"),
                "the drift direction must consult the inversion state every tick");
        assertTrue(balanceManager.contains("targetDir = -targetDir;"),
                "inversion reverses the pull direction");
        assertTrue(balanceManager.contains("new BalanceStateEvents.StateSwitched(player)"),
                "every state switch posts StateSwitched — D7's inversion-breaker needs the event");
    }

    // ==================================================================
    // §6.3 EQUINOX ANNIHILATION — the reachability bar
    // ==================================================================

    @Test
    @DisplayName("The blast is survivable at walk speed from every ring of the arena")
    void annihilationReachabilitySweep() {
        for (int ring = 0; ring <= ArbiterRules.ARENA_RADIUS_BLOCKS; ring++) {
            assertTrue(ArbiterRules.annihilationSurvivableFrom(ring,
                            ArbiterRules.ANNIHILATION_CHANNEL_TICKS,
                            ArbiterRules.ANNIHILATION_SAFE_RADIUS,
                            ArbiterRules.PLAYER_WALK_BLOCKS_PER_TICK),
                    "a player standing " + ring + " blocks out cannot walk to the glow in time");
        }
    }

    @Test
    @DisplayName("The channel clears the worst case with the designed margin")
    void annihilationMarginsPinned() {
        int worstCase = ArbiterRules.ticksToReachSafety(ArbiterRules.ARENA_RADIUS_BLOCKS,
                ArbiterRules.ANNIHILATION_SAFE_RADIUS, ArbiterRules.PLAYER_WALK_BLOCKS_PER_TICK);
        assertEquals(75, worstCase, "rim (20) to glow edge (4) at 0.216 b/t — if this moved, "
                + "the walk-speed constant or the arena did");
        assertTrue(ArbiterRules.ANNIHILATION_CHANNEL_TICKS >= 1.25 * worstCase,
                ArbiterRules.ANNIHILATION_CHANNEL_TICKS + " ticks leaves under the 25% margin "
                        + "the fairness table promises (" + (1.25 * worstCase) + " needed)");
        assertEquals(30.0, ArbiterRules.ANNIHILATION_DAMAGE, 1e-9);
        assertEquals(4.0, ArbiterRules.ANNIHILATION_SAFE_RADIUS, 1e-9);
        assertEquals(500, ArbiterRules.ANNIHILATION_COOLDOWN_TICKS);
    }

    @Test
    @DisplayName("The config's channel minimum stays above the walk-speed floor")
    void configChannelFloor() throws IOException {
        int floor = ArbiterRules.ticksToReachSafety(ArbiterRules.ARENA_RADIUS_BLOCKS,
                ArbiterRules.ANNIHILATION_SAFE_RADIUS, ArbiterRules.PLAYER_WALK_BLOCKS_PER_TICK);

        String config = javaSource("com/ember/duality/registry/DualityConfig.java");
        assertTrue(config.contains("defineInRange(\"annihilation_channel_ticks\", "
                        + "ArbiterRules.ANNIHILATION_CHANNEL_TICKS, 80, 400)"),
                "the channel's config minimum must be the literal 80 — the reachability floor is "
                        + floor + ", and a lower bound would make the blast unavoidable at the rim");
        assertTrue(80 > floor, "the pinned minimum drifted below the reachability floor (" + floor + ")");
    }

    // ==================================================================
    // §6.3 / AD7 BALANCE INVERSION — the counterplay package
    // ==================================================================

    @Test
    @DisplayName("The inversion package: telegraphed, capped, cooled down beyond the cap")
    void inversionPackageSane() {
        assertTrue(ArbiterRules.INVERSION_TELEGRAPH_TICKS >= 40,
                "the tell must be a full two seconds minimum — never a surprise reversal");
        assertTrue(ArbiterRules.INVERSION_MAX_TICKS >= 100,
                "the cap must let the reversal be felt");
        assertTrue(ArbiterRules.INVERSION_MAX_TICKS <= 400,
                "the cap must not outlast the player's trust in the gauge");
        assertTrue(ArbiterRules.INVERSION_COOLDOWN_TICKS > ArbiterRules.INVERSION_MAX_TICKS,
                "the cooldown must outlast the cap, or back-to-back invasions overlap");
    }

    @Test
    @DisplayName("inversionMayStart: only on a clean board — never twice concurrently (AD7)")
    void inversionNeverTwice() {
        assertTrue(ArbiterRules.inversionMayStart(false, false, true),
                "clean board, cooldown elapsed: start");
        assertFalse(ArbiterRules.inversionMayStart(true, false, true),
                "one already active: refuse");
        assertFalse(ArbiterRules.inversionMayStart(false, true, true),
                "a telegraph is still pending: refuse");
        assertFalse(ArbiterRules.inversionMayStart(true, true, true),
                "active and pending: refuse");
        assertFalse(ArbiterRules.inversionMayStart(false, false, false),
                "cooldown still running: refuse");
    }

    @Test
    @DisplayName("D7 wired in the engine: parry and state-switch both end the inversion early")
    void inversionEarlyEndWired() throws IOException {
        String engine = javaSource("com/ember/duality/boss/ArbiterAttackEngine.java");
        assertTrue(engine.contains("CombatFeelEvents.PerfectParryTriggered event"),
                "the engine must subscribe to the parry — D7's first early-end");
        assertTrue(engine.contains("BalanceStateEvents.StateSwitched event"),
                "the engine must subscribe to the state switch — D7's second early-end");
        assertEquals(2, countOccurrences(engine, "endInversion(player.serverLevel(), player,"),
                "both subscriptions must route through the same ender (two call sites)");
        assertTrue(engine.contains("inversionActiveUntil.remove(player.getUUID())"),
                "ending the inversion must actually remove the state, not just announce it");
    }

    // ==================================================================
    // §8.2 ADAPTATION — the spoken table and its thresholds
    // ==================================================================

    @Test
    @DisplayName("§8.2 thresholds: 5 samples to commit, 0.7/0.3 ratios, 0.75 counter-bias, streak 3")
    void adaptationThresholdsPinned() {
        assertEquals(5, ArbiterRules.ADAPT_MIN_SAMPLES);
        assertEquals(0.7, ArbiterRules.LIGHT_HEAVY_HOLY_RATIO, 1e-9);
        assertEquals(0.3, ArbiterRules.DARK_HEAVY_HOLY_RATIO, 1e-9);
        assertTrue(ArbiterRules.ADAPT_COUNTER_BIAS > 0 && ArbiterRules.ADAPT_COUNTER_BIAS < 1,
                "the bias is a probability");
        assertEquals(3, ArbiterRules.PERFECT_BALANCE_STREAK);
    }

    @Test
    @DisplayName("§8.2's five lines are spoken verbatim by the engine")
    void arbiterSpokenLinesPinned() throws IOException {
        String engine = javaSource("com/ember/duality/boss/ArbiterAttackEngine.java");
        List<String> docLines = List.of(
                "You hide in the Light.",
                "The Darkness will not save you.",
                "You understand.",
                "You are breaking.",
                "So... you can do it too.");
        for (String line : docLines) {
            assertTrue(engine.contains("\"" + line + "\""),
                    "the Arbiter's §8.2 line \"" + line + "\" is not spoken verbatim");
        }
    }

    // ==================================================================
    // GEOMETRY
    // ==================================================================

    @Test
    @DisplayName("beamHits: distance to the line, width inclusive")
    void beamGeometry() {
        // A beam through the origin along +X (angle 0): sin=0, cos=1, distance = |dz|.
        assertTrue(ArbiterRules.beamHits(5, 0, 0, 0, 0, 1.0), "on the line");
        assertTrue(ArbiterRules.beamHits(5, 1.0, 0, 0, 0, 1.0),
                "exactly at the width boundary is a hit — the beam's edge is inclusive");
        assertFalse(ArbiterRules.beamHits(5, 1.1, 0, 0, 0, 1.0), "just off the line");
        // The same test along +Z (angle π/2): distance = |dx|.
        assertTrue(ArbiterRules.beamHits(0, 5, 0, 0, Math.PI / 2, 1.0));
        assertFalse(ArbiterRules.beamHits(1.1, 5, 0, 0, Math.PI / 2, 1.0));
        // Off the pivot entirely (the engine adds the ray bound; the function is the line's width).
        assertTrue(ArbiterRules.beamHits(-5, 0, 0, 0, 0, 1.0),
                "the pure function measures the infinite line — the ray bound is the engine's");
    }

    @Test
    @DisplayName("ticksToReachSafety: rim-to-glow arithmetic, and closer rings are no slower")
    void reachabilityArithmetic() {
        assertEquals(75, ArbiterRules.ticksToReachSafety(20, 4, 0.216));
        assertEquals(0, ArbiterRules.ticksToReachSafety(4, 4, 0.216),
                "already at the glow: nothing to walk");
        assertEquals(0, ArbiterRules.ticksToReachSafety(2, 4, 0.216),
                "inside the glow: nothing to walk");
        for (int ring = 0; ring < 20; ring++) {
            assertTrue(ArbiterRules.ticksToReachSafety(ring, 4, 0.216)
                            <= ArbiterRules.ticksToReachSafety(20, 4, 0.216),
                    "monotonic: a closer ring can never be a longer walk");
        }
    }

    @Test
    @DisplayName("phaseIndexFor: the profile's phase names as the table's 1/2/3")
    void phaseIndexMapping() {
        assertEquals(1, ArbiterRules.phaseIndexFor(null), "no phase yet is phase 1's numbers");
        assertEquals(1, ArbiterRules.phaseIndexFor(""));
        assertEquals(1, ArbiterRules.phaseIndexFor("awakening"));
        assertEquals(2, ArbiterRules.phaseIndexFor("reckoning"));
        assertEquals(3, ArbiterRules.phaseIndexFor("shattering"));
        assertEquals(1, ArbiterRules.phaseIndexFor("anything-else"),
                "an unrecognized name falls back to phase 1, never to 0");
    }

    // ==================================================================
    // RULE #3: NO DAMAGE SPONGE — the HP budget
    // ==================================================================

    @Test
    @DisplayName("HP budget: 400 — between the Wither and the Warden, never above the Warden")
    void hpBudgetPinned() {
        assertEquals(400.0f, ArbiterRules.ARBITER_MAX_HEALTH, 1e-9f,
                "the budget is a design decision; moving it is a fairness-table change");
        assertTrue(ArbiterRules.ARBITER_MAX_HEALTH > 300.0f,
                "above the Wither: the climax is not a lesser fight");
        assertTrue(ArbiterRules.ARBITER_MAX_HEALTH <= 500.0f,
                "never above the Warden: the difficulty is the mechanics, not the pool");
        assertEquals(9.0, ArbiterRules.PROXY_MELEE_DAMAGE, 1e-9,
                "the melee touch is the fairness table's pressure row");
    }

    @Test
    @DisplayName("The proxy body reads its numbers from ArbiterRules, not its own")
    void proxyReadsTheRules() throws IOException {
        String proxy = javaSource("com/ember/duality/boss/ArbiterProxyEntity.java");
        assertTrue(proxy.contains("ArbiterRules.ARBITER_MAX_HEALTH"),
                "the entity must reference the budget the tests pin");
        assertTrue(proxy.contains("ArbiterRules.PROXY_MELEE_DAMAGE"),
                "the entity must reference the melee damage the tests pin");
    }

    // ==================================================================
    // THE ENGINE'S WIRING — source-pins for the Minecraft-bound half
    // ==================================================================

    @Test
    @DisplayName("The engine resolves each instant attack exactly once")
    void instantAttacksResolveOnce() throws IOException {
        String engine = javaSource("com/ember/duality/boss/ArbiterAttackEngine.java");
        assertEquals(4, countOccurrences(engine, "resolveOnce(fight, () ->"),
                "GROUND_SLAM, CORRUPTION_PULSE, EQUINOX_ANNIHILATION and BALANCE_INVERSION all "
                        + "have one-tick active windows — without the once-guard the window's "
                        + "closing tick resolves them a second time (a 60-damage annihilation)");
    }

    @Test
    @DisplayName("Scheduled damage flows through indirectMagic; melee keeps its own msgId path")
    void damageChannelsDisambiguated() throws IOException {
        String engine = javaSource("com/ember/duality/boss/ArbiterAttackEngine.java");
        assertTrue(engine.contains("damageSources().indirectMagic(arbiter, arbiter)"),
                "scheduled strikes use indirectMagic — a distinct msgId from the melee 'mob', "
                        + "so the multipliers apply exactly once");
        assertTrue(engine.contains("\"mob\".equals(event.getSource().getMsgId())"),
                "the melee intercept must key on the msgId, not on entity type alone");
        assertTrue(engine.contains("ArbiterRules.damageFor(attack, attackModifier, castElement, lean, overloaded)"),
                "the strike routes every multiplier through the Rules table");
    }

    @Test
    @DisplayName("The handler stamps the Anchor and speaks the phase lines")
    void handlerStampsAndSpeaks() throws IOException {
        String handler = javaSource("com/ember/duality/boss/ArbiterBossHandler.java");
        assertTrue(handler.contains("putLong(ArbiterAttackEngine.ARENA_CENTER_KEY, center.asLong())"),
                "the manifest route must stamp the Anchor — the moveset resolves against it, and "
                        + "the stamp survives chunk reloads with the entity");
        assertTrue(handler.contains("Trigger.ARBITER_PHASE_AWAKENING"),
                "engagement speaks §9.1's awakening line");
        assertTrue(handler.contains("Trigger.ARBITER_PHASE_RECKONING"));
        assertTrue(handler.contains("Trigger.ARBITER_PHASE_SHATTERING"));
    }

    @Test
    @DisplayName("A foreign /summon runs no moveset: the engine requires the ArenaCenter stamp")
    void foreignSummonHasNoMoveset() throws IOException {
        String engine = javaSource("com/ember/duality/boss/ArbiterAttackEngine.java");
        assertTrue(engine.contains("contains(ARENA_CENTER_KEY)"),
                "the engine must check the stamp before reading it — getLong on an absent key "
                        + "returns 0, and BlockPos.of(0) is the world origin");
    }

    @Test
    @DisplayName("Balance Break cancels the current attack — even a channeling annihilation")
    void breakCancelsTheUltimate() throws IOException {
        String engine = javaSource("com/ember/duality/boss/ArbiterAttackEngine.java");
        assertTrue(engine.contains("BalanceStateEvents.BalanceBreak event"),
                "the engine must subscribe to Balance Break");
        assertTrue(engine.contains("fight.staggeredUntilTick = now + ArbiterRules.BREAK_STAGGER_TICKS"),
                "the stagger is the Rules' 40 ticks");
        assertTrue(engine.contains("cancelCurrentAttack("),
                "§7.1's 'Break is the key to victory' means the in-flight attack stops");
        assertTrue(engine.contains("ArbiterRules.Attack.EQUINOX_ANNIHILATION)"),
                "the cancellation path must know the annihilation is interruptible");
    }

    // ==================================================================
    // THE FAIRNESS TABLE ITSELF — one line per attack, in the notes
    // ==================================================================

    /**
     * The design-of-record table, asserted as a whole so the file and the table cannot drift
     * apart silently. This is the acceptance card's "one line per attack" requirement: if any
     * row changes, this test changes with it, by name.
     */
    @Test
    @DisplayName("The fairness table, one row per attack (phases / variants / damage / verb)")
    void fairnessTableRowsPinned() {
        Map<String, String> expected = Map.ofEntries(
                Map.entry("SWEEPING_BEAM", "1|true|6.0|30|24|move"),
                Map.entry("GROUND_SLAM", "1|false|8.0|25|1|move"),
                Map.entry("SLOW_PROJECTILE", "1|true|7.0|25|46|move"),
                Map.entry("LIGHT_DARK_BEAM", "2|true|5.0|35|80|move"),
                Map.entry("TELEPORT_STRIKE", "2|false|9.0|20|12|move"),
                Map.entry("CORRUPTION_PULSE", "2|false|2.0|30|1|move"),
                Map.entry("EQUINOX_ANNIHILATION", "3|false|30.0|100|1|reach-anchor"),
                Map.entry("BALANCE_INVERSION", "3|false|0.0|60|1|parry/state-switch"));

        List<String> problems = new ArrayList<>();
        for (ArbiterRules.Attack attack : ArbiterRules.Attack.values()) {
            String row = attack.firstPhase + "|" + attack.lightDarkVariants + "|"
                    + attack.baseDamage + "|" + attack.baseTelegraphTicks + "|"
                    + attack.activeDurationTicks + "|" + attack.counterVerb;
            if (!row.equals(expected.get(attack.name()))) {
                problems.add(attack.name() + " is \"" + row + "\", table says \""
                        + expected.get(attack.name()) + "\"");
            }
        }
        assertEquals(expected.size(), ArbiterRules.Attack.values().length,
                "the table and the enum disagree on row count");
        assertTrue(problems.isEmpty(),
                "the fairness table drifted from ArbiterRules' design-of-record javadoc:\n  "
                        + String.join("\n  ", problems));
    }

    // ==================================================================
    // B4: ARENA EVOLUTION (§4.3) — the radii, the rim break, the cracks
    // ==================================================================

    @Test
    @DisplayName("§4.3 radii: the disc holds through Reckoning, breaks to 14 at Shattering, locks to 8")
    void arenaEvolutionRadii() {
        assertEquals(14, ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS, "the Shattering's smaller circle");
        assertEquals(8, ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS, "§4.3 Final Phase: 'only a small central area remains'");
        assertEquals(ArbiterRules.ARENA_RADIUS_BLOCKS, ArbiterRules.arenaRadiusForPhase(1),
                "phase 1 keeps the full disc");
        assertEquals(ArbiterRules.ARENA_RADIUS_BLOCKS, ArbiterRules.arenaRadiusForPhase(2),
                "phase 2's decay is cosmetic — the cracks change nothing structural (§4.3)");
        assertEquals(ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS, ArbiterRules.arenaRadiusForPhase(3),
                "phase 3 is the smaller disc, edge inclusive");
        assertTrue(ArbiterRules.arenaRadiusForPhase(3) < ArbiterRules.arenaRadiusForPhase(2),
                "the evolution only ever shrinks");

        // Nesting: the Annihilation's glow sits inside the remembrance disc, which sits inside
        // the phase-3 disc, which sits inside the platform. Every later stage is a subset.
        assertTrue(ArbiterRules.ANNIHILATION_SAFE_RADIUS <= ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS,
                "the safe glow must survive the victory lock — the Anchor stays the safe center");
        assertTrue(ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS < ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS,
                "the victory lock must actually remove floor");
        assertTrue(ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS < ArbiterRules.ARENA_RADIUS_BLOCKS,
                "the Shattering must actually remove floor");
    }

    @Test
    @DisplayName("rimBreaksAway is exactly the annulus between the discs")
    void rimBreakAnnulus() {
        // The annulus, counted by hand over the whole lattice, must equal the two disc counts'
        // difference — rimBreaksAway is only sound if it is in(20) AND NOT in(toRadius), no more.
        int counted = 0;
        for (int dx = -ArbiterRules.ARENA_RADIUS_BLOCKS; dx <= ArbiterRules.ARENA_RADIUS_BLOCKS; dx++) {
            for (int dz = -ArbiterRules.ARENA_RADIUS_BLOCKS; dz <= ArbiterRules.ARENA_RADIUS_BLOCKS; dz++) {
                if (ArbiterRules.rimBreaksAway(dx, dz, ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS)) {
                    counted++;
                }
            }
        }
        assertEquals(ArbiterRules.discColumnCount(ArbiterRules.ARENA_RADIUS_BLOCKS)
                        - ArbiterRules.discColumnCount(ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS),
                counted, "the annulus is exactly disc(20) − disc(14)");
        assertTrue(counted > 500, "the Shattering removes a real ring, not a gesture (π(400−196) ≈ 640)");

        assertFalse(ArbiterRules.rimBreaksAway(0, 0, ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS),
                "the Anchor's own column never breaks");
        assertTrue(ArbiterRules.rimBreaksAway(ArbiterRules.ARENA_RADIUS_BLOCKS, 0,
                ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS), "the rim is the annulus's outer edge");
        assertFalse(ArbiterRules.rimBreaksAway(ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS, 0,
                ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS), "the new rim stays standing");
        assertFalse(ArbiterRules.rimBreaksAway(ArbiterRules.ARENA_RADIUS_BLOCKS + 1, 0,
                ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS),
                "outside the original disc is not the platform's to lose");
    }

    @Test
    @DisplayName("§17 rule 4 applied to footing: both rim breaks are walkable inside the tell window")
    void rimBreakFairness() {
        assertEquals(40, ArbiterRules.RIM_BREAK_DELAY_TICKS,
                "two full seconds of announcement before the floor moves");

        // The worst corner of each break is the outer rim; the walk is 6 blocks either way
        // (20→14 at the Shattering, 14→8 at the victory lock), 28 ticks at walk speed.
        assertTrue(ArbiterRules.rimBreakSurvivable(ArbiterRules.ARENA_RADIUS_BLOCKS,
                        ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS, ArbiterRules.RIM_BREAK_DELAY_TICKS,
                        ArbiterRules.PLAYER_WALK_BLOCKS_PER_TICK),
                "the Shattering's break must be escapable at walk speed from the rim");
        assertTrue(ArbiterRules.rimBreakSurvivable(ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS,
                        ArbiterRules.REMEMBRANCE_RADIUS_BLOCKS, ArbiterRules.RIM_BREAK_DELAY_TICKS,
                        ArbiterRules.PLAYER_WALK_BLOCKS_PER_TICK),
                "the victory lock must be escapable at walk speed from the phase-3 rim");
        assertEquals(28, ArbiterRules.ticksToReachSafety(
                        ArbiterRules.ARENA_RADIUS_BLOCKS, ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS,
                        ArbiterRules.PLAYER_WALK_BLOCKS_PER_TICK),
                "the walk is 6 blocks at 0.216 b/t — if this moved, a radius did");
        assertFalse(ArbiterRules.rimBreakSurvivable(ArbiterRules.ARENA_RADIUS_BLOCKS,
                        ArbiterRules.ARENA_RADIUS_PHASE_3_BLOCKS, 20,
                        ArbiterRules.PLAYER_WALK_BLOCKS_PER_TICK),
                "a half window is not a window: the survivability check must actually bite");
    }

    @Test
    @DisplayName("§4.3's cracks: deterministic, sparse, inside the disc, never the whole floor")
    void crackPattern() {
        assertEquals(7, ArbiterRules.CRACK_SPACING, "roughly one column in seven");
        int cracked = 0;
        for (int dx = -ArbiterRules.ARENA_RADIUS_BLOCKS; dx <= ArbiterRules.ARENA_RADIUS_BLOCKS; dx++) {
            for (int dz = -ArbiterRules.ARENA_RADIUS_BLOCKS; dz <= ArbiterRules.ARENA_RADIUS_BLOCKS; dz++) {
                assertEquals(ArbiterRules.cracksAt(dx, dz), ArbiterRules.cracksAt(dx, dz),
                        "the pattern is a function of position — the scar is the same for everyone");
                if (ArbiterRules.cracksAt(dx, dz)) {
                    cracked++;
                    assertTrue(ArbiterRules.inDisc(dx, dz, ArbiterRules.ARENA_RADIUS_BLOCKS),
                            "a crack at (" + dx + "," + dz + ") is outside the platform disc");
                }
            }
        }
        assertTrue(cracked > 100, "visible decay, not a rumor (the disc is ~1256 columns, a seventh of it cracks)");
        assertTrue(cracked * 2 < ArbiterRules.discColumnCount(ArbiterRules.ARENA_RADIUS_BLOCKS),
                "the floor stays mostly floor — phase 2's decay is cosmetic (§4.3)");
    }

    @Test
    @DisplayName("§6.4's finale: monotonic stages, the rim lock finishing before the aftermath")
    void finaleTimeline() {
        assertTrue(0 < ArbiterRules.FINALE_LINE_AT_TICKS, "the direct line comes after a beat of stillness");
        assertTrue(ArbiterRules.FINALE_LINE_AT_TICKS < ArbiterRules.FINALE_ORBIT_AT_TICKS);
        assertTrue(ArbiterRules.FINALE_ORBIT_AT_TICKS < ArbiterRules.FINALE_SEAL_AT_TICKS);
        assertTrue(ArbiterRules.FINALE_SEAL_AT_TICKS < ArbiterRules.FINALE_WHISPER_AT_TICKS);
        assertTrue(ArbiterRules.FINALE_WHISPER_AT_TICKS < ArbiterRules.FINALE_AFTERMATH_AT_TICKS);
        assertEquals(ArbiterRules.FINALE_AFTERMATH_AT_TICKS + 1, ArbiterRules.FINALE_DONE_AT_TICKS,
                "done is one past the last beat, so the final beat itself always plays");

        // The victory lock's rim finishes falling before the aftermath closes the encounter —
        // the fight must not end with floor still visibly in the air.
        assertTrue(ArbiterRules.FINALE_SEAL_AT_TICKS + ArbiterRules.RIM_BREAK_DELAY_TICKS
                        <= ArbiterRules.FINALE_AFTERMATH_AT_TICKS,
                "the remembrance lock outlives the aftermath beat (" + ArbiterRules.FINALE_SEAL_AT_TICKS
                        + " + " + ArbiterRules.RIM_BREAK_DELAY_TICKS + " > "
                        + ArbiterRules.FINALE_AFTERMATH_AT_TICKS + ")");
        // The whisper-to-aftermath gap must clear the voice framework's 40-tick BOSS cooldown,
        // the same reason the handler's SIGHT_DELAY_TICKS is 45.
        assertTrue(ArbiterRules.FINALE_AFTERMATH_AT_TICKS - ArbiterRules.FINALE_WHISPER_AT_TICKS >= 40,
                "the aftermath beat would be swallowed by the whisper's voice cooldown");

        assertEquals("You... have done... what I could not.", ArbiterRules.FINALE_DIRECT_LINE,
                "§6.4's exact words — the Arbiter's one direct line to its wielder");
    }

    @Test
    @DisplayName("§13.3's reflection is rare: a five-minute throttle, not once per tick in the glow")
    void remembranceReflectionThrottled() {
        assertEquals(6000, ArbiterRules.REMEMBRANCE_REFLECTION_COOLDOWN_TICKS,
                "6000 ticks = 5 minutes — 'may offer a rare reflection', not a commentary track");
    }

    @Test
    @DisplayName("The leash reads the evolving radius — the Arbiter never stands on missing floor")
    void leashFollowsTheEvolvingArena() throws IOException {
        String engine = javaSource("com/ember/duality/boss/ArbiterAttackEngine.java");
        assertTrue(engine.contains("ArbiterRules.arenaRadiusForPhase(phase)"),
                "the leash must pull to the phase's actual disc — a phase-2 leash radius after the "
                        + "Shattering would pull players toward floor that no longer exists");
    }
}
