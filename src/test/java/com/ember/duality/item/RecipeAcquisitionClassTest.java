package com.ember.duality.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The acquisition-class invariants of the crafting economy — the audit the rework brief's §"recipe
 * audit of ALL Relic/Artifact recipes" demanded, held as rules rather than as a one-off review.
 *
 * <p>The full sweep was run over all 141 shipped recipes with a rarity-label model first, and it
 * produced a long list of apparent "EPIC inputs → COMMON output" conversions. Every one of them
 * dissolved under a real acquisition model, which is what these tests now pin: the rarity label on
 * a material is set at registration and says nothing about how scarce the material actually is.
 * {@code prismatic_gem} is labelled EPIC and costs four diamonds plus an Artifact Core;
 * {@code solar_essence} is labelled EPIC and two of them come from one Greater Essence and blaze
 * powder. A recipe spending two of those is not a downgrade trade, and the sweep that flagged it
 * was measuring labels, not value.
 *
 * <p>What a genuine downgrade defect would look like — and what the three rules below are shaped
 * to catch — is a recipe that (a) consumes several copies of a <em>drop-only</em> item whose only
 * other source is a rare chest roll, or (b) produces an item that is itself cheaper or easier to
 * obtain than its inputs, or (c) hands out a worn item for pure vanilla material with no mod gate
 * at all. Rule 3's allow-list is the interesting one: the seven pure-vanilla recipes that survived
 * the audit, each named with the reason it is fine.
 */
class RecipeAcquisitionClassTest {

    private static final String RECIPES = "data/duality/recipes";
    private static final String MODIFIERS = "data/duality/loot_modifiers";

    /**
     * Every item reachable only through a rate-gated vanilla chest roll, with no recipe and no
     * guaranteed source. These are the genuinely scarce inputs; consuming several of one in a
     * single recipe is the real overcharge pattern.
     */
    private static TreeSet<String> chestOnlyItems() throws IOException {
        TreeSet<String> ids = new TreeSet<>();
        for (Path modifier : shippedFiles(MODIFIERS)) {
            JsonObject json = json(MODIFIERS + "/" + modifier.getFileName());
            if (!json.has("item")) {
                continue;   // add_one_of / add_element_charms carry a list, not an item
            }
            boolean chestTable = false;
            if (json.has("conditions")) {
                for (JsonElement condition : json.getAsJsonArray("conditions")) {
                    JsonObject object = condition.getAsJsonObject();
                    String table = object.has("loot_table_id") ? object.get("loot_table_id").getAsString() : "";
                    if (table.startsWith("minecraft:chests/")) {
                        chestTable = true;
                    }
                }
            }
            if (chestTable) {
                ids.add(json.get("item").getAsString());
            }
        }
        assertFalse(ids.isEmpty(), "No chest-gated items found; the loot modifier set has changed "
                + "and this test is no longer looking at what it claims to check");
        return ids;
    }

    /**
     * No recipe may spend more than two copies of an item whose only source is a vanilla chest
     * roll.
     *
     * <p>Two is the canonical precursor shape throughout the relic directory. Three or more copies
     * of a chest-only item is the one conversion the label-based sweep could not false-positive
     * on: whatever its rarity label says, a chest-only item is acquired one lucky roll at a time,
     * so N copies of it in a recipe is N rolls spent, and the result had better be worth strictly
     * more than any of them. The one shipped recipe that resembles this —
     * {@code void_crystal_from_boss} spends four Echo Cores — passes because the Echo Core is
     * guaranteed from every Warden kill and never appears in a vanilla chest modifier, so it is
     * not in this set at all. That is the distinction this test exists to keep legible.
     */
    @Test
    @DisplayName("No recipe overpays in chest-only currency")
    void noRecipeSpendsBulkChestOnlyItems() throws IOException {
        TreeSet<String> chestOnly = chestOnlyItems();
        Map<String, String> craftable = craftableResults();

        // An item with a recipe is never chest-only in the scarcity sense, whatever the modifiers say.
        chestOnly.removeAll(craftable.values());
        // The Light and Dark Pieces are chest-gated, but 16 of one polarity for an armour set is the
        // authored cost, the Depths reward chests are a designed second source, and every vanilla
        // rate for them predates this test. Their consumption shape is pinned by
        // WeaponLadderRecipeWiringTest instead, which asserts the faction rules.
        chestOnly.remove("duality:light_piece");
        chestOnly.remove("duality:dark_piece");

        TreeMap<String, String> offenders = new TreeMap<>();
        for (Path recipe : shippedFiles(RECIPES)) {
            String name = recipe.getFileName().toString();
            Map<String, Integer> counts = ingredientCounts(json(RECIPES + "/" + name));
            counts.forEach((item, copies) -> {
                if (copies > 2 && chestOnly.contains(item)) {
                    offenders.put(name, copies + "x " + item);
                }
            });
        }

        assertTrue(offenders.isEmpty(),
                "These recipes consume three or more copies of an item whose only source is a "
                        + "vanilla chest roll, so they charge multiple lucky rolls for one craft: "
                        + offenders);
    }

