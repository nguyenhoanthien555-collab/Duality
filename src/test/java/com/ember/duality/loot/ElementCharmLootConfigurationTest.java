package com.ember.duality.loot;

import com.ember.duality.item.ElementCharmTier;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How a player comes to hold an Element Charm: what a chest can give them, and what only a crafting grid
 * can.
 *
 * <p>The defect this class exists to keep out is arithmetic rather than a missing file. The chest modifier
 * used to loop the seven elements and roll each independently at 1%, which is not a 7% Charm rate: it is a
 * ~6.79% chance that <em>some</em> Charm appears, a ~2.0% chance that two or more appear together, and a
 * vanishing but real chance of all seven out of one chest. Every one of those numbers reads to a player as
 * the whole Charm tier being common. The rework replaced it with a single roll whose position decides both
 * whether a Charm drops and which rung it is, so "at most one Charm per chest" is a property of the shape
 * rather than of a count checked afterwards.
 *
 * <p>{@link ElementCharmTier#chestLootTier} is the distribution, and it is asserted by being executed
 * rather than by being read: the enum carries no Forge types, so a headless JVM can walk the real
 * arithmetic a player experiences. {@code AddElementCharmsModifier} itself cannot be executed here — it
 * extends a Forge {@code LootModifier} and needs a {@code LootContext} and a live item registry — so the
 * one thing only that class can get wrong, emitting more than once per roll, is asserted against its
 * source. The two halves are labelled where they are used.
 */
class ElementCharmLootConfigurationTest {

    private static final String MODIFIER = "data/duality/loot_modifiers/element_charms_structure_chests.json";

    /**
     * A deterministic uniform sweep instead of a random sample. The distribution is a set of thresholds on
     * one value in [0, 1), so sampling the interval evenly measures each outcome's width to within 1/N —
     * exactly, repeatably, and without a seed anyone has to trust.
     */
    private static final int SAMPLES = 1_000_000;

    /** Two grid steps, which is the most a threshold can be misplaced by at this resolution. */
    private static final double TOLERANCE = 2.0 / SAMPLES;

    /** The seven elements whose Charms a chest can hold. Light and Darkness are boss-exclusive. */
    private static final List<String> CHEST_ELEMENTS =
            List.of("fire", "water", "earth", "lightning", "nature", "ice", "wind");

    private static JsonObject json(String classpath) throws IOException {
        try (InputStream stream = ElementCharmLootConfigurationTest.class.getClassLoader()
                .getResourceAsStream(classpath)) {
            assertNotNull(stream, "Missing shipped resource: " + classpath);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    /** The chance the mod actually ships, so every figure below is measured against real data. */
    private static float shippedChance() throws IOException {
        return json(MODIFIER).get("chance").getAsFloat();
    }

    private static String modifierSource() throws IOException {
        Path source = Path.of("src", "main", "java", "com", "ember", "duality",
                "loot", "AddElementCharmsModifier.java");
        assertTrue(Files.isRegularFile(source),
                "Cannot read " + source.toAbsolutePath() + " — tests must run from the project directory");
        return Files.readString(source, StandardCharsets.UTF_8);
    }

    /**
     * The same source with its comments removed, which is the only form the counts below can honestly be
     * made against.
     *
     * <p>A count of {@code nextFloat()} is a claim about how many rolls the method draws, and prose about
     * the code is not code. {@code AddElementCharmsModifier}'s own javadoc names {@code nextFloat()} while
     * explaining why there is exactly one of them, so counting raw file text read two rolls in a class that
     * draws one — the assertion failed on the documentation of the fix rather than on any defect. Every
     * assertion here that describes what {@code doApply} <em>does</em> therefore reads this, and only the
     * numbers that come out of the running distribution are read from the enum.
     */
    private static String modifierCode() throws IOException {
        return modifierSource()
                .replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)//[^\\n]*", " ");
    }

    /**
     * Whether the source names a constant, matched as a whole token rather than as a substring.
     *
     * <p>{@code contains("ElementIds.LIGHT")} is true of {@code ElementIds.LIGHTNING}, so the guard that
     * Light stays out of the chest pool fired on Lightning being in it — a passing design invariant
     * reported as a violated one. Any assertion about an identifier needs the boundary.
     */
    private static boolean namesConstant(String code, String constant) {
        return Pattern.compile(Pattern.quote(constant) + "(?![A-Za-z0-9_])").matcher(code).find();
    }

    private static int occurrences(String haystack, String needle) {
        int count = 0;
        for (int at = haystack.indexOf(needle); at >= 0; at = haystack.indexOf(needle, at + needle.length())) {
            count++;
        }
        return count;
    }

    /** Outcome of the sweep: how many of {@link #SAMPLES} rolls yielded each rung, absent rungs at zero. */
    private static Map<ElementCharmTier, Integer> sweep(float chance) {
        EnumMap<ElementCharmTier, Integer> counts = new EnumMap<>(ElementCharmTier.class);
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            counts.put(tier, 0);
        }
        for (int i = 0; i < SAMPLES; i++) {
            float roll = (float) ((i + 0.5) / SAMPLES);
            ElementCharmTier tier = ElementCharmTier.chestLootTier(roll, chance);
            if (tier != null) {
                counts.merge(tier, 1, Integer::sum);
            }
        }
        return counts;
    }

    private static double probability(Map<ElementCharmTier, Integer> counts, ElementCharmTier tier) {
        return counts.get(tier) / (double) SAMPLES;
    }

    private static double aggregate(Map<ElementCharmTier, Integer> counts) {
        int total = 0;
        for (int count : counts.values()) {
            total += count;
        }
        return total / (double) SAMPLES;
    }

    /**
     * Re-pinned from {@code 0.01} to {@code 0.075}, and the meaning of the field changed with the number.
     *
     * <p>It used to be a per-element rate that the modifier applied seven separate times; it is now the
     * whole budget one roll spends, so the file that reads 0.075 describes a 7.5% chance that a chest holds
     * a Charm — up from the ~6.79% seven 1% rolls actually aggregated to, and with the multi-Charm tail
     * removed. The 0.075 also has to decompose: 2.5 points are the above-Basic slice the requirement fixes,
     * and the remaining 5 are Basic.
     */
    @Test
    @DisplayName("The shipped chance is the whole one-roll budget, and it splits 5% Basic / 2.5% above")
    void keepsCharmInjectionAtTheReducedCentralRate() throws IOException {
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(MODIFIER)) {
            assertNotNull(stream, "Missing shipped resource: " + MODIFIER);
            String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(json.contains("\"chance\": 0.075"),
                    "The shipped modifier no longer declares the 7.5% one-roll budget: " + json);
        }

        assertEquals(0.075f, shippedChance(), 1.0e-7f);
        assertEquals(0.025f, ElementCharmTier.ABOVE_BASIC_CHEST_CHANCE, 1.0e-7f,
                "The above-Basic slice is fixed at 2.5% by the requirement; changing it changes what "
                        + "fraction of found Charms arrive already upgraded");
        assertEquals(0.05f, shippedChance() - ElementCharmTier.ABOVE_BASIC_CHEST_CHANCE, 1.0e-7f,
                "The budget no longer leaves 5% for Basic Charms, so either the total or the above-Basic "
                        + "slice moved without the other");
    }

    /**
     * The modifier ships with no loot conditions, so the table gate inside {@code doApply} is the only
     * thing standing between "Charms in structure chests" and "Charms in every loot table in the game".
     * It cannot be exercised without a LootContext, and the failure it guards against is a substring test
     * rather than a wrong number, so the source is what gets asserted.
     */
    @Test
    @DisplayName("Charm injection is gated on the chests/ directory, not the word chest")
    void injectionIsGatedOnContainerTablesOnly() throws IOException {
        String src = modifierCode();

        assertTrue(src.contains("startsWith(\"chests/\")"),
                "the gate must match the chests/ directory, which is where every vanilla container table "
                        + "and all four duality:chests/warden_depths tables live");
        assertFalse(src.contains("contains(\"chest\")"),
                "a substring gate also matched minecraft:blocks/chest — the table queried when a chest "
                        + "BLOCK is broken — so a crafted chest placed and broken rolled the whole charm "
                        + "pool. Eight planks for a Charm is an unlimited farm for items the design gates "
                        + "behind structure loot");
    }

    /**
     * The budget's upper edge, asserted rather than sampled.
     *
     * <p>A sweep measures the <em>width</em> of an outcome and cannot see which side of a boundary the
     * boundary itself falls on, because no sample ever lands exactly on it. The comparison is
     * {@code roll < totalChance} on a {@code nextFloat()} documented as {@code [0, 1)}, so the budget is a
     * half-open interval: the value {@code 0.075} itself must drop nothing, or the shipped rate is 7.5%
     * plus one float of probability. The same edge is what makes a zero budget mean zero rather than
     * "always Basic" — with a {@code <=} test, {@code chestLootTier(0, 0)} would hand out a Charm from
     * every chest in a world configured to have none.
     */
    @Test
    @DisplayName("The budget is half-open: a roll at or past it drops nothing, and a zero budget drops nothing")
    void noCharmDropsOnceTheRollReachesTheBudget() throws IOException {
        float chance = shippedChance();

        assertNull(ElementCharmTier.chestLootTier(chance, chance),
                "A roll of exactly " + chance + " yielded a Charm, so the budget is inclusive at its top "
                        + "and the real drop rate is the declared one plus a float");
        assertNotNull(ElementCharmTier.chestLootTier(Math.nextDown(chance), chance),
                "The largest roll below the budget yielded nothing, so the budget is short by a float and "
                        + "the boundary has moved the wrong way");

        for (float outside : new float[] {chance, Math.nextUp(chance), 0.08F, 0.5F, 0.999999F,
                Math.nextDown(1.0F)}) {
            assertNull(ElementCharmTier.chestLootTier(outside, chance),
                    "A roll of " + outside + " is outside the " + chance + " budget and must drop nothing");
        }

        assertNull(ElementCharmTier.chestLootTier(0.0F, 0.0F),
                "A zero budget handed out a Charm on a zero roll. Turning the rate off has to turn the "
                        + "drop off, not pin it to Basic");
        assertNull(ElementCharmTier.chestLootTier(0.5F, 0.0F),
                "A zero budget dropped a Charm");

        // A budget narrower than the above-Basic slice must not overspend it: the slice is clamped to the
        // budget, so a 1% rate is 1% of Charms rather than 2.5% of upgraded ones.
        assertNull(ElementCharmTier.chestLootTier(0.01F, 0.01F),
                "A budget below the above-Basic slice leaked past its own top");
        assertNotNull(ElementCharmTier.chestLootTier(0.009F, 0.01F),
                "A budget below the above-Basic slice dropped nothing inside itself");
    }

    /**
     * What a broken roll does. {@code nextFloat()} cannot produce these, but a config value, a division or
     * a mixin between the two can, and the failure mode is not symmetric: the natural way to write this
     * test is {@code roll < cut}, and {@code NaN < cut} is false while {@code NaN >= cut} is <em>also</em>
     * false, so a NaN slides into whichever branch the author happened to write second. Under a bare
     * {@code roll < aboveBasicCut} test that branch is the above-Basic slice — the rarest outcome in the
     * game handed out on every malformed roll. The implementation is written as {@code !(roll >= 0)} for
     * exactly this reason, and this is the test that keeps it that way.
     */
    @Test
    @DisplayName("A malformed roll drops nothing rather than falling into the rarest slice")
    void aMalformedRollDropsNothing() throws IOException {
        float chance = shippedChance();

        for (float broken : new float[] {Float.NaN, -0.0001F, -1.0F, -Float.MIN_VALUE,
                Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, Float.MAX_VALUE}) {
            assertNull(ElementCharmTier.chestLootTier(broken, chance),
                    "A roll of " + broken + " yielded a Charm. A roll outside [0, 1) must drop nothing, and "
                            + "a NaN in particular must not land in the above-Basic slice the way a bare "
                            + "roll-less-than-cut test puts it");
        }

        assertNull(ElementCharmTier.chestLootTier(Float.NaN, Float.NaN),
                "A NaN budget yielded a Charm");
    }

    /**
     * Where in the roll each rung lives, pinned at the boundaries the sweep cannot see.
     *
     * <p>The aggregate tests measure how wide each rung's band is. This asserts the bands are in the right
     * order and adjacent with no gap: the lowest rolls buy the <em>best</em> rung, the slice ends exactly at
     * {@link ElementCharmTier#ABOVE_BASIC_CHEST_CHANCE}, and everything from there to the budget is Basic. A
     * rung whose band was merely the right width but sat in the wrong place — or an off-by-one that let
     * Basic start a float early and swallow the top of the Superior band — measures identically in the
     * sweep and fails here.
     */
    @Test
    @DisplayName("The roll's position picks the rung: the slice holds only upper rungs, the remainder Basic")
    void theRollPositionDecidesWhichRungDrops() throws IOException {
        float chance = shippedChance();
        float cut = ElementCharmTier.ABOVE_BASIC_CHEST_CHANCE;

        assertEquals(ElementCharmTier.IMPROVED, ElementCharmTier.chestLootTier(0.0F, chance),
                "The first roll in the slice no longer buys the first weighted rung");
        assertEquals(ElementCharmTier.SUPERIOR, ElementCharmTier.chestLootTier(Math.nextDown(cut), chance),
                "The last roll inside the above-Basic slice no longer buys the rarest obtainable rung, so "
                        + "the weight bands do not fill the slice they divide");
        assertEquals(ElementCharmTier.BASIC, ElementCharmTier.chestLootTier(cut, chance),
                "The roll at exactly the above-Basic cut bought an upgraded Charm, so the slice is "
                        + "inclusive at its top and overlaps the Basic remainder");
        assertEquals(ElementCharmTier.BASIC, ElementCharmTier.chestLootTier(Math.nextDown(chance), chance),
                "The last roll inside the budget no longer yields a Basic Charm");

        // The 60/30/10 weight table read back as roll positions, sampled inside each band rather than on
        // its edge, so float rounding at a boundary cannot make this test lie either way.
        assertEquals(ElementCharmTier.IMPROVED, ElementCharmTier.chestLootTier(0.0140F, chance));
        assertEquals(ElementCharmTier.ADVANCED, ElementCharmTier.chestLootTier(0.0160F, chance));
        assertEquals(ElementCharmTier.ADVANCED, ElementCharmTier.chestLootTier(0.0220F, chance));
        assertEquals(ElementCharmTier.SUPERIOR, ElementCharmTier.chestLootTier(0.0240F, chance));

        // Every roll in the slice is an upper rung and never the craft-only one; every roll above it is
        // Basic. Walked finely enough to catch a band misplaced by a hundred-thousandth of the roll.
        int steps = 200_000;
        for (int i = 0; i < steps; i++) {
            float roll = (float) (cut * (i + 0.5) / steps);
            ElementCharmTier tier = ElementCharmTier.chestLootTier(roll, chance);
            assertNotNull(tier, "Roll " + roll + " is inside the above-Basic slice and dropped nothing");
            assertTrue(tier != ElementCharmTier.BASIC,
                    "Roll " + roll + " is inside the above-Basic slice but yielded BASIC, so part of the "
                            + "2.5% upgrade budget is being spent on the baseline rung");
            assertTrue(tier != ElementCharmTier.MASTERWORK,
                    "Roll " + roll + " yielded a Masterwork Charm from a chest, which is craft-only");
        }
        for (int i = 0; i < steps; i++) {
            float roll = (float) (cut + (chance - cut) * (i + 0.5) / steps);
            assertEquals(ElementCharmTier.BASIC, ElementCharmTier.chestLootTier(roll, chance),
                    "Roll " + roll + " sits between the above-Basic slice and the budget, so it must be a "
                            + "Basic Charm");
        }

        // One roll resolves to one rung and keeps resolving to the same one: the distribution is pure, so a
        // chest cannot re-spend its roll for a second Charm and there is no accumulated state a later call
        // could read differently. This is the half of "at most one Charm" that lives in the arithmetic; the
        // other half is doApply's single add, asserted against its source above.
        for (int i = 0; i < 10_000; i++) {
            float roll = (float) ((i + 0.5) / 10_000);
            ElementCharmTier first = ElementCharmTier.chestLootTier(roll, chance);
            assertEquals(first, ElementCharmTier.chestLootTier(roll, chance),
                    "Roll " + roll + " resolved to two different rungs across two calls, so the "
                            + "distribution carries state and one chest roll is not one outcome");
            if (first != null) {
                assertTrue(Arrays.asList(ElementCharmTier.values()).contains(first),
                        "Roll " + roll + " produced something that is not a rung of the ladder");
            }
        }
    }

    /**
     * The hard invariant: one chest roll, at most one Charm.
     *
     * <p>Asserted from both ends, because the failure has two halves and neither half catches the other.
     *
     * <p>The distribution half is arithmetic a headless JVM can run: the per-rung probabilities must sum
     * to exactly the aggregate. That is what a partition of one roll gives and what independent rolls
     * cannot — seven independent 1% rolls put 7% of probability mass into the rungs while only ~6.79% of
     * chests contain a Charm, and the missing 0.21 points are precisely the chests holding two or more.
     * Any scheme that can emit two Charms overspends its own aggregate and fails here.
     *
     * <p>The emission half lives in {@code doApply} and cannot be executed without a running game, so it
     * is pinned against the source: one roll, one {@code add}, and no loop over a Charm list. This is the
     * assertion that fails if the seven-independent-rolls loop is ever restored.
     */
    @Test
    @DisplayName("One roll yields at most one Charm: the rungs partition the budget and doApply adds once")
    void oneChestRollCanNeverProduceMoreThanOneCharm() throws IOException {
        float chance = shippedChance();
        Map<ElementCharmTier, Integer> counts = sweep(chance);

        double summed = 0.0;
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            summed += probability(counts, tier);
        }
        assertEquals(aggregate(counts), summed, 1.0e-12,
                "The per-rung probabilities do not sum to the chance that a chest holds a Charm at all, "
                        + "which means the outcomes overlap and one roll can produce more than one Charm");
        assertEquals(chance, summed, TOLERANCE,
                "The rungs between them spend " + summed + " of probability against a declared budget of "
                        + chance + ". Independent per-outcome rolls overspend exactly like this: seven 1% "
                        + "rolls put 7% into the outcomes for a 6.79% chance of any Charm at all");

        String src = modifierCode();
        assertEquals(1, occurrences(src, "generatedLoot.add("),
                "doApply adds to the loot more than once, so a single chest roll can emit more than one "
                        + "Charm — the exact defect the seven-independent-rolls loop had");
        assertEquals(1, occurrences(src, "nextFloat()"),
                "doApply draws more than one probability roll, so the outcomes are no longer one "
                        + "partition of one value and two of them can succeed together");
        assertFalse(src.contains(": CHARMS"),
                "doApply iterates a Charm list again. That loop is what rolled all seven elements "
                        + "independently and handed out two Charms from one chest");
        assertFalse(src.contains("for (Supplier<Item>"),
                "the per-charm supplier loop is back, which is the multi-roll behaviour restored");
        assertTrue(src.contains("ElementCharmTier.chestLootTier("),
                "doApply no longer resolves its rung through the one distribution these tests can "
                        + "execute, so the numbers asserted here would stop describing what drops");
    }

    /**
     * What the requirement fixes numerically: 2.5% above Basic, resolved as one roll rather than as one
     * roll per rung.
     *
     * <p>An independent 2.5% roll per above-Basic rung would give 1 - 0.975^3 = 7.3% above Basic and would
     * fail this outright, as would the old shape's aggregate of 1 - 0.99^7 = 6.79%.
     */
    @Test
    @DisplayName("2.5% of chest rolls land above Basic and 5% land on Basic, for 7.5% overall")
    void aggregateCharmProbabilityIsTheDeclaredBudget() throws IOException {
        float chance = shippedChance();
        Map<ElementCharmTier, Integer> counts = sweep(chance);

        assertEquals(chance, aggregate(counts), TOLERANCE,
                "The measured chance that a chest holds a Charm disagrees with the shipped budget");

        double aboveBasic = 0.0;
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            if (tier != ElementCharmTier.BASIC) {
                aboveBasic += probability(counts, tier);
            }
        }
        assertEquals(ElementCharmTier.ABOVE_BASIC_CHEST_CHANCE, aboveBasic, TOLERANCE,
                "Above-Basic Charms arrive at " + aboveBasic + " per chest rather than the required 2.5%. "
                        + "One independent 2.5% roll per rung would read 0.073 here");
        assertEquals(0.05, probability(counts, ElementCharmTier.BASIC), TOLERANCE,
                "Basic Charms no longer take the remainder of the budget");

        // The old aggregate, pinned so the regression is named rather than merely excluded.
        double sevenIndependentOnePercentRolls = 1.0 - Math.pow(0.99, 7);
        assertTrue(Math.abs(aggregate(counts) - sevenIndependentOnePercentRolls) > 1.0e-3,
                "The aggregate has drifted back onto " + sevenIndependentOnePercentRolls
                        + ", the figure seven independent 1% rolls produced");
    }

    @Test
    @DisplayName("A rung is strictly rarer than the rung below it, all the way up the ladder")
    void tierProbabilityStrictlyDecreasesUpTheLadder() throws IOException {
        Map<ElementCharmTier, Integer> counts = sweep(shippedChance());

        double previous = Double.MAX_VALUE;
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            double p = probability(counts, tier);
            assertTrue(p < previous,
                    tier + " drops at " + p + " per chest, which is no rarer than the rung below it ("
                            + previous + "). A ladder whose upper rungs are as common as its lower ones "
                            + "is not a progression, and finding an Advanced Charm has to be rarer than "
                            + "finding an Improved one");
            previous = p;
        }

        // The weight table the probabilities come from has to descend for the same reason, so a future
        // rung cannot be inserted with a weight that only happens to measure smaller at one budget.
        int previousWeight = Integer.MAX_VALUE;
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            if (tier == ElementCharmTier.BASIC) {
                continue;   // Basic is the remainder of the roll, not a member of the weighted slice
            }
            int weight = tier.getChestLootWeight();
            assertTrue(weight < previousWeight,
                    tier + " weighs " + weight + " inside the above-Basic slice, which is not less than "
                            + "the rung below it at " + previousWeight);
            previousWeight = weight;
        }
    }

    /**
     * Masterwork is craft-only, which is two claims: zero probability from any chest at any budget, and a
     * real recipe route.
     *
     * <p>The zero is asserted at a budget of 1.0 as well as at the shipped one. A rung that only fails to
     * appear because the slice is narrow would start appearing the moment someone raised the rate; a rung
     * weighted zero cannot appear even if every chest in the world rolls a Charm.
     */
    @Test
    @DisplayName("Masterwork has exactly zero loot probability and is reachable only by crafting")
    void masterworkIsCraftOnlyAndNeverInLoot() throws IOException {
        assertEquals(0, ElementCharmTier.MASTERWORK.getChestLootWeight(),
                "Masterwork carries loot weight, so chests can hand out the top of the ladder");

        for (float budget : new float[] {shippedChance(), 0.5f, 1.0f}) {
            Map<ElementCharmTier, Integer> counts = sweep(budget);
            assertEquals(0, counts.get(ElementCharmTier.MASTERWORK).intValue(),
                    "At a budget of " + budget + " the distribution yielded a Masterwork Charm from a "
                            + "chest. Masterwork must be craft-only at every rate, not merely improbable "
                            + "at the shipped one");
        }

        // No shipped loot data may name a Masterwork Charm either — a loot table entry would bypass the
        // distribution entirely and the weight above would be beside the point.
        TreeSet<String> offenders = new TreeSet<>();
        for (Path file : shippedLootData()) {
            String body = Files.readString(file, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (body.contains("masterwork")) {
                offenders.add(file.toString());
            }
        }
        assertTrue(offenders.isEmpty(),
                "These shipped loot files name a Masterwork Charm, which must never appear in loot: "
                        + offenders);

        // And the craft route it does have. One dynamic recipe covers the whole ladder, so what proves
        // Masterwork is craftable is that the recipe declares a cost for leaving SUPERIOR.
        assertEquals("duality:element_charm_upgrade",
                json("data/duality/recipes/element_charm_upgrade.json").get("type").getAsString(),
                "The Charm upgrade recipe changed type, so the only route to Masterwork is gone");

        String recipeSource = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "item", "ElementCharmUpgradeRecipe.java"), StandardCharsets.UTF_8);
        assertTrue(recipeSource.contains("ElementCharmTier.SUPERIOR, new Cost("),
                "The upgrade recipe declares no cost for leaving SUPERIOR, so Masterwork is neither "
                        + "lootable nor craftable and no player can ever obtain one");
        assertNull(ElementCharmTier.MASTERWORK.next(),
                "Masterwork reports a successor, so the ladder no longer ends where the recipe stops");
    }

    /**
     * Requirement A's other half: the Basic rung is craftable as well as findable.
     *
     * <p>Only the seven chest-pool elements. Light and Darkness are boss-exclusive by design — they are the
     * two EPIC Charms and the two whose skills are not element-typed — so giving them a recipe would hand
     * them the same acquisition story as Fire, which is the reason they were taken out of the chest pool in
     * the first place. That exclusion is asserted rather than assumed, so it cannot be undone silently.
     */
    @Test
    @DisplayName("Every chest-pool Charm is craftable at Basic; Light and Darkness stay boss-exclusive")
    void everyChestPoolCharmIsCraftableAtBasic() throws IOException {
        for (String element : CHEST_ELEMENTS) {
            String path = "data/duality/recipes/" + element + "_charm.json";
            JsonObject recipe = json(path);

            assertTrue(recipe.get("type").getAsString().startsWith("minecraft:crafting_"),
                    path + " is not a crafting recipe, so the Basic rung is loot-only again");
            JsonObject result = recipe.getAsJsonObject("result");
            assertNotNull(result, path + " declares no result");
            assertEquals("duality:" + element + "_charm", result.get("item").getAsString(),
                    path + " crafts something other than the Basic " + element + " Charm");
            assertEquals(1, result.has("count") ? result.get("count").getAsInt() : 1,
                    path + " crafts more than one Charm, which is worn equipment and made one at a time");
        }

        for (String bossOnly : List.of("light", "darkness")) {
            Path recipe = Path.of("src", "main", "resources", "data", "duality", "recipes",
                    bossOnly + "_charm.json");
            assertFalse(Files.exists(recipe),
                    bossOnly + "_charm now has a crafting recipe. It is boss-exclusive on purpose: it is "
                            + "one of the two EPIC Charms and the guaranteed drop from "
                            + ("light".equals(bossOnly) ? "the Ender Dragon" : "the Wither")
                            + ", and a recipe gives it the same acquisition story as Fire");
        }

        // A missing file named light_charm.json is not the same claim as "no recipe makes one". The
        // upgrade recipe deliberately does accept a Light or Darkness Charm — masterwork_light_charm is a
        // solar_sigil ingredient, so the ladder above the Basic rung is meant to be walkable — but nothing
        // may produce the Basic rung itself, under any file name, or the boss becomes optional.
        TreeSet<String> craftable = new TreeSet<>();
        for (Path recipe : shippedRecipes()) {
            JsonObject body = JsonParser.parseString(Files.readString(recipe, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            if (!body.has("result") || !body.get("result").isJsonObject()) {
                continue;   // dynamic recipe types such as duality:element_charm_upgrade name no result
            }
            JsonObject result = body.getAsJsonObject("result");
            if (!result.has("item")) {
                continue;
            }
            String item = result.get("item").getAsString();
            if ("duality:light_charm".equals(item) || "duality:darkness_charm".equals(item)) {
                craftable.add(recipe.getFileName() + " -> " + item);
            }
        }
        assertTrue(craftable.isEmpty(),
                "These recipes craft a Light or Darkness Charm, which are the two EPIC Charms and the "
                        + "guaranteed drops from the Ender Dragon and the Wither. A craft route makes both "
                        + "bosses skippable and gives the two rarest Charms Fire's acquisition story: "
                        + craftable);

        // The chest pool itself must stay seven elements wide, for the same reason.
        String src = modifierCode();
        assertFalse(namesConstant(src, "ElementIds.LIGHT"),
                "Light is back in the generic chest Charm pool, undoing its boss-exclusive acquisition. "
                        + "Matched as a whole token: ElementIds.LIGHTNING is a legitimate member of the "
                        + "pool and shares Light's prefix");
        assertFalse(namesConstant(src, "ElementIds.DARKNESS"),
                "Darkness is back in the generic chest Charm pool, undoing its boss-exclusive acquisition");
        for (String element : CHEST_ELEMENTS) {
            assertTrue(namesConstant(src, "ElementIds." + element.toUpperCase(Locale.ROOT)),
                    element + " left the chest Charm pool, so it can no longer be found at all");
        }
    }

    /** Every shipped crafting recipe file, walked from the source tree. */
    private static List<Path> shippedRecipes() throws IOException {
        Path recipes = Path.of("src", "main", "resources", "data", "duality", "recipes");
        assertTrue(Files.isDirectory(recipes),
                "Cannot read " + recipes.toAbsolutePath() + " — tests must run from the project directory");

        List<Path> files = new ArrayList<>();
        try (var walk = Files.walk(recipes)) {
            walk.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".json"))
                    .forEach(files::add);
        }
        assertFalse(files.isEmpty(), "No shipped recipes found under " + recipes.toAbsolutePath());
        return files;
    }

    /** Every shipped loot table and loot modifier file, walked from the source tree. */
    private static List<Path> shippedLootData() throws IOException {
        Path data = Path.of("src", "main", "resources", "data");
        assertTrue(Files.isDirectory(data),
                "Cannot read " + data.toAbsolutePath() + " — tests must run from the project directory");

        List<Path> files = new ArrayList<>();
        try (var walk = Files.walk(data)) {
            walk.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".json"))
                    .filter(path -> {
                        String normalised = path.toString().replace('\\', '/');
                        return normalised.contains("/loot_tables/") || normalised.contains("/loot_modifiers/");
                    })
                    .forEach(files::add);
        }
        assertFalse(files.isEmpty(), "No shipped loot data found under " + data.toAbsolutePath());
        return files;
    }
}
