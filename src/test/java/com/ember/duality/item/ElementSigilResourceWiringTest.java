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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether a Sigil is actually obtainable and usable, checked from the shipped resources.
 *
 * <p>Everything asserted here fails silently in-game rather than loudly: an item missing from the
 * Curios tag simply refuses to go into the slot, a missing model renders as the purple-black cube, a
 * missing lang key shows the raw translation string. None of that is caught by compiling, and none of
 * it is caught by the skill or circle tests — a Sigil can be a perfectly valid spell that no player
 * can equip.
 *
 * <p>The item registrations themselves are not instantiated here on purpose: {@code ElementCharmItem}
 * implements the Curios {@code ICurioItem} interface, which is a compile-only dependency, and
 * {@code ModItems} needs a live Forge registry. What can be verified without a game is the data that
 * wires those registrations to the world, and that is what this checks.
 */
class ElementSigilResourceWiringTest {

    /** Registry path to the display name the brief fixed for it. */
    private static final Map<String, String> SIGILS = new LinkedHashMap<>();

    static {
        SIGILS.put("infernal_sigil", "Infernal Sigil");
        SIGILS.put("tidal_sigil", "Tidal Sigil");
        SIGILS.put("verdant_sigil", "Verdant Sigil");
        SIGILS.put("storm_sigil", "Storm Sigil");
        SIGILS.put("frost_sigil", "Frost Sigil");
        SIGILS.put("seismic_sigil", "Seismic Sigil");
        SIGILS.put("tempest_sigil", "Tempest Sigil");
        SIGILS.put("solar_sigil", "Solar Sigil");
        SIGILS.put("abyssal_sigil", "Abyssal Sigil");
    }

    private static final List<String> BASIC_CHARMS = List.of(
            "fire_charm", "water_charm", "earth_charm", "lightning_charm", "nature_charm",
            "ice_charm", "light_charm", "darkness_charm", "wind_charm"
    );

    private static byte[] resource(String path) throws IOException {
        try (InputStream stream = ElementSigilResourceWiringTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            stream.transferTo(out);
            return out.toByteArray();
        }
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStream stream = ElementSigilResourceWiringTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    @Test
    @DisplayName("Every Sigil is in the Curios tag, or the slot silently refuses it")
    void everySigilIsEquippable() throws IOException {
        JsonArray values = json("data/curios/tags/items/duality_element_charm.json")
                .getAsJsonArray("values");
        assertNotNull(values, "The element charm slot tag has no values array");

        List<String> ids = values.asList().stream().map(JsonElement::getAsString).toList();
        for (String sigil : SIGILS.keySet()) {
            assertTrue(ids.contains("duality:" + sigil),
                    sigil + " is not in the element charm slot tag, so it cannot be equipped at all");
        }
        // Adding the Sigils must not have displaced any Basic Charm from the same slot.
        for (String charm : BASIC_CHARMS) {
            assertTrue(ids.contains("duality:" + charm),
                    charm + " fell out of the element charm slot tag");
        }
        assertEquals(ids.size(), ids.stream().distinct().count(),
                "A duplicated tag entry means the slot tag was edited twice");
    }

    @Test
    @DisplayName("Every Sigil has its authored name and a tooltip line, not a raw translation key")
    void everySigilIsNamed() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        SIGILS.forEach((path, expectedName) -> {
            String nameKey = "item.duality." + path;
            assertTrue(lang.has(nameKey), "No display name for " + path + " (" + nameKey + ")");
            assertEquals(expectedName, lang.get(nameKey).getAsString(),
                    path + " is not named as the tier specifies");
            assertTrue(lang.has(nameKey + ".desc"), "No tooltip line for " + path);
            assertTrue(lang.get(nameKey + ".desc").getAsString().contains("Inscribed"),
                    path + " tooltip does not read as an inscribed Sigil");
        });

        for (String charm : BASIC_CHARMS) {
            assertTrue(lang.has("item.duality." + charm), charm + " lost its display name");
        }
    }

    @Test
    @DisplayName("Every Sigil has a model pointing at a texture that exists and is a real 16-wide sprite")
    void everySigilIsRendered() throws IOException {
        for (String path : SIGILS.keySet()) {
            JsonObject model = json("assets/duality/models/item/" + path + ".json");
            assertEquals("item/generated", model.get("parent").getAsString(),
                    path + " model does not use the flat item parent");
            String layer0 = model.getAsJsonObject("textures").get("layer0").getAsString();
            assertEquals("duality:item/" + path, layer0,
                    path + " model points at the wrong texture");

            assertSpriteSheet(path);
        }
    }

    /**
     * No Sigil or Ritual wears another item's sprite.
     *
     * <p>The cheap way to ship eighteen new icons is to point two models at one PNG, and nothing else here
     * would catch it: the model is valid, the texture exists, it is a real 16×16 sprite, and the item is
     * named correctly — it simply looks like a different spell in the hotbar. {@code ElementRitualResource-}
     * {@code WiringTest} guards the nine Rituals against each other; this covers all eighteen at once and,
     * more importantly, guards them against the Basic Charm sprites they sit above.
     *
     * <p>The Charms are compared against but not among themselves on purpose: that is
     * {@code ElementCharmResourceWiringTest}'s job, and it does it across all forty-five rungs rather than
     * the nine Basic ones this list holds. It also does it on decoded pixels rather than file bytes, which
     * is what {@code water_charm.png} and {@code wind_charm.png} needed — they shipped byte-identical,
     * with Wind wearing Water's registered blue, and a byte comparison stops catching that as soon as one
     * pixel is edited.
     */
    @Test
    @DisplayName("All eighteen sprites are their own, and none is a Basic Charm's")
    void tierSpritesAreNeverBorrowed() throws IOException {
        Map<String, String> byHash = new LinkedHashMap<>();
        List<String> tier = new java.util.ArrayList<>(SIGILS.keySet());
        for (String sigil : SIGILS.keySet()) tier.add(sigil.replace("_sigil", "_ritual"));

        for (String path : tier) {
            String hash = hex(resource("assets/duality/textures/item/" + path + ".png"));
            String owner = byHash.put(hash, path);
            assertNull(owner, path + " ships the same sprite bytes as " + owner
                    + ", so the two read as one item in the hotbar");
        }
        assertEquals(18, byHash.size(), "Nine Sigils and nine Rituals, eighteen distinct sprites");

        for (String charm : BASIC_CHARMS) {
            String hash = hex(resource("assets/duality/textures/item/" + charm + ".png"));
            assertFalse(byHash.containsKey(hash),
                    byHash.get(hash) + " reuses the sprite of " + charm + ", so the tier above is"
                            + " indistinguishable from the tier below at a glance");
        }
    }

    private static String hex(byte[] bytes) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder out = new StringBuilder(digest.length * 2);
            for (byte b : digest) out.append(String.format("%02x", b));
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new AssertionError("SHA-256 is required by every JRE", e);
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
        assertNotNull(ElementSigilResourceWiringTest.class.getClassLoader().getResource(metaPath),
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
