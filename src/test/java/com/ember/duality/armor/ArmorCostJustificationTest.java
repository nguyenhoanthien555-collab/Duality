package com.ember.duality.armor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether forging a Duality set out of blocks is visibly worth it.
 *
 * <p>Every Layer 1 set costs twenty-four blocks of its material — an order of magnitude more than the
 * vanilla set it replaces, which costs twenty-four ingots. {@link DualityArmorLadderTest} already checks
 * that the ladder rises from rung to rung; what it cannot see is whether the bottom of that ladder is
 * anywhere above the vanilla armour a player already has. A tier can be a perfectly monotone upgrade on
 * the tier below and still be a waste of nine stacks of iron.
 *
 * <p>So this compares outwards rather than upwards: each reinforced set against the specific vanilla
 * material it is built from, on every axis a player feels — armour per piece, armour total, toughness,
 * durability and enchantability — and then checks the two properties that make the table a design rather
 * than a multiplication: that the gain is not one shared ratio applied four times, and that the best
 * conventional plate still stops short of the Duality sets above it.
 *
 * <p>Read as source text for the same reason {@link ArmorTierSource} exists: the tier enum evaluates
 * {@code SoundEvents} constants in its constants, so it cannot be class-loaded here.
 */
public class ArmorCostJustificationTest {

    /**
     * The vanilla counterpart of a reinforced set, stated as literals.
     *
     * <p>{@code ArmorMaterials} cannot be loaded in this JVM any more than the Duality enum can, and
     * these are the specific numbers each tier exists to beat, so writing them down is the point rather
     * than a workaround. Defence is in {@link ArmorTierSource#PIECES} order: helmet, chestplate,
     * leggings, boots.
     */
    private record Vanilla(String name, List<Integer> defense, double toughness,
                           double knockbackResistance, int durabilityMultiplier,
                           int enchantmentValue) {

        int totalDefense() {
            return defense.stream().mapToInt(Integer::intValue).sum();
        }
    }

    private static final Map<String, Vanilla> COUNTERPARTS = new LinkedHashMap<>();
    static {
        COUNTERPARTS.put("gilded",
                new Vanilla("golden", List.of(2, 5, 3, 1), 0.0, 0.0, 7, 25));
        COUNTERPARTS.put("reinforced_iron",
                new Vanilla("iron", List.of(2, 6, 5, 2), 0.0, 0.0, 15, 9));
        COUNTERPARTS.put("reinforced_diamond",
                new Vanilla("diamond", List.of(3, 8, 6, 3), 2.0, 0.0, 33, 10));
        COUNTERPARTS.put("reinforced_netherite",
                new Vanilla("netherite", List.of(3, 8, 6, 3), 3.0, 0.1, 37, 15));
    }

    /** The chestplate slot, whose base durability is the largest and so the clearest to compare. */
    private static final int CHESTPLATE = 1;

    @Test
    @DisplayName("The durability base is vanilla's, so the multipliers are comparable at all")
    void theDurabilityBaseIsVanillas() throws IOException {
        // Durability is base[slot] * multiplier in Duality exactly as it is in vanilla. Comparing the
        // multipliers only means anything while the bases agree, so that agreement is asserted before
        // every other durability claim in this class leans on it.
        assertEquals(List.of(11, 16, 15, 13), baseDurability(),
                "Duality's per-slot durability base has drifted from vanilla's, which invalidates every "
                        + "multiplier comparison below");
    }

    @Test
    @DisplayName("Every reinforced set beats the vanilla material it is forged from, on every axis")
    void everyReinforcedSetBeatsItsCounterpart() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        List<Integer> base = baseDurability();
        Map<String, String> shortfalls = new TreeMap<>();

