package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether a Ritual is actually obtainable and usable, checked from the shipped resources.
 *
 * <p>The same class of failure the Sigil wiring test exists for, and the same reason it cannot be caught
 * by compiling or by the skill and circle suites: an item missing from the Curios tag simply refuses to
 * enter the slot, a missing model renders the purple-black cube, a missing lang key shows the raw key. A
 * Ritual can be a perfectly valid spell with a beautiful circle that no player is able to equip.
 *
 * <p>Rituals deliberately ride the same Curios slot and the same item class as Sigils, so this also
 * asserts the other half of that decision: that adding nine entries displaced nothing already in the tag
 * or the language file.
 */
class ElementRitualResourceWiringTest {

    /** Registry path to the display name the tier fixed for it. */
    private static final Map<String, String> RITUALS = new LinkedHashMap<>();

    static {
        RITUALS.put("infernal_ritual", "Infernal Ritual");
        RITUALS.put("tidal_ritual", "Tidal Ritual");
        RITUALS.put("verdant_ritual", "Verdant Ritual");
        RITUALS.put("storm_ritual", "Storm Ritual");
        RITUALS.put("frost_ritual", "Frost Ritual");
        RITUALS.put("seismic_ritual", "Seismic Ritual");
        RITUALS.put("tempest_ritual", "Tempest Ritual");
        RITUALS.put("solar_ritual", "Solar Ritual");
        RITUALS.put("abyssal_ritual", "Abyssal Ritual");
    }

    private static final List<String> SIGILS = List.of(
            "infernal_sigil", "tidal_sigil", "verdant_sigil", "storm_sigil", "frost_sigil",
            "seismic_sigil", "tempest_sigil", "solar_sigil", "abyssal_sigil"
    );

    private static final List<String> BASIC_CHARMS = List.of(
            "fire_charm", "water_charm", "earth_charm", "lightning_charm", "nature_charm",
            "ice_charm", "light_charm", "darkness_charm", "wind_charm"
    );

    private static byte[] resource(String path) throws IOException {
        try (InputStream stream = ElementRitualResourceWiringTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            stream.transferTo(out);
            return out.toByteArray();
        }
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStream stream = ElementRitualResourceWiringTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    @Test
    @DisplayName("Every Ritual is in the same Curios tag as its Sigil, and displaced nothing already there")
    void everyRitualIsEquippable() throws IOException {
        JsonArray values = json("data/curios/tags/items/duality_element_charm.json")
                .getAsJsonArray("values");
        assertNotNull(values, "The element charm slot tag has no values array");

        List<String> ids = values.asList().stream().map(JsonElement::getAsString).toList();
        for (String ritual : RITUALS.keySet()) {
            assertTrue(ids.contains("duality:" + ritual),
                    ritual + " is not in the element charm slot tag, so it cannot be equipped at all");
        }
        for (String sigil : SIGILS) {
            assertTrue(ids.contains("duality:" + sigil),
                    sigil + " fell out of the element charm slot tag");
        }
        for (String charm : BASIC_CHARMS) {
            assertTrue(ids.contains("duality:" + charm),
                    charm + " fell out of the element charm slot tag");
        }
        assertEquals(ids.size(), ids.stream().distinct().count(),
                "A duplicated tag entry means the slot tag was edited twice");
        assertEquals(27, ids.size(),
                "The slot tag should hold exactly nine Charms, nine Sigils and nine Rituals");
    }

    @Test
    @DisplayName("Every Ritual has its authored name and a tooltip that reads as a Ritual, not as a Sigil")
    void everyRitualIsNamed() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        RITUALS.forEach((path, expectedName) -> {
            String nameKey = "item.duality." + path;
            assertTrue(lang.has(nameKey), "No display name for " + path + " (" + nameKey + ")");
            assertEquals(expectedName, lang.get(nameKey).getAsString(),
                    path + " is not named as the tier specifies");
            assertTrue(lang.has(nameKey + ".desc"), "No tooltip line for " + path);

            String desc = lang.get(nameKey + ".desc").getAsString();
            assertTrue(desc.contains("Ritual"),
                    path + " tooltip does not read as a Ritual: " + desc);
            assertNotEquals(lang.get("item.duality." + path.replace("_ritual", "_sigil") + ".desc")
                            .getAsString(), desc,
                    path + " reuses its Sigil's tooltip, so the tiers are indistinguishable in the slot");
        });

        for (String sigil : SIGILS) {
            assertTrue(lang.has("item.duality." + sigil), sigil + " lost its display name");
        }
        for (String charm : BASIC_CHARMS) {
            assertTrue(lang.has("item.duality." + charm), charm + " lost its display name");
        }
    }

    @Test
    @DisplayName("Every Ritual has a model pointing at a texture that exists and is a real 16x16 sprite")
    void everyRitualIsRendered() throws IOException {
        for (String path : RITUALS.keySet()) {
            JsonObject model = json("assets/duality/models/item/" + path + ".json");
            assertEquals("item/generated", model.get("parent").getAsString(),
                    path + " model does not use the flat item parent");
            String layer0 = model.getAsJsonObject("textures").get("layer0").getAsString();
            assertEquals("duality:item/" + path, layer0,
                    path + " model points at the wrong texture");

            byte[] png = resource("assets/duality/textures/item/" + path + ".png");
            assertPng16(png, path);
        }
    }

    @Test
    @DisplayName("A Ritual's sprite is its own, not a recoloured copy of another Ritual's")
    void ritualSpritesAreDistinct() throws IOException {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String path : RITUALS.keySet()) {
            byte[] png = resource("assets/duality/textures/item/" + path + ".png");
            assertTrue(seen.add(java.util.Arrays.toString(png)),
                    path + " ships byte-for-byte the same sprite as another Ritual");
        }
    }

    /** Reads the IHDR directly: a file that is present but not a usable sprite would still load as bytes. */
    private static void assertPng16(byte[] png, String name) {
        assertTrue(png.length > 33, name + " texture is too short to be a PNG");
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        for (int i = 0; i < signature.length; i++) {
            assertEquals(signature[i], png[i], name + " texture is not a PNG");
        }
        assertEquals("IHDR", new String(png, 12, 4, StandardCharsets.US_ASCII),
                name + " texture has no image header");

        ByteBuffer header = ByteBuffer.wrap(png, 16, 10);
        assertEquals(16, header.getInt(), name + " texture is not 16 pixels wide");
        assertEquals(16, header.getInt(), name + " texture is not 16 pixels tall");
        assertEquals(8, header.get(), name + " texture is not 8-bit");
        assertEquals(6, header.get(), name + " texture has no alpha channel, so it renders on a black square");
    }
}
