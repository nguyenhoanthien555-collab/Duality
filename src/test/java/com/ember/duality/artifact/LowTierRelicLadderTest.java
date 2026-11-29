package com.ember.duality.artifact;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.PlayerAlignmentData;
import com.ember.duality.artifact.effect.ArtifactEffectRegistry;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The relic line's bottom rung — the same claim {@code StarterArtifactLadderTest} makes for the
 * artifact line, held against the real profiles.
 *
 * <p>Every relic in the registry shipped at EPIC or above, which made the relic Curios slot a slot
 * you either already deserved or never touched: a player at zero alignment has no relic they can
 * earn that builds toward the first EPIC's weight. Six items were added — a COMMON and an UNCOMMON
 * on each of Light, Dark and Balance — and this suite pins the three properties that make them a
 * rung rather than six filler drops.
 *
 * <p>Profiles are loaded by calling {@code onCommonSetup(null)} directly, the same trick
 * {@code ColossusRelicMechanicTest} and {@code LegendaryMythicTierContractTest} use: the
 * registrations are plain statics and the one Forge lifecycle object the method signature wants is
 * never dereferenced.
 */
class LowTierRelicLadderTest {

    /**
     * The six low-tier relics, by side and rarity.
     *
     * <p>Written out rather than derived from the registry, for the same reason the starter test
     * writes its nine out: a roster computed from the same file it checks would still pass after
     * all six were deleted.
     */
    private static final Map<Affinity, Map<String, String>> RUNG = Map.of(
            Affinity.LIGHT, Map.of("COMMON", "kindled_wick", "UNCOMMON", "morning_censer"),
            Affinity.DARK, Map.of("COMMON", "umbra_mote", "UNCOMMON", "dirge_bell"),
            Affinity.BALANCED, Map.of("COMMON", "level_stone", "UNCOMMON", "wayfarers_knot"));

    private static Set<String> rungIds() {
        Set<String> ids = new LinkedHashSet<>();
        RUNG.values().forEach(byRarity -> ids.addAll(byRarity.values()));
        return ids;
    }

    /** No score is ever asked for above MYTHIC's 32; 64 is twice the ceiling. */
    private static final int SCORE_PROBE_CEILING = 64;

    @BeforeAll
    static void loadProfiles() {
        ArtifactEffectRegistry.onCommonSetup(null);
    }

    // ===== the rung, and whether it can be climbed =====

    /**
     * The rung exists on all three sides at both rarities, and the relic registry has nothing
     * below COMMON — the gap this phase set out to close is closed, and not by moving it.
     */
    @Test
    @DisplayName("Each side has a Common and an Uncommon relic, and nothing sits below Common")
    void theLowRungExistsOnAllThreeSides() {
        for (Affinity side : RUNG.keySet()) {
            for (String rarity : List.of("COMMON", "UNCOMMON")) {
                String id = RUNG.get(side).get(rarity);
                RelicProfile profile = RelicRegistry.get(
                        new net.minecraft.resources.ResourceLocation("duality", id));
                assertNotNull(profile, "The registry no longer declares " + id + ", the " + side
                        + " " + rarity + " relic rung. That side's relic ladder loses its bottom.");
                assertEquals(rarity, profile.getRarity(), id + " changed rarity.");
                assertEquals(side, profile.affinity(), id + " resolved to affinity " + profile
                        .affinity() + ". The weight is what decides which score it builds.");
            }
        }

        for (RelicProfile relic : RelicRegistry.getAll()) {
            assertTrue(!relic.getRarity().equals("COMMON") || RUNG.get(Affinity.LIGHT)
                    .containsValue(relic.getRelicId().getPath())
                    || RUNG.get(Affinity.DARK).containsValue(relic.getRelicId().getPath())
                    || RUNG.get(Affinity.BALANCED).containsValue(relic.getRelicId().getPath()),
                    relic.getName() + " is a COMMON relic this suite does not know about. Update "
                            + "the roster with intent: the census counts, and a COMMON is a strong "
                            + "claim about the shape of the relic line.");
        }
    }

