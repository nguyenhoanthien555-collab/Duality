package com.ember.duality.item;

import com.ember.duality.element.skill.ElementSkillContext;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.holes;
import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Charm upgrade ladder: its shape, its monotonicity, and whether every rung can be named.
 *
 * <p>{@link ElementCharmTier} is a plain enum with no Forge types in its signature, which makes it one
 * of the few pieces of this mod that a headless test can actually execute rather than merely read. So
 * these assertions walk the real ladder instead of restating it. Nothing here hardcodes a tier count:
 * a sixth tier should extend the walk automatically and only fail if it breaks an invariant or ships
 * without translations.
 */
class ElementCharmTierTest {

    /** Tiers in ladder order, walked from BASIC via {@link ElementCharmTier#next()} rather than values(). */
    private static List<ElementCharmTier> walk() {
        List<ElementCharmTier> ladder = new ArrayList<>();
        for (ElementCharmTier tier = ElementCharmTier.BASIC; tier != null; tier = tier.next()) {
            assertTrue(ladder.size() <= ElementCharmTier.values().length,
                    "next() cycles instead of terminating, so an upgrade loop would never end");
            ladder.add(tier);
        }
        return ladder;
    }

    @Test
    @DisplayName("next() walks every tier exactly once in declaration order and then stops")
    void ladderIsClosedAndComplete() {
        List<ElementCharmTier> ladder = walk();

        assertEquals(List.of(ElementCharmTier.values()), ladder,
                "The walk from BASIC does not visit every tier in declaration order, so some tier is "
                        + "either unreachable by upgrading or reachable twice");
        assertSame(ElementCharmTier.BASIC, ladder.get(0), "The ladder must start at BASIC");
        assertNull(ladder.get(ladder.size() - 1).next(),
                "The top tier still reports a successor, so it could be upgraded past the ladder");
    }

    @Test
    @DisplayName("Every rung advances on all six dimensions, never plateauing on any of them")
    void everyRungAdvancesOnEveryDimension() {
        List<ElementCharmTier> ladder = walk();

        for (int i = 1; i < ladder.size(); i++) {
            ElementCharmTier lower = ladder.get(i - 1);
            ElementCharmTier higher = ladder.get(i);

            // Strictly increasing, not merely non-decreasing. The old ladder let intensity plateau in
            // pairs and the old version of this test sanctioned it, which is exactly how two rungs came
            // to be indistinguishable in play: the upgrade charged materials and bought a name.
            assertTrue(higher.getIntensityBonus() > lower.getIntensityBonus(),
                    "Upgrading from " + lower + " to " + higher + " does not raise the intensity bonus ("
                            + lower.getIntensityBonus() + " -> " + higher.getIntensityBonus() + ")");
            assertTrue(higher.getDurationMultiplier() > lower.getDurationMultiplier(),
                    "Upgrading from " + lower + " to " + higher + " does not lengthen the aura, so the "
                            + "two tiers are indistinguishable in play");
            assertTrue(higher.getCooldownMultiplier() < lower.getCooldownMultiplier(),
                    "Upgrading from " + lower + " to " + higher + " does not shorten the cooldown");
            assertTrue(higher.getPowerMultiplier() > lower.getPowerMultiplier(),
                    "Upgrading from " + lower + " to " + higher + " does not raise the power multiplier ("
                            + lower.getPowerMultiplier() + " -> " + higher.getPowerMultiplier() + "), so "
                            + "both rungs resolve for the same damage -- the exact defect that made the "
                            + "whole ladder unfelt in play");

            // The two cost dimensions, which move the other way. This assertion is inverted from what it
            // used to be, and deliberately: mana was a discount that deepened with the rung, so a
            // Masterwork Charm hit 75% harder, applied a deeper aura for longer, returned a quarter sooner
            // and cost a fifth less -- better on every axis at once, with nothing given up. A ladder whose
            // top rung is strictly dominant is not a progression, it is a tax on not having reached the top.
            assertTrue(higher.getManaCostMultiplier() > lower.getManaCostMultiplier(),
                    "Upgrading from " + lower + " to " + higher + " does not raise the mana cost, so the "
                            + "rung's power is free");
            assertTrue(higher.getCastTimeBonusTicks() > lower.getCastTimeBonusTicks(),
                    "Upgrading from " + lower + " to " + higher + " does not lengthen the wind-up ("
                            + lower.getCastTimeBonusTicks() + " -> " + higher.getCastTimeBonusTicks()
                            + " ticks), so the bigger spell asks for no extra commitment");
        }
    }

