package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Thunderheart's bar: fill it, hold it armed, then spend it on the next hit that lands.
 *
 * <p>The arm-then-spend rule is the weapon's whole identity and the easiest thing in the mod to break by
 * accident: swapping the order of the two branches in {@code hurtEnemy} would let one swing both fill the heart
 * and spend it, which collapses the armed state to nothing and makes the tooltip's Energized line a thing no
 * player could ever be looking at. It would also still pass a test that only checked the damage number. So the
 * order is what this suite pins, one transition at a time, alongside the number.
 *
 * <p>Driven through {@link LegendaryRules.Thunderheart}, which is where the item's branch conditions now live:
 * {@code hurtEnemy} asks {@link LegendaryRules.Thunderheart#armed} whether to spend,
 * {@link LegendaryRules.Thunderheart#energizeAfterSpend} what to leave behind,
 * {@link LegendaryRules.Thunderheart#energizeAfterHit} what a charge hit leaves,
 * {@link LegendaryRules.Thunderheart#armedTell} whether to announce, and
 * {@link LegendaryRules.Thunderheart#appliesLight} whether the target can still take the affliction. Nothing
 * about the combat behaviour changed to make it testable -- the arithmetic moved to where a test can reach it
 * and the item delegates.
 */
@DisplayName("Thunderheart - energize and spend")
class ThunderheartEnergizeSpendTest {

    private static final String THUNDERHEART_SOURCE = "com/ember/duality/item/ThunderheartItem.java";

    private static final int FULL = LegendaryRules.Thunderheart.ENERGIZE_FULL;
    private static final int MIN_GAIN = LegendaryRules.Thunderheart.ENERGIZE_PER_HIT_MIN;
    private static final int MAX_GAIN = LegendaryRules.Thunderheart.ENERGIZE_PER_HIT_MAX;

    // ----------------------------------------------------------------------------------------------------
    // Reaching full arms; it does not spend
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("reaching 100 arms the weapon and does not spend on the same hit")
    void reachingFullArmsWithoutSpending() {
        // The hit that fills the bar took the charge branch, because the spend branch is checked against the
        // bar as it was *before* the gain. That is the arm-then-spend rule in one assertion.
        int before = FULL - MIN_GAIN;
        assertFalse(LegendaryRules.Thunderheart.armed(before),
                "The bar was already armed before the hit that fills it, so this is not the filling hit");

        int after = LegendaryRules.Thunderheart.energizeAfterHit(before, MIN_GAIN);
        assertEquals(FULL, after, "The hit did not fill the bar");
        assertTrue(LegendaryRules.Thunderheart.armed(after), "A full bar is not armed");

        // And the state survives the hit that created it rather than being consumed by it.
        assertEquals(FULL, after,
                "Reaching full left something other than a full bar, so the armed state has no duration");
    }

    @Test
    @DisplayName("the energized state stays true across further charge hits without re-announcing")
    void armedStatePersistsAndAnnouncesOnce() {
        int arming = LegendaryRules.Thunderheart.energizeAfterHit(FULL - MIN_GAIN, MIN_GAIN);
        assertTrue(LegendaryRules.Thunderheart.armedTell(FULL - MIN_GAIN, arming),
                "The hit that armed the weapon did not fire the tell");

        // A wielder who keeps swinging while armed stays armed, and is not told again.
        int stillArmed = LegendaryRules.Thunderheart.energizeAfterHit(arming, MAX_GAIN);
        assertTrue(LegendaryRules.Thunderheart.armed(stillArmed),
                "A charge hit while armed disarmed the weapon");
        assertEquals(FULL, stillArmed,
                "The bar climbed past full, so overflow is being banked and the next ramp would be shorter");
        assertFalse(LegendaryRules.Thunderheart.armedTell(arming, stillArmed),
                "The tell fired again on a swing while already armed, which is noise rather than information");
    }

    @Test
    @DisplayName("a partial bar is not armed at any value below 100")
    void partialBarIsNotArmed() {
        for (int bar = 0; bar < FULL; bar++) {
            assertFalse(LegendaryRules.Thunderheart.armed(bar),
                    "A bar of " + bar + " reported itself armed");
        }
        assertTrue(LegendaryRules.Thunderheart.armed(FULL), "A bar of exactly 100 is armed");
    }

    @Test
    @DisplayName("the ramp takes between four and ten hits, whatever the rolls")
    void rampLengthIsBoundedByTheGainRange() {
        assertEquals(4, LegendaryRules.Thunderheart.fastestHitsToFull());
        assertEquals(10, LegendaryRules.Thunderheart.slowestHitsToFull());

        // Walked rather than divided, at both ends of the roll, so the clamp cannot hide a rounding error.
        assertEquals(LegendaryRules.Thunderheart.fastestHitsToFull(), hitsToFill(MAX_GAIN));
        assertEquals(LegendaryRules.Thunderheart.slowestHitsToFull(), hitsToFill(MIN_GAIN));
    }

    // ----------------------------------------------------------------------------------------------------
    // Spending
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the next valid hit spends the bar, and spending leaves zero")
    void spendingResetsTheBarToZero() {
        assertTrue(LegendaryRules.Thunderheart.armed(FULL), "A full bar has to be spendable");

        int after = LegendaryRules.Thunderheart.energizeAfterSpend();
        assertEquals(0, after,
                "A spend left charge behind. The overflow from the arming hit is spent with the rest, so the "
                        + "ramp is the same length every time regardless of how the last hit rolled");
        assertFalse(LegendaryRules.Thunderheart.armed(after),
                "The weapon is still armed after spending, so one bar pays twice");
    }

    @Test
    @DisplayName("the energized strike is exactly 22")
    void energizedStrikeIsTwentyTwo() {
        assertEquals(22f, LegendaryRules.Thunderheart.ENERGIZED_DAMAGE, 1.0e-6f,
                "The Energized strike's damage moved. It is the single-target payoff Stormchain's full chain "
                        + "is priced under");
    }

    @Test
    @DisplayName("the strike keeps its existing damage type and pierces the swing's own invulnerability")
    void strikeKeepsItsDamagePath() throws Exception {
        String source = javaSource(THUNDERHEART_SOURCE);

        assertTrue(source.contains("DualityDamageTypes.through(target,")
                        && source.contains("indirectMagic(target, player), ENERGIZED_DAMAGE)"),
                "The Energized strike changed damage path. It is indirect magic pushed through the target's "
                        + "invulnerability window -- the swing that armed it already set that window, so a "
                        + "normal instance of this size would be discarded for being no bigger");
    }

    @Test
    @DisplayName("Light is applied on a spend that leaves the target alive")
    void lightIsAppliedToASurvivingTarget() {
        assertTrue(LegendaryRules.Thunderheart.appliesLight(true),
                "A surviving target is not being afflicted, which is half the Energized strike");
        assertEquals(100, LegendaryRules.Thunderheart.LIGHT_DURATION,
                "The Light window moved. Five seconds is what makes it overlap what the player does next");
        assertEquals(1, LegendaryRules.Thunderheart.LIGHT_INTENSITY);
    }

    @Test
    @DisplayName("a killing blow does not try to afflict the corpse")
    void lightIsNotAppliedToADeadTarget() {
        assertFalse(LegendaryRules.Thunderheart.appliesLight(false),
                "The spend is applying Light to a dead target. The strike can be the killing blow, and an "
                        + "element on a corpse is state no other part of the mod produces");
    }

    @Test
    @DisplayName("the spend checks the target is alive after the strike, not before it")
    void livenessIsCheckedAfterTheStrike() throws Exception {
        String source = javaSource(THUNDERHEART_SOURCE);

        int strike = source.indexOf("ENERGIZED_DAMAGE);");
        int light = source.indexOf("appliesLight(target.isAlive())");
        assertTrue(strike > 0, "The Energized strike is gone from hurtEnemy");
        assertTrue(light > 0, "The spend no longer gates its Light on the target still being alive");
        assertTrue(light > strike,
                "The liveness check moved above the strike. Read before the strike it is always true, which "
                        + "is exactly the corpse case it exists to reject");
    }

    // ----------------------------------------------------------------------------------------------------
    // What the spend must not acquire
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("no cooldown gates the spend")
    void spendHasNoCooldown() throws Exception {
        String source = javaSource(THUNDERHEART_SOURCE);

        assertFalse(source.contains("WeaponStacks.ready("),
                "A cooldown appeared on Thunderheart. The bar *is* the pacing -- a lockout on top of a ten-hit "
                        + "ramp would gate the same payoff twice");
        assertFalse(source.contains("WeaponStacks.stamp("),
                "Thunderheart started stamping a cooldown");
        assertFalse(source.contains("COOLDOWN"),
                "A cooldown constant appeared on Thunderheart");
    }

    @Test
    @DisplayName("the spend branch is still checked before the gain, which is the arm-then-spend rule")
    void spendBranchPrecedesTheGain() throws Exception {
        String source = javaSource(THUNDERHEART_SOURCE);

        int hurt = source.indexOf("public boolean hurtEnemy(");
        assertTrue(hurt > 0, "hurtEnemy is gone");

        int spend = source.indexOf("if (isEnergized(stack)) {", hurt);
        int gain = source.indexOf("int after = LegendaryRules.Thunderheart.energizeAfterHit(before, ENERGIZE_PER_HIT);", hurt);
        assertTrue(spend > 0, "The spend branch is gone from hurtEnemy");
        assertTrue(gain > 0, "The deterministic charge gain is gone from hurtEnemy");
        assertTrue(source.contains("public static final int ENERGIZE_PER_HIT = 25;"),
                "v3.0.0 Thunderheart must use deterministic 4-hit ENERGIZE_PER_HIT = 25");
        assertTrue(spend < gain,
                "The gain now runs before the spend check, so one swing can fill the heart and spend it in "
                        + "the same hit and the armed state has no duration a player could see");
    }

    /** How many hits of a fixed gain fill the bar, walked through the real clamp. */
    private static int hitsToFill(int gain) {
        int bar = 0;
        int hits = 0;
        while (!LegendaryRules.Thunderheart.armed(bar)) {
            bar = LegendaryRules.Thunderheart.energizeAfterHit(bar, gain);
            hits++;
            assertTrue(hits <= FULL, "The bar never filled at a gain of " + gain + " a hit");
        }
        return hits;
    }

    private static String javaSource(String relativePath) throws Exception {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