    /**
     * A COMMON relic must be equippable from zero alignment, or it cannot be how alignment is
     * earned — the same tautology the starter artifacts pinned. Probed against the shipped gate,
     * not a copy of its table.
     */
    @Test
    @DisplayName("A player at zero alignment can wear every low-tier relic")
    void theLowRungIsReachableFromZero() {
        for (String id : rungIds()) {
            RelicProfile profile = RelicRegistry.get(
                    new net.minecraft.resources.ResourceLocation("duality", id));
            UUID pid = UUID.randomUUID();
            AlignmentManager.setClientDominance(pid, AlignmentManager.Dominance.BALANCED);
            PlayerAlignmentData data = AlignmentManager.get(pid);
            data.setScores(0, 0, 0, 0);
            assertTrue(AlignmentManager.validateEquipment(pid, profile) == null,
                    id + " is refused at zero alignment, so it cannot be the bottom of the relic "
                            + "ladder it is supposed to open.");
        }
    }

    // ===== power ordering =====

    /**
     * COMMON is strictly under UNCOMMON on the damage line, and both sit strictly under the EPIC
     * tier's minimum. The EPIC relics grant 0.10-0.12 on their line, so 0.03 / 0.06 keeps the
     * entire rung under every rarity above it — no low-rarity relic outperforms a high-rarity one
     * on the same stat, the ordering {@code StarterArtifactLadderTest} pins for artifacts.
     */
    @Test
    @DisplayName("The damage line climbs COMMON < UNCOMMON < EPIC, strictly")
    void theDamageLineClimbsStrictly() {
        Map<String, Double> epicLine = new TreeMap<>();
        for (RelicProfile relic : RelicRegistry.getAll()) {
            if ("EPIC".equals(relic.getRarity())) {
                epicLine.put(relic.getName(), relicDamageLine(relic));
            }
        }
        double weakestEpic = epicLine.values().stream().mapToDouble(Double::doubleValue).min()
                .orElseThrow(() -> new AssertionError("No EPIC relic carries a damage line"));

        for (Affinity side : RUNG.keySet()) {
            double common = relicDamageLine(profile(RUNG.get(side).get("COMMON")));
            double uncommon = relicDamageLine(profile(RUNG.get(side).get("UNCOMMON")));
            assertTrue(common > 0.0, side + "'s COMMON relic grants no damage line at all.");
            assertTrue(common < uncommon, side + ": " + common + " at COMMON is not below "
                    + uncommon + " at UNCOMMON.");
            assertTrue(uncommon < weakestEpic, side + "'s UNCOMMON grants " + uncommon + " which "
                    + "is not below the weakest EPIC's " + weakestEpic
                    + ". A low-rarity relic must not outperform the tier above it.");
        }
    }

    /**
     * The COMMONs are one small bonus and nothing else — the shape the starter artifacts' own test
     * pins, applied to the family where a mechanic at COMMON would make the bottom rung a
     * destination rather than a rung.
     */
    @Test
    @DisplayName("COMMONs carry one effect; only the UNCOMMONs carry a mechanic")
    void powerShapeMatchesTheRarityRung() {
        for (Affinity side : RUNG.keySet()) {
            RelicProfile common = profile(RUNG.get(side).get("COMMON"));
            assertEquals(1, common.getEquipmentEffects().size(), common.getName() + " carries "
                    + common.getEquipmentEffects().size() + " effects. A COMMON is one small bonus.");
            assertTrue(common.getEquipmentEffects().get(0).typeId()
                            .equals(ElementDamageEffectType.ID),
                    common.getName() + "'s one effect is not the damage line, so the COMMON rung "
                            + "has a mechanic on it.");

            RelicProfile uncommon = profile(RUNG.get(side).get("UNCOMMON"));
            assertEquals(2, uncommon.getEquipmentEffects().size(), uncommon.getName() + " carries "
                    + uncommon.getEquipmentEffects().size() + " effects. An UNCOMMON is the damage "
                    + "line plus exactly one mechanic.");
            assertTrue(uncommon.getEquipmentEffects().stream()
                            .filter(e -> !e.typeId().equals(ElementDamageEffectType.ID))
                            .count() == 1,
                    uncommon.getName() + " carries more than one non-damage effect.");
        }
    }