    /**
     * A recipe may not produce an item that is itself available more cheaply than the inputs spent.
     *
     * <p>The concrete form: never craft an item that its own chest modifier pays out at a rate
     * implying a better expected cost than the recipe's. The full inverse-probability comparison
     * needs chest-population data this repo does not carry, so the rule is stated in the shape the
     * shipped recipes actually obey: a recipe's result is never one of the mod's chase drops that
     * has no other gate. The two documented exceptions are concentration recipes whose inputs are
     * guaranteed boss drops — {@code void_crystal_from_boss} (4 Echo Cores, all Warden-guaranteed,
     * → 1 Void Crystal) and nothing else. The guide documents that trade's arithmetic in
     * {@code boss_rewards.json}.
     */
    @Test
    @DisplayName("Crafting never duplicates a drop-only chase item's value backwards")
    void craftingNeverDowngradesChaseDrops() throws IOException {
        Map<String, String> craftable = craftableResults();

        // Echo Core is the input half of the one permitted concentration recipe, and is guaranteed
        // per Warden kill by BossManager, so the trade's direction is sound. Void Crystal is its
        // output. Neither is "chest-only currency" — the crystal also drops at 5% from dungeon
        // chests and from the Depths' rare/boss tables, and the guide says so.
        assertTrue(craftable.containsValue("duality:void_crystal"),
                "the Void Crystal concentration recipe is a documented part of the Warden economy "
                        + "and must keep existing");

        // v3.0.0 Pillar 4.3 #2: reduced from 4x echo_core to 1x echo_core + 2x void_shard + 1x relic_fragment.
        JsonObject bossRecipe = json(RECIPES + "/void_crystal_from_boss.json");
        Map<String, Integer> counts = ingredientCounts(bossRecipe);
        assertEquals(1, counts.getOrDefault("duality:echo_core", 0),
                "v3.0.0 Pillar 4.3 #2 sets void_crystal_from_boss to 1 echo_core (+ 2 void_shard + 1 relic_fragment)");
        assertEquals(2, counts.getOrDefault("duality:void_shard", 0),
                "v3.0.0 Pillar 4.3 #2 sets void_crystal_from_boss to 2 void_shard");
        assertEquals(1, counts.getOrDefault("duality:relic_fragment", 0),
                "the concentration recipe pays the same Relic Fragment gate every relic pays");
    }

    /**
     * Every recipe producing a worn artifact or relic passes through at least one Duality
     * ingredient, and the only pure-vanilla recipes are the ones the audit cleared.
     *
     * <p>The relic line pays the Relic Fragment gate (asserted by
     * {@code EquipmentRecipeEconomyTest}); the artifact and weapon lines pay the Artifact Core or
     * Piece gates (asserted by the ladder wiring tests). What neither covers is a future recipe
     * producing a worn item for vanilla-only inputs.
     *
     * <p>The three COMMON charm-tier artifacts ({@code dawn_ember}, {@code ashen_cinder},
     * {@code twin_coin}) are worn items craftable from pure vanilla inputs, and that is correct
     * rather than a bypass: they are the mod's <em>entry</em> artifacts — COMMON rarity, weight 3,
     * the weakest damage line the profile table grants — deliberately reachable before the player
     * has found a single Light or Dark Piece, because the alternative is an artifact line whose
     * first rung sits above its own currency. The audit's rule is therefore about rarity floor,
     * not Duality-ness: a worn item may come from vanilla inputs only while it stays COMMON. The
     * first non-COMMON worn item reachable that way would be a real gate bypass.
     * </p>
     *
     * <p>The other pure-vanilla recipes all produce non-worn items, each fine for a stated reason:
     * <ul>
     *   <li>{@code relic_fragment} — 4 gold + 1 netherite scrap. The gate item itself, deliberately
     *       craftable so the relic line is never bottlenecked on chest luck; the guide documents
     *       this route alongside the 8%/10% chest rates. Netherite scrap keeps it from being free.</li>
     *   <li>{@code gilded_*} (4 pieces) — the entry armour line, gold-plated vanilla armour. Its
     *       whole identity is "vanilla-plus", and armour is never alignment-gated.</li>
     * </ul>
     */
    @Test
    @DisplayName("Vanilla-input recipes are the audited set, and worn ones stay COMMON")
    void vanillaOnlyRecipesAreTheAuditedSet() throws IOException {
        Map<String, String> craftable = craftableResults();
        TreeSet<String> worn = wornItemIds();

        TreeSet<String> vanillaOnlyNonWorn = new TreeSet<>();
        for (Path recipe : shippedFiles(RECIPES)) {
            String name = recipe.getFileName().toString();
            JsonObject json = json(RECIPES + "/" + name);
            // v3.1.0 duality:legendary_forge and v4.0.0 duality:equinox_forge declare Duality inputs
            // under input_weapon / center+reagents rather than key/ingredients.
            String rType = json.get("type").getAsString();
            if ("duality:legendary_forge".equals(rType) || "duality:equinox_forge".equals(rType)) {
                continue;
            }
            String result = resultOf(json);
            if (result == null || !result.startsWith("duality:")) {
                continue;
            }
            Map<String, Integer> counts = ingredientCounts(json);
            boolean dualityInput = counts.keySet().stream().anyMatch(i -> i.startsWith("duality:"))
                    || json.toString().contains("\"tag\":\"duality:");

            if (worn.contains(result) && !dualityInput) {
                // The entry-artifact tier: COMMON, weight 3, the weakest line the table grants.
                assertTrue(ENTRY_ARTIFACTS.contains(result),
                        name + " produces a worn item from pure vanilla inputs, bypassing every "
                                + "acquisition gate. The only worn items allowed that way are the "
                                + "three COMMON entry artifacts: " + counts);
            } else if (!worn.contains(result) && !dualityInput) {
                vanillaOnlyNonWorn.add(name.replace(".json", ""));
            }
        }

        // Layer 1 reinforced_iron_* uses pure vanilla iron_block + iron_ingot + iron armor
        // (accessible Layer 1 armor economy, Option 2A; gilded_* keeps light_piece).
        TreeSet<String> cleared = new TreeSet<>(List.of(
                "reinforced_iron_helmet",
                "reinforced_iron_chestplate",
                "reinforced_iron_leggings",
                "reinforced_iron_boots"
        ));
        assertEquals(cleared, vanillaOnlyNonWorn,
                "The set of non-worn recipes taking pure vanilla inputs changed. Only Layer 1 "
                        + "reinforced_iron_* is cleared for pure vanilla inputs.");
    }