        COUNTERPARTS.forEach((id, vanilla) -> {
            ArmorTierSource.Tier tier = tiers.get(id);
            assertTrue(tier != null, "No such tier in the enum: " + id);

            for (int slot = 0; slot < ArmorTierSource.PIECES.size(); slot++) {
                if (tier.defense().get(slot) < vanilla.defense().get(slot)) {
                    shortfalls.put(id + " " + ArmorTierSource.PIECES.get(slot) + " defence",
                            vanilla.defense().get(slot) + " (" + vanilla.name() + ") -> "
                                    + tier.defense().get(slot));
                }
                int mine = base.get(slot) * tier.durabilityMultiplier();
                int theirs = base.get(slot) * vanilla.durabilityMultiplier();
                if (mine <= theirs) {
                    shortfalls.put(id + " " + ArmorTierSource.PIECES.get(slot) + " durability",
                            theirs + " (" + vanilla.name() + ") -> " + mine);
                }
            }
            if (tier.totalDefense() <= vanilla.totalDefense()) {
                shortfalls.put(id + " total defence",
                        vanilla.totalDefense() + " (" + vanilla.name() + ") -> " + tier.totalDefense());
            }
            if (tier.toughness() <= vanilla.toughness()) {
                shortfalls.put(id + " toughness",
                        vanilla.toughness() + " (" + vanilla.name() + ") -> " + tier.toughness());
            }
            if (tier.knockbackResistance() < vanilla.knockbackResistance()) {
                shortfalls.put(id + " knockback resistance",
                        vanilla.knockbackResistance() + " (" + vanilla.name() + ") -> "
                                + tier.knockbackResistance());
            }
        });