    /**
     * The UNCOMMON mechanic is gated — a trigger the player performs, a condition, or a cooldown —
     * because an ungated mechanic is an unconditional bonus with extra steps, the same clause the
     * LEGENDARY contract enforces on the tier above.
     */
    @Test
    @DisplayName("Every UNCOMMON mechanic is gated by something the player controls")
    void uncommonMechanicsAreGated() {
        for (Affinity side : RUNG.keySet()) {
            RelicProfile uncommon = profile(RUNG.get(side).get("UNCOMMON"));
            for (EquipmentEffect effect : uncommon.getEquipmentEffects()) {
                if (effect.typeId().equals(ElementDamageEffectType.ID)) continue;
                assertTrue(!effect.conditions().isEmpty() || effect.cooldownTicks() > 0
                                || effect.trigger() == EquipmentTrigger.ATTACK
                                || effect.trigger() == EquipmentTrigger.DAMAGE_TAKEN,
                        uncommon.getName() + "'s mechanic (" + effect.typeId().getPath() + " on "
                                + effect.trigger() + ") has no gate. A mechanic that fires "
                                + "unconditionally is a stat with extra steps.");
            }
        }
    }

    // ===== identity =====

    /**
     * Each UNCOMMON's mechanic answers its own name, pinned as a source claim the way the starter
     * test pins gravewake_censer's Weakness: hardcoded, because derived from the registry it would
     * pass no matter what the registry said.
     *
     * <p>Morning Censer leaves Light on what it passes (the weak draft of Celestial Core's
     * application); Dirge Bell tolls Weakness on what it strikes (the small sibling of Gravewake
     * Censer's shape); Wayfarer's Knot answers being struck while travelling, which is a crossing
     * cord refusing to be thrown off.
     */
    @Test
    @DisplayName("Every UNCOMMON mechanic answers to its own name")
    void everyUncommonMechanicAnswersToItsName() throws IOException {
        String source = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "artifact", "effect", "ArtifactEffectRegistry.java"));

        assertTrue(source.contains("morning_censer\")") && source
                        .contains("applyElementOnHit(ElementIds.LIGHT, 60, 1, 60"),
                "Morning Censer no longer leaves a trace of Light on what it strikes. A censer "
                        + "swung at first light putting real Light on its target is the reason this "
                        + "item exists; the 60-tick duration is what keeps it the weak draft of "
                        + "Celestial Core's 120.");
        assertTrue(source.contains("dirge_bell\")") && source
                        .contains("\"minecraft:weakness\", 40, 0"),
                "Dirge Bell no longer weakens what it tolls for. A funeral bell diminishes; it "
                        + "does not strike.");
        assertTrue(source.contains("wayfarers_knot\")") && source
                        .contains("selfEffectOn(EquipmentTrigger.DAMAGE_TAKEN, \"minecraft:speed\", 40"),
                "Wayfarer's Knot no longer recovers footing when its wearer is struck. Two cords "
                        + "crossing is a knot that refuses to be thrown off, not a stat.");
    }

    // ===== wiring =====

    /**
     * Every low-tier relic is registered, named, modelled, animated, crafted one at a time, and
     * slotted exactly like the starters: duality_relic plus one secondary slot, so wearing the
     * pair to build score does not spend slots the EPIC payoff wants.
     */
    @Test
    @DisplayName("Every low-tier relic is registered, crafted one at a time, slotted and named")
    void everyLowTierRelicIsWired() throws IOException {
        String modItems = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "registry", "ModItems.java"));
        String lang = Files.readString(Path.of("src", "main", "resources", "assets", "duality",
                "lang", "en_us.json"));

        for (String id : rungIds()) {
            assertTrue(modItems.contains("ITEMS.register(\"" + id + "\""),
                    id + " has a profile but no item registered for it.");
            assertTrue(lang.contains("\"item.duality." + id + "\""),
                    id + " has no en_us entry and would show as item.duality." + id + ".");
            for (Path resource : List.of(
                    Path.of("src", "main", "resources", "assets", "duality", "models", "item", id + ".json"),
                    Path.of("src", "main", "resources", "assets", "duality", "textures", "item", id + ".png"),
                    Path.of("src", "main", "resources", "assets", "duality", "textures", "item", id + ".png.mcmeta"),
                    Path.of("src", "main", "resources", "data", "duality", "recipes", id + ".json"))) {
                assertTrue(Files.exists(resource), "Missing shipped resource: " + resource);
            }

            String recipe = Files.readString(Path.of("src", "main", "resources", "data", "duality",
                    "recipes", id + ".json"));
            Matcher count = Pattern.compile("\"count\"\\s*:\\s*(\\d+)").matcher(recipe);
            if (count.find()) {
                assertEquals("1", count.group(1), id + "'s recipe outputs " + count.group(1)
                        + " items. Duality equipment is crafted one at a time.");
            }
        }

        // Curios slots: every low-tier relic in duality_relic plus exactly one secondary.
        Map<String, List<String>> slots = curiosSlots();
        for (String id : rungIds()) {
            List<String> tags = slots.getOrDefault(id, List.of());
            assertTrue(tags.contains("duality_relic"), id + " is not in the duality_relic Curios "
                    + "tag, so it cannot be equipped at all.");
            assertEquals(2, tags.size(), id + " sits in " + tags + ". A sub-EPIC relic needs "
                    + "exactly one secondary slot besides duality_relic — the same convention the "
                    + "sub-RARE starters follow — or wearing the pair costs slots the EPIC payoff "
                    + "needs.");
        }
    }

    /**
     * The UNCOMMON artifact row is closed at 2/2/2 — the parity claim this phase was asked for,
     * held against the real profiles rather than a written-out roster.
     *
     * <p>Counted by alignment weight rather than by the authored affinity token, because the
     * weight is what builds score: ancient_memory authors {@code "neutral"} but carries
     * {@code of(0, 0, 5)}, which pulls five Balance — it is a balanced item for every purpose the
     * ladder serves, and the census this phase planned from counted it that way.
     */
    @Test
    @DisplayName("The UNCOMMON artifact row is 2 light, 2 dark, 2 balanced")
    void theUncommonArtifactRowIsEven() {
        Map<Affinity, Long> bySide = new LinkedHashMap<>();
        for (com.ember.duality.artifact.ArtifactProfile artifact
                : com.ember.duality.artifact.ArtifactRegistry.getAll()) {
            if (!"UNCOMMON".equals(artifact.rarity().name())) continue;
            bySide.merge(artifact.alignmentWeight().affinity(), 1L, Long::sum);
        }
        assertEquals(2L, bySide.getOrDefault(Affinity.LIGHT, 0L), "Light UNCOMMON artifacts: "
                + bySide.getOrDefault(Affinity.LIGHT, 0L) + ". The row was closed at 2/2/2.");
        assertEquals(2L, bySide.getOrDefault(Affinity.DARK, 0L), "Dark UNCOMMON artifacts: "
                + bySide.getOrDefault(Affinity.DARK, 0L) + ".");
        assertEquals(2L, bySide.getOrDefault(Affinity.BALANCED, 0L), "Balanced UNCOMMON artifacts: "
                + bySide.getOrDefault(Affinity.BALANCED, 0L) + ".");
    }

    // ===== helpers =====

    private static RelicProfile profile(String id) {
        RelicProfile profile = RelicRegistry.get(
                new net.minecraft.resources.ResourceLocation("duality", id));
        assertNotNull(profile, id + " is not registered");
        return profile;
    }

    /** The single element-typed damage line every low-tier relic carries exactly one of. */
    private static double relicDamageLine(RelicProfile relic) {
        List<Double> lines = relic.getEquipmentEffects().stream()
                .filter(e -> e.typeId().equals(ElementDamageEffectType.ID))
                .map(e -> {
                    double value = e.params().getDouble("value", -1.0);
                    assertTrue(value >= 0.0, relic.getName() + "'s damage line carries "
                            + "no numeric value.");
                    return value;
                })
                .toList();
        assertEquals(1, lines.size(), relic.getName() + " carries " + lines.size()
                + " damage lines. The ladder is compared line by line, which needs exactly one.");
        return lines.get(0);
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
                    slots.computeIfAbsent(m.group(1), k -> new java.util.ArrayList<>()).add(tag);
                }
            }
        }
        return slots;
    }
}
