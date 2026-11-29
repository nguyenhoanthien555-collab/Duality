package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The forge chain that gates both legendary weapons, and the loot table that feeds it.
 *
 * <p>Recipes are the one part of this system with no compile-time protection at all. A recipe naming an
 * item that does not exist does not fail the build; it fails silently at data load, and the only symptom
 * is a recipe the player can never craft. The chain here is deliberately deep — each legendary sits
 * behind an Artifact Core, which sits behind Greater Essence — so a single broken link strands
 * everything above it, which is exactly the failure this suite is meant to make loud.
 *
 * <p>The Artifact Core gate is asserted explicitly rather than left implicit. It is the pinch point that
 * makes both legendaries share a progression floor, and because two dozen other recipes consume the
 * same Core, quietly removing it from one branch would let that branch skip a tier of progression
 * while every other branch still paid for it.
 */
class LegendaryLadderRecipeWiringTest {

    private static final String RECIPES = "data/duality/recipes/";

    /** Every {@code item} string anywhere inside a recipe's ingredient tree. */
    private static Set<String> ingredientsOf(JsonObject recipe) {
        Set<String> items = new HashSet<>();
        collect(recipe, items);
        // The result is not an ingredient. Removing it keeps a recipe that produces what it consumes
        // from appearing to satisfy its own gate.
        JsonObject result = recipe.getAsJsonObject("result");
        if (result != null && result.has("item")) {
            items.remove(result.get("item").getAsString());
        }
        return items;
    }

    private static void collect(Object node, Set<String> items) {
        if (node instanceof JsonObject object) {
            if (object.has("result")) {
                // Walk everything except the result subtree.
                object.entrySet().stream()
                        .filter(e -> !e.getKey().equals("result"))
                        .forEach(e -> collect(e.getValue(), items));
                return;
            }
            if (object.has("item") && object.get("item").isJsonPrimitive()) {
                items.add(object.get("item").getAsString());
            }
            object.entrySet().forEach(e -> collect(e.getValue(), items));
        } else if (node instanceof JsonArray array) {
            array.forEach(element -> collect(element, items));
        }
    }

    private static void assertConsumes(String recipe, String ingredient) throws IOException {
        Set<String> items = ingredientsOf(json(RECIPES + recipe + ".json"));
        assertTrue(items.contains(ingredient),
                recipe + " no longer consumes " + ingredient + ", which breaks the forge chain. It "
                        + "consumes: " + new TreeSet<>(items));
    }

    private static String resultOf(String recipe) throws IOException {
        JsonObject json = json(RECIPES + recipe + ".json");
        JsonObject result = json.getAsJsonObject("result");
        assertNotNull(result, recipe + " declares no result");
        return result.get("item").getAsString();
    }

    @Test
    @DisplayName("The Aethernox Bow sits behind a Divine Core, which sits behind the Artifact Core gate")
    void bowChainIsIntact() throws IOException {
        assertEquals("duality:aethernox_bow", resultOf("aethernox_bow"));
        assertConsumes("aethernox_bow", "duality:ancient_bow_limb");
        assertConsumes("aethernox_bow", "duality:celestial_string");
        assertConsumes("aethernox_bow", "duality:divine_core");

        assertEquals("duality:divine_core", resultOf("divine_core"));
        assertConsumes("divine_core", "duality:sacred_alloy");
        assertConsumes("divine_core", "duality:blessed_essence");
        assertConsumes("divine_core", "duality:artifact_core");
    }

    @Test
    @DisplayName("The Eclipse Blade sits behind an Eclipse Fragment, which sits behind the same gate")
    void bladeChainIsIntact() throws IOException {
        JsonObject smithing = json(RECIPES + "eclipse_blade_smithing.json");
        assertEquals("duality:eclipse_blade", smithing.getAsJsonObject("result").get("item").getAsString());
        assertEquals("duality:eclipse_fragment",
                smithing.getAsJsonObject("addition").get("item").getAsString(),
                "The blade's addition slot no longer takes the Fragment, which would move the blade off "
                        + "the Artifact Core gate the Fragment carries");

        assertEquals("duality:eclipse_fragment", resultOf("eclipse_fragment"));
        assertConsumes("eclipse_fragment", "duality:light_piece");
        assertConsumes("eclipse_fragment", "duality:dark_piece");
        assertConsumes("eclipse_fragment", "duality:artifact_core");
    }

