package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether any recipe charges a player more copies of a worn artifact than wearing copies is worth.
 *
 * <p>The equipment engine deduplicates by item id, everywhere and deliberately. {@code CuriosPoller
 * .scanAll} returns a {@code Set<ResourceLocation>}, {@code EquipmentEffectEngine.ACTIVE} is keyed
 * {@code UUID -> Set<ResourceLocation>}, and the attribute modifier UUIDs are seeded from
 * {@code itemId + "#" + effectIndex}, so three of the same artifact in three artifact slots collapse
 * to one set entry and one modifier. That is the intended balance rule — bonuses are not meant to
 * multiply — but it has a consequence for crafting: <em>N</em> copies of an artifact are worth
 * exactly one artifact's bonus, so a recipe consuming four of them is spending four times the
 * material for a single item's worth of realised value.
 *
 * <p>Five relic recipes were authored that way. Each used the canonical relic diamond but let the
 * precursor fill all four arm positions, so Relic of Storms cost four Lightning Orbs (+8% universal
 * each, which four of only ever paid once) and returned +12% universal, and Relic of Void cost four
 * Void Crystals (+10% universal) and returned +15%. The direction of the trade was the real problem:
 * it converted artifact-slot pressure into relic-slot value at a rate that made stacking the cheaper
 * item and converting it strictly better than wearing it. All five now match the shape their ten
 * siblings in the same directory already used — two precursors, two of that precursor's own signature
 * material, one Relic Fragment — with no bonus number touched.
 *
 * <p>The cap here is two rather than one because two is that established shape, and because two
 * copies of a precursor is a real cost a player pays once. Three is the point at which the recipe is
 * charging for value the engine will never hand back.
 *
 * <p>Membership comes from the Curios artifact and relic tags, matching
 * {@link EquipmentTooltipIntegrityTest}: those tags are the authoritative slot rosters, they ship as
 * resources so they load headlessly, and the profile table itself is Java that cannot be class-loaded
 * outside ModLauncher. A new artifact added to a tag is covered without anyone editing this file.
 */
class EquipmentRecipeEconomyTest {

    private static final String RECIPES = "data/duality/recipes";

    /**
     * The most copies of a single worn artifact or relic any one recipe may consume.
     *
     * <p>Two is the canonical relic shape. Anything above it charges for stacking the engine does not
     * reward.
     */
    private static final int MAX_PROFILE_COPIES = 2;

    /** Item ids that carry an {@code ArtifactProfile} or {@code RelicProfile}, so wearing them grants effects. */
    private static TreeSet<String> profileItemIds() throws IOException {
        TreeSet<String> ids = tagMembers("data/curios/tags/items/duality_artifact.json");
        ids.addAll(tagMembers("data/curios/tags/items/duality_relic.json"));
        return ids;
    }

    /**
     * How many of each item a recipe consumes, counting duplicates.
     *
     * <p>The shaped case expands the pattern rather than reading the key map, because the key map lists
     * each symbol once no matter how many grid cells use it — which is precisely how four copies of an
     * artifact hid in a recipe that looked, at a glance, like it took one.
     *
     * <p>Only literal {@code item} ingredients are counted. A {@code tag} ingredient names a set rather
     * than an item, and no artifact or relic is reachable through one: the {@code curios:*} tags exist
     * for slot membership and are never used as recipe ingredients.
     */
    private static Map<String, Integer> ingredientCounts(JsonObject recipe) {
        Map<String, Integer> counts = new HashMap<>();
        String type = recipe.has("type") ? recipe.get("type").getAsString() : "";

        if (type.equals("minecraft:crafting_shaped")) {
            JsonObject key = recipe.getAsJsonObject("key");
            if (key == null) {
                return counts;
            }
            for (JsonElement row : recipe.getAsJsonArray("pattern")) {
                for (char symbol : row.getAsString().toCharArray()) {
                    if (symbol == ' ') {
                        continue;
                    }
                    JsonElement ingredient = key.get(String.valueOf(symbol));
                    if (ingredient != null) {
                        count(ingredient, counts);
                    }
                }
            }
            return counts;
        }

        if (type.equals("minecraft:crafting_shapeless")) {
            JsonArray ingredients = recipe.getAsJsonArray("ingredients");
            if (ingredients != null) {
                ingredients.forEach(ingredient -> count(ingredient, counts));
            }
            return counts;
        }

        // Smithing and the two dynamic Duality serialisers. Smithing slots hold one item each; the
        // dynamic recipes carry no data ingredients at all because their matching lives in Java.
        for (String slot : new String[]{"base", "addition", "template", "ingredient"}) {
            JsonElement ingredient = recipe.get(slot);
            if (ingredient != null) {
                count(ingredient, counts);
            }
        }
        return counts;
    }