        assertTrue(shortfalls.isEmpty(), "Reinforced sets that cost twenty-four blocks and are not an "
                + "improvement on the vanilla set costing twenty-four ingots: " + shortfalls);
    }

    @Test
    @DisplayName("The durability a forge buys grows along the ladder rather than shrinking")
    void theDurabilityGainGrowsAlongTheLadder() throws IOException {
        // The failure mode a flat multiplier produces: because vanilla durability itself climbs steeply,
        // multiplying every tier by the same factor gives the cheap early forge a huge absolute gain and
        // the expensive late forge a small one, so the ladder feels backwards at exactly the point the
        // player has invested most. The gain has to grow.
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        int base = baseDurability().get(CHESTPLATE);

        List<Integer> gains = new ArrayList<>();
        List<String> shown = new ArrayList<>();
        COUNTERPARTS.forEach((id, vanilla) -> {
            int gain = base * (tiers.get(id).durabilityMultiplier() - vanilla.durabilityMultiplier());
            gains.add(gain);
            shown.add(id + " +" + gain);
        });

        for (int i = 1; i < gains.size(); i++) {
            assertTrue(gains.get(i) > gains.get(i - 1),
                    "Chestplate durability gained over the vanilla counterpart must grow along the "
                            + "ladder, and does not: " + shown);
        }
    }

    @Test
    @DisplayName("The four reinforced sets are designed individually, not by one shared multiplier")
    void noSingleMultiplierExplainsTheTable() throws IOException {
        // The requirement this pins is a negative one, so it is worth stating as a test rather than a
        // comment: if every tier were the vanilla figure times some constant k, this table would carry no
        // design decisions at all and the ratios would all be equal. They are deliberately not.
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        Map<String, Double> ratios = new LinkedHashMap<>();
        COUNTERPARTS.forEach((id, vanilla) -> ratios.put(id,
                (double) tiers.get(id).durabilityMultiplier() / vanilla.durabilityMultiplier()));

        double first = ratios.values().iterator().next();
        boolean varies = ratios.values().stream().anyMatch(r -> Math.abs(r - first) > 1.0e-9);
        assertTrue(varies, "Every reinforced tier is the same multiple of its vanilla counterpart "
                + ratios + ", which means the table was multiplied rather than designed");
    }

    @Test
    @DisplayName("Gilded trades enchantability for durability, and the others gain both")
    void enchantabilityIsTradedDeliberately() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();

        // Gold's 25 is the highest enchantability in the game and belongs to the flimsiest armour there
        // is. Gilded is a starter rung, so it keeps most of that but not all of it — the one place the
        // table deliberately goes down, and the reason it is asserted rather than left to drift.
        int gilded = tiers.get("gilded").enchantmentValue();
        int gold = COUNTERPARTS.get("gilded").enchantmentValue();
        assertTrue(gilded < gold, "Gilded is meant to give up some of gold's enchantability; it is "
                + gilded + " against " + gold);
        assertTrue(gilded > COUNTERPARTS.get("reinforced_netherite").enchantmentValue(),
                "...but it should still be the most enchantable armour on the ladder, which is the "
                        + "reason to forge it at all");

        Map<String, String> regressions = new TreeMap<>();
        COUNTERPARTS.forEach((id, vanilla) -> {
            if (id.equals("gilded")) return;
            if (tiers.get(id).enchantmentValue() <= vanilla.enchantmentValue()) {
                regressions.put(id, vanilla.enchantmentValue() + " (" + vanilla.name() + ") -> "
                        + tiers.get(id).enchantmentValue());
            }
        });
        assertTrue(regressions.isEmpty(), "Reinforced sets no more enchantable than the vanilla material "
                + "they are forged from: " + regressions);
    }

    @Test
    @DisplayName("The best conventional plate still stops below every Duality set")
    void reinforcedNetheriteStaysUnderTheDualitySets() throws IOException {
        // The ceiling. Layer 1 is reachable with blocks and no alignment commitment whatsoever, so it
        // must not arrive anywhere near the sets that require picking a side. The ladder test checks the
        // step upwards exists; this checks it exists on every axis at once, for all three states.
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        ArmorTierSource.Tier top = tiers.get("reinforced_netherite");
        Map<String, String> breaches = new TreeMap<>();

        for (String state : List.of("celestial", "equilibrium", "unholy")) {
            ArmorTierSource.Tier duality = tiers.get(state);
            if (top.totalDefense() >= duality.totalDefense()) {
                breaches.put(state + " total defence",
                        top.totalDefense() + " >= " + duality.totalDefense());
            }
            if (top.toughness() >= duality.toughness()) {
                breaches.put(state + " toughness", top.toughness() + " >= " + duality.toughness());
            }
            if (top.durabilityMultiplier() >= duality.durabilityMultiplier()) {
                breaches.put(state + " durability",
                        top.durabilityMultiplier() + " >= " + duality.durabilityMultiplier());
            }
            assertTrue(top.passives().maxHealthBonus() < duality.passives().maxHealthBonus(),
                    "Reinforced netherite Max Health bonus must stay strictly below " + state);
            assertFalse(duality.passives().isEmpty(),
                    state + " should carry the passives that are the real reason to commit to it");
        }

        assertTrue(breaches.isEmpty(), "Reinforced netherite has reached or passed a Duality set, so "
                + "forging blocks substitutes for choosing a side: " + breaches);

        // And it keeps none of the alignment/elemental/sustain identity that the sets above it are bought for.
        assertEquals(ArmorAlignment.NONE, top.alignment());
        assertEquals(4.0, top.passives().maxHealthBonus(), 1.0e-9);
        assertEquals(0.0, top.passives().damageReduction(), 1.0e-9);
        assertEquals(0.0, top.passives().lightDamage(), 1.0e-9);
        assertEquals(0.0, top.passives().darkDamage(), 1.0e-9);
        assertFalse(top.passives().hasRegeneration());
        assertFalse(top.passives().hasLifesteal());
    }

    /**
     * The per-slot durability base, read out of the enum source.
     *
     * <p>Private in the enum and unreachable by reflection here, since the class cannot be loaded at
     * all — so it is parsed, like everything else {@link ArmorTierSource} reads.
     */
    private static List<Integer> baseDurability() throws IOException {
        Matcher matcher = Pattern
                .compile("private static final int\\[] BASE_DURABILITY = \\{([^}]*)}")
                .matcher(ArmorTierSource.source());
        assertTrue(matcher.find(), "BASE_DURABILITY is no longer declared in the shape this test reads");

        List<Integer> base = new ArrayList<>();
        for (String part : matcher.group(1).split(",")) {
            base.add(Integer.parseInt(part.trim()));
        }
        assertEquals(ArmorTierSource.PIECES.size(), base.size(),
                "BASE_DURABILITY should hold one figure per armour slot");
        return base;
    }
}
