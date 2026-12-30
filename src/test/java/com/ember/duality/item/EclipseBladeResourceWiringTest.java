package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static com.ember.duality.item.AethernoxBowResourceWiringTest.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies v3.0.0 Eclipse Blade resource wiring: forge branch names, smithing recipe labels,
 * sound events (legacy detonation + v3.0.0 martial SFX), and item model/texture integrity.
 */
class EclipseBladeResourceWiringTest {

    private static final Path BLADE = Path.of("src", "main", "java", "com", "ember", "duality",
            "item", "EclipseBladeItem.java");

    private static final Set<String> DETONATE_SOUNDS = Set.of(
            "eclipse_detonate_holy", "eclipse_detonate_unholy", "eclipse_detonate_balance");

    private static final Set<String> MARTIAL_OGG_FILES = Set.of(
            "eclipse_qi_charge.ogg",
            "eclipse_perfect_ping.ogg",
            "eclipse_parry.ogg",
            "eclipse_dash.ogg",
            "eclipse_wave.ogg",
            "eclipse_sheathe_pop.ogg");

    @Test
    @DisplayName("Every forge branch has a non-blank display name")
    void forgeBranchesAreNamed() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");
        for (String key : new String[]{
                "item.duality.eclipse_blade",
                "item.duality.eclipse_blade.stage2.holy",
                "item.duality.eclipse_blade.stage2.unholy",
                "item.duality.eclipse_blade.stage3"}) {
            assertTrue(lang.has(key), "No display name for " + key);
            assertFalse(lang.get(key).getAsString().isBlank(), key + " is blank");
        }
    }

    @Test
    @DisplayName("All 6 v3.0.0 martial arts .ogg sound files exist on disk")
    void martialOggFilesExist() {
        for (String ogg : MARTIAL_OGG_FILES) {
            Path p = Path.of("src", "main", "resources", "assets", "duality", "sounds", "eclipse", ogg);
            assertTrue(Files.isRegularFile(p), "Missing martial SFX asset: " + p);
        }
    }

    @Test
    @DisplayName("Legacy detonation sound events remain defined and subtitled")
    void detonationSoundEventsAreWired() throws IOException {
        JsonObject sounds = json("assets/duality/sounds.json");
        JsonObject lang = json("assets/duality/lang/en_us.json");

        for (String event : DETONATE_SOUNDS) {
            assertTrue(sounds.has(event), "sounds.json missing " + event);
            JsonObject entry = sounds.getAsJsonObject(event);
            assertTrue(entry.has("subtitle"), event + " has no subtitle");
            assertTrue(lang.has(entry.get("subtitle").getAsString()),
                    event + " subtitle missing from en_us.json");
            JsonArray list = entry.getAsJsonArray("sounds");
            assertNotNull(list, event + " defines no sounds");
            assertFalse(list.isEmpty(), event + " has empty sounds array");
        }
    }

    @Test
    @DisplayName("Smithing template labels match eclipse_blade_smithing.json")
    void smithingTemplateLabelsMatchTheRecipe() throws IOException {
        JsonObject recipe = json("data/duality/recipes/eclipse_blade_smithing.json");
        JsonObject lang = json("assets/duality/lang/en_us.json");

        assertEquals("minecraft:smithing_transform", recipe.get("type").getAsString());
        assertEquals("duality:eclipse_smithing_template",
                recipe.getAsJsonObject("template").get("item").getAsString());
        assertEquals("duality:eclipse_blade", recipe.getAsJsonObject("result").get("item").getAsString());

        String addition = recipe.getAsJsonObject("addition").get("item").getAsString();
        String additionName = lang.get("item.duality." + addition.substring("duality:".length())).getAsString();
        String slotLabel = lang.get("item.duality.smithing_template.eclipse_upgrade.additions_slot_description")
                .getAsString();
        String ingredients = lang.get("item.duality.smithing_template.eclipse_upgrade.ingredients").getAsString();

        assertTrue(slotLabel.contains(additionName),
                "Slot label \"" + slotLabel + "\" must mention " + additionName);
        assertTrue(ingredients.contains(additionName),
                "Ingredients line \"" + ingredients + "\" must mention " + additionName);
    }

    @Test
    @DisplayName("Item model exists and EclipseBladeItem references ECLIPSE_WHETSTONE & martial SFX")
    void modelAndSourceWiringAreValid() throws IOException {
        JsonObject model = json("assets/duality/models/item/eclipse_blade.json");
        JsonObject textures = model.getAsJsonObject("textures");
        assertNotNull(textures, "eclipse_blade.json missing textures");
        for (var entry : textures.entrySet()) {
            String ref = entry.getValue().getAsString();
            if (!ref.startsWith("duality:")) continue;
            String path = "assets/duality/textures/" + ref.substring("duality:".length()) + ".png";
            try (InputStream png = getClass().getClassLoader().getResourceAsStream(path)) {
                assertNotNull(png, "Missing texture " + ref);
            }
        }

        String src = Files.readString(BLADE, StandardCharsets.UTF_8);
        assertTrue(src.contains("ModItems.ECLIPSE_WHETSTONE.get()"));
        assertTrue(src.contains("ModSounds.ECLIPSE_QI_CHARGE.get()"));
        assertTrue(src.contains("ModSounds.ECLIPSE_PERFECT_PING.get()"));
        assertTrue(src.contains("ModSounds.ECLIPSE_DASH.get()"));
        assertTrue(src.contains("ModSounds.ECLIPSE_WAVE.get()"));
        assertTrue(src.contains("ModSounds.ECLIPSE_SHEATHE_POP.get()"));
    }
}