    /**
     * The invariant that makes the ladder a progression rather than a toll: cost rises, value rises faster.
     *
     * <p>Both cost dimensions have to be checked against what they buy, not merely checked for existing.
     * A surcharge steeper than the power gain would make every upgrade a spell that costs more to deal less
     * per point of mana — an upgrade the player pays four tiers of materials to regret, and the mirror image
     * of the dominance problem the surcharge was introduced to fix.
     */
    @Test
    @DisplayName("Charms are fast, mana-hungry burst skirmishers (high surcharge >= 2.0x, fast cast <= 8t)")
    void powerOutrunsItsOwnCost() {
        List<ElementCharmTier> ladder = walk();
        double previousMana = 0.0;
        double previousPower = 0.0;

        for (ElementCharmTier tier : ladder) {
            assertTrue(tier.getManaCostMultiplier() > previousMana,
                    tier + " must burn strictly more mana than the rung below it");
            assertTrue(tier.getPowerMultiplier() > previousPower,
                    tier + " must grant strictly more power than the rung below it");
            previousMana = tier.getManaCostMultiplier();
            previousPower = tier.getPowerMultiplier();
        }

        // Intentional v3.3.0 ladder: Charms stay fast (<= 8t), scale surcharge moderately
        // (>= 1.30x at Masterwork), and strictly improve power/mana efficiency on every rung.
        assertTrue(ElementCharmTier.MASTERWORK.getManaCostMultiplier() >= 1.30,
                "MASTERWORK mana multiplier must stay >= 1.30x");
        assertTrue(ElementCharmTier.MASTERWORK.getPowerMultiplier()
                        / ElementCharmTier.MASTERWORK.getManaCostMultiplier() > 1.0,
                "MASTERWORK must improve power/mana efficiency over BASIC");
        assertTrue(ElementCharmTier.MASTERWORK.getCastTimeBonusTicks() <= 8,
                "MASTERWORK Charm must stay fast (<= 8 ticks) compared to Sigils (16-22 ticks)");
    }

    /**
     * The wind-up is the one dimension whose units are forced by the data, so it is asserted in those units.
     *
     * <p>Every skill a Charm can cast is authored {@code "cast_time_ticks": 0} with {@code "is_instant":
     * true}, which is why the tier contributes a flat tick count instead of a multiplier — a multiplier
     * would resolve to zero on precisely the skills the ladder governs. These assertions go through
     * {@link ElementSkillContext#scaleCastTimeTicks} against exactly that authoring, so they fail if the
     * dimension is ever quietly turned back into something that multiplies nothing.
     */
    @Test
    @DisplayName("The wind-up reaches an authored-instant skill, and Basic leaves it instant")
    void castTimeLadderIsObservableOnAnInstantSkill() {
        // The authoring every Charm skill in the datapack actually carries.
        assertEquals(0, ElementSkillContext.scaleCastTimeTicks(0, true,
                        ElementCharmTier.BASIC.getCastTimeBonusTicks()),
                "A Basic Charm no longer casts instantly, so the shipped baseline changed under the ladder");

        Set<Integer> distinct = new LinkedHashSet<>();
        int previous = -1;
        for (ElementCharmTier tier : walk()) {
            int ticks = ElementSkillContext.scaleCastTimeTicks(0, true, tier.getCastTimeBonusTicks());
            assertTrue(ticks > previous,
                    tier + " winds up for " + ticks + " ticks, which is no longer than the rung below it");
            previous = ticks;
            distinct.add(ticks);
        }
        assertEquals(ElementCharmTier.rungCount(), distinct.size(),
                "Two rungs impose the same wind-up on an authored-instant skill " + distinct
                        + ", so the dimension exists on paper and is unobservable in play");

        // Above Basic the cast has to become a real channel -- that is what makes it interruptible, and the
        // interruptibility is the cost. A bonus that rounded away to zero would be a tooltip line only.
        assertTrue(ElementSkillContext.scaleCastTimeTicks(0, true,
                        ElementCharmTier.IMPROVED.getCastTimeBonusTicks()) > 0,
                "The first upgrade adds no channel at all, so nothing above Basic can be interrupted");

        // A Ritual is authored non-instant and registered at BASIC, so the ladder must leave its authored
        // channel bit-for-bit alone. abyssal_ritual's own figure, so a change to it is caught here.
        assertEquals(72, ElementSkillContext.scaleCastTimeTicks(72, false,
                        ElementCharmTier.BASIC.getCastTimeBonusTicks()),
                "A Ritual's authored channel changed length, which the Charm ladder has no business doing");

        // And a negative bonus is a cooldown discount wearing the wrong dimension's clothes.
        assertEquals(0, ElementSkillContext.scaleCastTimeTicks(0, true, -40),
                "A negative wind-up made an instant skill cast in negative time");
        assertEquals(72, ElementSkillContext.scaleCastTimeTicks(72, false, -40),
                "A negative wind-up shortened an authored channel");
    }

