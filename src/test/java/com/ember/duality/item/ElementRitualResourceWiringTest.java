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

    /**
     * Registry path of one Charm tier variant, mirroring {@code ModItems.charmItemName}.
     *
     * <p>Mirrored rather than called because that method is private to the registry class and this suite
     * deliberately reads only shipped resources, with no Forge registry standing up.
     */
    private static String charmId(String baseName, ElementCharmTier tier) {
        return switch (tier) {
            case BASIC -> baseName;
            case IMPROVED -> "improved_" + baseName;
            case ADVANCED -> "advanced_" + baseName;
            case SUPERIOR -> "superior_" + baseName;
            case MASTERWORK -> "masterwork_" + baseName;
        };
    }

    /**
     * Every item the slot tag is supposed to hold: one entry per Charm tier variant, plus the Sigils and
     * Rituals that ride the same slot.
     *
     * <p>Derived from {@link ElementCharmTier#values()} instead of a hardcoded total on purpose. Each of
     * the nine ladders registers one item per tier, so adding a tier changes the correct count — a
     * literal number would then fail without saying which entries were actually missing, which is
     * exactly how the previous expectation of 27 outlived the ladder it described.
     */
    private static java.util.Set<String> expectedTagEntries() {
        java.util.Set<String> expected = new java.util.LinkedHashSet<>();
        for (String charm : BASIC_CHARMS) {
            for (ElementCharmTier tier : ElementCharmTier.values()) {
                expected.add("duality:" + charmId(charm, tier));
            }
        }
        SIGILS.forEach(sigil -> expected.add("duality:" + sigil));
        RITUALS.keySet().forEach(ritual -> expected.add("duality:" + ritual));
        return expected;
    }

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

        // Every Charm tier variant has to be in the slot too. An upgraded Charm that cannot be re-equipped
        // would strand the player's progress in the tier ladder, and only the base nine were listed before.
        java.util.Set<String> expected = expectedTagEntries();
        java.util.Set<String> actual = new java.util.LinkedHashSet<>(ids);

        java.util.Set<String> missing = new java.util.TreeSet<>(expected);
        missing.removeAll(actual);
        assertTrue(missing.isEmpty(),
                "Missing from the element charm slot tag, so these cannot be equipped: " + missing);

        java.util.Set<String> unexpected = new java.util.TreeSet<>(actual);
        unexpected.removeAll(expected);
        assertTrue(unexpected.isEmpty(),
                "Unexpected entries in the element charm slot tag, so something was displaced or "
                        + "pasted in: " + unexpected);

        assertEquals(expected.size(), ids.size(),
                "The slot tag should hold one entry per Charm tier variant plus every Sigil and Ritual");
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
    @DisplayName("Every Ritual has a model pointing at a texture that exists and is a real 16-wide sprite")
    void everyRitualIsRendered() throws IOException {
        for (String path : RITUALS.keySet()) {
            JsonObject model = json("assets/duality/models/item/" + path + ".json");
            assertEquals("item/generated", model.get("parent").getAsString(),
                    path + " model does not use the flat item parent");
            String layer0 = model.getAsJsonObject("textures").get("layer0").getAsString();
            assertEquals("duality:item/" + path, layer0,
                    path + " model points at the wrong texture");

            assertSpriteSheet(path);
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

    /**
     * Reads the IHDR directly: a file that is present but not a usable sprite would still load as bytes.
     *
     * <p>Height is deliberately not pinned to 16. These sprites ship as vertical animation strips, so
     * what matters is that the width is still one grid square and the height is a whole number of frames
     * of that width. A strip must also carry its {@code .png.mcmeta}; without the sidecar Minecraft
     * treats the whole column as one image and the item renders as a vertically squashed smear.
     */
    private static void assertSpriteSheet(String name) throws IOException {
        byte[] png = resource("assets/duality/textures/item/" + name + ".png");
        assertTrue(png.length > 33, name + " texture is too short to be a PNG");
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        for (int i = 0; i < signature.length; i++) {
            assertEquals(signature[i], png[i], name + " texture is not a PNG");
        }
        assertEquals("IHDR", new String(png, 12, 4, StandardCharsets.US_ASCII),
                name + " texture has no image header");

        ByteBuffer header = ByteBuffer.wrap(png, 16, 10);
        int width = header.getInt();
        int height = header.getInt();
        assertEquals(16, width, name + " texture is not 16 pixels wide");
        assertEquals(8, header.get(), name + " texture is not 8-bit");
        assertEquals(6, header.get(),
                name + " texture has no alpha channel, so it renders on a black square");

        assertEquals(0, height % width, name + " texture is " + width + "x" + height
                + ", which is not a whole number of square frames");
        int frames = height / width;
        if (frames == 1) {
            return;
        }

        String metaPath = "assets/duality/textures/item/" + name + ".png.mcmeta";
        assertNotNull(ElementRitualResourceWiringTest.class.getClassLoader().getResource(metaPath),
                name + " ships a " + frames + "-frame strip with no .png.mcmeta, so every frame is drawn"
                        + " at once and the item appears squashed");
        JsonObject animation = json(metaPath).getAsJsonObject("animation");
        assertNotNull(animation, name + ".png.mcmeta has no animation block");
        assertTrue(animation.get("frametime").getAsInt() > 0, name + " animation has no frametime");
        JsonArray declared = animation.getAsJsonArray("frames");
        assertEquals(frames, declared.size(), name + " strip holds " + frames
                + " frames but its .png.mcmeta declares " + declared.size());
    }
}
