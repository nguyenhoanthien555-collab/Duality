package com.ember.duality.equipment;

import com.ember.duality.artifact.ArtifactProfile;
import com.ember.duality.artifact.ArtifactRegistry;
import com.ember.duality.artifact.RelicProfile;
import com.ember.duality.artifact.RelicRegistry;
import com.ember.duality.artifact.effect.ArtifactEffectRegistry;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;
import com.ember.duality.equipment.effect.builtin.HealWearerEffectType;
import com.ember.duality.equipment.effect.builtin.ManaRestoreEffectType;
import com.ember.duality.equipment.effect.builtin.MobEffectApplyType;
import com.ember.duality.equipment.effect.builtin.StackingProcEffectType;
import com.ember.duality.equipment.effect.builtin.ThresholdWardEffectType;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The family identities of the worn-equipment space — items 12 through 15 of the rework brief,
 * held as contracts rather than as a one-off review.
 *
 * <p>Item 12 asked whether Relic and Artifact are actually different things. The census answer is
 * yes, along three axes at once, and the test below pins each: the two Curios slot families are
 * disjoint sets of items (no item is both), the families use disjoint effect vocabularies (the
 * stat-and-curse vocabulary against the mechanic vocabulary), and the curse — the compensation
 * mechanic that prices an EPIC artifact's stat line — is exclusive to the artifact line. "Avoid an
 * unnecessary architecture redesign" was a constraint on item 12, and the finding is that none is
 * needed: the split is structural, not cosmetic.
 *
 * <p>Item 13 (equipment synergy) and item 14 (alignment × equipment) are verified by the existing
 * suites — the resonance system and its per-set attribute isolation, the three-way exclusion of
 * mixed-pole builds, the equip gate asymmetry — and the one thing this file adds is the
 * philosophy distribution check on item 14: every alignment must have a real roster on both sides
 * of the Curios space, or the philosophy is a label rather than a choice.
 *
 * <p>Item 15 (element × alignment) is the separation the Design Bible states as "ELEMENT = HOW YOU
 * FIGHT, ALIGNMENT = BUILD PHILOSOPHY". The operational form: the element registry's alignment
 * property maps every element into the alignment space (light/dark/neutral), the Element Charm —
 * the element-delivery item — carries <em>no</em> equip restriction of its own, and the alignment
 * gate applies only to the stat families. A Light-dominant player can cast Dark elements; what they
 * cannot do is wear the Dark stat line. That is the separation, and the last test pins it.
 */
class EquipmentFamilyIdentityTest {

    @BeforeAll
    static void loadProfiles() {
        ArtifactEffectRegistry.onCommonSetup(null);
    }

    // ===== ITEM 12: the two families are different things =====

    /**
     * The Curios tag rosters are disjoint: no item is both an artifact and a relic.
     *
     * <p>Read from the shipped tag JSON rather than the registries, because the tag is what Curios
     * actually consults — a profile registered in both registries but tagged for one slot is one
     * family, and an item tagged for both would be a slot-count bug the profile layer could not
     * see.
     */
    @Test
    @DisplayName("No item sits in both the artifact and the relic Curios slot family")
    void theTwoSlotFamiliesAreDisjoint() throws IOException {
        Set<String> artifacts = tagValues("src/main/resources/data/curios/tags/items/duality_artifact.json");
        Set<String> relics = tagValues("src/main/resources/data/curios/tags/items/duality_relic.json");

        assertFalse(artifacts.isEmpty());
        assertFalse(relics.isEmpty());

        Set<String> overlap = new TreeSet<>(artifacts);
        overlap.retainAll(relics);
        assertTrue(overlap.isEmpty(),
                "These items are tagged as both artifact and relic, so the two Curios families are "
                        + "not actually separate: " + overlap);

        // And every tagged id has a profile: a tag entry whose profile is missing would be an item
        // that occupies a slot and does nothing. The Call of God is the one deliberate exception —
        // the primordial bound relic is implemented as its own item class (TheCallOfGodItem) rather
        // than a RelicProfile, and the guide documents it as the 23rd relic-slot item.
        for (String id : artifacts) {
            assertNotNull(ArtifactRegistry.get(ResourceLocation.tryParse(id)),
                    id + " is tagged as an artifact but has no artifact profile");
        }
        for (String id : relics) {
            if (id.equals("duality:the_call_of_god")) {
                continue;
            }
            assertNotNull(RelicRegistry.get(ResourceLocation.tryParse(id)),
                    id + " is tagged as a relic but has no relic profile");
        }
    }