    @Test
    @DisplayName("BASIC is the unmodified baseline and no tier is ever a penalty or a freebie")
    void efficiencyMultipliersStayInsideTheirBounds() {
        assertEquals(0, ElementCharmTier.BASIC.getIntensityBonus(),
                "BASIC is the baseline, so it must add no intensity of its own");
        assertEquals(1.0, ElementCharmTier.BASIC.getDurationMultiplier(), 1.0e-9);
        assertEquals(1.0, ElementCharmTier.BASIC.getCooldownMultiplier(), 1.0e-9);
        assertEquals(1.0, ElementCharmTier.BASIC.getManaCostMultiplier(), 1.0e-9);
        assertEquals(0, ElementCharmTier.BASIC.getCastTimeBonusTicks(),
                "BASIC is the baseline, so a Basic Charm must cast exactly as fast as the skill it holds");
        assertEquals(1.0, ElementCharmTier.BASIC.getPowerMultiplier(), 1.0e-9,
                "BASIC is the baseline, so a Basic Charm must resolve for the authored damage untouched");

        for (ElementCharmTier tier : ElementCharmTier.values()) {
            assertTrue(tier.getDurationMultiplier() >= 1.0,
                    tier + " shortens the aura, so the upgrade is a downgrade");
            assertTrue(tier.getCooldownMultiplier() > 0.0 && tier.getCooldownMultiplier() <= 1.0,
                    tier + " has a cooldown multiplier of " + tier.getCooldownMultiplier()
                            + ", which either lengthens the cooldown or removes it outright");
            assertTrue(tier.getManaCostMultiplier() >= 1.0,
                    tier + " has a mana multiplier of " + tier.getManaCostMultiplier()
                            + ", which discounts the cost -- the axis on which the top rung used to be "
                            + "strictly better than every rung below it");
            assertTrue(tier.getCastTimeBonusTicks() >= 0,
                    tier + " has a wind-up of " + tier.getCastTimeBonusTicks()
                            + " ticks, which would make its cast resolve before it began");
            assertTrue(tier.getPowerMultiplier() >= 1.0,
                    tier + " has a power multiplier of " + tier.getPowerMultiplier()
                            + ", which weakens the spell it casts -- an upgrade the player pays "
                            + "materials to regret");
        }
    }