    @Test
    @DisplayName("The Artifact Core itself is gated behind Greater Essence")
    void artifactCoreIsGatedBehindGreaterEssence() throws IOException {
        assertEquals("duality:artifact_core", resultOf("artifact_core"));
        assertConsumes("artifact_core", "duality:greater_essence");
    }

    @Test
    @DisplayName("Both legendaries share the Artifact Core gate, so neither can skip a progression tier")
    void bothLegendariesShareTheGate() throws IOException {
        // Stated as one assertion on purpose. The two branches above each check their own link, but the
        // property that matters for progression is that no branch reaches a legendary without passing
        // through the Core -- and that is only visible when both are checked together.
        assertTrue(ingredientsOf(json(RECIPES + "divine_core.json")).contains("duality:artifact_core"),
                "The bow branch bypasses the Artifact Core gate");
        assertTrue(ingredientsOf(json(RECIPES + "eclipse_fragment.json")).contains("duality:artifact_core"),
                "The blade branch bypasses the Artifact Core gate");
    }

    @Test
    @DisplayName("Both dynamic upgrade recipes name a serializer that is actually registered")
    void dynamicRecipesNameRegisteredSerialisers() throws IOException {
        // These two ship as a bare {"type": ...} with no ingredients, because the matching lives in Java.
        // That makes the type string the entire contract: misspell it and the recipe vanishes at load
        // with no error a player or a build would ever see.
        for (String recipe : new String[]{"legendary_upgrade", "element_charm_upgrade"}) {
            JsonObject json = json(RECIPES + recipe + ".json");
            assertEquals("duality:" + recipe, json.get("type").getAsString(),
                    recipe + ".json names a type that does not match its own file name, so the "
                            + "serializer registered under that name will never be reached");
            assertFalse(json.has("ingredients"),
                    recipe + " declares ingredients, but a dynamic recipe matches in Java -- data "
                            + "ingredients here are ignored and would mislead anyone reading it");
        }
    }

    @Test
    @DisplayName("Every loot modifier on disk is listed globally, and every listing has a file")
    void lootModifiersAreListedOneToOne() throws IOException {
        JsonObject global = json("data/forge/loot_modifiers/global_loot_modifiers.json");

        assertFalse(global.get("replace").getAsBoolean(),
                "global_loot_modifiers.json sets replace to true, which discards every other mod's "
                        + "loot modifiers instead of adding to them");

        Set<String> listed = new TreeSet<>();
        for (var entry : global.getAsJsonArray("entries")) {
            listed.add(entry.getAsString());
        }

        // Read the file list from the classpath rather than the source tree, so this reflects what is
        // actually packaged.
        Set<String> onDisk = new TreeSet<>();
        for (String name : listResources("data/duality/loot_modifiers")) {
            if (name.endsWith(".json")) {
                onDisk.add("duality:" + name.substring(0, name.length() - ".json".length()));
            }
        }

        assertFalse(onDisk.isEmpty(), "No loot modifier files found on the classpath at all");

        Set<String> unlisted = new TreeSet<>(onDisk);
        unlisted.removeAll(listed);
        assertTrue(unlisted.isEmpty(),
                "Loot modifier files that are never registered globally, so they simply do not run: "
                        + unlisted);

        Set<String> missing = new TreeSet<>(listed);
        missing.removeAll(onDisk);
        assertTrue(missing.isEmpty(),
                "Globally listed loot modifiers with no file behind them, which logs an error at load: "
                        + missing);
    }

    /**
     * File names directly inside a packaged resource directory.
     *
     * <p>Resolved through the classpath URL rather than by reading the directory as a stream. Streaming
     * a directory happens to yield a newline-separated listing under the app class loader, but it is not
     * specified to, and it returns nothing at all once the resources are packaged into a jar.
     */
    private static List<String> listResources(String directory) throws IOException {
        URL url = LegendaryLadderRecipeWiringTest.class.getClassLoader().getResource(directory);
        assertNotNull(url, "Missing resource directory: " + directory);

        Path path;
        try {
            path = Path.of(url.toURI());
        } catch (URISyntaxException | java.nio.file.FileSystemNotFoundException e) {
            throw new IOException("Cannot walk resource directory " + directory, e);
        }

        List<String> names = new ArrayList<>();
        try (var entries = Files.list(path)) {
            entries.forEach(entry -> names.add(entry.getFileName().toString()));
        }
        return names;
    }
}