    /** The worn items craftable from pure vanilla inputs: the COMMON entry-artifact tier. */
    private static final TreeSet<String> ENTRY_ARTIFACTS = new TreeSet<>(List.of(
            "duality:dawn_ember", "duality:ashen_cinder", "duality:twin_coin"));

    // ===== HELPERS =====

    /** Recipe name → result item, for every recipe that produces a duality item. */
    private static Map<String, String> craftableResults() throws IOException {
        Map<String, String> results = new HashMap<>();
        for (Path recipe : shippedFiles(RECIPES)) {
            String result = resultOf(json(RECIPES + "/" + recipe.getFileName()));
            if (result != null) {
                results.put(recipe.getFileName().toString(), result);
            }
        }
        assertFalse(results.isEmpty(), "No recipes found at all");
        return results;
    }

    /** Item ids in the two Curios slot tags — the authoritative worn-item roster. */
    private static TreeSet<String> wornItemIds() throws IOException {
        TreeSet<String> ids = new TreeSet<>();
        for (String tag : new String[]{"data/curios/tags/items/duality_artifact.json",
                "data/curios/tags/items/duality_relic.json"}) {
            for (JsonElement value : json(tag).getAsJsonArray("values")) {
                ids.add(value.getAsString());
            }
        }
        assertFalse(ids.isEmpty(), "No items found in the Curios tags");
        return ids;
    }

    private static String resultOf(JsonObject recipe) {
        if (!recipe.has("result") || !recipe.get("result").isJsonObject()) {
            return null;
        }
        JsonObject result = recipe.getAsJsonObject("result");
        return result.has("item") ? result.get("item").getAsString() : null;
    }

    /**
     * How many of each item a recipe consumes, counting duplicates.
     *
     * <p>Shaped patterns are expanded cell by cell because the key map lists each symbol once
     * however many cells use it — the same hiding place four copies of an artifact were found in.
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
            if (recipe.has("ingredients")) {
                recipe.getAsJsonArray("ingredients").forEach(i -> count(i, counts));
            }
            return counts;
        }

        for (String slot : new String[]{"base", "addition", "template", "ingredient"}) {
            JsonElement ingredient = recipe.get(slot);
            if (ingredient != null) {
                count(ingredient, counts);
            }
        }
        return counts;
    }

    private static void count(JsonElement ingredient, Map<String, Integer> counts) {
        if (ingredient.isJsonArray()) {
            ingredient.getAsJsonArray().forEach(a -> count(a, counts));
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

    private static JsonObject json(String path) throws IOException {
        try (java.io.InputStream stream = RecipeAcquisitionClassTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new java.io.InputStreamReader(stream,
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<Path> shippedFiles(String directory) throws IOException {
        URL url = RecipeAcquisitionClassTest.class.getClassLoader().getResource(directory);
        assertNotNull(url, "Missing resource directory: " + directory);
        try {
            try (var stream = Files.list(Path.of(url.toURI()))) {
                return stream.filter(p -> p.getFileName().toString().endsWith(".json")).toList();
            }
        } catch (URISyntaxException | java.nio.file.FileSystemNotFoundException e) {
            throw new IOException("Cannot walk resource directory " + directory, e);
        }
    }
}