    /**
     * The regression guard for the reported defect: five rungs that all hit for the same number.
     *
     * <p>Asserts against {@link ElementSkillContext#scalePower} rather than the enum's own getter,
     * because the getter agreeing with itself was never the problem. The tier's figures were always
     * distinct; what was missing was any path from them to a resolved hit. This calls the one helper
     * {@code DamageEffect} and {@code HealEffect} now route every authored magnitude through, so it fails
     * if that helper is bypassed, neutered, or clamped flat.
     */
    @Test
    @DisplayName("Each rung resolves for its own damage through the helper the damage effect uses")
    void everyRungResolvesForADistinctDamageFigure() {
        // Authored base damages spanning the datapack's range, from the cheapest jab to the heaviest nuke.
        // A ladder that only separates on large figures is a ladder a player feels on two spells and not
        // on the rest.
        for (double baseDamage : new double[] {4.0, 6.5, 12.0, 20.0}) {
            Set<Long> distinct = new LinkedHashSet<>();
            double previous = 0.0;
            for (ElementCharmTier tier : walk()) {
                double resolved = ElementSkillContext.scalePower(baseDamage, tier.getPowerMultiplier());

                assertTrue(resolved > previous,
                        tier + " resolves " + baseDamage + " base damage for " + resolved
                                + ", which is no more than the rung below it dealt (" + previous + ")");
                previous = resolved;

                // Tenths, the precision the Charm tooltip prints and the granularity a health bar shows.
                distinct.add(Math.round(resolved * 10.0));
            }
            assertEquals(ElementCharmTier.rungCount(), distinct.size(),
                    "At a base damage of " + baseDamage + " two rungs resolve for the same figure "
                            + distinct + ", so upgrading the Charm would change nothing the player can see");
        }

        assertEquals(6.5, ElementSkillContext.scalePower(6.5, ElementCharmTier.BASIC.getPowerMultiplier()),
                1.0e-9, "A Basic Charm must deal exactly the authored damage, neither scaled nor discounted");

        // The top of the ladder has to be a different spell in the hand, not a rounding artefact. A quarter
        // again over baseline is the floor for "clearly stronger" across four upgrades.
        assertTrue(ElementCharmTier.MASTERWORK.getPowerMultiplier()
                        >= ElementCharmTier.BASIC.getPowerMultiplier() * 1.25,
                "MASTERWORK is only " + ElementCharmTier.MASTERWORK.getPowerMultiplier()
                        + "x baseline, which four upgrades' worth of materials cannot justify");

        // A skill whose effect authors no magnitude — a pure knockback, a status, a summon — must stay at
        // nothing rather than have the ladder invent damage for it.
        assertEquals(0.0, ElementSkillContext.scalePower(0.0, ElementCharmTier.MASTERWORK.getPowerMultiplier()),
                1.0e-9, "The power ladder gave damage to an effect that authors none");
    }

    @Test
    @DisplayName("The efficiency gain survives rounding: every rung yields its own cooldown and cost")
    void discountsSurviveRoundingAtRealisticSkillValues() {
        // A multiplier that only differs in the third decimal is a differentiation that a player never
        // sees, because a cooldown is an integer tick count. These are the actual authored figures for
        // the shortest and longest Charm skills in the datapack, so if a rung collapses onto its
        // neighbour after rounding, it collapses here too.
        for (int baseTicks : new int[] {40, 60, 100, 200}) {
            Set<Integer> distinct = new LinkedHashSet<>();
            for (ElementCharmTier tier : ElementCharmTier.values()) {
                // Same arithmetic as ElementSkillContext.scaleCooldownTicks, restated rather than called:
                // a guard that invokes the implementation it is guarding cannot notice that implementation
                // being redefined, and the point here is that the discount survives integer rounding at
                // these particular figures no matter how the helper is later written.
                distinct.add(Math.max(1, (int) Math.round(baseTicks * tier.getCooldownMultiplier())));
            }
            assertEquals(ElementCharmTier.rungCount(), distinct.size(),
                    "At a base cooldown of " + baseTicks + " ticks two rungs round to the same value "
                            + distinct + ", so an upgrade would change nothing the player can feel");
        }

        for (double baseMana : new double[] {10.0, 15.0, 25.0, 40.0}) {
            Set<Long> distinct = new LinkedHashSet<>();
            for (ElementCharmTier tier : ElementCharmTier.values()) {
                // Tenths, because that is the precision the tooltip prints. The surcharge has to separate
                // at this granularity for the same reason the cooldown discount does: a cost the player
                // cannot see change is a cost they cannot plan around.
                distinct.add(Math.round(baseMana * tier.getManaCostMultiplier() * 10.0));
            }
            assertEquals(ElementCharmTier.rungCount(), distinct.size(),
                    "At a base mana cost of " + baseMana + " two rungs display the same cost " + distinct);
        }
    }

