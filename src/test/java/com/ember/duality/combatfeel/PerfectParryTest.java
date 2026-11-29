package com.ember.duality.combatfeel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Perfect Parry window rule and the contracts around it.
 *
 * <p>The arithmetic is exercised directly through {@link ParryRules} — every edge of the plan's
 * window table as a call. The handler itself drags Minecraft's event types in behind it and cannot
 * live in a unit-test JVM, so its behaviour is pinned the way this repo pins every other
 * Minecraft-touching rule: source assertions on the wiring that must hold (one caller of
 * {@code triggerPerfectParry}, one place the window is decided, logout cleanup, and nothing at all
 * under the frozen {@code trident/} and {@code wardendragon/} packages).
 */
class PerfectParryTest {

    private static final String MAIN = "src/main/java";
    private static final String HANDLER = MAIN + "/com/ember/duality/combatfeel/PerfectParryHandler.java";
    private static final String API = MAIN + "/com/ember/duality/combatfeel/CombatFeelAPI.java";
    private static final String CONFIG = MAIN + "/com/ember/duality/registry/DualityConfig.java";
    private static final String BALANCE_MANAGER = MAIN + "/com/ember/duality/balance/BalanceManager.java";

    private static final int WINDOW = 6;
    private static final int COOLDOWN = 40;

    // ===== THE WINDOW =====

    @Test
    @DisplayName("A hit just inside the window is a parry")
    void hitInsideWindowParries() {
        assertTrue(ParryRules.isParry(0, 5, ParryRules.NEVER_PARRIED, WINDOW, COOLDOWN));
    }

    @Test
    @DisplayName("The window edge itself is still a parry")
    void windowEdgeIsInclusive() {
        assertTrue(ParryRules.isParry(0, WINDOW, ParryRules.NEVER_PARRIED, WINDOW, COOLDOWN));
    }

    @Test
    @DisplayName("A hit one tick past the window is a block, not a parry")
    void hitPastWindowIsOnlyABlock() {
        assertFalse(ParryRules.isParry(0, WINDOW + 1, ParryRules.NEVER_PARRIED, WINDOW, COOLDOWN));
    }

    @Test
    @DisplayName("A blocked hit with no recorded raise is never a parry")
    void noRecordedRaiseIsNeverAParry() {
        assertFalse(ParryRules.isParry(ParryRules.NO_RAISE, 100, ParryRules.NEVER_PARRIED,
                WINDOW, COOLDOWN));
    }

    @Test
    @DisplayName("A hit that predates the raise is not a parry")
    void hitBeforeRaiseIsNotAParry() {
        assertFalse(ParryRules.isParry(100, 99, ParryRules.NEVER_PARRIED, WINDOW, COOLDOWN));
    }

    // ===== THE COOLDOWN =====

    @Test
    @DisplayName("A first-ever parry has no cooldown to wait out")
    void firstParryIsUnGated() {
        assertTrue(ParryRules.isParry(0, 0, ParryRules.NEVER_PARRIED, WINDOW, COOLDOWN));
    }

    @Test
    @DisplayName("A flicker re-raise inside the cooldown does not pay out")
    void flickerReraiseIsBlockedByCooldown() {
        // Parried at 100. Shield dropped and re-raised at 130, hit lands at 131 — a fresh raise
        // re-arms the window, but 131 - 100 = 31 < 40, so the cooldown refuses it. This is the
        // line that makes raise/lower spam worth nothing.
        assertFalse(ParryRules.isParry(130, 131, 100, WINDOW, COOLDOWN));
    }

    @Test
    @DisplayName("The cooldown expires exactly at its edge")
    void cooldownExpiresAtEdge() {
        assertTrue(ParryRules.isParry(140, 140, 100, WINDOW, COOLDOWN));
    }

    @Test
    @DisplayName("One tick before the edge, the cooldown still refuses")
    void cooldownStillRefusesJustBeforeEdge() {
        assertFalse(ParryRules.isParry(139, 139, 100, WINDOW, COOLDOWN));
    }

    @Test
    @DisplayName("A fresh raise outside any cooldown parries normally")
    void freshRaiseParriesWhenNotCooling() {
        assertTrue(ParryRules.isParry(100, 103, ParryRules.NEVER_PARRIED, WINDOW, COOLDOWN));
    }

    // ===== THE TUNED DEFAULTS =====

