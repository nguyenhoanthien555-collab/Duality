package com.ember.duality.armor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the armour ladder a player can actually climb matches the one the tier table declares.
 *
 * <p>Forty-four pieces exist, and not one of them is written down twice. {@code ModItems} registers them
 * from a loop over {@code DualityArmorTier.values()} crossed with {@code ArmorItem.Type.values()}, so
 * "every piece is registered" is not a list to check against — it is arithmetic, and the thing worth
 * checking is that the arithmetic is still what registers them. What genuinely can drift is everything
 * hand-written alongside: forty-four recipes, forty-four models, forty-four sprites and the localisation,
 * none of which is derived from anything.
 *
 * <p>So this walks the other way round. The tier table is read as source (see {@link ArmorTierSource} for
 * why it cannot be read as a class), the forty-four ids are derived from it, and each one is required to
 * have the four hand-written things a player needs for the piece to be craftable, visible and named. A
 * twelfth tier added to the enum fails here forty-four times over until its resources exist, rather than
 * shipping as a set of invisible items with untranslated names.
 *
 * <p>The recipe assertions also pin the shape of the ladder itself, because the shape is a design decision
 * rather than an accident: Layer 1 is bought with blocks, netherite is reached through vanilla smithing so
 * the netherite economy is untouched, every rung consumes the rung below it, and every recipe yields
 * exactly one piece.
 */
class DualityArmorLadderTest {

    /** Layer 1's solid block & ingot/gem materials per tier (Option 2A accessible Layer 1 recipes). */
    private static final Map<String, String> LAYER_ONE_BLOCK = Map.of(
            "gilded", "minecraft:gold_block",
            "reinforced_iron", "minecraft:iron_block",
            "reinforced_diamond", "minecraft:diamond_block");

    private static final Map<String, String> LAYER_ONE_MATERIAL = Map.of(
            "gilded", "minecraft:gold_ingot",
            "reinforced_iron", "minecraft:iron_ingot",
            "reinforced_diamond", "minecraft:diamond");

    /** The Option 2A cost of a full Layer 1 set: 4 blocks + 8 ingots/gems across its four pieces. */
    private static final int LAYER_ONE_MATERIALS_PER_SET = 8;

    /**
     * What each tier's recipe upgrades. Netherite is absent because it is a smithing transform, checked
     * separately; Eclipse is absent because it consumes a tag rather than one item.
     */
    private static final Map<String, String> UPGRADES_FROM = Map.of(
            "gilded", "minecraft:golden_",
            "reinforced_iron", "minecraft:iron_",
            "reinforced_diamond", "duality:reinforced_iron_",
            "celestial", "duality:reinforced_netherite_",
            "equilibrium", "duality:reinforced_netherite_",
            "unholy", "duality:reinforced_netherite_",
            "heavy_celestial", "duality:celestial_",
            "heavy_equilibrium", "duality:equilibrium_",
            "heavy_unholy", "duality:unholy_");

    /** Tiers the spec explicitly forbids inventing. Checked as ids, not as prose. */
    private static final List<String> FORBIDDEN_TIERS = List.of(
            "eclipse_ii", "eclipse_2", "eclipse_iii", "eclipse_3", "heavy_eclipse", "eclipse_heavy");

    /**
     * The Heavy tag each slot converges through on the way to Eclipse.
     *
     * <p>Spelled out rather than pluralised in code: {@code leggings} is already plural and {@code boots}
     * would become {@code bootss}.
     */
    private static final Map<String, String> HEAVY_TAG = Map.of(
            "helmet", "heavy_helmets",
            "chestplate", "heavy_chestplates",
            "leggings", "heavy_leggings",
            "boots", "heavy_boots");

