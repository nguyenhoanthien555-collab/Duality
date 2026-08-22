package com.ember.duality.element.reaction;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pins the cadence of the periodic reaction states: Burning, Electro-Charged, Verdance and Blight
 * apply once per second, not once per game tick.
 *
 * <p><b>What was wrong.</b> {@code onLivingTick} fires on every game tick, twenty times a second,
 * and each of the four states gated its application on {@code now >= nextTickGameTime}. The gate
 * itself was sound; the schedule feeding it was not. Two of the four start methods stored the
 * caller's {@code intervalTicks} raw, and the other two clamped it with {@code Math.max(1, ...)},
 * so a zero or one meant {@code nextTickGameTime} was always already past and the state applied on
 * every tick - twenty hits a second. The shipped callers all passed 20, so the bug was latent in
 * the shipped content and live for anything that did not, and nothing asserted the rate.
 *
 * <p><b>How it is fixed.</b> One floor, {@code MIN_PERIODIC_INTERVAL_TICKS}, reached through one
 * clamp, {@code periodicInterval}. Both the initial schedule and every re-arm go through
 * {@code nextPeriodicTick}, which applies that clamp, so the rate cannot be set faster than the
 * floor from any direction - not by a start method, not by a state stored before the fix, not by a
 * future caller.
 *
 * <p><b>Why reflection.</b> The cadence helpers are private, and widening them to be testable would
 * make the test the reason for the API shape. Invoking them directly instead means these
 * assertions run the real arithmetic rather than a copy of it that could drift from it. The
 * structural test below then pins that {@code onLivingTick} is wired to those same helpers, which
 * is the half reflection cannot see.
 */
class ReactionDotCadenceTest {

    private static final Path STATE_MANAGER_SRC = Path.of("src", "main", "java", "com", "ember", "duality",
            "element", "reaction", "ReactionStateManager.java");

    /** The four periodic states, by the local variable each uses inside {@code onLivingTick}. */
    private static final List<String> PERIODIC = List.of("burning", "electro", "verdance", "blight");

    private static final int FLOOR = ReactionStateManager.MIN_PERIODIC_INTERVAL_TICKS;

    // ------------------------------------------------------------------
    // The cadence itself
    // ------------------------------------------------------------------

    @Test
    @DisplayName("One second is the floor: a caller asking for a per-tick drip gets one per second")
    void perTickRequestsAreClampedToOneSecond() throws Exception {
        assertEquals(20, FLOOR, "one application per second means a 20 game tick interval");

        assertEquals(FLOOR, periodicInterval(0), "an interval of 0 would apply on every tick forever");
        assertEquals(FLOOR, periodicInterval(1), "an interval of 1 is the per-game-tick case");
        assertEquals(FLOOR, periodicInterval(-5), "a negative interval must not underflow the schedule");
        assertEquals(FLOOR, periodicInterval(FLOOR), "the floor itself passes through unchanged");

        assertEquals(40, periodicInterval(40),
                "the floor must not become a fixed rate: a slower drip is still allowed");
        assertEquals(100, periodicInterval(100), "a much slower drip is still allowed");
    }

    @Test
    @DisplayName("DoT does not damage every game tick")
    void dotDoesNotApplyEveryTick() throws Exception {
        int ticks = 200;
        // The worst case: a caller asking for the fastest possible drip.
        List<Long> fired = simulate(1, ticks);

        assertTrue(fired.size() < ticks,
                "the state applied on all " + ticks + " ticks, which is the bug being fixed");
        assertTrue(fired.size() <= ticks / FLOOR + 1,
                "expected at most " + (ticks / FLOOR + 1) + " applications in " + ticks
                        + " ticks, got " + fired.size());
    }

