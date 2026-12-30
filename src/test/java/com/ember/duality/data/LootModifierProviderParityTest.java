package com.ember.duality.data;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether {@code ModGlobalLootModifierProvider} still generates the loot modifiers that actually ship.
 *
 * <p>The provider is registered with the data generator, so {@code runData} writes both
 * {@code data/duality/loot_modifiers/} and the {@code global_loot_modifiers.json} index that decides which
 * of those files Forge loads at all. That makes silent drift between the two unusually expensive: the
 * provider had fallen to twenty-two of the thirty-nine shipped modifiers, so regenerating would have
 * written an index omitting Element Charm chest drops, every boss drop, the Artifact Core and Relic
 * Fragment gates and nine artifacts and relics — turning off a third of the mod's acquisition without
 * touching a line of logic — and would have rewritten the four Light and Dark Piece rates it did declare.
 *
 * <p>Compared as source text against the shipped resources rather than by running the generator, for the
 * usual reason: {@code GlobalLootModifierProvider} needs a {@code PackOutput} and the item registry needs
 * ModLauncher, and neither exists in a unit-test JVM. Every field that ends up in the JSON is checked —
 * the entry name, the modifier type, the loot table it is conditioned on, the item, and the chance — so
 * this fails on a drifted number as readily as on a missing entry.
 */
class LootModifierProviderParityTest {

    private static final String MODIFIERS = "data/duality/loot_modifiers";
    private static final String INDEX = "data/forge/loot_modifiers/global_loot_modifiers.json";

    /** One {@code add(...)} call in the provider, reduced to the fields that reach the JSON. */
    private record Declared(String type, String table, String itemConstant, float chance, String saberTier) {}

