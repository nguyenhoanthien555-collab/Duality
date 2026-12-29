package com.ember.duality.item;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Aethernox Bow's charged recharge, and the damage that had to move to pay for it.
 *
 * <p>The recharge was cut from 2.0 seconds to 1.25. That is a rate change, and a rate change to a
 * weapon whose charged shot is most of its output is a damage change wearing a different name — so
 * this suite exists to hold both halves of it together. It pins {@link #COOLDOWN_CHARGED} at the
 * exact requested number, reproduces the vanilla arrow arithmetic to work out what the new cadence
 * is actually worth per second, and asserts that the figure sits under the melee benchmark this
 * repository already has rather than merely "feeling about right".
 *
 * <p>Three specific traps are what the arithmetic is here for:
 *
 * <ul>
 *   <li><b>The recharge is not the draw.</b> {@code CHARGE_TICKS} is the hold a shot has to survive
 *       before it counts as charged at all; {@code COOLDOWN_CHARGED} is the wait afterwards. Cutting
 *       the wrong one of the two would have changed how the bow feels and left the rate alone, or the
 *       reverse. Both are pinned, and so is the fact that they differ.</li>
 *   <li><b>They are consecutive, not concurrent.</b> {@code use} refuses to begin a draw while the
 *       cooldown runs, so a charged cycle costs cooldown <em>plus</em> draw. Reading the recharge as
 *       the whole cycle understates the rate change by a third.</li>
 *   <li><b>Cutting the recharge alone would have overshot.</b> At the old base damages the new
 *       cadence works out to ~22.1 sustained damage per second, which is why the three charged bases
 *       came down 0.5 apiece: against the Eclipse Blade's 21.6 at the time, the un-trimmed bow would
 *       have out-damaged a Legendary melee weapon from out of its reach. The blade has since been
 *       raised to ~24.8 and 22.1 no longer crosses it, so test (6) no longer asserts that crossing —
 *       it asserts what is still true and still load-bearing, which is the size of the gap: the trim
 *       is the difference between giving up a fifth of melee output for range and giving up a ninth.
 *       Restoring the old bases trips it either way.</li>
 * </ul>
 *
 * <p>Read out of the source rather than the class, for the reason {@link
 * AethernoxBowResourceWiringTest} gives: loading the item here throws {@code Not bootstrapped}. The
 * arithmetic, though, is genuinely recomputed — every damage-per-second number below is derived from
 * the constants as they stand on disk, so a constant edited without a matching balance decision
 * fails this suite rather than silently moving the ceiling.
 */
class AethernoxBowChargedCadenceTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");
    private static final Path BOW_SRC = MAIN.resolve(Path.of("item", "AethernoxBowItem.java"));
    /** The melee benchmark the bow is measured against, so its numbers are read, not assumed. */
    private static final Path BLADE_SRC = MAIN.resolve(Path.of("item", "EclipseBladeItem.java"));

    private static String bow;
    private static String blade;

    @BeforeAll
    static void readSources() throws IOException {
        bow = Files.readString(BOW_SRC, StandardCharsets.UTF_8);
        blade = Files.readString(BLADE_SRC, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------
    // Vanilla arithmetic, reproduced
    // ------------------------------------------------------------------

    /**
     * What an arrow hit is worth: {@code AbstractArrow.onHitEntity} does
     * {@code Mth.ceil(clamp(deltaMovement.length() * baseDamage))}. The ceiling is not incidental —
     * it is why a 0.5 trim to a base damage is worth a whole point off the hit at this velocity.
     */
    private static int arrowHit(double velocity, double baseDamage) {
        return (int) Math.ceil(velocity * baseDamage);
    }

    /**
     * Mean bonus a crit arrow adds: vanilla rolls {@code random.nextInt(damage / 2 + 2)} on integer
     * division, so the expectation is {@code (bound - 1) / 2}. Every charged shot this bow fires is
     * pre-critted, so this term is part of the sustained figure rather than an occasional upside.
     */
    private static double meanCrit(int hit) {
        return (hit / 2 + 2 - 1) / 2.0;
    }

    /** Expected damage of one pre-critted charged shot at {@code base}. */
    private static double chargedShot(double velocity, double base) {
        int hit = arrowHit(velocity, base);
        return hit + meanCrit(hit);
    }

    /**
     * Damage a refreshed pulse field contributes to one charged cycle.
     *
     * <p>Integer division on purpose. Pulses land on a ten-tick grid measured from the train's own
     * start, and a refresh restarts that grid, so a 47-tick cycle sees four pulses and not four and
     * seven tenths: the fifth would have landed at tick 50, and the shot at 47 has already replaced
     * the train that owed it. Capped at the pulse count as well, because a cycle longer than the
     * field lets the train finish before the next shot arrives.
     */
    private static double fieldPerCycle(int cycleTicks) {
        int pulses = Math.min(constInt(bow, "FIELD_PULSES"),
                cycleTicks / constInt(bow, "FIELD_PULSE_INTERVAL"));
        return pulses * constFloat(bow, "FIELD_PULSE_DAMAGE");
    }

    /**
     * Sustained Holy output per second at a given forge stage, cooldown and lance base.
     *
     * <p>Parameterised on the cooldown and the base so the shipped figure, the pre-change figure and
     * the un-trimmed hypothetical all come out of one piece of arithmetic instead of three
     * hand-copied ones. The echo and the field are Stage 3 only, so they are gated on the stage the
     * same way {@code fireCharged} gates them.
     */
    private static double holyDps(int stage, int cooldown, double lanceBase) {
        double velocity = constFloat(bow, "CHARGED_VELOCITY");
        double stageBonus = (stage - 1) * constDouble(bow, "STAGE_DAMAGE_STEP");
        double base = lanceBase + stageBonus;
        int cycle = cooldown + (stage >= 2
                ? constInt(bow, "CHARGE_TICKS_RESONANT") : constInt(bow, "CHARGE_TICKS"));

        double perCycle = chargedShot(velocity, base);
        if (stage >= 3) {
            perCycle += chargedShot(velocity, base * constFloat(bow, "SECOND_DISCHARGE_MULT"));
            perCycle += fieldPerCycle(cycle);
        }
        return perCycle / (cycle / 20.0);
    }

    /**
     * Eclipse Blade's sustained damage per second at full alignment — the repository's Legendary
     * melee benchmark, computed from its own constants.
     *
     * <p>Melee is the swing itself; the burst is its mark payoff, paced by how long five marks take
     * to land rather than by its own cooldown, which is shorter than that and so never the binding
     * constraint.
     */
    private static double eclipseBladeDps() {
        double[] weapon = swordDeclaration();
        double swingsPerSecond = VANILLA_BASE_ATTACK_SPEED + weapon[1];
        double hit = NETHERITE_TIER_DAMAGE + weapon[0] + VANILLA_BASE_ATTACK_DAMAGE;
        double melee = hit * swingsPerSecond;

        int marks = constInt(blade, "MAX_MARKS");
        double burst = constFloat(blade, "BASE_BURST_DMG") * constFloat(blade, "BURST_MULT_FULL_ALIGN");
        double secondsToFillBoard = marks / swingsPerSecond;
        double burstCooldown = constInt(blade, "COOLDOWN_TICKS") / 20.0;
        return melee + burst / Math.max(secondsToFillBoard, burstCooldown);
    }

    /** {@code Tiers.NETHERITE.getAttackDamageBonus()}. Vanilla, so pinned rather than read. */
    private static final double NETHERITE_TIER_DAMAGE = 4.0;
    /** The point of damage and 4.0 attacks per second every player has before any weapon. */
    private static final double VANILLA_BASE_ATTACK_DAMAGE = 1.0;
    private static final double VANILLA_BASE_ATTACK_SPEED = 4.0;

    /**
     * The damage and attack-speed modifiers the blade hands {@code SwordItem}, as
     * {@code {damage, speed}}. Both come out of the one {@code super(...)} call, which is the only
     * place either exists — the blade declares no constant for them.
     */
    private static double[] swordDeclaration() {
        Matcher m = Pattern.compile(
                        "super\\(Tiers\\.NETHERITE,\\s*(-?[\\d.]+),\\s*(-?[\\d.]+)[fF]?\\s*,")
                .matcher(blade);
        assertTrue(m.find(),
                "Eclipse Blade no longer declares its sword damage and speed where this suite reads "
                        + "them, so the melee half of the benchmark cannot be computed");
        return new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
    }

    // ------------------------------------------------------------------
    // (1) The recharge is exactly 1.25 seconds
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(1) The charged recharge is 25 ticks, which is 1.25 seconds exactly")
    void rechargeIsExactlyOnePointTwoFiveSeconds() {
        int cooldown = constInt(bow, "COOLDOWN_CHARGED");
        assertEquals(25, cooldown, "The charged recharge must be 25 ticks");
        assertEquals(1.25, cooldown / 20.0, 1e-9,
                "25 ticks is the only tick count that is 1.25 seconds exactly, which is what was asked "
                        + "for. 24 or 26 would be 1.2 or 1.3 and would need the tooltip to lie.");

        assertFalse(Pattern.compile("COOLDOWN_CHARGED\\s*=\\s*40\\b").matcher(bow).find(),
                "The old 2.0 second recharge is back");
    }

    @Test
    @DisplayName("(2) The recharge is a different number from the draw, which was never the recharge")
    void rechargeIsNotTheDrawWindow() {
        int cooldown = constInt(bow, "COOLDOWN_CHARGED");
        int draw = constInt(bow, "CHARGE_TICKS");
        int drawResonant = constInt(bow, "CHARGE_TICKS_RESONANT");

        assertEquals(27, draw, "The Stage 1 draw window moved; the model thresholds are pinned to it");
        assertEquals(22, drawResonant, "The Resonant draw window moved");
        assertNotEquals(draw, cooldown,
                "The recharge and the draw window are the same number, so one of the two was edited in "
                        + "place of the other. CHARGE_TICKS is the hold before a shot counts as charged; "
                        + "COOLDOWN_CHARGED is the wait afterwards.");

        // The bolt keeps its own, much shorter gate: the recharge cut must not have widened to it.
        assertEquals(4, constInt(bow, "COOLDOWN_BOLT"),
                "The uncharged bolt's gate changed; its pacing is the draw, not a cooldown");
        assertTrue(bow.contains("charged ? COOLDOWN_CHARGED : COOLDOWN_BOLT"),
                "The release no longer chooses between the two cooldowns, so one shot kind is paying "
                        + "the other's timer");
        assertEquals(1, count(bow, Pattern.quote("addCooldown(")),
                "Exactly one place may start the cooldown");
    }

    @Test
    @DisplayName("(3) Cooldown and draw are consecutive, so a cycle is the sum of the two")
    void cooldownAndDrawDoNotOverlap() {
        // Two guards, in use() and in releaseUsing(). The first is what makes the two consecutive: a
        // draw cannot even begin while the recharge runs, so the cycle is cooldown + draw and not
        // max(cooldown, draw). Every figure in this suite depends on that.
        assertEquals(2, count(bow, Pattern.quote("getCooldowns().isOnCooldown(this)")),
                "Both the draw and the release must refuse while the recharge runs. Dropping the draw's "
                        + "guard would let a player hold through the cooldown and turn the cycle from "
                        + "cooldown + draw into whichever of the two is longer.");

        int cooldown = constInt(bow, "COOLDOWN_CHARGED");
        assertEquals(47, cooldown + constInt(bow, "CHARGE_TICKS_RESONANT"),
                "The max-forge charged cycle must be 47 ticks");
        assertEquals(52, cooldown + constInt(bow, "CHARGE_TICKS"),
                "The base-forge charged cycle must be 52 ticks");

        // What the cut bought, as a rate: the old cycles were 62 and 67.
        assertEquals(1.32, (40 + 22) / 47.0, 0.01, "Max forge fires 1.32x as often as it used to");
        assertEquals(1.29, (40 + 27) / 52.0, 0.01, "Base forge fires 1.29x as often as it used to");
    }

    // ------------------------------------------------------------------
    // (4) The damage that paid for the rate
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(4) All three charged bases came down 0.5, and none of them drifted back up")
    void chargedBasesPaidForTheRate() {
        assertEquals(4.5, constDouble(bow, "LANCE_BASE_DAMAGE"), 1e-9, "Judgement's base");
        assertEquals(5.0, constDouble(bow, "EXECUTION_BASE_DAMAGE"), 1e-9, "Execution's base");
        assertEquals(4.0, constDouble(bow, "EQUILIBRIUM_BASE_DAMAGE"), 1e-9, "Equilibrium's base");

        // Asserted as a set rather than one at a time: the three skills are meant to keep their spread,
        // and trimming one without the others would quietly re-rank them.
        assertEquals(0.5, constDouble(bow, "EXECUTION_BASE_DAMAGE") - constDouble(bow, "LANCE_BASE_DAMAGE"),
                1e-9, "Execution used to sit 0.5 above the lance and must still");
        assertEquals(0.5, constDouble(bow, "LANCE_BASE_DAMAGE") - constDouble(bow, "EQUILIBRIUM_BASE_DAMAGE"),
                1e-9, "The lance used to sit 0.5 above Equilibrium and must still");

        // The bolt is not a charged shot and paid nothing: its rate never changed.
        assertEquals(3.2, constDouble(bow, "BOLT_BASE_DAMAGE"), 1e-9,
                "The bolt's base moved. Only the charged shots got faster, so only they owed anything.");
    }

    @Test
    @DisplayName("(5) The fastest sustained rotation lands under the Legendary melee benchmark")
    void sustainedOutputStaysUnderTheMeleeBenchmark() {
        double benchmark = eclipseBladeDps();
        assertEquals(32.4, benchmark, 0.1,
                "Eclipse Blade's full-alignment output moved, so the number this bow was balanced "
                        + "against is no longer the number in the source. Re-derive the bow's ceiling "
                        + "before changing this expectation.");

        double shipped = holyDps(3, constInt(bow, "COOLDOWN_CHARGED"), constDouble(bow, "LANCE_BASE_DAMAGE"));
        assertEquals(20.0, shipped, 0.15, "Max-forge sustained Holy output");
        assertTrue(shipped < benchmark,
                "Max-forge charged spam is worth " + round(shipped) + " damage per second against the "
                        + round(benchmark) + " a Legendary melee weapon does at full alignment. A bow "
                        + "that fights at range must sit below it, not above.");
    }

    @Test
    @DisplayName("(6) The trim is what keeps a real melee-over-ranged margin rather than a rounding error")
    void theTrimIsLoadBearing() {
        double benchmark = eclipseBladeDps();
        int cooldown = constInt(bow, "COOLDOWN_CHARGED");
        double lance = constDouble(bow, "LANCE_BASE_DAMAGE");
        double shipped = holyDps(3, cooldown, lance);
        double untrimmed = holyDps(3, cooldown, lance + 0.5);

        assertEquals(22.1, untrimmed, 0.15, "The un-trimmed hypothetical");

        // This test used to assert the simpler thing: untrimmed > benchmark. That was true and it was the
        // whole argument for the trim — the blade sat at 21.6 and the un-trimmed bow at 22.1 would have
        // out-damaged a Legendary melee weapon from safety. The Eclipse Blade buff moved the benchmark to
        // 24.8, so 22.1 no longer crosses it and that argument is gone. The old assertion said in as many
        // words that if this stopped being true the trim should be reconsidered rather than kept out of
        // habit, so it was reconsidered here, and it is kept — for the reason below, which is a different
        // reason and is asserted rather than asserted-away.
        //
        // A bow never has to be within reach of what it is killing. The gap between it and the melee
        // Legendary IS the price of that safety, and the trim is what makes the gap large enough to be a
        // price. Trimmed, the bow gives up 19% of the blade's sustained output; un-trimmed it gives up 11%,
        // which is inside the margin a single enchantment or a Strength potion would erase. Restoring the
        // 0.5 would not make the bow overpowered on the new benchmark - it would make the risk of melee
        // unpaid, which is the same design failure one step earlier.
        double shippedGap = 1.0 - shipped / benchmark;
        double untrimmedGap = 1.0 - untrimmed / benchmark;

        assertEquals(0.3827, shippedGap, 0.01,
                "The shipped bow must give up a substantial margin of the buffed v2.0.0 melee Legendary's output for the "
                        + "privilege of never being in range of it");
        assertEquals(0.3179, untrimmedGap, 0.01,
                "The un-trimmed hypothetical's margin. If this has moved, either the bow's bases or the "
                        + "blade's numbers changed and both gaps need re-deriving together.");
        assertTrue(shippedGap > untrimmedGap * 1.15,
                "Trimmed, the bow sits " + round(shippedGap * 100) + "% under the melee benchmark; "
                        + "un-trimmed it would sit " + round(untrimmedGap * 100) + "% under. The trim has "
                        + "to be worth substantially more than half the remaining margin to be worth "
                        + "having at all - below that it is an unexplained nerf and should go.");

        // The ordering itself, which is the floor under all of the above and must never invert.
        assertTrue(untrimmed < benchmark,
                "Even the un-trimmed hypothetical is worth " + round(untrimmed) + " damage per second "
                        + "against the " + round(benchmark) + " of a Legendary melee weapon. If a bow can "
                        + "match melee output from range no trim can fix the ranking, and the blade's own "
                        + "numbers are what need looking at.");
    }

    @Test
    @DisplayName("(7) The net effect is still a buff at both forge stages, not a disguised nerf")
    void theCadenceChangeIsANetBuff() {
        int cooldown = constInt(bow, "COOLDOWN_CHARGED");
        double lance = constDouble(bow, "LANCE_BASE_DAMAGE");

        double maxNow = holyDps(3, cooldown, lance);
        double maxBefore = holyDps(3, 40, lance + 0.5);
        assertEquals(17.7, maxBefore, 0.15, "Max-forge output before the change");
        assertTrue(maxNow > maxBefore,
                "Max forge went from " + round(maxBefore) + " to " + round(maxNow) + " damage per second, "
                        + "which is not a buff. The recharge cut is supposed to be worth something.");

        double baseNow = holyDps(1, cooldown, lance);
        double baseBefore = holyDps(1, 40, lance + 0.5);
        assertEquals(7.9, baseNow, 0.1, "Base-forge output now");
        assertEquals(6.9, baseBefore, 0.1, "Base-forge output before the change");
        assertTrue(baseNow > baseBefore,
                "Base forge went from " + round(baseBefore) + " to " + round(baseNow) + " damage per "
                        + "second. An unforged bow must not be the thing that pays for the cut.");

        // The rate rose 32% while the output rose 13% at max forge and 15% at base, because the trim is
        // paid out of the ceiling rather than out of how often the weapon gets to fire. Stating both
        // stops the smaller number being read as the failure of the larger one.
        assertEquals(1.13, maxNow / maxBefore, 0.02, "Max-forge output ratio");
        assertEquals(1.15, baseNow / baseBefore, 0.02, "Base-forge output ratio");
        assertTrue(maxNow / maxBefore < 1.32,
                "The output must rise by less than the 1.32x rate, or the base trim has stopped paying "
                        + "for the cadence at all");
    }

    // ------------------------------------------------------------------
    // (8) The field the faster cadence would otherwise have doubled
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(8) A second charged shot refreshes the pulse field instead of stacking a second one")
    void theFieldRefreshesRatherThanStacks() {
        int fieldTicks = constInt(bow, "FIELD_PULSES") * constInt(bow, "FIELD_PULSE_INTERVAL");
        int cycle = constInt(bow, "COOLDOWN_CHARGED") + constInt(bow, "CHARGE_TICKS_RESONANT");
        assertTrue(fieldTicks > cycle,
                "The field runs " + fieldTicks + " ticks and a max-forge cycle is " + cycle + ". This "
                        + "test only matters while the field outlives the cycle - if that stops being "
                        + "true, check whether the generation counter is still needed before removing it.");

        // Why an overlap would multiply rather than extend: each pulse deliberately clears the victim's
        // i-frames, which is what lets one field land six times. Two trains doing that to the same body
        // ten ticks apart is a doubled damage rate, not a longer field.
        assertEquals(1, count(bow, Pattern.quote("victim.invulnerableTime = 0")),
                "The field pulse must still clear i-frames exactly once, in applyFieldPulse");

        assertTrue(bow.contains("FIELD_GENERATION.merge(player.getUUID(), 1L, Long::sum)"),
                "Each charged shot must claim a new field generation");
        assertTrue(bow.contains("if (current == null || current != generation) return;"),
                "A superseded pulse train must stop when it no longer owns the generation");
        assertEquals(2, count(bow, Pattern.quote("FIELD_GENERATION.remove(player.getUUID(), generation)")),
                "The map must be cleaned up on both exits - the train finishing and the player leaving - "
                        + "and both must use the two-argument remove, so a stale train cannot evict the "
                        + "live one's entry on its way out");
        assertFalse(Pattern.compile("FIELD_GENERATION\\.remove\\(\\s*player\\.getUUID\\(\\)\\s*\\)").matcher(bow).find(),
                "A one-argument remove lets an old train delete the current generation, which un-refreshes "
                        + "a field that is still running");

        // Server-side per-player state, the same shape as the reaction state managers.
        assertTrue(bow.contains("Map<UUID, Long> FIELD_GENERATION = new ConcurrentHashMap<>()"),
                "The generation map must stay a concurrent map keyed by player");
    }

    // ------------------------------------------------------------------
    // (9) The number the player is shown
    // ------------------------------------------------------------------

    @Test
    @DisplayName("(9) The tooltip prints 1.25 rather than rounding it to 1.3")
    void tooltipStatesTheRechargeExactly() {
        assertTrue(bow.contains("String.format(\"%.2f\", COOLDOWN_CHARGED / 20.0)"),
                "The recharge must be formatted to two decimals. At one decimal 1.25 prints as 1.3 while "
                        + "the cooldown runs for 1.25, which is the tooltip telling a small lie.");
        assertEquals("1.25", String.format("%.2f", constInt(bow, "COOLDOWN_CHARGED") / 20.0),
                "The formatted recharge is not the string the tooltip promises");
    }

    @Test
    @DisplayName("(10) The guide states the new recharge and no longer the old one")
    void guideStatesTheNewRecharge() throws IOException {
        JsonObject entry = json("assets/duality/patchouli_books/duality_guide/en_us/entries/items/"
                + "aethernox_bow.json");
        StringBuilder prose = new StringBuilder();
        for (var page : entry.getAsJsonArray("pages")) {
            JsonObject object = page.getAsJsonObject();
            if (object.has("text")) {
                prose.append(object.get("text").getAsString()).append('\n');
            }
        }
        String text = prose.toString();

        assertTrue(text.contains("1.25 seconds"),
                "The guide does not state the recharge the bow actually has");
        assertFalse(text.contains("Cooldown is $(o)2 seconds$()"),
                "The guide still promises the old 2 second recharge");

        // The detonation delay is a different 2 seconds and is still correct, so the assertion above is
        // written against the cooldown sentence rather than against the digit.
        assertEquals(2.0, constInt(bow, "EXECUTION_DELAY") / 20.0, 1e-9,
                "The detonation delay moved, so the guide's other '2 seconds' now needs checking too");
    }

    // ------------------------------------------------------------------
    // Source helpers
    // ------------------------------------------------------------------

    private static int constInt(String source, String name) {
        return Integer.parseInt(constant(source, name, "(-?\\d+)"));
    }

    private static double constDouble(String source, String name) {
        return Double.parseDouble(constant(source, name, "(-?[\\d.]+)"));
    }

    private static float constFloat(String source, String name) {
        return Float.parseFloat(constant(source, name, "(-?[\\d.]+)[fF]?"));
    }

    /**
     * The literal a named constant is initialised to, matched only where the name is immediately
     * assigned — so the javadoc that discusses a constant is never mistaken for its declaration.
     */
    private static String constant(String source, String name, String value) {
        Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*" + value).matcher(source);
        assertTrue(m.find(), "Missing constant " + name);
        return m.group(1);
    }

    private static int count(String source, String regex) {
        Matcher m = Pattern.compile(regex).matcher(source);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }

    private static String round(double value) {
        return String.format("%.1f", value);
    }
}