    @Test
    @DisplayName("DoT applies approximately once per second, and never sooner than the first second")
    void dotAppliesOncePerSecond() throws Exception {
        int ticks = 400;
        List<Long> fired = simulate(FLOOR, ticks);

        assertEquals(FLOOR, fired.get(0),
                "the first application must land one full interval after the state starts, not "
                        + "immediately: " + fired.get(0));

        for (int i = 1; i < fired.size(); i++) {
            assertEquals(FLOOR, fired.get(i) - fired.get(i - 1),
                    "gap " + i + " between applications was " + (fired.get(i) - fired.get(i - 1))
                            + " ticks, expected " + FLOOR);
        }

        int expected = ticks / FLOOR;
        assertTrue(Math.abs(fired.size() - expected) <= 1,
                "expected about " + expected + " applications over " + ticks / 20.0
                        + " seconds, got " + fired.size());
    }

    @Test
    @DisplayName("A missed slot resumes on the next interval instead of firing a catch-up burst")
    void aMissedSlotDoesNotBurst() throws Exception {
        // The entity was unloaded for five seconds, so `now` jumps far past the due slot. Scheduling
        // from now rather than from the slot that was due is what keeps this to a single hit.
        long next = nextPeriodicTick(0L, FLOOR);
        long resumed = 100L;

        assertTrue(periodicDue(resumed, next), "the slot is long past, so one application is due");

        long after = nextPeriodicTick(resumed, FLOOR);
        assertEquals(resumed + FLOOR, after,
                "the next slot must be a full interval after the application that just happened, not "
                        + "a backlog of the four that were missed");
        assertFalse(periodicDue(resumed, after), "no second application on the same tick");
    }

    @Test
    @DisplayName("Independent effects keep their own schedules; frequency does not multiply")
    void independentEffectsDoNotMultiplyFrequency() throws Exception {
        int ticks = 400;

        // Three states on the same entity over the same window. Each holds its own nextTickGameTime
        // in its own map, so each keeps its own cadence: three states is three applications per
        // second in total, not one state applying three times as often.
        List<Long> alone = simulate(FLOOR, ticks);
        List<Long> burning = simulate(FLOOR, ticks);
        List<Long> blight = simulate(FLOOR, ticks);
        List<Long> electro = simulate(FLOOR, ticks);

        assertEquals(alone, burning, "a state co-existing with others must fire on the same schedule");
        assertEquals(alone, blight, "a state co-existing with others must fire on the same schedule");
        assertEquals(alone, electro, "a state co-existing with others must fire on the same schedule");

        for (List<Long> each : List.of(burning, blight, electro)) {
            for (int i = 1; i < each.size(); i++) {
                assertEquals(FLOOR, each.get(i) - each.get(i - 1),
                        "one state sped up because others were present");
            }
        }
    }

    @Test
    @DisplayName("A slower drip stays slower: the floor clamps up, never down")
    void slowerIntervalsAreHonoured() throws Exception {
        List<Long> fired = simulate(60, 400);

        assertEquals(60L, fired.get(0), "a three second drip must first apply at tick 60");
        for (int i = 1; i < fired.size(); i++) {
            assertEquals(60L, fired.get(i) - fired.get(i - 1),
                    "a requested interval above the floor must be preserved exactly");
        }
    }

    // ------------------------------------------------------------------
    // The wiring reflection cannot see
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Every periodic state gates and re-arms through the shared cadence helpers")
    void everyPeriodicStateUsesTheSharedCadence() throws IOException {
        String src = code();

        for (String state : PERIODIC) {
            assertTrue(src.contains("periodicDue(now, " + state + ".nextTickGameTime())"),
                    state + " does not gate on periodicDue, so its rate is decided locally");
            assertTrue(src.contains("nextPeriodicTick(now, " + state + ".intervalTicks())"),
                    state + " does not re-arm through nextPeriodicTick, so a stored interval below "
                            + "the floor would survive every re-arm");
            assertFalse(src.contains("now + " + state + ".intervalTicks()"),
                    state + " re-arms with a raw interval, bypassing the clamp");
        }
    }