    /**
     * One shipped resource, read off the classpath so it is the packaged copy that is checked.
     *
     * <p>The equivalent helper in {@code AethernoxBowResourceWiringTest} is package-private, and widening
     * it to share would change another test's surface for this one's convenience.
     */
    private static JsonObject json(String path) throws IOException {
        try (InputStream stream = LootModifierProviderParityTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    private static String providerSource() throws IOException {
        return Files.readString(Path.of("src", "main", "java", "com", "ember", "duality", "data",
                "ModGlobalLootModifierProvider.java"));
    }

    /**
     * Every {@code add("name", new Modifier(...))} the provider declares literally.
     *
     * <p>The Sigil entries are built in a loop from a table array, so their names are not literals and they
     * are added separately by {@link #declaredSigils}. Everything else is one call with a literal name.
     */
    private static Map<String, Declared> declaredEntries(String source) {
        Map<String, Declared> declared = new LinkedHashMap<>();
        Matcher m = Pattern.compile("add\\(\\s*\"([a-z0-9_]+)\"\\s*,\\s*new ([\\w.]+)\\(\\s*(.*?)\\)\\s*\\);",
                Pattern.DOTALL).matcher(source);
        while (m.find()) {
            String name = m.group(1);
            String type = m.group(2).substring(m.group(2).lastIndexOf('.') + 1);
            String body = m.group(3);

            Matcher table = Pattern.compile("LootTableIdCondition\\.builder\\(new ResourceLocation\\(\"([\\w/]+)\"\\)")
                    .matcher(body);
            Matcher item = Pattern.compile("ModItems\\.([A-Z0-9_]+)\\.get\\(\\)").matcher(body);
            Matcher chance = Pattern.compile("([0-9]*\\.?[0-9]+)F").matcher(body);

            assertTrue(chance.find(), "No chance literal in the add(\"" + name + "\", ...) call");
            Matcher saberTierMatcher = Pattern.compile(",\\s*\"([a-z0-9_]+)\"\\s*$")
                    .matcher(body.substring(chance.end()).trim());
            declared.put(name, new Declared(
                    type,
                    table.find() ? table.group(1) : null,
                    item.find() ? item.group(1) : null,
                    Float.parseFloat(chance.group(1)),
                    saberTierMatcher.find() ? saberTierMatcher.group(1) : ""));
        }
        assertFalse(declared.isEmpty(), "No add(...) calls parsed out of the provider at all");
        return declared;
    }

    /** The loop-built Sigil entries, keyed the same way the provider names them. */
    private static Map<String, Declared> declaredSigils(String source) {
        Matcher loop = Pattern.compile("for \\(String table : new String\\[\\]\\{(.*?)\\}\\)(.*?)\\n        \\}",
                Pattern.DOTALL).matcher(source);
        assertTrue(loop.find(), "The Sigil loop is gone; if it was unrolled into literal add(...) calls "
                + "this helper should be deleted rather than left asserting a shape that no longer exists");

        Matcher chance = Pattern.compile("([0-9]*\\.?[0-9]+)F").matcher(loop.group(2));
        assertTrue(chance.find(), "No chance literal in the Sigil loop");
        float rate = Float.parseFloat(chance.group(1));

        Map<String, Declared> sigils = new LinkedHashMap<>();
        Matcher tables = Pattern.compile("\"([\\w/]+)\"").matcher(loop.group(1));
        while (tables.find()) {
            String table = tables.group(1);
            sigils.put("sigil_" + table.substring(table.indexOf('/') + 1),
                    new Declared("AddOneOfModifier", table, null, rate, ""));
        }
        assertEquals(4, sigils.size(), "Expected four Sigil tables in the loop, parsed: " + sigils.keySet());
        return sigils;
    }

    private static Map<String, Declared> allDeclared() throws IOException {
        String source = providerSource();
        Map<String, Declared> declared = new LinkedHashMap<>(declaredEntries(source));
        declaredSigils(source).forEach((name, entry) -> assertTrue(declared.put(name, entry) == null,
                name + " is declared both literally and by the Sigil loop"));
        return declared;
    }

    /** Maps a {@code ModItems} constant onto its registry id, asserting the naming convention holds. */
    private static String registryId(String constant) throws IOException {
        String modItems = Files.readString(Path.of("src", "main", "java", "com", "ember", "duality",
                "registry", "ModItems.java"));
        Matcher m = Pattern.compile("RegistryObject<Item>\\s+" + constant
                + "\\s*=\\s*[^;]*?register\\w*\\(\\s*\"([a-z0-9_]+)\"", Pattern.DOTALL).matcher(modItems);
        if (m.find()) {
            assertEquals(constant, m.group(1).toUpperCase(Locale.ROOT),
                    "ModItems constants are named after their id upper-cased everywhere else");
            return "duality:" + m.group(1);
        }
        Matcher trident = Pattern.compile("RegistryObject<Item>\\s+" + constant
                + "\\s*=\\s*registerTrident\\(com\\.ember\\.duality\\.trident\\.TridentAspectRegistry\\.([A-Z]+)\\)")
                .matcher(modItems);
        assertTrue(trident.find(), "ModItems does not register a constant named " + constant);
        String id = trident.group(1).toLowerCase(Locale.ROOT) + "_trident";
        assertEquals(constant, id.toUpperCase(Locale.ROOT));
        return "duality:" + id;
    }

    @Test
    @DisplayName("The provider declares exactly the loot modifiers that ship, and no others")
    void providerCoversEveryShippedModifier() throws IOException {
        TreeSet<String> declared = new TreeSet<>(allDeclared().keySet());
        TreeSet<String> shipped = shippedNames();

        TreeSet<String> missing = new TreeSet<>(shipped);
        missing.removeAll(declared);
        assertTrue(missing.isEmpty(),
                "These loot modifiers ship but the provider does not declare them, so running runData "
                        + "would write an index that leaves them out and switch them off: " + missing);

        TreeSet<String> extra = new TreeSet<>(declared);
        extra.removeAll(shipped);
        assertTrue(extra.isEmpty(),
                "The provider declares loot modifiers that ship no file, so running runData would add "
                        + "drops the mod does not currently have: " + extra);
    }

    @Test
    @DisplayName("Every declared chance, item and loot table matches the file that ships")
    void everyDeclaredFieldMatchesTheShippedJson() throws IOException {
        TreeMap<String, String> mismatches = new TreeMap<>();

        for (Map.Entry<String, Declared> entry : allDeclared().entrySet()) {
            String name = entry.getKey();
            Declared declared = entry.getValue();
            if (!shippedNames().contains(name)) {
                continue;   // reported by the coverage test above
            }
            JsonObject shipped = json(MODIFIERS + "/" + name + ".json");

            float shippedChance = shipped.get("chance").getAsFloat();
            if (Math.abs(shippedChance - declared.chance()) > 1.0e-6f) {
                mismatches.put(name + " chance",
                        "provider " + declared.chance() + " vs shipped " + shippedChance);
            }

            String shippedType = shipped.get("type").getAsString();
            String expectedType = switch (declared.type()) {
                case "AddItemModifier" -> "duality:add_item";
                case "AddOneOfModifier" -> "duality:add_one_of";
                case "AddElementCharmsModifier" -> "duality:add_element_charms";
                case "AddRegionalChestLootModifier" -> "duality:add_regional_chest_loot";
                default -> declared.type();
            };
            if (!shippedType.equals(expectedType)) {
                mismatches.put(name + " type", "provider " + expectedType + " vs shipped " + shippedType);
            }

            if (declared.itemConstant() != null) {
                String expected = registryId(declared.itemConstant());
                String actual = shipped.has("item") ? shipped.get("item").getAsString() : "(none)";
                if (!expected.equals(actual)) {
                    mismatches.put(name + " item", "provider " + expected + " vs shipped " + actual);
                }
            }

            String shippedSaberTier = shipped.has("saber_tier") ? shipped.get("saber_tier").getAsString() : "";
            if (!shippedSaberTier.equals(declared.saberTier())) {
                mismatches.put(name + " saber_tier",
                        "provider '" + declared.saberTier() + "' vs shipped '" + shippedSaberTier + "'");
            }

            String shippedTable = null;
            if (shipped.has("conditions")) {
                for (JsonElement condition : shipped.getAsJsonArray("conditions")) {
                    JsonObject object = condition.getAsJsonObject();
                    if (object.has("loot_table_id")) {
                        // The provider passes a bare path and Forge namespaces it to minecraft:.
                        shippedTable = object.get("loot_table_id").getAsString().replaceFirst("^minecraft:", "");
                    }
                }
            }
            if (!java.util.Objects.equals(shippedTable, declared.table())) {
                mismatches.put(name + " table", "provider " + declared.table() + " vs shipped " + shippedTable);
            }
        }

        assertTrue(mismatches.isEmpty(),
                "The generator and the shipped loot modifiers disagree, so regenerating would change what "
                        + "the mod drops: " + mismatches);
    }

    /**
     * The Charm chest budget, named rather than left to the sweep above.
     *
     * <p>{@link #everyDeclaredFieldMatchesTheShippedJson()} already compares every chance in the provider
     * against every shipped file, and would catch this drifting too — but it reports a diff over
     * thirty-nine entries, and this one number is not interchangeable with the others. It is the entire
     * probability budget that one chest roll spends, split 5% Basic and 2.5% above Basic by
     * {@code ElementCharmTier.chestLootTier}, and {@code ElementCharmLootConfigurationTest} measures its
     * distribution against the shipped JSON rather than against the provider. If the two copies of the
     * number ever part company, that suite keeps passing while {@code runData} silently rewrites the rate
     * it was measuring. Naming the entry here is what closes that loop.
     *
     * <p>The empty condition array is part of the same claim: this modifier carries no
     * {@code LootTableIdCondition}, so the only thing keeping Charms out of every loot table in the game is
     * the {@code chests/} gate inside {@code doApply}. A condition appearing here would mean the gate moved
     * into data, and the source assertion that guards it would no longer be guarding anything.
     */
    @Test
    @DisplayName("The Charm chest budget is one number: the provider's 0.075F is the shipped chance")
    void charmChestBudgetMatchesBetweenProviderAndShippedJson() throws IOException {
        Declared charms = allDeclared().get("element_charms_structure_chests");
        assertNotNull(charms, "The provider no longer declares element_charms_structure_chests, so running "
                + "runData would write an index without it and Element Charms would stop dropping from "
                + "chests entirely");
        assertEquals("AddElementCharmsModifier", charms.type(),
                "element_charms_structure_chests is generated by some other modifier class, so the "
                        + "one-roll-one-Charm distribution is no longer what produces chest Charms");
        assertEquals(0.075f, charms.chance(), 1.0e-7f,
                "The provider no longer declares the 7.5% one-roll budget. 2.5 of those points are the "
                        + "above-Basic slice and 5 are Basic, so moving this number moves both");

        JsonObject shipped = json(MODIFIERS + "/element_charms_structure_chests.json");
        assertEquals("duality:add_element_charms", shipped.get("type").getAsString(),
                "The shipped Charm chest modifier changed type");
        assertEquals(charms.chance(), shipped.get("chance").getAsFloat(), 1.0e-7f,
                "The provider declares " + charms.chance() + " but the shipped file reads "
                        + shipped.get("chance").getAsFloat() + ", so runData would change the Charm drop "
                        + "rate that ElementCharmLootConfigurationTest measures off the shipped file");

        assertEquals(0, shipped.getAsJsonArray("conditions").size(),
                "The Charm chest modifier now ships loot conditions. It is unconditioned on purpose — the "
                        + "table gate is the startsWith(\"chests/\") test inside doApply — so a condition "
                        + "here means the gate moved and the source assertion guarding it is now vacuous");
        assertNull(charms.table(),
                "The provider now conditions the Charm modifier on a single loot table, which would narrow "
                        + "chest Charms to that one table");
    }

    @Test
    @DisplayName("The global index names every shipped modifier and nothing that is missing")
    void indexMatchesTheShippedFiles() throws IOException {
        TreeSet<String> indexed = new TreeSet<>();
        for (JsonElement entry : json(INDEX).getAsJsonArray("entries")) {
            indexed.add(entry.getAsString().replaceFirst("^duality:", ""));
        }

        TreeSet<String> shipped = shippedNames();

        TreeSet<String> unlisted = new TreeSet<>(shipped);
        unlisted.removeAll(indexed);
        assertTrue(unlisted.isEmpty(),
                "These modifier files ship but are absent from global_loot_modifiers.json, so Forge never "
                        + "loads them and their drops silently do not happen: " + unlisted);

        TreeSet<String> dangling = new TreeSet<>(indexed);
        dangling.removeAll(shipped);
        assertTrue(dangling.isEmpty(),
                "The index names modifiers with no file behind them: " + dangling);
    }

    /** The modifier file names as actually packaged. */
    private static TreeSet<String> shippedNames() throws IOException {
        URL url = LootModifierProviderParityTest.class.getClassLoader().getResource(MODIFIERS);
        assertNotNull(url, "Missing resource directory: " + MODIFIERS);

        Path directory;
        try {
            directory = Path.of(url.toURI());
        } catch (URISyntaxException | java.nio.file.FileSystemNotFoundException e) {
            throw new IOException("Cannot walk resource directory " + MODIFIERS, e);
        }

        List<String> names = new ArrayList<>();
        try (var entries = Files.list(directory)) {
            entries.map(entry -> entry.getFileName().toString())
                    .filter(entry -> entry.endsWith(".json"))
                    .forEach(entry -> names.add(entry.substring(0, entry.length() - ".json".length())));
        }
        assertFalse(names.isEmpty(), "No loot modifier files found on the classpath at all");
        return new TreeSet<>(names);
    }
}
