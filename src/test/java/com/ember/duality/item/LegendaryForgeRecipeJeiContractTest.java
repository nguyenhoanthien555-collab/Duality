package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies the JEI-visible Legendary Forge &amp; Equinox Forge recipes:
 * 5 Stage II/swap recipes use {@code type = duality:legendary_forge},
 * 12 apex upgrade recipes (Stage III &amp; Awakened Tridents) are exclusive to {@code type = duality:equinox_forge},
 * hidden {@code legendary_upgrade.json} is removed, {@code EclipseBladeItem} no longer
 * appends forge recipes inside its tooltip, and {@code ModCreativeTab} exposes staged variants.
 */
final class LegendaryForgeRecipeJeiContractTest {

    private static final Path RECIPES_DIR = Path.of("src/main/resources/data/duality/recipes");

    private static final List<String> LEGENDARY_FORGE_RECIPES = List.of(
            "eclipse_blade_stage2_solar.json",
            "eclipse_blade_stage2_lunar.json",
            "eclipse_blade_swap_to_lunar.json",
            "eclipse_blade_swap_to_solar.json",
            "aethernox_bow_stage2.json"
    );

    private static final List<String> EQUINOX_FORGE_APEX_RECIPES = List.of(
            "eclipse_blade_stage3_from_solar.json",
            "eclipse_blade_stage3_from_lunar.json",
            "aethernox_bow_stage3.json",
            "fire_trident_awakened.json",
            "water_trident_awakened.json",
            "earth_trident_awakened.json",
            "lightning_trident_awakened.json",
            "ice_trident_awakened.json",
            "nature_trident_awakened.json",
            "light_trident_awakened.json",
            "darkness_trident_awakened.json",
            "wind_trident_awakened.json"
    );

    @Test
    void hiddenCustomRecipeRemovedAndAll17ExplicitJeiRecipesValid() throws Exception {
        assertFalse(Files.exists(RECIPES_DIR.resolve("legendary_upgrade.json")),
                "Hidden duality:legendary_upgrade recipe must be replaced by explicit JEI-visible recipes");

        for (String name : LEGENDARY_FORGE_RECIPES) {
            Path file = RECIPES_DIR.resolve(name);
            assertTrue(Files.exists(file), "Missing recipe JSON: " + name);
            JsonObject obj = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("duality:legendary_forge", obj.get("type").getAsString(), name);
            assertTrue(obj.has("input_weapon"), "Missing input_weapon in " + name);
            assertTrue(obj.has("ingredients"), "Missing ingredients in " + name);
            assertTrue(obj.has("result"), "Missing result in " + name);

            JsonObject input = obj.getAsJsonObject("input_weapon");
            JsonObject result = obj.getAsJsonObject("result");
            assertEquals(input.get("item").getAsString(), result.get("item").getAsString(),
                    "Result item must match input_weapon in " + name);

            JsonArray ings = obj.getAsJsonArray("ingredients");
            assertFalse(ings.isEmpty(), "Empty ingredients in " + name);
            assertTrue(ings.size() <= 8, "Exceeds 3x3 crafting grid with weapon in " + name);
            for (JsonElement elem : ings) {
                assertTrue(elem.getAsJsonObject().has("item") || elem.getAsJsonObject().has("tag"),
                        "Invalid ingredient entry in " + name);
            }
        }

        for (String name : EQUINOX_FORGE_APEX_RECIPES) {
            Path file = RECIPES_DIR.resolve(name);
            assertTrue(Files.exists(file), "Missing Equinox Forge apex recipe JSON: " + name);
            JsonObject obj = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("duality:equinox_forge", obj.get("type").getAsString(), name);
            assertTrue(obj.has("center"), "Missing center in " + name);
            assertTrue(obj.has("reagents"), "Missing reagents in " + name);
            assertTrue(obj.has("result"), "Missing result in " + name);

            JsonObject center = obj.getAsJsonObject("center");
            JsonObject result = obj.getAsJsonObject("result");
            assertEquals(center.get("item").getAsString(), result.get("item").getAsString(),
                    "Result item must match center in " + name);

            JsonArray reagents = obj.getAsJsonArray("reagents");
            assertFalse(reagents.isEmpty(), "Empty reagents in " + name);
            assertTrue(reagents.size() <= 4, "Exceeds 4 pedestal reagent slots in " + name);
            for (JsonElement elem : reagents) {
                assertTrue(elem.getAsJsonObject().has("item") || elem.getAsJsonObject().has("tag"),
                        "Invalid reagent entry in " + name);
            }
        }
    }

    @Test
    void legendaryForgeRecipeIsNotSpecialForJeiVisibility() throws Exception {
        String src = Files.readString(Path.of("src/main/java/com/ember/duality/item/LegendaryForgeRecipe.java"),
                StandardCharsets.UTF_8);
        assertTrue(src.contains("public boolean isSpecial()"), "Must override isSpecial()");
        assertTrue(src.contains("return false;"), "isSpecial() must return false so JEI indexes every forge rung");
    }

    @Test
    void eclipseBladeTooltipOmitsForgeRecipesAndShowsStageOnly() throws Exception {
        String src = Files.readString(Path.of("src/main/java/com/ember/duality/item/EclipseBladeItem.java"),
                StandardCharsets.UTF_8);
        assertFalse(src.contains("ForgeTooltip.appendNextForge"),
                "EclipseBladeItem tooltip must not print crafting recipes");
        assertTrue(src.contains("item.duality.eclipse_blade.tooltip.stage"),
                "EclipseBladeItem tooltip must show current forge stage");
    }

    @Test
    void creativeTabExposesStagedEclipseAndAethernoxVariants() throws Exception {
        String src = Files.readString(Path.of("src/main/java/com/ember/duality/registry/ModCreativeTab.java"),
                StandardCharsets.UTF_8);
        assertTrue(src.contains("BRANCH_HOLY"), "Creative tab must expose Ascendant Eclipse (Stage II Solar)");
        assertTrue(src.contains("BRANCH_UNHOLY"), "Creative tab must expose Descendant Eclipse (Stage II Lunar)");
        assertTrue(src.contains("STAGE_ABSOLUTE"), "Creative tab must expose Stage III Absolute variants");
    }
}