    /** Adds one occurrence of an ingredient, following a one-of alternatives array if present. */
    private static void count(JsonElement ingredient, Map<String, Integer> counts) {
        if (ingredient.isJsonArray()) {
            // An alternatives array still occupies a single slot, so it consumes one of whichever it
            // matched. Counting every branch would overstate the cost of a recipe nobody can overpay.
            for (JsonElement alternative : ingredient.getAsJsonArray()) {
                count(alternative, counts);
            }
            return;
        }
        if (!ingredient.isJsonObject()) {
            return;
        }
        JsonObject object = ingredient.getAsJsonObject();
        if (object.has("item") && object.get("item").isJsonPrimitive()) {
            counts.merge(object.get("item").getAsString(), 1, Integer::sum);
        }
    }

    @Test
    @DisplayName("No recipe consumes more copies of a worn artifact than the engine ever pays for")
    void noRecipeOverchargesForDeduplicatedEquipment() throws IOException {
        TreeSet<String> profiles = profileItemIds();
        TreeMap<String, String> offenders = new TreeMap<>();

        for (Path recipe : shippedRecipes()) {
            String name = recipe.getFileName().toString();
            Map<String, Integer> counts = ingredientCounts(json(RECIPES + "/" + name));
            counts.forEach((item, copies) -> {
                if (copies > MAX_PROFILE_COPIES && profiles.contains(item)) {
                    offenders.put(name, copies + "x " + item);
                }
            });
        }

        assertTrue(offenders.isEmpty(),
                "These recipes consume more than " + MAX_PROFILE_COPIES + " copies of an item that "
                        + "grants equipment effects. Wearing duplicates grants the bonus once, so the "
                        + "extra copies buy nothing and the conversion is worth more than the items "
                        + "spent: " + offenders);
    }

    /**
     * Low-tier starter relics exempt from the Relic Fragment / Duality Catalyst gate.
     *
     * <p>{@code wayfarers_knot} uses an {@code artifact_core} and {@code dark_piece} instead of a
     * fragment or catalyst.
     */
    private static final java.util.Set<String> STARTER_RELICS = java.util.Set.of(
            "kindled_wick", "umbra_mote", "level_stone", "morning_censer", "dirge_bell",
            "wayfarers_knot");

    @Test
    @DisplayName("The normalised relics each take two precursors and a Relic Fragment or Duality Catalyst")
    void normalisedRelicsKeepTheCanonicalShape() throws IOException {
        // Stated per recipe on purpose. The test above is a ceiling and would still pass if one of these
        // were rewritten to take a single precursor and three of something else; these are the shapes the
        // ten unaffected siblings in the same directory establish, and the point of the fix was to join
        // them rather than to invent five new costs.
        assertShape("relic_of_storms", "duality:lightning_orb", "minecraft:lightning_rod");
        assertShape("relic_of_frost", "duality:frost_crystal", "minecraft:packed_ice");
        assertShape("relic_of_shadows", "duality:shadow_band", "minecraft:nether_brick");
        // v3.0.0 Pillar 4.3: relic_of_blood uses void_heart x2 + corrupted_essence x2 + duality_catalyst x1
        // (and duality_catalyst itself requires relic_fragment + artifact_core + prismatic_gem).
        assertShape("relic_of_blood", "duality:void_heart", "duality:corrupted_essence");
        assertShape("relic_of_void", "duality:void_crystal", "duality:echo_core");

        // Relic of Abyss had sculk in all four arms of the diamond and no precursor at all, so the
        // strongest damage tier the mod grants was reachable for four sculk and the universal Relic
        // Fragment gate. Sculk is not a limited material: one sculk catalyst placed where mobs die
        // produces it indefinitely, which made a Legendary relic cheaper in practice than several of
        // the Epics below it and skipped the Light/Dark Piece line every other Legendary pays. The
        // precursor is Abyssal Talisman on the name, on the dark alignment, and because it is the one
        // dark artifact no relic recipe consumed -- so this also gives it a distinct place in the
        // economy without altering what it does. Sculk stays as the flavour material at two.
        assertShape("relic_of_abyss", "duality:abyssal_talisman", "minecraft:sculk");
    }

