package com.ember.duality;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

public class RecipeAndContentIntegrityTest {

    @Test
    public void testVialOfTwilightIsCompletelyRemoved() {
        File recipe = new File("src/main/resources/data/duality/recipes/vial_of_twilight.json");
        assertFalse(recipe.exists(), "vial_of_twilight recipe must be deleted");

        File model = new File("src/main/resources/assets/duality/models/item/vial_of_twilight.json");
        assertFalse(model.exists(), "vial_of_twilight model must be deleted");

        File texture = new File("src/main/resources/assets/duality/textures/item/vial_of_twilight.png");
        assertFalse(texture.exists(), "vial_of_twilight texture must be deleted");
    }

    @Test
    public void testArtifactCoreRecipe() throws IOException {
        File file = new File("src/main/resources/data/duality/recipes/artifact_core.json");
        assertTrue(file.exists());

        try (FileReader reader = new FileReader(file)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject keys = json.getAsJsonObject("key");

            // Verify no flowers are used
            for (String k : keys.keySet()) {
                String item = keys.getAsJsonObject(k).get("item").getAsString();
                assertFalse(item.contains("dandelion"), "No flowers allowed");
                assertFalse(item.contains("tulip"), "No flowers allowed");
                assertFalse(item.contains("poppy"), "No flowers allowed");
                assertFalse(item.contains("orchid"), "No flowers allowed");
            }

            // Verify center Greater Essence
            assertEquals("duality:greater_essence", keys.getAsJsonObject("X").get("item").getAsString());

            // Output count is 2
            assertEquals(2, json.getAsJsonObject("result").get("count").getAsInt());
        }
    }

    @Test
    public void testHolyCrestMcmeta() throws IOException {
        File mcmeta = new File("src/main/resources/assets/duality/textures/item/holy_crest.png.mcmeta");
        assertTrue(mcmeta.exists(), "holy_crest.png.mcmeta must exist");

        try (FileReader reader = new FileReader(mcmeta)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            assertTrue(json.has("animation"), "Must define animation object");
            JsonObject anim = json.getAsJsonObject("animation");
            assertEquals(4, anim.getAsJsonArray("frames").size(), "Must have 4 frames");
        }
    }

    @Test
    public void testMobEffectIconsExist() {
        String[] icons = {"fire", "water", "lightning", "ice", "earth", "wind", "nature", "light", "darkness"};
        File dir = new File("src/main/resources/assets/duality/textures/mob_effect");
        assertTrue(dir.exists() && dir.isDirectory());

        for (String icon : icons) {
            File f = new File(dir, icon + ".png");
            assertTrue(f.exists() && f.length() > 0, "Icon must exist: " + icon);
        }
    }

    @Test
    public void testColossusAssetsAndRecipe() throws IOException {
        File model = new File("src/main/resources/assets/duality/models/item/colossus.json");
        assertTrue(model.exists(), "colossus.json model must exist");

        File texture = new File("src/main/resources/assets/duality/textures/item/colossus.png");
        assertTrue(texture.exists() && texture.length() > 0, "colossus.png texture must exist");

        File recipe = new File("src/main/resources/data/duality/recipes/colossus.json");
        assertTrue(recipe.exists(), "colossus.json recipe must exist");

        try (FileReader reader = new FileReader(recipe)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            assertEquals("duality:colossus", json.getAsJsonObject("result").get("item").getAsString());
            assertEquals(1, json.getAsJsonObject("result").get("count").getAsInt());
        }
    }

    /**
     * The only two recipes allowed to output more than one item.
     *
     * <p>Both are plain crafting materials that equipment recipes consume one or two at a time, and both
     * also drop from mobs. Normalising them to 1 would silently double the material cost of Eclipse
     * armour and six relics, which is a balance change rather than a consistency fix. They are named here
     * so the exception is visible in the assertion rather than buried in a skip, and
     * {@link #testTheTwoStackedMaterialsAreNotWornEquipment()} checks they are still materials.
     */
    private static final java.util.Set<String> STACKED_MATERIALS =
            java.util.Set.of("duality:abyssal_ingot", "duality:artifact_core", "duality:astral_prism",
                    "duality:eclipse_smithing_template", "duality:lunar_dust", "duality:solar_essence",
                    // v4.0.0 consumable oils & purifying whetstone are crafted in pairs (x2).
                    "duality:fire_oil", "duality:water_oil", "duality:ice_oil",
                    "duality:lightning_oil", "duality:earth_oil", "duality:nature_oil",
                    "duality:wind_oil", "duality:light_oil", "duality:darkness_oil",
                    "duality:purifying_whetstone");

    @Test
    public void testAllEquipmentRecipesOutputCountIsOne() throws IOException {
        File dir = new File("src/main/resources/data/duality/recipes");
        assertTrue(dir.exists() && dir.isDirectory());

        File[] files = dir.listFiles((d, name) -> name.endsWith(".json"));
        assertNotNull(files);

        java.util.Set<String> stacked = new java.util.TreeSet<>();
        int checked = 0;

        for (File f : files) {
            try (FileReader reader = new FileReader(f)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                if (json.has("result") && json.get("result").isJsonObject()) {
                    JsonObject result = json.getAsJsonObject("result");
                    String itemId = result.has("item") ? result.get("item").getAsString() : "";
                    if (itemId.startsWith("duality:")) {
                        checked++;
                        int count = result.has("count") ? result.get("count").getAsInt() : 1;
                        if (count != 1) {
                            stacked.add(itemId + " (x" + count + ", " + f.getName() + ")");
                        }
                    }
                }
            }
        }

        // A floor, so a listing that silently matches nothing cannot make this pass on no data.
        assertTrue(checked > 100, "Only " + checked + " Duality recipes were read out of " + dir
                + ", which is far fewer than the mod ships. The directory or the result shape has "
                + "changed and this test is no longer looking at the recipes it claims to check.");

        // Asserted as a set rather than skipped item by item: a third recipe outputting more than one
        // fails here, and so does an exemption that has stopped excusing anything, which is the signal
        // to trim the list rather than leave a stale allowance behind.
        java.util.Set<String> ids = new java.util.TreeSet<>();
        stacked.forEach(entry -> ids.add(entry.substring(0, entry.indexOf(" ("))));
        assertEquals(STACKED_MATERIALS, ids, "The recipes outputting more than one item are " + stacked
                + ". Exactly " + STACKED_MATERIALS + " are allowed to: everything else the mod crafts is "
                + "equipment, a relic, an artifact, a sigil or a ritual, and those are made one at a time.");
    }

    /**
     * The two stacked recipes are materials, which is the whole reason they are exempt.
     *
     * <p>Without this, the exemption above could be widened by turning one of the two into a worn item
     * rather than by editing the list, and a duplicated artifact would pass both tests.
     */
    @Test
    public void testTheTwoStackedMaterialsAreNotWornEquipment() throws IOException {
        File dir = new File("src/main/resources/data/curios/tags/items");
        assertTrue(dir.exists() && dir.isDirectory(), "Curios tag directory missing: " + dir);

        File[] tags = dir.listFiles((d, name) -> name.endsWith(".json"));
        assertNotNull(tags);
        assertTrue(tags.length > 0, "No Curios tags found in " + dir);

        for (File tag : tags) {
            String body = java.nio.file.Files.readString(tag.toPath());
            for (String material : STACKED_MATERIALS) {
                assertFalse(body.contains("\"" + material + "\""), material + " is listed in the Curios "
                        + "tag " + tag.getName() + ", so it is worn equipment and must be crafted one at "
                        + "a time. Either the recipe count or the exemption list is wrong.");
            }
        }
    }
}