    /**
     * The relic damage-line vocabulary belongs to the relic line.
     *
     * <p>Of the built-in effect types, the ones that implement a mechanic the player works around —
     * a commitment detonation (StackingProc), a defensive reaction (ThresholdWard), a status
     * application (MobEffectApply) — appear on relics. This does not forbid an artifact from ever
     * carrying one (the fire/ice EPIC artifacts legitimately apply elements on hit); what it pins
     * is that the <em>positive</em> element-typed damage percentage — the stat every relic carries
     * as its price anchor — never appears as an artifact's benefit. An artifact granting one would
     * be a relic in the artifact line: the same stat in a cheaper slot family.
     *
     * <p>The one legitimate artifact use of the type is a <em>curse</em> implemented through it:
     * Saint's Broken Halo suppresses its own Light damage after the wearer takes a hit (a negative
     * value, gated on a state the hit writes, declared as the profile's curse). That is the
     * artifact family's pricing mechanism expressed in the engine's vocabulary, not a relic-style
     * damage line, and the sign of the value is exactly what tells them apart.
     */
    @Test
    @DisplayName("The relic damage-line vocabulary stays off the artifact family")
    void theVocabulariesDoNotOverlap() {
        for (ArtifactProfile artifact : ArtifactRegistry.getAll()) {
            for (EquipmentEffect effect : artifact.getEquipmentEffects()) {
                if (!ElementDamageEffectType.ID.equals(effect.typeId())) {
                    continue;
                }
                double value = effect.params().getDouble("value", 0.0);
                if (value > 0.0) {
                    fail(artifact.getDisplayName() + " carries a positive element-typed damage "
                            + "percentage — the relic line's signature stat — in the artifact slot "
                            + "family, so the two families are no longer priced differently");
                }
                assertTrue(artifact.getCurse().toLowerCase().contains("light")
                                || artifact.getCurse().toLowerCase().contains("dark"),
                        artifact.getDisplayName() + " grants a negative element damage line with "
                                + "no matching curse text, so the drawback is undeclared");
            }
        }
    }

    /**
     * The curse is the artifact family's pricing mechanism, and only theirs.
     *
     * <p>Every relic profile is curse-free (verified by the tier-contract suite for the top tiers;
     * this extends it to all of them), while the artifact line carries eight — the resistance
     * penalties and healing penalties that make a stat-stacking item honest. If relics started
     * carrying curses, the two families would converge from the other direction.
     */
    @Test
    @DisplayName("Relics carry no curses; the artifact line prices its power with them")
    void theCurseIsTheArtifactPricingMechanism() {
        TreeMap<String, String> offenders = new TreeMap<>();
        for (RelicProfile relic : RelicRegistry.getAll()) {
            if (!relic.getCurse().isEmpty()) {
                offenders.put(relic.getName(), relic.getCurse());
            }
        }
        assertTrue(offenders.isEmpty(),
                "Relics are priced by rarity and acquisition, not by drawbacks: " + offenders);
        assertTrue(ArtifactRegistry.getAll().stream().anyMatch(a -> !a.getCurse().isEmpty()),
                "The artifact line's curse mechanism has disappeared; the stat family would be "
                        + "free stat stacking with no compensation");
    }

    // ===== ITEM 14: every philosophy is a real roster, not a label =====

    /**
     * Both pole philosophies must have wearable options at the tier where they are worn.
     *
     * <p>The direction brief says LIGHT/DARK/BALANCE are "design directions, not rigid class
     * definitions" — but a direction with no equipment is not a direction. What is pinned is a
     * floor: at least three artifacts and three relics per side, which is roughly the smallest
     * roster that still offers a choice between items of the same philosophy rather than the one
     * item of it. The starter ladder below that (COMMON→UNCOMMON→RARE) is pinned separately by
     * {@code StarterArtifactLadderTest}, which is the stronger claim and already green.
     */
    @Test
    @DisplayName("Every alignment philosophy has a real roster in both worn families")
    void everyPhilosophyIsWearable() {
        for (com.ember.duality.alignment.Affinity side :
                new com.ember.duality.alignment.Affinity[]{com.ember.duality.alignment.Affinity.LIGHT,
                        com.ember.duality.alignment.Affinity.DARK,
                        com.ember.duality.alignment.Affinity.BALANCED}) {
            long artifacts = ArtifactRegistry.getAll().stream()
                    .filter(a -> a.affinity() == side).count();
            long relics = RelicRegistry.getAll().stream()
                    .filter(r -> r.affinity() == side).count();
            assertTrue(artifacts >= 3,
                    "the " + side + " philosophy has only " + artifacts
                            + " artifacts; a direction needs a choice, not a single item");
            assertTrue(relics >= 3,
                    "the " + side + " philosophy has only " + relics + " relics");
        }
    }

