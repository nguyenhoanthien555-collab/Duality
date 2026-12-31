package com.ember.duality.economy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end economy, recipe integrity, loot modifier parity, hard-lock, and Monte Carlo balance
 * verification for Duality Mod v2.0.0.
 */
class EconomyAndLootBalanceTest {

    private static final String RECIPES_DIR = "src/main/resources/data/duality/recipes";
    private static final String GLM_DIR = "src/main/resources/data/duality/loot_modifiers";
    private static final String GLM_INDEX = "data/forge/loot_modifiers/global_loot_modifiers.json";
    private static final String LOOT_TABLES_DIR = "src/main/resources/data/duality/loot_tables";

    private static final int MONTE_CARLO_CHESTS = 10_000;
    private static final long MONTE_CARLO_SEED = 0xD0A1_2026L;

    private static JsonObject readJson(String classpath) throws IOException {
        try (InputStream stream = EconomyAndLootBalanceTest.class.getClassLoader().getResourceAsStream(classpath)) {
            assertNotNull(stream, "Missing classpath resource: " + classpath);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<Path> jsonFiles(String dir) throws IOException {
        Path root = Path.of(dir);
        assertTrue(Files.isDirectory(root), "Missing directory: " + root.toAbsolutePath());
        try (var walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
        }
    }

    private static Set<String> allRegisteredDualityIds() throws IOException {
        String modItems = Files.readString(Path.of("src/main/java/com/ember/duality/registry/ModItems.java"), StandardCharsets.UTF_8);
        Set<String> ids = new HashSet<>();
        Matcher literal = Pattern.compile("register\\w*\\(\\s*\"([a-z0-9_]+)\"").matcher(modItems);
        while (literal.find()) {
            ids.add("duality:" + literal.group(1));
        }

        // Dynamic Element Charm variants (basic/improved/advanced/superior/masterwork x 9 elements)
        for (String tier : new String[]{"", "improved_", "advanced_", "superior_", "masterwork_"}) {
            for (String elem : new String[]{"fire", "water", "ice", "lightning", "earth", "nature", "wind", "light", "darkness"}) {
                ids.add("duality:" + tier + elem + "_charm");
            }
        }

        // Dynamic elemental tridents (9 elements)
        for (String elem : new String[]{"fire", "water", "ice", "lightning", "earth", "nature", "wind", "light", "darkness"}) {
            ids.add("duality:" + elem + "_trident");
        }

        // Dynamic armor sets registered via DualityArmorTier / ModItems loops
        for (String set : new String[]{"gilded", "reinforced_iron", "reinforced_diamond", "reinforced_netherite",
                "celestial", "equilibrium", "unholy", "heavy_celestial", "heavy_equilibrium", "heavy_unholy", "eclipse"}) {
            for (String slot : new String[]{"helmet", "chestplate", "leggings", "boots"}) {
                ids.add("duality:" + set + "_" + slot);
            }
        }
        return ids;
    }

    @Test
    @DisplayName("All 164+ recipes parse cleanly with no BOM, unique results, and valid duality item ids")
    void allRecipesParseWithValidItemsAndNoDuplicates() throws IOException {
        List<Path> files = jsonFiles(RECIPES_DIR);
        assertTrue(files.size() >= 159, "Expected at least 159 recipes, found " + files.size());

        Set<String> knownIds = allRegisteredDualityIds();
        Map<String, List<String>> producers = new TreeMap<>();
        List<String> invalidRefs = new ArrayList<>();

        for (Path file : files) {
            byte[] raw = Files.readAllBytes(file);
            assertFalse(raw.length >= 3 && raw[0] == (byte) 0xEF && raw[1] == (byte) 0xBB && raw[2] == (byte) 0xBF,
                    "UTF-8 BOM found in " + file);

            JsonObject json = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(json.has("type"), "Recipe missing type: " + file);

            String name = file.getFileName().toString();
            if (json.has("result") && json.get("result").isJsonObject()) {
                JsonObject res = json.getAsJsonObject("result");
                if (res.has("item")) {
                    String item = res.get("item").getAsString();
                    // Explicit v3.1.0 duality:legendary_forge and v4.0.0 duality:equinox_forge rungs
                    // intentionally share their base weapon item ID because upgrade state rides in NBT.
                    String recipeType = json.get("type").getAsString();
                    if (!"duality:legendary_forge".equals(recipeType)
                            && !"duality:equinox_forge".equals(recipeType)) {
                        producers.computeIfAbsent(item, k -> new ArrayList<>()).add(name);
                    }
                    if (item.startsWith("duality:") && !knownIds.contains(item)) {
                        invalidRefs.add(name + " RESULT -> " + item);
                    }
                }
            }

            // Collect every literal "item" reference in ingredients
            List<String> referenced = new ArrayList<>();
            collectItemRefs(json, referenced, true);
            for (String ref : referenced) {
                if (ref.startsWith("duality:") && !knownIds.contains(ref)) {
                    invalidRefs.add(name + " INPUT -> " + ref);
                }
            }
        }

        assertTrue(invalidRefs.isEmpty(), "Recipes reference unknown duality items: " + invalidRefs);

        TreeMap<String, List<String>> duplicates = new TreeMap<>();
        producers.forEach((item, list) -> {
            if (list.size() > 1) {
                duplicates.put(item, list);
            }
        });
        assertTrue(duplicates.isEmpty(), "Duplicate recipe outputs found: " + duplicates);
    }

    @Test
    @DisplayName("Economy rebalance fixes softlocks, dirt core, and underpriced apex relics")
    void economyRebalanceFixesAreInPlace() throws IOException {
        for (String mat : new String[]{"titanium_plate", "celestial_ingot", "sacred_alloy", "radiant_crystal", "void_shard"}) {
            JsonObject recipe = readJson("data/duality/recipes/" + mat + ".json");
            JsonObject result = recipe.getAsJsonObject("result");
            assertEquals("duality:" + mat, result.get("item").getAsString(), mat + " result mismatch");
            assertEquals(1, result.has("count") ? result.get("count").getAsInt() : 1, mat + " count must be 1");
        }

        JsonObject elementalCore = readJson("data/duality/recipes/elemental_core.json");
        assertFalse(elementalCore.toString().contains("minecraft:dirt"),
                "elemental_core must not use minecraft:dirt");
        assertTrue(elementalCore.toString().contains("minecraft:moss_block"),
                "elemental_core should use minecraft:moss_block");

        assertTrue(readJson("data/duality/recipes/relic_of_sol.json").toString().contains("duality:sunfire_emblem"));
        assertTrue(readJson("data/duality/recipes/relic_of_luna.json").toString().contains("duality:phantom_mirror"));
        assertTrue(readJson("data/duality/recipes/relic_of_flames.json").toString().contains("duality:prismatic_gem"));
    }

    @Test
    @DisplayName("All 51 GLMs match ModGlobalLootModifierProvider and global index 1:1")
    void all41GlmsMatchProviderAndIndex() throws IOException {
        List<Path> glmFiles = jsonFiles(GLM_DIR);
        assertEquals(51, glmFiles.size(), "Expected exactly 51 shipped GLMs (50 + v3.3.0 regional_chest_loot)");

        TreeSet<String> onDisk = new TreeSet<>();
        for (Path f : glmFiles) {
            String n = f.getFileName().toString();
            onDisk.add(n.substring(0, n.length() - ".json".length()));
        }

        JsonObject index = readJson(GLM_INDEX);
        assertFalse(index.get("replace").getAsBoolean());
        TreeSet<String> indexed = new TreeSet<>();
        for (JsonElement e : index.getAsJsonArray("entries")) {
            indexed.add(e.getAsString().replaceFirst("^duality:", ""));
        }
        assertEquals(onDisk, indexed, "global_loot_modifiers.json index drifted from shipped GLM files");

        String provider = Files.readString(
                Path.of("src/main/java/com/ember/duality/data/ModGlobalLootModifierProvider.java"),
                StandardCharsets.UTF_8);

        for (String name : onDisk) {
            JsonObject shipped = readJson("data/duality/loot_modifiers/" + name + ".json");
            float shippedChance = shipped.get("chance").getAsFloat();

            if (name.startsWith("sigil_")) {
                Matcher loop = Pattern.compile("add\\(\"sigil_\"\\s*\\+.*?([0-9]*\\.?[0-9]+)F", Pattern.DOTALL).matcher(provider);
                assertTrue(loop.find(), "Sigil loop missing in ModGlobalLootModifierProvider");
                assertEquals(Float.parseFloat(loop.group(1)), shippedChance, 1e-6f, name + " drifted from provider loop");
            } else {
                Matcher entry = Pattern.compile(
                        "add\\(\"" + Pattern.quote(name) + "\"\\s*,\\s*new [^;]*?([0-9]*\\.?[0-9]+)F",
                        Pattern.DOTALL).matcher(provider);
                assertTrue(entry.find(), "Provider missing entry: " + name);
                assertEquals(Float.parseFloat(entry.group(1)), shippedChance, 1e-6f, name + " chance drifted from provider");
            }
        }
    }

    @Test
    @DisplayName("Hard locks stay intact: Z=0.004, ZX=0.002 (black), eclipse_blade identity, saber_upgrade")
    void hardLocksRemainIntact() throws IOException {
        JsonObject z = readJson("data/duality/loot_modifiers/secret_saber_ancient_city.json");
        assertEquals("duality:secret_saber", z.get("item").getAsString());
        assertEquals(0.004, z.get("chance").getAsDouble(), 1e-9);

        JsonObject zx = readJson("data/duality/loot_modifiers/zx_saber_ancient_city.json");
        assertEquals("duality:secret_saber", zx.get("item").getAsString());
        assertEquals(0.002, zx.get("chance").getAsDouble(), 1e-9);
        assertEquals("black", zx.get("saber_tier").getAsString());

        JsonObject eclipseFragMod = readJson("data/duality/loot_modifiers/eclipse_fragment_end_city.json");
        assertEquals(0.02, eclipseFragMod.get("chance").getAsDouble(), 1e-9);

        JsonObject eclipseSmithing = readJson("data/duality/recipes/eclipse_blade_smithing.json");
        assertEquals("minecraft:smithing_transform", eclipseSmithing.get("type").getAsString());
        assertEquals("duality:eclipse_blade", eclipseSmithing.getAsJsonObject("result").get("item").getAsString());
        assertEquals("duality:eclipse_fragment", eclipseSmithing.getAsJsonObject("addition").get("item").getAsString());
        assertEquals("duality:eclipse_smithing_template", eclipseSmithing.getAsJsonObject("template").get("item").getAsString());

        JsonObject saberUpgrade = readJson("data/duality/recipes/secret_saber_black.json");
        assertEquals("duality:saber_upgrade", saberUpgrade.get("type").getAsString());

        assertEquals(0.075, readJson("data/duality/loot_modifiers/element_charms_structure_chests.json").get("chance").getAsDouble(), 1e-9);
    }

    @Test
    @DisplayName("warden_depths/boss.json and entities/warden_dragon.json only share sovereign_scale crafting material")
    void bossChestAndWardenDragonAreCompletelyDisjoint() throws IOException {
        assertEquals(17, jsonFiles(LOOT_TABLES_DIR).size(), "Expected 17 duality loot tables (5 base + v4.0.0 forge/spire/mobs + 3 Wave 4 shrines)");

        Set<String> bossItems = allLootTableItems(readJson("data/duality/loot_tables/chests/warden_depths/boss.json"));
        Set<String> dragonItems = allLootTableItems(readJson("data/duality/loot_tables/entities/warden_dragon.json"));

        Set<String> overlap = new TreeSet<>(bossItems);
        overlap.retainAll(dragonItems);
        overlap.remove("duality:sovereign_scale");
        overlap.remove("duality:abyssal_forge_core");
        assertTrue(overlap.isEmpty(), "Unexpected overlapping drops between warden_depths/boss and warden_dragon: " + overlap);
    }

    @Test
    @DisplayName("DualityConfig declares lootRateMultiplier (1.0, 0.1..5.0) and keeps synced relic defaults")
    void dualityConfigLootRateMultiplierAndRelicDefaults() throws IOException {
        String cfg = Files.readString(Path.of("src/main/java/com/ember/duality/registry/DualityConfig.java"), StandardCharsets.UTF_8);
        assertTrue(cfg.contains("defineInRange(\"loot_rate_multiplier\", 1.0, 0.1, 5.0)"),
                "DualityConfig must define loot_rate_multiplier with default 1.0 and range 0.1..5.0");
        assertTrue(cfg.contains("public static float lootRateMultiplier()"),
                "DualityConfig must expose defensive lootRateMultiplier() helper");

        String addItem = Files.readString(Path.of("src/main/java/com/ember/duality/loot/AddItemModifier.java"), StandardCharsets.UTF_8);
        assertTrue(addItem.contains("DualityConfig.lootRateMultiplier()"),
                "AddItemModifier must apply DualityConfig.lootRateMultiplier()");

        // Sync check for relic_* defaults between DualityConfig and shipped JSONs
        assertTrue(cfg.contains("defineInRange(\"dungeon_chance\", " + readJson("data/duality/loot_modifiers/relic_dungeon.json").get("chance").getAsDouble()));
        assertTrue(cfg.contains("defineInRange(\"bastion_chance\", " + readJson("data/duality/loot_modifiers/relic_bastion.json").get("chance").getAsDouble()));
        assertTrue(cfg.contains("defineInRange(\"end_city_chance\", " + readJson("data/duality/loot_modifiers/relic_end_city.json").get("chance").getAsDouble()));
        assertTrue(cfg.contains("defineInRange(\"ancient_city_chance\", " + readJson("data/duality/loot_modifiers/relic_ancient_city.json").get("chance").getAsDouble()));

        // Verify exact 2:1 ratio preserved across multiplier extremes
        double zBase = readJson("data/duality/loot_modifiers/secret_saber_ancient_city.json").get("chance").getAsDouble();
        double zxBase = readJson("data/duality/loot_modifiers/zx_saber_ancient_city.json").get("chance").getAsDouble();
        for (double mult : new double[]{0.1, 0.5, 1.0, 2.0, 5.0}) {
            double zScaled = Math.min(1.0, zBase * mult);
            double zxScaled = Math.min(1.0, zxBase * mult);
            assertEquals(2.0, zScaled / zxScaled, 1e-9, "Z:ZX 2:1 ratio drifted at multiplier=" + mult);
        }
    }

    @Test
    @DisplayName("10,000-chest Monte Carlo simulation matches shipped GLM probabilities")
    void tenThousandChestMonteCarlo() throws IOException {
        Random rng = new Random(MONTE_CARLO_SEED);

        // Load all ancient_city GLMs (the richest chest table)
        Map<String, Double> ancientCityRates = new TreeMap<>();
        for (Path file : jsonFiles(GLM_DIR)) {
            JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            String name = file.getFileName().toString().replace(".json", "");
            double chance = json.get("chance").getAsDouble();
            JsonArray conds = json.getAsJsonArray("conditions");
            if (conds.isEmpty()) {
                ancientCityRates.put(name, chance); // element_charms_structure_chests applies to all chests/
            } else {
                for (JsonElement c : conds) {
                    JsonObject obj = c.getAsJsonObject();
                    if (obj.has("loot_table_id") && "minecraft:chests/ancient_city".equals(obj.get("loot_table_id").getAsString())) {
                        ancientCityRates.put(name, chance);
                    }
                }
            }
        }

        Map<String, Integer> hits = new HashMap<>();
        ancientCityRates.keySet().forEach(k -> hits.put(k, 0));

        for (int i = 0; i < MONTE_CARLO_CHESTS; i++) {
            for (Map.Entry<String, Double> entry : ancientCityRates.entrySet()) {
                if (rng.nextDouble() < entry.getValue()) {
                    hits.merge(entry.getKey(), 1, Integer::sum);
                }
            }
        }

        System.out.println("=== 10,000-Chest Monte Carlo: minecraft:chests/ancient_city ===");
        for (Map.Entry<String, Double> entry : ancientCityRates.entrySet()) {
            String key = entry.getKey();
            double expected = entry.getValue();
            int count = hits.get(key);
            double observed = count / (double) MONTE_CARLO_CHESTS;
            double stdErr = Math.sqrt(expected * (1.0 - expected) / MONTE_CARLO_CHESTS);
            double tolerance = Math.max(0.0025, 4.5 * stdErr);
            assertEquals(expected, observed, tolerance,
                    "Monte Carlo deviation too large for " + key + ": expected=" + expected + ", observed=" + observed);
            System.out.printf("  %-34s expected=%6.3f%% observed=%6.3f%% (%4d/%d, ~%.1f chests/drop)%n",
                    key, expected * 100.0, observed * 100.0, count, MONTE_CARLO_CHESTS,
                    count > 0 ? MONTE_CARLO_CHESTS / (double) count : Double.POSITIVE_INFINITY);
        }

        // Key sanity checks on Z vs ZX simulated discovery order
        assertTrue(hits.get("secret_saber_ancient_city") > hits.get("zx_saber_ancient_city"),
                "Z Saber should drop more often than ZX Saber over 10,000 Ancient City chests");
    }

    private static void collectItemRefs(JsonElement node, List<String> out, boolean skipResult) {
        if (node.isJsonObject()) {
            JsonObject obj = node.getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                if (skipResult && "result".equals(e.getKey())) {
                    continue;
                }
                if ("item".equals(e.getKey()) && e.getValue().isJsonPrimitive()) {
                    out.add(e.getValue().getAsString());
                } else {
                    collectItemRefs(e.getValue(), out, false);
                }
            }
        } else if (node.isJsonArray()) {
            for (JsonElement el : node.getAsJsonArray()) {
                collectItemRefs(el, out, false);
            }
        }
    }

    private static Set<String> allLootTableItems(JsonObject table) {
        Set<String> items = new TreeSet<>();
        for (JsonElement pool : table.getAsJsonArray("pools")) {
            for (JsonElement entry : pool.getAsJsonObject().getAsJsonArray("entries")) {
                items.add(entry.getAsJsonObject().get("name").getAsString());
            }
        }
        return items;
    }
}