    private static JsonObject json(String path) throws IOException {
        try (InputStream stream = DualityArmorLadderTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    private static boolean shipped(String path) {
        return DualityArmorLadderTest.class.getClassLoader().getResource(path) != null;
    }

    /**
     * The shipped recipe directory, found by asking for a file inside it.
     *
     * <p>Resolved to a {@link Path} rather than streamed as a resource because a directory listing is
     * wanted, and streaming a directory happens to yield one under the app class loader but is not
     * specified to.
     */
    private static Path recipeDirectory() throws URISyntaxException {
        URL anchor = DualityArmorLadderTest.class.getClassLoader()
                .getResource("data/duality/recipes/gilded_helmet.json");
        assertNotNull(anchor, "Cannot locate the shipped recipe directory");
        return Path.of(anchor.toURI()).getParent();
    }

    /** Every armour registry id the tier table implies, in ladder order. */
    private static List<String> armourIds() throws IOException {
        List<String> ids = new ArrayList<>();
        for (String tier : ArmorTierSource.tiers().keySet()) {
            for (String piece : ArmorTierSource.PIECES) {
                ids.add(tier + "_" + piece);
            }
        }
        return ids;
    }

    /**
     * The recipe that produces one armour piece.
     *
     * <p>The netherite files carry a {@code _smithing} suffix, because a smithing recipe and a crafting
     * recipe for the same result would otherwise want the same id.
     */
    private static JsonObject recipeFor(String itemId) throws IOException {
        String direct = "data/duality/recipes/" + itemId + ".json";
        if (shipped(direct)) {
            return json(direct);
        }
        String smithing = "data/duality/recipes/" + itemId + "_smithing.json";
        assertTrue(shipped(smithing), "No recipe ships for duality:" + itemId
                + ", so the piece exists but cannot be obtained");
        return json(smithing);
    }

    /** How many of {@code ingredient} a shaped recipe consumes, counted off the pattern. */
    private static int patternCount(JsonObject recipe, String ingredient) {
        JsonObject key = recipe.getAsJsonObject("key");
        TreeSet<String> symbols = new TreeSet<>();
        for (String symbol : key.keySet()) {
            JsonObject entry = key.getAsJsonObject(symbol);
            if (entry.has("item") && ingredient.equals(entry.get("item").getAsString())) {
                symbols.add(symbol);
            }
        }
        int count = 0;
        for (JsonElement row : recipe.getAsJsonArray("pattern")) {
            for (char c : row.getAsString().toCharArray()) {
                if (symbols.contains(String.valueOf(c))) count++;
            }
        }
        return count;
    }

    /** Every ingredient a recipe of any supported type names, as namespaced ids or {@code #tag}. */
    private static List<String> ingredientsOf(JsonObject recipe) {
        List<String> out = new ArrayList<>();
        if (recipe.has("key")) {
            JsonObject key = recipe.getAsJsonObject("key");
            for (String symbol : key.keySet()) {
                out.add(reference(key.getAsJsonObject(symbol)));
            }
        }
        for (String slot : new String[]{"template", "base", "addition"}) {
            if (recipe.has(slot)) out.add(reference(recipe.getAsJsonObject(slot)));
        }
        if (recipe.has("ingredients")) {
            for (JsonElement element : recipe.getAsJsonArray("ingredients")) {
                out.add(reference(element.getAsJsonObject()));
            }
        }
        return out;
    }

    private static String reference(JsonObject entry) {
        return entry.has("tag") ? "#" + entry.get("tag").getAsString() : entry.get("item").getAsString();
    }

    @Test
    @DisplayName("The ladder is eleven tiers, and none of the forbidden Eclipse variants exists")
    void theLadderIsElevenTiersWithNoInventedEclipseGrades() throws IOException, URISyntaxException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        assertEquals(11, tiers.size(), "Four Layer 1 reinforced sets, the three Duality states, their "
                + "three Heavy variants and Eclipse: " + tiers.keySet());
        assertEquals(44, armourIds().size(), "Eleven tiers times four slots");

        // Asserted against what ships rather than only against the enum, because an invented grade would
        // announce itself as a recipe or a texture long before anyone added it to the tier table.
        TreeSet<String> found = new TreeSet<>();
        for (String forbidden : FORBIDDEN_TIERS) {
            if (tiers.containsKey(forbidden)) found.add("tier " + forbidden);
            for (String piece : ArmorTierSource.PIECES) {
                String id = forbidden + "_" + piece;
                if (shipped("data/duality/recipes/" + id + ".json")
                        || shipped("assets/duality/models/item/" + id + ".json")
                        || shipped("assets/duality/textures/item/" + id + ".png")) {
                    found.add(id);
                }
            }
        }
        assertTrue(found.isEmpty(), "The design ends the ladder at one Eclipse tier. These invented "
                + "grades have appeared: " + found);

        // And the other direction: nothing in the recipe directory produces armour the tier table has
        // never heard of.
        TreeSet<String> known = new TreeSet<>(armourIds());
        TreeSet<String> orphaned = new TreeSet<>();
        try (Stream<Path> files = Files.list(recipeDirectory())) {
            for (Path file : files.toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".json")) continue;
                JsonObject recipe = json("data/duality/recipes/" + name);
                if (!recipe.has("result") || !recipe.get("result").isJsonObject()) continue;
                JsonObject result = recipe.getAsJsonObject("result");
                if (!result.has("item")) continue;
                String item = result.get("item").getAsString();
                if (!item.startsWith("duality:")) continue;
                String id = item.substring("duality:".length());
                boolean looksLikeArmour = ArmorTierSource.PIECES.stream().anyMatch(p -> id.endsWith("_" + p));
                if (looksLikeArmour && !known.contains(id)) {
                    orphaned.add(name + " -> " + item);
                }
            }
        }
        assertTrue(orphaned.isEmpty(), "Recipes producing armour that no tier declares, so the result "
                + "resolves to air: " + orphaned);
    }

    @Test
    @DisplayName("The forty-four pieces are registered from the tier table, not from a second list")
    void registrationIsDerivedFromTheTierTable() throws IOException {
        String modItems = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "registry", "ModItems.java"));

        assertTrue(modItems.contains("for (DualityArmorTier tier : DualityArmorTier.values())"),
                "ModItems no longer derives armour registration from the tier table. If a hand-written "
                        + "list replaced the loop, the two can drift and this test's premise is gone.");
        assertTrue(modItems.contains("ITEMS.register(armorItemName(tier, type)"),
                "The loop no longer registers through armorItemName(tier, type), so the ids this test "
                        + "derives may not be the ids that register");

        // A literal registration for any piece would mean two authorities for the same id.
        TreeSet<String> duplicated = new TreeSet<>();
        for (String id : armourIds()) {
            if (modItems.contains("ITEMS.register(\"" + id + "\"")) duplicated.add(id);
        }
        assertTrue(duplicated.isEmpty(), "Armour pieces registered literally as well as by the loop, "
                + "which registers the same id twice: " + duplicated);
    }

    @Test
    @DisplayName("Every piece has a recipe, and every armour recipe yields exactly one")
    void everyPieceIsObtainableAndNeverDuplicated() throws IOException {
        TreeMap<String, String> wrong = new TreeMap<>();

        for (String id : armourIds()) {
            JsonObject recipe = recipeFor(id);
            JsonObject result = recipe.getAsJsonObject("result");
            assertEquals("duality:" + id, result.get("item").getAsString(),
                    "The recipe found for " + id + " produces something else");

            // Absent means one. Written out only where the file bothers to say so, which most do.
            int count = result.has("count") ? result.get("count").getAsInt() : 1;
            if (count != 1) wrong.put(id, "count = " + count);

            String type = recipe.get("type").getAsString();
            if (!"minecraft:crafting_shaped".equals(type) && !"minecraft:smithing_transform".equals(type)) {
                wrong.put(id, "unexpected recipe type " + type);
            }
        }

        assertTrue(wrong.isEmpty(), "Armour recipes that do not yield exactly one piece of armour. "
                + "Duplicating equipment halves the cost of the whole ladder above it: " + wrong);
    }

    @Test
    @DisplayName("Layer 1 uses 1 solid block + 2 ingots/gems (Option 2A), and netherite keeps vanilla's smithing economy")
    void layerOneUsesBlocksAndNetheriteUsesSmithing() throws IOException {
        for (Map.Entry<String, String> entry : LAYER_ONE_MATERIAL.entrySet()) {
            String tier = entry.getKey();
            String block = LAYER_ONE_BLOCK.get(tier);
            int total = 0;
            for (String piece : ArmorTierSource.PIECES) {
                JsonObject recipe = recipeFor(tier + "_" + piece);
                assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString(),
                        tier + "_" + piece + " should be a bench recipe");
                assertEquals(1, patternCount(recipe, block), tier + "_" + piece
                        + " should consume 1 " + block + " (Option 2A)");
                int count = patternCount(recipe, entry.getValue());
                assertEquals(2, count, tier + "_" + piece + " should consume 2 "
                        + entry.getValue() + " (Option 2A)");
                if ("gilded".equals(tier)) {
                    assertEquals(1, patternCount(recipe, "duality:light_piece"),
                            "gilded_" + piece + " should consume 1 duality:light_piece");
                }
                total += count;
            }
            assertEquals(LAYER_ONE_MATERIALS_PER_SET, total, "A full " + tier + " set should cost "
                    + LAYER_ONE_MATERIALS_PER_SET + " " + entry.getValue() + " across its four pieces");
        }

        for (String piece : ArmorTierSource.PIECES) {
            JsonObject recipe = recipeFor("reinforced_netherite_" + piece);
            assertEquals("minecraft:smithing_transform", recipe.get("type").getAsString(),
                    "Netherite must be reached the vanilla way, through the smithing table");
            assertEquals("minecraft:netherite_upgrade_smithing_template",
                    recipe.getAsJsonObject("template").get("item").getAsString());
            assertEquals("minecraft:netherite_ingot",
                    recipe.getAsJsonObject("addition").get("item").getAsString(),
                    "An ingot, so a player who found one template and one ingot upgrades one piece");
            assertEquals("duality:reinforced_diamond_" + piece,
                    recipe.getAsJsonObject("base").get("item").getAsString());
        }

        // The netherite block is deliberately absent from the entire ladder: making it a material would
        // reprice netherite for everything else the player does with it.
        TreeMap<String, String> blockUsers = new TreeMap<>();
        for (String id : armourIds()) {
            for (String ingredient : ingredientsOf(recipeFor(id))) {
                if (ingredient.contains("netherite_block")) blockUsers.put(id, ingredient);
            }
        }
        assertTrue(blockUsers.isEmpty(), "Armour recipes consuming netherite blocks: " + blockUsers);
    }

    @Test
    @DisplayName("Every rung of the ladder is crafted from the rung below it")
    void theLadderIsAChainRatherThanParallelUnlocks() throws IOException {
        TreeMap<String, String> broken = new TreeMap<>();

        for (Map.Entry<String, String> entry : UPGRADES_FROM.entrySet()) {
            for (String piece : ArmorTierSource.PIECES) {
                String id = entry.getKey() + "_" + piece;
                String expected = entry.getValue() + piece;
                if (!ingredientsOf(recipeFor(id)).contains(expected)) {
                    broken.put(id, "does not consume " + expected);
                }
            }
        }

        // Eclipse takes a tag so any of the three Heavy sets converges on it, rather than three recipes
        // or an arbitrary favourite among the states.
        for (String piece : ArmorTierSource.PIECES) {
            String tag = "#duality:" + HEAVY_TAG.get(piece);
            List<String> ingredients = ingredientsOf(recipeFor("eclipse_" + piece));
            if (!ingredients.contains(tag)) {
                broken.put("eclipse_" + piece, "does not consume " + tag + "; found " + ingredients);
            }
            JsonObject tagFile = json("data/duality/tags/items/" + HEAVY_TAG.get(piece) + ".json");
            TreeSet<String> members = new TreeSet<>();
            for (JsonElement value : tagFile.getAsJsonArray("values")) {
                members.add(value.getAsString());
            }
            assertEquals(new TreeSet<>(List.of(
                            "duality:heavy_celestial_" + piece,
                            "duality:heavy_equilibrium_" + piece,
                            "duality:heavy_unholy_" + piece)), members,
                    "All three Heavy states must lead to Eclipse, and nothing else may");
        }

        assertTrue(broken.isEmpty(), "Rungs that skip the rung below them, so a player can reach them "
                + "without climbing the ladder: " + broken);
    }

    @Test
    @DisplayName("Every piece has a model and a sprite, so it is visible in an inventory")
    void everyPieceHasItsInventoryAssets() throws IOException {
        TreeSet<String> missing = new TreeSet<>();

        for (String id : armourIds()) {
            String model = "assets/duality/models/item/" + id + ".json";
            String texture = "assets/duality/textures/item/" + id + ".png";
            if (!shipped(model)) missing.add(model);
            if (!shipped(texture)) missing.add(texture);
            if (!shipped(model)) continue;

            JsonObject doc = json(model);
            if (!doc.has("textures")) {
                missing.add(model + " (declares no textures)");
                continue;
            }
            for (Map.Entry<String, JsonElement> entry : doc.getAsJsonObject("textures").entrySet()) {
                String value = entry.getValue().getAsString();
                if (!value.startsWith("duality:")) continue;
                String referenced = "assets/duality/textures/"
                        + value.substring("duality:".length()) + ".png";
                if (!shipped(referenced)) {
                    missing.add(model + " -> " + value);
                }
            }
        }

        assertTrue(missing.isEmpty(), "Armour pieces that would render as the missing-texture cube or a "
                + "black-and-magenta square: " + missing);
    }

    @Test
    @DisplayName("Every armour piece and every tooltip line it renders is translated")
    void localisationCoversTheLadder() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        TreeSet<String> untranslated = new TreeSet<>();

        for (String id : armourIds()) {
            if (!lang.has("item.duality." + id)) untranslated.add("item.duality." + id);
        }

        // Every literal key DualityArmorItem hands to Component.translatable. Read from source because the
        // class extends ArmorItem and cannot be loaded here.
        //
        // Two of the keys are built by concatenation — "armor.duality.tier." + tier.id() and
        // "armor.duality.bonus." + key, the latter through the bonus(String, Object) helper. Rather than
        // waving those through as prefixes, both are expanded: the tier suffixes come from the tier table
        // and the bonus suffixes from the helper's call sites, so a bonus line added with a key nobody
        // translated still fails here.
        String item = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality", "armor",
                "DualityArmorItem.java"));
        TreeSet<String> emitted = new TreeSet<>();
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\"(armor\\.duality\\.[a-z0-9_.]*)\"").matcher(item);
        while (m.find()) {
            String key = m.group(1);
            if (key.endsWith(".")) continue;  // a prefix, expanded below
            emitted.add(key);
        }
        assertFalse(emitted.isEmpty(), "No tooltip keys found in DualityArmorItem, which means this "
                + "check is passing vacuously — the regex needs updating, not deleting");

        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        for (String tier : tiers.keySet()) {
            emitted.add("armor.duality.tier." + tier);
        }
        java.util.regex.Matcher bonus = java.util.regex.Pattern
                .compile("bonus\\(\"([a-z0-9_]+)\"").matcher(item);
        TreeSet<String> bonusKeys = new TreeSet<>();
        while (bonus.find()) bonusKeys.add(bonus.group(1));
        assertFalse(bonusKeys.isEmpty(), "The bonus(String, Object) helper has no literal call sites, so "
                + "the armor.duality.bonus.* prefix is no longer being expanded by this check");
        for (String key : bonusKeys) {
            emitted.add("armor.duality.bonus." + key);
        }

        for (ArmorAlignment alignment : ArmorAlignment.values()) {
            String key = "armor.duality.alignment." + alignment.token();
            if (!lang.has(key)) untranslated.add(key);
        }
        for (String key : emitted) {
            if (!lang.has(key)) untranslated.add(key);
        }

        assertTrue(untranslated.isEmpty(), "Keys that would render as raw dotted text in a tooltip: "
                + untranslated);

        // Orphans matter here too: an armor.duality.* key nothing emits is usually a renamed tier whose
        // old line is still being shown by nothing at all.
        TreeSet<String> orphaned = new TreeSet<>();
        for (String key : lang.keySet()) {
            if (!key.startsWith("armor.duality.")) continue;
            boolean claimed = emitted.contains(key)
                    || Stream.of(ArmorAlignment.values())
                            .anyMatch(a -> key.equals("armor.duality.alignment." + a.token()));
            if (!claimed) orphaned.add(key);
        }
        assertTrue(orphaned.isEmpty(), "Translated armour lines that nothing renders: " + orphaned);
    }

    @Test
    @DisplayName("Defence, toughness and durability rise along the ladder rather than wandering")
    void theProgressionActuallyProgresses() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        List<String> chain = List.of("gilded", "reinforced_iron", "reinforced_diamond",
                "reinforced_netherite");
        TreeMap<String, String> regressions = new TreeMap<>();

        for (int i = 1; i < chain.size(); i++) {
            compare(tiers.get(chain.get(i - 1)), tiers.get(chain.get(i)), regressions);
        }
        // Then each state set above netherite, and each Heavy above its own state, and Eclipse above all.
        for (String state : List.of("celestial", "equilibrium", "unholy")) {
            compare(tiers.get("reinforced_netherite"), tiers.get(state), regressions);
            compare(tiers.get(state), tiers.get("heavy_" + state), regressions);
            compare(tiers.get("heavy_" + state), tiers.get("eclipse"), regressions);
        }

        assertTrue(regressions.isEmpty(), "Rungs that are not an upgrade on the rung below: "
                + regressions);

        // Eclipse's target figures, stated in the design as helmet 16, chestplate 30, leggings 22,
        // boots 16. Restated here because they are the one place the ladder stops doubling gently.
        assertEquals(List.of(16, 30, 22, 16), tiers.get("eclipse").defense());
        assertEquals(84, tiers.get("eclipse").totalDefense());
        assertEquals(42, tiers.get("heavy_celestial").totalDefense(),
                "Eclipse is meant to be about twice a Heavy set");
    }

    private static void compare(ArmorTierSource.Tier lower, ArmorTierSource.Tier upper,
                               Map<String, String> regressions) {
        String label = lower.id() + " -> " + upper.id();
        for (int slot = 0; slot < ArmorTierSource.PIECES.size(); slot++) {
            if (upper.defense().get(slot) < lower.defense().get(slot)) {
                regressions.put(label + " " + ArmorTierSource.PIECES.get(slot),
                        lower.defense().get(slot) + " -> " + upper.defense().get(slot));
            }
        }
        if (upper.totalDefense() <= lower.totalDefense()) {
            regressions.put(label + " total defence",
                    lower.totalDefense() + " -> " + upper.totalDefense());
        }
        if (upper.toughness() <= lower.toughness()) {
            regressions.put(label + " toughness", lower.toughness() + " -> " + upper.toughness());
        }
        if (upper.durabilityMultiplier() <= lower.durabilityMultiplier()) {
            regressions.put(label + " durability",
                    lower.durabilityMultiplier() + " -> " + upper.durabilityMultiplier());
        }
    }

    @Test
    @DisplayName("Gilded really is an upgrade on the vanilla gold it is built from")
    void gildedBeatsTheGoldItReplaces() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        ArmorTierSource.Tier gilded = tiers.get("gilded");

        // Vanilla GOLD is 1/3/5/2 for boots/leggings/chestplate/helmet, 7x durability, 0 toughness. Stated
        // as literals because ArmorMaterials cannot be loaded here either, and because the point of the
        // tier is to beat these specific numbers.
        List<Integer> vanillaGold = List.of(2, 5, 3, 1);
        for (int slot = 0; slot < 4; slot++) {
            assertTrue(gilded.defense().get(slot) >= vanillaGold.get(slot),
                    "Gilded " + ArmorTierSource.PIECES.get(slot) + " is weaker than vanilla golden");
        }
        assertTrue(gilded.totalDefense() > 11, "Vanilla gold totals 11 armour points; Gilded totals "
                + gilded.totalDefense());
        assertTrue(gilded.durabilityMultiplier() > 7,
                "Gold's durability multiplier is 7, and paper durability is the flaw the tier exists to "
                        + "fix. Gilded is " + gilded.durabilityMultiplier());
        assertTrue(gilded.toughness() > 0.0, "Vanilla gold has no toughness at all");

        // Option 1A durability ladder: Gilded chestplate 1,280 (helmet 880) scaling cleanly up to
        // Eclipse chestplate 12,000 (helmet 8,250) — genuinely meaningful durability without absurd 40k inflation.
        for (ArmorTierSource.Tier tier : tiers.values()) {
            int floor = 11 * tier.durabilityMultiplier();
            int ceiling = 16 * tier.durabilityMultiplier();
            assertTrue(floor >= 880, tier.id() + " helmet at " + floor + " is below the 880 "
                    + "Option 1A durability floor");
            assertTrue(ceiling <= 12000, tier.id() + " chestplate at " + ceiling + " is above the "
                    + "12,000 Option 1A durability ceiling");
        }

        // And it carries no Duality alignment identity, granting only its Layer 1 +2 HP full-set bonus.
        assertEquals(ArmorAlignment.NONE, gilded.alignment());
        assertEquals(2.0, gilded.passives().maxHealthBonus(), 1.0e-9,
                "Gilded grants +2 Max Health (1 heart) as a solid gold-block upgrade");
        assertTrue(gilded.knockbackResistance() >= 0.10F - 1.0e-6F,
                "Gilded is crafted from solid gold blocks and must grant real knockback resistance");
        assertFalse(gilded.animated(), "Layer 1 does not shimmer; only the Duality sets do");
        assertEquals("COMMON", gilded.rarity().toUpperCase(Locale.ROOT));
    }

    @Test
    @DisplayName("Every tier's worn texture and animation flag agree with each other")
    void animationFlagsMatchTheShippedLayers() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        Map<String, String> disagreements = new LinkedHashMap<>();

        for (ArmorTierSource.Tier tier : tiers.values()) {
            boolean framesShipped = shipped(
                    "assets/duality/textures/models/armor/" + tier.id() + "_layer_1_0.png");
            boolean staticShipped = shipped(
                    "assets/duality/textures/models/armor/" + tier.id() + "_layer_1.png");

            if (tier.animated() && !framesShipped) {
                disagreements.put(tier.id(), "declares itself animated but ships no numbered frames");
            }
            if (!tier.animated() && !staticShipped) {
                disagreements.put(tier.id(), "declares itself static but ships no plain layer texture");
            }
            if (tier.animated() && staticShipped) {
                disagreements.put(tier.id(), "ships both an animated frame set and a static texture");
            }
        }

        assertTrue(disagreements.isEmpty(), "Tiers whose isAnimated() flag and shipped worn textures "
                + "disagree, which shows as untextured plate on the body: " + disagreements);

        // Which tiers animate is a design line, not an accident: Layer 1 is conventional plate.
        for (String tier : List.of("gilded", "reinforced_iron", "reinforced_diamond",
                "reinforced_netherite")) {
            assertFalse(tiers.get(tier).animated(), tier + " is Layer 1 and must not shimmer");
        }
        for (String tier : List.of("celestial", "equilibrium", "unholy", "heavy_celestial",
                "heavy_equilibrium", "heavy_unholy", "eclipse")) {
            assertTrue(tiers.get(tier).animated(), tier + " is a Duality set and must shimmer");
        }
    }
}