    @Test
    @DisplayName("Every craftable relic pays the Relic Fragment or Duality Catalyst gate and a mod precursor")
    void everyCraftableRelicPaysTheGateAndAPrecursor() throws IOException {
        // The invariant the sixteen shipped relic recipes agree on, asserted as a rule rather than per
        // file so a new relic cannot land on a vanilla-only cost. Low-tier starter relics are exempt.
        // Drop-only relics simply have no recipe here.
        TreeSet<String> relics = tagMembers("data/curios/tags/items/duality_relic.json");
        TreeMap<String, String> offenders = new TreeMap<>();
        int checked = 0;

        for (Path recipe : shippedRecipes()) {
            String name = recipe.getFileName().toString();
            String id = name.replace(".json", "");
            if (STARTER_RELICS.contains(id)) {
                continue;
            }
            JsonObject json = json(RECIPES + "/" + name);
            JsonObject result = json.getAsJsonObject("result");
            if (result == null || !result.has("item") || !relics.contains(result.get("item").getAsString())) {
                continue;
            }
            checked++;

            Map<String, Integer> counts = ingredientCounts(json);
            int gates = counts.getOrDefault("duality:relic_fragment", 0)
                    + counts.getOrDefault("duality:duality_catalyst", 0);
            boolean hasPrecursor = counts.keySet().stream()
                    .anyMatch(item -> item.startsWith("duality:")
                            && !item.equals("duality:relic_fragment")
                            && !item.equals("duality:duality_catalyst"));

            if (gates != 1) {
                offenders.put(name, "consumes " + gates + " Relic Fragment/Duality Catalyst gate items, expected exactly 1");
            } else if (!hasPrecursor) {
                offenders.put(name, "consumes no Duality material beyond the gate item: "
                        + new TreeMap<>(counts));
            }
        }

        assertTrue(checked >= 15,
                "Only " + checked + " gated relic recipes were found; this test has stopped covering the set");
        assertTrue(offenders.isEmpty(),
                "Every non-starter relic is gated behind one Relic Fragment or Duality Catalyst plus a "
                        + "material this mod produces, so reaching one means having played through the "
                        + "artifact line rather than mining a renewable vanilla block: " + offenders);
    }

    /** Item ids listed in one Curios slot tag. */
    private static TreeSet<String> tagMembers(String tag) throws IOException {
        TreeSet<String> ids = new TreeSet<>();
        for (JsonElement value : json(tag).getAsJsonArray("values")) {
            ids.add(value.getAsString());
        }
        assertFalse(ids.isEmpty(), "No items found in " + tag);
        return ids;
    }

    private static void assertShape(String recipe, String precursor, String material) throws IOException {
        JsonObject json = json(RECIPES + "/" + recipe + ".json");
        assertEquals("duality:" + recipe, json.getAsJsonObject("result").get("item").getAsString(),
                recipe + ".json no longer produces the relic it is named for");

        Map<String, Integer> counts = ingredientCounts(json);
        assertEquals(2, counts.getOrDefault(precursor, 0),
                recipe + " should consume exactly two " + precursor + ", the canonical relic cost. It "
                        + "consumes: " + new TreeMap<>(counts));
        assertEquals(2, counts.getOrDefault(material, 0),
                recipe + " should consume two " + material + " on the vertical arms. That material is "
                        + "taken from " + precursor + "'s own recipe, so the relic stays on its "
                        + "precursor's material line. It consumes: " + new TreeMap<>(counts));
        int gates = counts.getOrDefault("duality:relic_fragment", 0)
                + counts.getOrDefault("duality:duality_catalyst", 0);
        assertEquals(1, gates,
                recipe + " should consume exactly one Relic Fragment or Duality Catalyst, the gate every "
                        + "non-starter relic pays. It consumes: " + new TreeMap<>(counts));
    }

    /**
     * Every recipe file as it is actually packaged.
     *
     * <p>Resolved through the classpath URL rather than by reading the directory as a stream, for the
     * reason given in {@code LegendaryLadderRecipeWiringTest}: streaming a directory happens to yield a
     * listing under the app class loader but is not specified to.
     */
    private static List<Path> shippedRecipes() throws IOException {
        URL url = EquipmentRecipeEconomyTest.class.getClassLoader().getResource(RECIPES);
        assertNotNull(url, "Missing resource directory: " + RECIPES);

        Path directory;
        try {
            directory = Path.of(url.toURI());
        } catch (URISyntaxException | java.nio.file.FileSystemNotFoundException e) {
            throw new IOException("Cannot walk resource directory " + RECIPES, e);
        }

        List<Path> recipes = new ArrayList<>();
        try (var entries = Files.list(directory)) {
            entries.filter(entry -> entry.getFileName().toString().endsWith(".json"))
                    .forEach(recipes::add);
        }
        assertFalse(recipes.isEmpty(), "No recipe files found on the classpath at all");
        return recipes;
    }
}