    @Test
    @DisplayName("The parry defaults are within the config clamps that ship them")
    void defaultsAreWithinTheirClamps() throws IOException {
        // The clamp and the default must agree at the source level, so a retune that moves one
        // past the other fails here rather than silently shipping a clamped-off value.
        String config = code(CONFIG);
        assertTrue(config.contains("defineInRange(\"window_ticks\", ParryRules.DEFAULT_WINDOW_TICKS, 1, 20)"));
        assertTrue(config.contains("defineInRange(\"cooldown_ticks\", ParryRules.DEFAULT_COOLDOWN_TICKS, 0, 400)"));
        assertTrue(config.contains("defineInRange(\"stagger_ticks\", ParryRules.DEFAULT_STAGGER_TICKS, 0, 100)"));
        assertTrue(config.contains("defineInRange(\"parry_balance_pull\", ParryRules.DEFAULT_BALANCE_PULL, 0, 100)"));

        assertTrue(ParryRules.DEFAULT_WINDOW_TICKS >= 1 && ParryRules.DEFAULT_WINDOW_TICKS <= 20);
        assertTrue(ParryRules.DEFAULT_COOLDOWN_TICKS >= 0 && ParryRules.DEFAULT_COOLDOWN_TICKS <= 400);
        assertTrue(ParryRules.DEFAULT_STAGGER_TICKS >= 0 && ParryRules.DEFAULT_STAGGER_TICKS <= 100);
        assertTrue(ParryRules.DEFAULT_BALANCE_PULL >= 0 && ParryRules.DEFAULT_BALANCE_PULL <= 100);
    }

    @Test
    @DisplayName("The default window clears vanilla's 5-tick shield-raise gate with a real window")
    void defaultWindowClearsTheShieldRaiseGate() {
        // Vanilla's LivingEntity.isBlocking gates a shield behind 5 ticks of use before it can
        // block at all (decompiled 1.20.1: elapsed = useDuration - useItemRemaining >= 5), and
        // the handler records the raise at the use-start tick - so ticks 0-4 of the window can
        // never produce a blocked hit. The blockable window is [5, DEFAULT_WINDOW_TICKS]. The
        // shipped default of 6 left 2 blockable ticks (~100 ms), which the first live pass
        // (2026-09-13) read as "needs frame-perfect timing"; this pin keeps any future retune
        // from quietly shipping a default that tight again - at least 5 blockable ticks.
        assertTrue(ParryRules.DEFAULT_WINDOW_TICKS - ParryRules.SHIELD_RAISE_DELAY_TICKS >= 5,
                "the default window must leave at least 5 blockable ticks (~250 ms) past "
                        + "vanilla's shield-raise gate, or the parry is frame-perfect");
    }

    // ===== THE GAUGE PULL (A2) =====

    @Test
    @DisplayName("A parry pulls the gauge toward center by the configured amount")
    void pullMovesTowardCenter() {
        assertEquals(7, ParryRules.pullTowardCenter(10, 3));
        assertEquals(-7, ParryRules.pullTowardCenter(-10, 3));
        assertEquals(97, ParryRules.pullTowardCenter(100, 3));
        assertEquals(-97, ParryRules.pullTowardCenter(-100, 3));
    }

    @Test
    @DisplayName("The pull stops at center and never overshoots to the other pole")
    void pullStopsAtCenter() {
        // balance 2 with pull 3 is the overshoot case: naive arithmetic lands at -1, flinging the
        // wielder across center. The parry steadies; it does not throw.
        assertEquals(0, ParryRules.pullTowardCenter(2, 3));
        assertEquals(0, ParryRules.pullTowardCenter(-2, 3));
        assertEquals(0, ParryRules.pullTowardCenter(3, 3));
        assertEquals(0, ParryRules.pullTowardCenter(-3, 3));
    }

    @Test
    @DisplayName("An already-centered gauge and a disabled pull both leave the gauge alone")
    void pullIsANoOpWhenCenteredOrDisabled() {
        assertEquals(0, ParryRules.pullTowardCenter(0, 3));
        assertEquals(10, ParryRules.pullTowardCenter(10, 0));
    }

    @Test
    @DisplayName("For every gauge reading and pull, the result shrinks without ever crossing center")
    void pullNeverFlipsSignAnywhere() {
        for (int balance = -100; balance <= 100; balance++) {
            for (int pull = 0; pull <= 5; pull++) {
                int result = ParryRules.pullTowardCenter(balance, pull);
                if (balance > 0) assertTrue(result >= 0,
                        "balance " + balance + " flipped negative with pull " + pull);
                if (balance < 0) assertTrue(result <= 0,
                        "balance " + balance + " flipped positive with pull " + pull);
                assertTrue(Math.abs(result) <= Math.abs(balance),
                        "balance " + balance + " moved away from center with pull " + pull);
                if (balance != 0 && pull > 0) assertTrue(Math.abs(result) < Math.abs(balance),
                        "balance " + balance + " did not move toward center with pull " + pull);
            }
        }
    }