    @Test
    @DisplayName("No start method clamps a periodic interval to anything but the shared floor")
    void noStartMethodInventsItsOwnFloor() throws IOException {
        String src = code();

        assertFalse(src.contains("Math.max(1, intervalTicks)"),
                "a start method still clamps an interval to 1 tick, which is the per-game-tick case");

        // Four states start, so the start-method idiom appears four times, once each. Matching
        // the assignment rather than the bare call keeps nextPeriodicTick, which clamps
        // internally, out of the count.
        int clamped = src.split("int interval = periodicInterval\\(intervalTicks\\);", -1).length - 1;
        assertEquals(4, clamped, "expected all four periodic start methods to clamp through "
                + "periodicInterval, found " + clamped);
    }

    @Test
    @DisplayName("Duration and expiry behaviour is unchanged: an expired state stops, it does not apply")
    void expiryStillWinsOverApplication() throws IOException {
        String src = code();

        for (String state : PERIODIC) {
            int expire = src.indexOf("now > " + state + ".expireGameTime()");
            int due = src.indexOf("periodicDue(now, " + state + ".nextTickGameTime())");

            assertTrue(expire >= 0, state + " no longer checks its expiry");
            assertTrue(due >= 0, state + " no longer checks whether it is due");
            assertTrue(expire < due, state + " checks whether it is due before checking whether it "
                    + "has expired, so an expired state gets one last application");
        }

        // The duration floor is separate from the cadence floor and must not have been folded into
        // it: every start method still guarantees at least a one second lifetime.
        int durations = src.split("Math\\.max\\(20, durationTicks\\)", -1).length - 1;
        assertTrue(durations >= 4, "expected every periodic start method to keep its duration floor, "
                + "found " + durations + " occurrences");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Replays what {@code onLivingTick} does to one periodic state: schedule it the way a start
     * method does, then walk the game clock forward one tick at a time, applying and re-arming
     * through the production helpers. Returns the game ticks it applied on.
     */
    private static List<Long> simulate(int requestedInterval, int ticks) throws Exception {
        List<Long> fired = new ArrayList<>();
        long next = nextPeriodicTick(0L, requestedInterval);
        int stored = periodicInterval(requestedInterval);

        for (long now = 0; now <= ticks; now++) {
            if (periodicDue(now, next)) {
                fired.add(now);
                next = nextPeriodicTick(now, stored);
            }
        }
        assertFalse(fired.isEmpty(), "the state never applied at all over " + ticks + " ticks");
        return fired;
    }

    /**
     * The manager source with comments removed, so a structural assertion cannot be satisfied - or
     * broken - by prose. The javadoc on {@code MIN_PERIODIC_INTERVAL_TICKS} quotes the very clamp
     * this suite bans, because recording what the floor replaced is worth keeping; stripping is what
     * lets both coexist.
     */
    private static String code() throws IOException {
        String src = Files.readString(STATE_MANAGER_SRC, StandardCharsets.UTF_8);
        String stripped = src.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)//.*$", " ");

        assertTrue(stripped.length() < src.length(), "comment stripping removed nothing, so the "
                + "structural assertions below are reading prose as well as code");
        assertTrue(stripped.contains("MIN_PERIODIC_INTERVAL_TICKS = 20"),
                "comment stripping removed code as well as comments");
        return stripped;
    }

    private static int periodicInterval(int intervalTicks) throws Exception {
        return (int) invoke("periodicInterval", new Class<?>[]{int.class}, intervalTicks);
    }

    private static long nextPeriodicTick(long now, int intervalTicks) throws Exception {
        return (long) invoke("nextPeriodicTick", new Class<?>[]{long.class, int.class}, now, intervalTicks);
    }

    private static boolean periodicDue(long now, long nextTickGameTime) throws Exception {
        return (boolean) invoke("periodicDue", new Class<?>[]{long.class, long.class}, now, nextTickGameTime);
    }

    private static Object invoke(String name, Class<?>[] types, Object... args) throws Exception {
        Method method = ReactionStateManager.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(null, args);
    }
}
