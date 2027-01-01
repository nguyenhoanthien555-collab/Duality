package com.ember.duality.artifact;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.AlignmentWeight;
import com.ember.duality.alignment.PlayerAlignmentData;
import com.ember.duality.artifact.effect.ArtifactEffect;
import com.ember.duality.artifact.effect.ArtifactEffectRegistry;
import com.ember.duality.artifact.effect.ArtifactEffectType;
import com.ember.duality.equipment.EquipmentRarity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bottom rung of the artifact ladder, and whether it actually opens the ladder.
 *
 * <p>The problem these nine items were added for is arithmetic, not flavour.
 * {@code AlignmentManager.validateEquipment} asks a RARE Light artifact for 8 Light score; Light score
 * is summed only from the alignment weights of equipped items; and before these nine, every Light and
 * Dark artifact in the registry was itself RARE or above. A player starting from nothing therefore had
 * no item they were allowed to equip that could build the score the first gated item wanted — and since
 * the Aethernox Bow reads the same authoritative alignment, its Light and Dark states were unreachable
 * too. So the first test below does not check that nine items exist; it checks that the ladder they form
 * can be climbed, by driving the shipped gate.
 *
 * <p>The gate thresholds are never restated here. {@link #lowestScoreThatOpens} finds them by asking
 * the real {@code validateEquipment} at every score until it stops refusing, so the "3 plus 5 is exactly
 * 8" claim is checked against the number the game actually enforces rather than against a copy of it.
 * Effect magnitudes come from the real {@code ArtifactEffectRegistry} table, which is a plain static
 * initialiser and so loads here.
 *
 * <p>CODE-PROVEN, not asserted here: that the alignment score a player accumulates in a running game
 * comes out equal to the sum of their equipped weights. That path is {@code CuriosPoller.scanAll} into
 * {@code onCuriosPoll}, which needs a server. What is asserted is the arithmetic on the weights the
 * items declare and the thresholds the gate enforces.
 */
class StarterArtifactLadderTest {

    /**
     * The nine starter artifacts, by side and rarity.
     *
     * <p>Written out rather than derived from the registry, because "the starter rung exists" is exactly
     * the claim under test: a roster computed from the same file it is checking against would still pass
     * after all nine were deleted.
     */
    private static final Map<Affinity, Map<EquipmentRarity, String>> STARTERS = Map.of(
            Affinity.LIGHT, new LinkedHashMap<>(Map.of(
                    EquipmentRarity.COMMON, "dawn_ember",
                    EquipmentRarity.UNCOMMON, "pilgrims_charm",
                    EquipmentRarity.RARE, "reliquary_candle")),
            Affinity.DARK, new LinkedHashMap<>(Map.of(
                    EquipmentRarity.COMMON, "ashen_cinder",
                    EquipmentRarity.UNCOMMON, "grave_token",
                    EquipmentRarity.RARE, "gravewake_censer")),
            Affinity.BALANCED, new LinkedHashMap<>(Map.of(
                    EquipmentRarity.COMMON, "twin_coin",
                    EquipmentRarity.UNCOMMON, "equinox_compass",
                    EquipmentRarity.RARE, "concord_seal")));

    /** Every starter id, flattened. */
    private static Set<String> starterIds() {
        Set<String> ids = new LinkedHashSet<>();
        STARTERS.values().forEach(byRarity -> ids.addAll(byRarity.values()));
        return ids;
    }

    /** No score is ever asked for above MYTHIC's 32; 64 is twice the ceiling. */
    private static final int SCORE_PROBE_CEILING = 64;

    /**
     * The one place the whole-registry power ordering is knowingly broken, and why.
     *
     * <p>{@code the_isolation} is RARE and carries {@code darkness_damage_epic} at 0.12, above the 0.10
     * that {@code duality_codex} and {@code eclipse_fragment} carry at EPIC. The source records it as a
     * deliberate buff, and the comparison is not the unfairness it looks like: both of those EPICs carry
     * a Light effect <em>and</em> a Dark one, so their per-element share is smaller while their total is
     * larger. {@link #noLowRarityArtifactOutperformsAHighRarityOneOnTheSameStat} asserts that
     * justification rather than merely asserting the exemption, and fails if it stops holding.
     */
    private static final String DOCUMENTED_PER_ELEMENT_OUTLIER = "the_isolation";

    // ===== the rung, and whether it can be climbed =====

    @Test
    @DisplayName("Each side has a Common, an Uncommon and a Rare, and nothing else sits below Rare")
    void theStarterRungExistsOnAllThreeSides() throws IOException {
        Map<String, ArtifactProfileSource.Profile> profiles = ArtifactProfileSource.profiles();

        for (Affinity side : List.of(Affinity.LIGHT, Affinity.DARK, Affinity.BALANCED)) {
            for (EquipmentRarity rarity : List.of(EquipmentRarity.COMMON, EquipmentRarity.UNCOMMON,
                    EquipmentRarity.RARE)) {
                String id = STARTERS.get(side).get(rarity);
                ArtifactProfileSource.Profile p = profiles.get(id);
                assertNotNull(p, "The registry no longer declares " + id + ", which is the " + side
                        + " " + rarity + " starter. Without it that side's ladder loses a rung.");
                assertEquals(rarity, p.built().rarity(), id + " changed rarity.");
                assertEquals(side, p.built().affinity(), id + " changed affinity. The affinity is what "
                        + "decides which score its weight builds, so a side swap breaks the ladder it "
                        + "belongs to rather than just relabelling it.");
            }
        }

        // The registry may grow more sub-RARE artifacts later; what must not happen is a side losing its
        // only one. Checked as a count per side so an addition is fine and a deletion is not.
        for (Affinity side : List.of(Affinity.LIGHT, Affinity.DARK)) {
            long belowRare = profiles.values().stream()
                    .filter(p -> p.built().affinity() == side)
                    .filter(p -> p.built().rarity().ordinal() < EquipmentRarity.RARE.ordinal())
                    .count();
            assertTrue(belowRare >= 2, "Only " + belowRare + " " + side + " artifacts sit below RARE. "
                    + "Two are needed — the RARE gate wants 8 score and no single sub-RARE item carries "
                    + "8, so the first rung is reached by wearing the pair.");
        }
    }

    @Test
    @DisplayName("A player at zero alignment can equip the starters, and the pair earns exactly the Rare rung")
    void aPlayerAtZeroAlignmentCanClimbToTheFirstRareRung() throws IOException {
        Map<String, ArtifactProfileSource.Profile> profiles = ArtifactProfileSource.profiles();

        AlignmentManager.enforceStanceLocks = true;
        AlignmentManager.enforceTierScoreLocks = true;
        try {
            // Nothing below RARE may ask for score. This is what makes the bottom of the ladder reachable
            // from an empty inventory, and it is the shipped gate answering, not a table copied into a test.
            for (Affinity side : STARTERS.keySet()) {
                for (EquipmentRarity rarity : List.of(EquipmentRarity.COMMON, EquipmentRarity.UNCOMMON)) {
                    String id = STARTERS.get(side).get(rarity);
                    assertEquals(0, lowestScoreThatOpens(profiles.get(id)),
                            id + " cannot be equipped from zero alignment. A starter that needs score to "
                                    + "wear cannot be how score is earned.");
                }
            }

            // Light and Dark: the two starters below RARE add up to exactly what the RARE asks for.
            for (Affinity side : List.of(Affinity.LIGHT, Affinity.DARK)) {
                Map<EquipmentRarity, String> ladder = STARTERS.get(side);
                AlignmentWeight common = profiles.get(ladder.get(EquipmentRarity.COMMON)).built().alignmentWeight();
                AlignmentWeight uncommon = profiles.get(ladder.get(EquipmentRarity.UNCOMMON)).built().alignmentWeight();
                ArtifactProfileSource.Profile rare = profiles.get(ladder.get(EquipmentRarity.RARE));

                int required = lowestScoreThatOpens(rare);
                int earned = sideWeight(common, side) + sideWeight(uncommon, side);
                assertTrue(required > 0, ladder.get(EquipmentRarity.RARE) + " is gated at 0 score, so the "
                        + "rung below it has nothing to earn and this test proves nothing.");
                assertEquals(required, earned, "The " + side + " starter pair carries " + earned
                        + " score but " + ladder.get(EquipmentRarity.RARE) + " asks for " + required
                        + ". These must match: less and the ladder has a gap the player cannot cross, more "
                        + "and the rung was never really earned.");

                // And one of the pair is not enough on its own, or the rung below it is decoration.
                assertTrue(sideWeight(common, side) < required, ladder.get(EquipmentRarity.COMMON)
                        + " alone already opens " + ladder.get(EquipmentRarity.RARE) + ".");
                assertTrue(sideWeight(uncommon, side) < required, ladder.get(EquipmentRarity.UNCOMMON)
                        + " alone already opens " + ladder.get(EquipmentRarity.RARE) + ".");
            }
            // Balance is gated differently on purpose: validateEquipment only asks a BALANCED item for score
            // once the player has committed hard to a side (effective diff above 15), and then asks for half.
            // So the claim here is about the committed player, who is the one the gate can actually refuse.
            ArtifactProfileSource.Profile concord = profiles.get("concord_seal");
            int balanceRequired = lowestBalanceScoreThatOpensForACommittedPlayer(concord);
            assertTrue(balanceRequired > 0, "concord_seal is refused to nobody, so the balanced line has no "
                    + "rung to earn. The gate's balanced branch may have changed shape.");
            int twinCoin = profiles.get("twin_coin").built().alignmentWeight().balance();
            int compass = profiles.get("equinox_compass").built().alignmentWeight().balance();
            assertTrue(twinCoin < balanceRequired, "twin_coin alone opens concord_seal for a committed "
                    + "player, which leaves equinox_compass with nothing to do on that line.");
            assertTrue(twinCoin + compass >= balanceRequired, "The balanced starter pair carries "
                    + (twinCoin + compass) + " balance score and concord_seal asks a committed player for "
                    + balanceRequired + ", so the line cannot be climbed.");
        } finally {
            AlignmentManager.enforceStanceLocks = true;
        AlignmentManager.enforceTierScoreLocks = false;
        }
    }

    // ===== power ordering =====

    @Test
    @DisplayName("Common, Uncommon and Rare climb strictly on every starter's own damage line")
    void starterDamageClimbsStrictlyWithRarity() throws IOException {
        Map<String, ArtifactProfileSource.Profile> profiles = ArtifactProfileSource.profiles();

        for (Affinity side : STARTERS.keySet()) {
            Map<EquipmentRarity, String> ladder = STARTERS.get(side);
            double common = damageBonus(profiles.get(ladder.get(EquipmentRarity.COMMON)));
            double uncommon = damageBonus(profiles.get(ladder.get(EquipmentRarity.UNCOMMON)));
            double rare = damageBonus(profiles.get(ladder.get(EquipmentRarity.RARE)));

            assertTrue(common > 0.0, ladder.get(EquipmentRarity.COMMON) + " grants no damage bonus at "
                    + "all, so its rung carries nothing.");
            assertTrue(common < uncommon, side + ": " + common + " at COMMON is not below " + uncommon
                    + " at UNCOMMON.");
            assertTrue(uncommon < rare, side + ": " + uncommon + " at UNCOMMON is not below " + rare
                    + " at RARE.");
        }

        // The Commons are meant to be very small. A fifth of the RARE on the same line is the shape the
        // registry ships; anything approaching half would make the bottom rung a destination.
        for (Affinity side : STARTERS.keySet()) {
            Map<EquipmentRarity, String> ladder = STARTERS.get(side);
            double common = damageBonus(profiles.get(ladder.get(EquipmentRarity.COMMON)));
            double rare = damageBonus(profiles.get(ladder.get(EquipmentRarity.RARE)));
            assertTrue(common <= rare / 2.0, ladder.get(EquipmentRarity.COMMON) + " grants " + common
                    + " against the RARE's " + rare + ", which is more than half. A Common is supposed "
                    + "to be a very small bonus, not a cheap substitute.");
        }
    }

    @Test
    @DisplayName("No low-rarity artifact outperforms a high-rarity one on the same stat")
    void noLowRarityArtifactOutperformsAHighRarityOneOnTheSameStat() throws IOException {
        Map<String, ArtifactProfileSource.Profile> profiles = ArtifactProfileSource.profiles();

        // Grouped by stat and by element, because the two are separate budgets: a balanced damage bonus
        // applies to both sides and is deliberately smaller than a single-sided one, so comparing a
        // balanced EPIC against a Light RARE would read as a violation when it is the design.
        record Stat(ArtifactEffectType type, String element) {
        }
        Map<Stat, Map<EquipmentRarity, List<Double>>> byStat = new HashMap<>();
        for (ArtifactProfileSource.Profile p : profiles.values()) {
            if (p.id().equals(DOCUMENTED_PER_ELEMENT_OUTLIER)) continue;
            for (String effectId : p.effectIds()) {
                ArtifactEffect effect = ArtifactEffectRegistry.get(effectId);
                assertNotNull(effect, p.id() + " claims the effect id '" + effectId + "', which the "
                        + "registry does not know. Unknown ids are logged at warn level and dropped, so "
                        + "the item would ship wearable and doing nothing it advertises.");
                byStat.computeIfAbsent(new Stat(effect.type(), effect.element()), k -> new HashMap<>())
                        .computeIfAbsent(p.built().rarity(), k -> new ArrayList<>())
                        .add(effect.value());
            }
        }

        int comparisons = 0;
        for (Map.Entry<Stat, Map<EquipmentRarity, List<Double>>> entry : byStat.entrySet()) {
            List<EquipmentRarity> present = new ArrayList<>(entry.getValue().keySet());
            present.sort(java.util.Comparator.comparingInt(EquipmentRarity::ordinal));
            for (int i = 0; i + 1 < present.size(); i++) {
                EquipmentRarity lower = present.get(i);
                EquipmentRarity higher = present.get(i + 1);
                double strongestLow = entry.getValue().get(lower).stream()
                        .mapToDouble(Double::doubleValue).max().orElseThrow();
                double weakestHigh = entry.getValue().get(higher).stream()
                        .mapToDouble(Double::doubleValue).min().orElseThrow();
                assertTrue(strongestLow <= weakestHigh, "On " + entry.getKey().type() + " ("
                        + entry.getKey().element() + ") the best " + lower + " grants " + strongestLow
                        + " while the weakest " + higher + " grants only " + weakestHigh
                        + ". A player has no reason to chase the higher rarity for that stat.");
                comparisons++;
            }
        }
        assertTrue(comparisons >= 8, "Only " + comparisons + " rarity comparisons were made, which is "
                + "fewer than the registry supports. The grouping above has probably stopped matching "
                + "the effect ids, so this test would pass on almost no data.");

        // The one exemption, justified rather than waved through: the outlier's per-element figure is
        // higher than some EPIC's, but every such EPIC spends its budget across two elements and ends up
        // with a larger total. If that stops being true the exemption is no longer defensible.
        ArtifactProfileSource.Profile outlier = profiles.get(DOCUMENTED_PER_ELEMENT_OUTLIER);
        assertNotNull(outlier, DOCUMENTED_PER_ELEMENT_OUTLIER + " is gone from the registry. Delete the "
                + "exemption above rather than leaving it to silently excuse nothing.");
        assertEquals(EquipmentRarity.RARE, outlier.built().rarity(),
                DOCUMENTED_PER_ELEMENT_OUTLIER + " is no longer RARE, so it is no longer an exception "
                        + "to anything. Remove the exemption and let it be compared like the rest.");
        double outlierTotal = totalDamageBonus(outlier);
        boolean exemptionStillNeeded = false;
        for (ArtifactProfileSource.Profile p : profiles.values()) {
            if (p.built().rarity().ordinal() <= EquipmentRarity.RARE.ordinal()) continue;
            for (String effectId : p.effectIds()) {
                ArtifactEffect effect = ArtifactEffectRegistry.get(effectId);
                if (effect == null || effect.type() != ArtifactEffectType.DAMAGE_BONUS) continue;
                if (!effect.element().equals("darkness") || effect.value() >= 0.12) continue;
                exemptionStillNeeded = true;
                assertTrue(totalDamageBonus(p) > outlierTotal, p.id() + " is " + p.built().rarity()
                        + " and grants " + effect.value() + " Dark damage against "
                        + DOCUMENTED_PER_ELEMENT_OUTLIER + "'s 0.12, and its total damage bonus of "
                        + totalDamageBonus(p) + " is not larger either. The exemption above rested on "
                        + "these items trading a bigger per-element share for a second element; that no "
                        + "longer holds, so one of the two rarities is now wrong.");
            }
        }
        assertTrue(exemptionStillNeeded, "Nothing is out of order any more, so the exemption for "
                + DOCUMENTED_PER_ELEMENT_OUTLIER + " excuses nothing. Delete it and the branch above, "
                + "and let every profile be compared.");
    }

    @Test
    @DisplayName("No starter out-sustains or out-mitigates the artifacts it is meant to lead to")
    void noStarterOutperformsTheArtifactsItLeadsTo() throws IOException {
        Map<String, ArtifactProfileSource.Profile> profiles = ArtifactProfileSource.profiles();
        Set<String> starters = starterIds();

        // Healing is compared as a rate, not as an amount. A smaller heal on a shorter cooldown can
        // easily beat a larger one, and only the rate says which is actually stronger.
        Map<String, Double> weakestEstablished = new HashMap<>();
        for (ArtifactProfileSource.Profile p : profiles.values()) {
            if (starters.contains(p.id())) continue;
            if (p.built().rarity().ordinal() < EquipmentRarity.RARE.ordinal()) continue;
            for (ArtifactProfileSource.Heal heal : p.heals()) {
                weakestEstablished.merge(heal.trigger(), rate(heal), Math::min);
            }
        }
        assertFalse(weakestEstablished.isEmpty(), "No non-starter RARE-or-above artifact heals at all, "
                + "so there is nothing to compare the starters against.");

        int compared = 0;
        for (String id : starters) {
            for (ArtifactProfileSource.Heal heal : profiles.get(id).heals()) {
                Double established = weakestEstablished.get(heal.trigger());
                if (established == null) continue;
                assertTrue(rate(heal) <= established, id + " heals " + heal.amount() + " every "
                        + heal.cooldownTicks() + " ticks on " + heal.trigger() + " — a rate of "
                        + rate(heal) + " — against " + established + " for the weakest established "
                        + "RARE-or-above artifact on the same trigger. A starter must not be the better "
                        + "sustain item.");
                compared++;
            }
        }
        assertTrue(compared >= 2, "Only " + compared + " starter heals were compared. The starter line "
                + "ships with sustain on both sides, so this test should be looking at more than one.");

        // Incoming-damage mitigation: a larger factor is a gentler cut, so the starter must carry the
        // largest factor of any artifact that mitigates at all.
        double gentlest = Double.MIN_VALUE;
        double harshestNonStarter = Double.MAX_VALUE;
        for (ArtifactProfileSource.Profile p : profiles.values()) {
            for (double factor : p.factors()) {
                if (factor >= 1.0) continue;  // an offensive multiplier, not mitigation
                if (starters.contains(p.id())) {
                    gentlest = Math.max(gentlest, factor);
                } else {
                    harshestNonStarter = Math.min(harshestNonStarter, factor);
                }
            }
        }
        assertTrue(gentlest > 0.0, "No starter artifact mitigates damage, so concord_seal has lost its "
                + "mechanic and the balanced line has no RARE payoff.");
        assertTrue(harshestNonStarter < Double.MAX_VALUE, "No established artifact mitigates damage.");
        assertTrue(gentlest > harshestNonStarter, "A starter cuts incoming damage to " + gentlest
                + " where the established artifacts cut it to " + harshestNonStarter
                + ". A larger factor is a weaker effect, so the starter must be the larger of the two.");
    }

    // ===== identity =====

    @Test
    @DisplayName("Every starter's effect answers to its own name")
    void everyStarterEffectAnswersToItsName() throws IOException {
        Map<String, ArtifactProfileSource.Profile> profiles = ArtifactProfileSource.profiles();

        // The element an item's damage carries has to be the side it belongs to. A Light artifact
        // granting Dark damage would still gate, tooltip and score as Light while playing as Dark.
        Map<Affinity, String> element = Map.of(Affinity.LIGHT, "light", Affinity.DARK, "darkness",
                Affinity.BALANCED, "balanced");
        for (Affinity side : STARTERS.keySet()) {
            for (String id : STARTERS.get(side).values()) {
                ArtifactProfileSource.Profile p = profiles.get(id);
                for (String effectId : p.effectIds()) {
                    ArtifactEffect effect = ArtifactEffectRegistry.get(effectId);
                    assertNotNull(effect, id + " claims unknown effect '" + effectId + "'");
                    if (effect.type() != ArtifactEffectType.DAMAGE_BONUS) continue;
                    assertEquals(element.get(side), effect.element(), id + " is a " + side
                            + " artifact whose damage bonus is scoped to " + effect.element() + ".");
                }
            }
        }

        // Named claims, one per item. Each is the item's fantasy stated as a mechanic, and each is
        // hardcoded on purpose: derived from the registry it would pass no matter what the registry said.
        assertTrue(profiles.get("dawn_ember").heals().isEmpty()
                        && profiles.get("dawn_ember").factors().isEmpty(),
                "Dawn Ember is the first warmth of a sunrise kept in a clay bead — one small bonus and "
                        + "nothing else. A mechanic on it makes the COMMON rung a destination.");

        // The two Uncommons are deliberate mirrors: the pilgrim's road costs you, so the charm answers
        // being hurt, while a coin left on a grave is collected when something dies. Same shape, opposite
        // trigger — which is what stops the two sides playing identically.
        ArtifactProfileSource.Heal charm = profiles.get("pilgrims_charm").healOn("DAMAGE_TAKEN");
        assertNotNull(charm, "Pilgrim's Charm no longer mends when its wearer is hurt, which was the "
                + "whole reading of a charm carried for a road that costs you something.");
        ArtifactProfileSource.Heal token = profiles.get("grave_token").healOn("KILL");
        assertNotNull(token, "Grave Token no longer pays out on a kill. A coin left on a grave is "
                + "collected by something dying, not by its owner being hit.");
        assertNull(profiles.get("pilgrims_charm").healOn("KILL"),
                "Pilgrim's Charm now also heals on a kill, which makes it Grave Token with a different "
                        + "name and collapses the mirror the two Uncommons were built as.");
        assertNull(profiles.get("grave_token").healOn("DAMAGE_TAKEN"),
                "Grave Token now also heals when hurt, collapsing the mirror.");

        // The two side Rares are rites: each puts its own element on what it touches, which is the first
        // time a starter build can reach the element reaction matrix through melee alone.
        assertTrue(profiles.get("reliquary_candle").declaration().contains("applyElementOnHit(ElementIds.LIGHT"),
                "Reliquary Candle no longer leaves Light on what it touches. A lit candle putting real "
                        + "Light on its target is the reason this item is the Light line's payoff.");
        assertTrue(profiles.get("gravewake_censer").declaration().contains("applyElementOnHit(ElementIds.DARKNESS"),
                "Gravewake Censer no longer leaves Darkness on what it touches.");
        assertTrue(profiles.get("gravewake_censer").declaration().contains("minecraft:weakness"),
                "Gravewake Censer no longer weakens what it censes. A funeral rite diminishes; it does "
                        + "not strike, which is why this is Weakness and not bonus damage.");
        assertTrue(profiles.get("gravewake_censer").factors().isEmpty(),
                "Gravewake Censer has gained a damage multiplier. A censer swung over the dead is not "
                        + "a weapon — the Dark line's aggression belongs on the relics, not on the rite.");

        // The balanced line reads a level needle literally: nothing shoves it off true, and a treaty is
        // worth something only under pressure.
        assertTrue(profiles.get("equinox_compass").effectIds().stream()
                        .map(ArtifactEffectRegistry::get)
                        .anyMatch(e -> e != null && e.type() == ArtifactEffectType.KNOCKBACK_RESIST),
                "Equinox Compass no longer resists knockback, which was its needle resting level read "
                        + "as a mechanic.");
        assertTrue(profiles.get("concord_seal").declaration().contains("HealthBelowCondition"),
                "Concord Seal's mitigation is no longer conditioned on being pressed. A treaty between "
                        + "two powers that hate each other matters under pressure; unconditional, it is "
                        + "just a defensive number.");
    }

    @Test
    @DisplayName("Commons carry one small bonus, and only the Rares carry a mechanic or a curse")
    void powerShapeMatchesTheRarityRung() throws IOException {
        Map<String, ArtifactProfileSource.Profile> profiles = ArtifactProfileSource.profiles();

        for (Affinity side : STARTERS.keySet()) {
            ArtifactProfileSource.Profile common =
                    profiles.get(STARTERS.get(side).get(EquipmentRarity.COMMON));
            assertEquals(1, common.effectIds().size(), common.id() + " carries "
                    + common.effectIds().size() + " bonuses. A Common is one small bonus.");
            assertTrue(common.heals().isEmpty() && common.factors().isEmpty(),
                    common.id() + " carries a triggered mechanic. Those belong further up the ladder — "
                            + "a Common with a mechanic is the rung nobody needs to leave.");

            ArtifactProfileSource.Profile rare =
                    profiles.get(STARTERS.get(side).get(EquipmentRarity.RARE));
            assertFalse(rare.heals().isEmpty() && rare.factors().isEmpty()
                            && !rare.declaration().contains("addEquipmentEffect"),
                    rare.id() + " carries no triggered effect at all, so the top of the starter ladder "
                            + "is only a bigger number than the rung below it.");
        }

        // A curse is a RARE-and-above tradeoff. Putting one on a starter would make the bottom rung a
        // decision, which is the opposite of what it is for.
        for (Affinity side : STARTERS.keySet()) {
            for (EquipmentRarity rarity : List.of(EquipmentRarity.COMMON, EquipmentRarity.UNCOMMON)) {
                ArtifactProfileSource.Profile p = profiles.get(STARTERS.get(side).get(rarity));
                assertFalse(p.cursed(), p.id() + " carries a curse at " + rarity + ". The first two "
                        + "rungs exist to be picked up without thinking about them.");
            }
        }
    }

    // ===== wiring =====

    @Test
    @DisplayName("Every starter is registered, crafted one at a time, slotted, modelled and named")
    void everyStarterIsRegisteredWiredAndNamed() throws IOException {
        String modItems = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "registry", "ModItems.java"));
        String lang = Files.readString(Path.of("src", "main", "resources", "assets", "duality", "lang",
                "en_us.json"));

        for (String id : starterIds()) {
            assertTrue(modItems.contains("ITEMS.register(\"" + id + "\""),
                    id + " has a profile in the artifact registry but no item registered for it, so "
                            + "nothing in the game can hold it.");
            assertTrue(lang.contains("\"item.duality." + id + "\""),
                    id + " has no en_us entry and would show as item.duality." + id + " in the tooltip.");
            for (Path resource : List.of(
                    Path.of("src", "main", "resources", "assets", "duality", "models", "item", id + ".json"),
                    Path.of("src", "main", "resources", "assets", "duality", "textures", "item", id + ".png"),
                    Path.of("src", "main", "resources", "data", "duality", "recipes", id + ".json"))) {
                assertTrue(Files.exists(resource), "Missing shipped resource: " + resource);
            }

            // Every Duality equipment recipe outputs one item. An absent count means one.
            String recipe = Files.readString(Path.of("src", "main", "resources", "data", "duality",
                    "recipes", id + ".json"));
            Matcher count = Pattern.compile("\"count\"\\s*:\\s*(\\d+)").matcher(recipe);
            if (count.find()) {
                assertEquals("1", count.group(1), id + "'s recipe outputs " + count.group(1)
                        + " items. Duality equipment is crafted one at a time.");
            }
        }

        // Curios slots. All nine are artifacts; the six below RARE are also listed in one secondary slot
        // so that wearing a pair to build alignment does not spend the three artifact slots the RARE
        // payoff wants. The three RARE ones are deliberately artifact-only — spending the slot is the
        // cost of the payoff.
        Map<String, List<String>> slots = curiosSlots();
        for (String id : starterIds()) {
            List<String> tags = slots.getOrDefault(id, List.of());
            assertTrue(tags.contains("duality_artifact"), id + " is not in the duality_artifact Curios "
                    + "tag, so it cannot be equipped at all and its alignment weight can never count.");
        }
        for (Affinity side : STARTERS.keySet()) {
            for (EquipmentRarity rarity : List.of(EquipmentRarity.COMMON, EquipmentRarity.UNCOMMON)) {
                String id = STARTERS.get(side).get(rarity);
                assertEquals(2, slots.get(id).size(), id + " sits in " + slots.get(id) + ". A sub-RARE "
                        + "starter needs exactly one secondary slot besides duality_artifact, or "
                        + "wearing the pair costs the artifact slots their payoff needs.");
            }
            String rare = STARTERS.get(side).get(EquipmentRarity.RARE);
            assertEquals(List.of("duality_artifact"), slots.get(rare), rare + " sits in " + slots.get(rare)
                    + ". The RARE payoff is meant to spend an artifact slot; a secondary slot would let "
                    + "a player wear all three of a line for free.");
        }
    }

    // ===== helpers =====

    /**
     * The lowest score at which the shipped gate stops refusing this profile, or 0 if it never refuses.
     *
     * <p>Found by asking {@code validateEquipment} rather than by restating its table, so the thresholds
     * this test reasons about are the ones the game enforces. Dominance is set to BALANCED because
     * dominance is a separate refusal — it blocks a side outright regardless of score, and mixing the two
     * would make a dominance rejection look like a missing threshold.
     */
    private static int lowestScoreThatOpens(ArtifactProfileSource.Profile profile) {
        Affinity side = profile.built().affinity();
        UUID pid = UUID.randomUUID();
        AlignmentManager.setClientDominance(pid, AlignmentManager.Dominance.BALANCED);
        PlayerAlignmentData data = AlignmentManager.get(pid);
        for (int score = 0; score <= SCORE_PROBE_CEILING; score++) {
            data.setScores(side == Affinity.LIGHT ? score : 0, side == Affinity.DARK ? score : 0, 0, 0);
            if (AlignmentManager.validateEquipment(pid, profile.built()) == null) return score;
        }
        throw new AssertionError(profile.id() + " is refused at every score up to "
                + SCORE_PROBE_CEILING + ", which is twice MYTHIC's requirement. It cannot be equipped.");
    }

    /**
     * The lowest balance score that opens this profile for a player who has committed hard to one side.
     *
     * <p>The gate's balanced branch only asks for score once the effective diff is above 15, so an
     * uncommitted player is never refused and there would be no threshold to find. The committed player
     * is the one the branch exists for.
     */
    private static int lowestBalanceScoreThatOpensForACommittedPlayer(ArtifactProfileSource.Profile profile) {
        UUID pid = UUID.randomUUID();
        AlignmentManager.setClientDominance(pid, AlignmentManager.Dominance.BALANCED);
        PlayerAlignmentData data = AlignmentManager.get(pid);
        for (int balance = 0; balance <= SCORE_PROBE_CEILING; balance++) {
            data.setScores(30, 0, balance, 30);
            if (AlignmentManager.validateEquipment(pid, profile.built()) == null) return balance;
        }
        throw new AssertionError(profile.id() + " is refused at every balance score up to "
                + SCORE_PROBE_CEILING + ".");
    }

    private static int sideWeight(AlignmentWeight weight, Affinity side) {
        return side == Affinity.LIGHT ? weight.light() : weight.dark();
    }

    /** The single damage bonus a starter carries. Every one of the nine carries exactly one. */
    private static double damageBonus(ArtifactProfileSource.Profile profile) {
        List<Double> found = profile.effectIds().stream()
                .map(ArtifactEffectRegistry::get)
                .filter(e -> e != null && e.type() == ArtifactEffectType.DAMAGE_BONUS)
                .map(ArtifactEffect::value)
                .toList();
        assertEquals(1, found.size(), profile.id() + " carries " + found.size() + " damage bonuses. "
                + "The starter ladder is compared line by line, which needs exactly one per item.");
        return found.get(0);
    }

    /** Every damage bonus on a profile, summed — the figure that spans multi-element items. */
    private static double totalDamageBonus(ArtifactProfileSource.Profile profile) {
        return profile.effectIds().stream()
                .map(ArtifactEffectRegistry::get)
                .filter(e -> e != null && e.type() == ArtifactEffectType.DAMAGE_BONUS)
                .mapToDouble(ArtifactEffect::value)
                .sum();
    }

    /** Health per tick, which is the only fair way to compare two heals on different cooldowns. */
    private static double rate(ArtifactProfileSource.Heal heal) {
        assertTrue(heal.cooldownTicks() > 0, "A heal with no cooldown would fire every tick.");
        return heal.amount() / heal.cooldownTicks();
    }

    /** Which Curios tags list each item, by item id. */
    private static Map<String, List<String>> curiosSlots() throws IOException {
        Path dir = Path.of("src", "main", "resources", "data", "curios", "tags", "items");
        Map<String, List<String>> slots = new LinkedHashMap<>();
        try (var files = Files.list(dir)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                String tag = file.getFileName().toString().replace(".json", "");
                Matcher m = Pattern.compile("\"duality:([a-z0-9_]+)\"")
                        .matcher(Files.readString(file));
                while (m.find()) {
                    slots.computeIfAbsent(m.group(1), k -> new ArrayList<>()).add(tag);
                }
            }
        }
        assertFalse(slots.isEmpty(), "No Curios tags were read from " + dir);
        return slots;
    }
}