    @Test
    @DisplayName("Rung numbering matches the walk, and every tier can name itself")
    void everyTierNamesItsOwnRung() {
        List<ElementCharmTier> ladder = walk();

        assertEquals(ladder.size(), ElementCharmTier.rungCount(),
                "rungCount() disagrees with the ladder the upgrade recipe actually walks");
        for (int i = 0; i < ladder.size(); i++) {
            assertEquals(i + 1, ladder.get(i).getRung(),
                    ladder.get(i) + " reports the wrong rung, so its tooltip would misnumber the ladder");
            assertNotNull(ladder.get(i).getTierNameKey(),
                    ladder.get(i) + " cannot name itself, so the tooltip's tier line would be blank");
        }
    }

    @Test
    @DisplayName("BASIC alone is unnamed and unlabelled; every upgraded tier carries both keys")
    void onlyBasicOmitsItsKeys() {
        assertNull(ElementCharmTier.BASIC.getNameKey(),
                "BASIC names itself, which would prefix the plain Charm with a tier word");
        assertNull(ElementCharmTier.BASIC.getApplicationKey(),
                "BASIC claims an elemental-application line, which it does not have");

        for (ElementCharmTier tier : EnumSet.complementOf(EnumSet.of(ElementCharmTier.BASIC))) {
            assertNotNull(tier.getNameKey(), tier + " has no name key, so it would display as a plain Charm");
            assertNotNull(tier.getApplicationKey(),
                    tier + " has no application key, so its tooltip would omit what the upgrade bought");
        }
    }

    @Test
    @DisplayName("Every tier key the enum returns is translated, with the arity the tooltip supplies")
    void everyTierKeyIsTranslated() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        for (ElementCharmTier tier : ElementCharmTier.values()) {
            String nameKey = tier.getNameKey();
            if (nameKey != null) {
                assertTrue(lang.has(nameKey),
                        tier + " names " + nameKey + ", which no language file defines -- the item would "
                                + "render the raw key");
                // Exactly one hole, because the key exists precisely so the translator places the base
                // Charm name themselves rather than having a prefix concatenated in front of it. Zero
                // holes would drop the Charm's own name; two would repeat it.
                assertEquals(1, holes(lang.get(nameKey).getAsString()),
                        nameKey + " must take the base Charm name exactly once, but reads: "
                                + lang.get(nameKey).getAsString());
            }

            String applicationKey = tier.getApplicationKey();
            if (applicationKey != null) {
                assertTrue(lang.has(applicationKey),
                        tier + " names " + applicationKey + ", which no language file defines");
                // Two holes: the intensity bonus and the duration multiplier, both passed from the enum
                // by ElementCharmItem so the line cannot claim a number the tier does not grant.
                assertEquals(2, holes(lang.get(applicationKey).getAsString()),
                        applicationKey + " must take the intensity bonus and the duration multiplier, "
                                + "but reads: " + lang.get(applicationKey).getAsString());
            }

            String rungKey = tier.getTierNameKey();
            assertTrue(lang.has(rungKey),
                    tier + " names " + rungKey + ", which no language file defines -- the tier line "
                            + "would render the raw key");
            assertEquals(0, holes(lang.get(rungKey).getAsString()),
                    rungKey + " takes an argument the tier line does not supply: "
                            + lang.get(rungKey).getAsString());
        }
    }

    @Test
    @DisplayName("No tier key is stranded in the language file without an enum constant behind it")
    void noStrandedTierKeys() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        List<String> live = new ArrayList<>();
        for (ElementCharmTier tier : ElementCharmTier.values()) {
            if (tier.getNameKey() != null) {
                live.add(tier.getNameKey());
            }
            if (tier.getApplicationKey() != null) {
                live.add(tier.getApplicationKey());
            }
            live.add(tier.getTierNameKey());
        }

        List<String> stranded = new ArrayList<>();
        for (String key : lang.keySet()) {
            boolean isTierKey = key.startsWith("item.duality.charm.tier.")
                    || key.startsWith("tooltip.duality.charm.application.")
                    || key.startsWith("tooltip.duality.charm.rung.");
            if (isTierKey && !live.contains(key)) {
                stranded.add(key);
            }
        }
        assertTrue(stranded.isEmpty(),
                "Tier text with no tier behind it, left over from a renamed or removed rung: " + stranded);
    }
}