    // ===== ITEM 15: element is how you fight, alignment is build philosophy =====

    /**
     * The element registry maps every element into the alignment space, and the mapping is not a
     * degenerate one-side dump.
     *
     * <p>Read from source the way {@code MonsterElementIdentityTest} reads it, because
     * {@code ElementRegistry.onCommonSetup} needs the Forge lifecycle. The census as shipped: five
     * light elements (water, lightning, earth, nature, light), three dark (fire, ice, darkness),
     * one neutral (wind). The assertion is the shape, not the exact roster: both poles must be
     * populated through ordinary elements, or the element system would be decoration on one side
     * of the alignment system.
     */
    @Test
    @DisplayName("Every element carries an alignment, and both poles are populated")
    void everyElementHasAnAlignment() throws IOException {
        String source = Files.readString(Path.of(
                "src/main/java/com/ember/duality/element/ElementRegistry.java"),
                StandardCharsets.UTF_8);
        Pattern block = Pattern.compile(
                "register\\(ElementDefinition\\.builder\\(([^)]+)\\)(.*?)\\.build\\(\\)\\)", Pattern.DOTALL);

        int light = 0;
        int dark = 0;
        int neutral = 0;
        Matcher matcher = block.matcher(source);
        while (matcher.find()) {
            String alignment = null;
            Matcher prop = Pattern.compile("ALIGNMENT_KEY,\\s*ALIGNMENT_(LIGHT|DARK|NEUTRAL)")
                    .matcher(matcher.group(2));
            if (prop.find()) {
                alignment = prop.group(1);
            }
            assertNotNull(alignment, "an element is registered without an ALIGNMENT property; the "
                    + "element-to-alignment mapping must be total");
            switch (alignment) {
                case "LIGHT" -> light++;
                case "DARK" -> dark++;
                case "NEUTRAL" -> neutral++;
            }
        }
        assertTrue(light >= 2 && dark >= 2 && neutral >= 1,
                "both poles of the alignment space need ordinary elements: light=" + light
                        + ", dark=" + dark + ", neutral=" + neutral);
    }

    /**
     * The Element Charm — the element-delivery item — carries no alignment gate of its own.
     *
     * <p>The gate asymmetry is the separation itself: artifacts and relics consult
     * {@code AlignmentManager.isEquippable} on equip (pinned by
     * {@code CurioDeathRetentionTest.equipGateUnchanged}), while the Charm does not, because
     * refusing a Light-dominant player a Dark-element Charm would collapse "how you fight" into
     * "build philosophy" — exactly the conflation item 15 forbids. Asserted on source because the
     * item class cannot be class-initialised headlessly.
     */
    @Test
    @DisplayName("Element Charms carry no equip restriction; alignment gates only the stat families")
    void charmsAreNotAlignmentGated() throws IOException {
        String source = Files.readString(Path.of(
                "src/main/java/com/ember/duality/item/ElementCharmItem.java"),
                StandardCharsets.UTF_8);
        assertFalse(source.contains("isEquippable"),
                "the Charm consults the alignment gate; element choice is how you fight, not build "
                        + "philosophy, and a Light-dominant player must be able to cast Dark elements");
        assertFalse(source.contains("canEquip"),
                "the Charm re-introduced an equip gate through the Curios hook");

        for (String path : new String[]{
                "src/main/java/com/ember/duality/item/ArtifactItem.java",
                "src/main/java/com/ember/duality/item/RelicItem.java"}) {
            String family = Files.readString(Path.of(path), StandardCharsets.UTF_8);
            assertTrue(family.contains("AlignmentManager.isEquippable"),
                    path + " must keep consulting the alignment gate on equip — the gate on the "
                            + "stat families is what makes the Charm's freedom a real separation");
        }
    }

    // ===== helper =====

    private static Set<String> tagValues(String path) throws IOException {
        String json = Files.readString(Path.of(path), StandardCharsets.UTF_8);
        Set<String> values = new TreeSet<>();
        Matcher m = Pattern.compile("\"(duality:[a-z0-9_]+)\"").matcher(json);
        while (m.find()) {
            values.add(m.group(1));
        }
        return values;
    }
}