    @Test
    @DisplayName("The handler wires the parry into the gauge pull")
    void handlerCallsTheGaugePull() throws IOException {
        String handler = code(HANDLER);
        assertTrue(handler.contains("BalanceManager.onPerfectParry(player)"),
                "a confirmed parry must reach the gauge system");
    }

    @Test
    @DisplayName("The pull arithmetic is decided in exactly one place, through ParryRules")
    void pullDecidedInExactlyOneClass() throws IOException {
        List<String> pullers = filesInCodeContaining("ParryRules.pullTowardCenter(", MAIN);
        assertEquals(List.of(path(BALANCE_MANAGER)), pullers,
                "no second gauge-pull arithmetic may exist anywhere in main");
    }

    @Test
    @DisplayName("The gauge side keeps the combat clock alive and gates on the relic")
    void gaugeSideRefreshesCombatClockAndGatesOnRelic() throws IOException {
        String manager = code(BALANCE_MANAGER);
        assertTrue(manager.contains("setLastCombatTime"),
                "a fully negated hit never reaches the hurt pipeline, so the parry must stamp the combat clock itself");
        assertTrue(manager.contains("hasRelicEquipped()"),
                "a parry does not steady a gauge the player does not have");
    }

    // ===== THE CONTRACTS =====

    @Test
    @DisplayName("triggerPerfectParry has exactly one gameplay caller: the handler")
    void triggerHasExactlyOneGameplayCaller() throws IOException {
        List<String> callers = filesInCodeContaining("triggerPerfectParry", MAIN);
        callers.removeIf(p -> p.equals(API));   // the definition itself
        assertEquals(List.of(path(HANDLER)), callers,
                "the parry trigger must have exactly one gameplay caller");
    }

    @Test
    @DisplayName("The window is decided in exactly one class, through ParryRules")
    void windowDecidedInExactlyOneClass() throws IOException {
        List<String> deciders = filesInCodeContaining("ParryRules.isParry(", MAIN);
        assertEquals(List.of(path(HANDLER)), deciders,
                "no second window detection may exist anywhere in main");
    }

    @Test
    @DisplayName("The handler subscribes the raise and the block, server-side only")
    void handlerSubscribesBothEvents() throws IOException {
        String handler = code(HANDLER);
        assertTrue(handler.contains("LivingEntityUseItemEvent.Start"),
                "the shield raise must be recorded");
        assertTrue(handler.contains("ShieldBlockEvent"),
                "the parry must be detected on the block");
        assertTrue(handler.contains("instanceof ServerPlayer"),
                "both decisions must be server-authoritative");
        assertTrue(handler.contains("UseAnim.BLOCK"),
                "any blocking item must get the verb, not just vanilla shields");
    }

    @Test
    @DisplayName("Logout removes both per-player tick maps")
    void logoutCleansBothMaps() throws IOException {
        String handler = code(HANDLER);
        assertTrue(handler.contains("PlayerLoggedOutEvent"),
                "the handler must subscribe logout");
        assertTrue(handler.contains("SHIELD_RAISE_TICK.remove(pid)"));
        assertTrue(handler.contains("LAST_PARRY_TICK.remove(pid)"));
    }

    @Test
    @DisplayName("No parry code exists under the frozen trident/ and wardendragon/ packages")
    void noParryCodeInFrozenPackages() throws IOException {
        for (String frozen : List.of(MAIN + "/com/ember/duality/trident",
                MAIN + "/com/ember/duality/wardendragon")) {
            for (String file : javaFilesUnder(frozen)) {
                String source = code(file);
                assertFalse(source.contains("PerfectParry"),
                        file + " must not touch the parry system");
                assertFalse(source.contains("parryWindowTicks"),
                        file + " must not read the parry config");
            }
        }
    }

    // ===== HELPERS =====

    /**
     * A file's source with comments removed, for assertions about what the code does rather than
     * what it says — the handler's javadoc names the very tokens these tests look for.
     */
    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }

    /** Every .java under {@code dir} (recursively), as forward-slash relative paths. */
    private static List<String> javaFilesUnder(String dir) throws IOException {
        try (Stream<Path> walk = Files.walk(Path.of(dir))) {
            List<String> out = new ArrayList<>();
            walk.filter(p -> p.toString().endsWith(".java"))
                    .forEach(p -> out.add(p.toString().replace('\\', '/')));
            return out;
        }
    }

    /** Files under {@code dir} whose comment-stripped source contains {@code token}. */
    private static List<String> filesInCodeContaining(String token, String dir) throws IOException {
        List<String> hits = new ArrayList<>();
        for (String file : javaFilesUnder(dir)) {
            if (code(file).contains(token)) hits.add(file);
        }
        return hits;
    }

    private static String path(String relative) {
        return relative.replace('\\', '/');
    }
}
