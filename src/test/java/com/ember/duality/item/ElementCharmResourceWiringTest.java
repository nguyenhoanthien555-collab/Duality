package com.ember.duality.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether all forty-five Element Charms are actually distinguishable in the hands of a player.
 *
 * <p>{@link ElementCharmTierTest} covers what a rung is worth in numbers. This covers whether the player
 * can see it. Those are separate failures with separate causes: the ladder shipped with every one of the
 * thirty-six upper-rung models reading {@code {"parent": "duality:item/<element>_charm"}} and nothing
 * else, so a Masterwork Fire Charm inherited the Basic sprite exactly and five rungs of every element
 * rendered as one icon. Nothing else in the build could catch it — the models were valid JSON, the
 * parents resolved, the items registered, the names translated, and the numbers were all correct. The
 * ladder was invisible, not broken.
 *
 * <p>The same class of bug reached across elements as well: {@code wind_charm.png} shipped carrying
 * Water's {@code #1E90FF} instead of Wind's registered {@code #87CEEB}, byte-identical to
 * {@code water_charm.png}. {@link #noElementWearsAnotherElementsColour()} is the guard for that, and it
 * is a colour check rather than a byte check on purpose: byte equality catches only the copied file, and
 * the bug that matters is the copied identity.
 *
 * <p>Sprites are compared by decoded pixel data, not by file bytes. Two PNGs that differ only in
 * compression or in a metadata chunk are the same icon to a player, and the brief this pass answers asks
 * for the images themselves to be distinct rather than merely the filenames.
 *
 * <p>Nothing here instantiates an item. {@code ElementCharmItem} implements the Curios
 * {@code ICurioItem} interface and {@code ModItems} needs a live Forge registry, so what is verified is
 * the shipped data that wires those registrations to the screen — which is where every one of these
 * failures lived. {@link ElementCharmTier} itself carries no Forge types and so is read directly, which
 * keeps the ladder under test the real one rather than a copy of it that can drift.
 */
class ElementCharmResourceWiringTest {

    /** The nine elements with a Charm ladder, in {@code ModItems} registration order. */
    private static final List<String> ELEMENTS = List.of(
            "fire", "water", "earth", "lightning", "nature", "ice", "wind", "light", "darkness"
    );

    /** Sprites are 16 wide; an animated one is that repeated down the strip. */
    private static final int SPRITE = 16;

    /**
     * Registry path for one rung, mirroring {@code ModItems.charmItemName}: Basic keeps the bare id every
     * existing world's saved stacks name, and the four above it are prefixed with their own tier word.
     */
    private static String charmId(String element, ElementCharmTier tier) {
        String base = element + "_charm";
        return tier == ElementCharmTier.BASIC ? base : tier.name().toLowerCase(Locale.ROOT) + "_" + base;
    }

    private static List<String> allCharmIds() {
        List<String> ids = new ArrayList<>();
        for (String element : ELEMENTS) {
            for (ElementCharmTier tier : ElementCharmTier.values()) {
                ids.add(charmId(element, tier));
            }
        }
        return ids;
    }

    private static byte[] resource(String path) throws IOException {
        try (InputStream stream = ElementCharmResourceWiringTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            stream.transferTo(out);
            return out.toByteArray();
        }
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStream stream = ElementCharmResourceWiringTest.class.getClassLoader()
                .getResourceAsStream(path)) {
            assertNotNull(stream, "Missing shipped resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    private static byte[] sprite(String id) throws IOException {
        return resource("assets/duality/textures/item/" + id + ".png");
    }

    @Test
    @DisplayName("Every rung has its own model pointing at its own texture, not the rung below's")
    void everyRungHasItsOwnModelAndTexture() throws IOException {
        Map<String, String> textureOwner = new LinkedHashMap<>();

        for (String id : allCharmIds()) {
            JsonObject model = json("assets/duality/models/item/" + id + ".json");

            // A model's overrides and textures are not inherited from a Duality parent in any useful way
            // here: pointing an upper rung at the Basic model is how all five rungs became one icon.
            assertEquals("item/generated", model.get("parent").getAsString(),
                    id + " model does not use the flat vanilla item parent, so its own texture is never"
                            + " consulted");

            JsonObject textures = model.getAsJsonObject("textures");
            assertNotNull(textures, id + " model declares no textures of its own");
            String layer0 = textures.get("layer0").getAsString();
            assertEquals("duality:item/" + id, layer0, id + " model points at another item's texture");

            String owner = textureOwner.put(layer0, id);
            assertNull(owner, layer0 + " is claimed by both " + owner + " and " + id);

            assertPngStrip(sprite(id), id);
        }

        assertEquals(45, textureOwner.size(),
                "Nine elements times five rungs is forty-five charms and forty-five textures");
    }

    /**
     * No two Charms are the same picture.
     *
     * <p>Compared as decoded pixels rather than as file bytes, because the requirement is that the images
     * be distinct and not merely the filenames: re-saving one PNG under a second name changes the bytes
     * and changes nothing a player can see.
     */
    @Test
    @DisplayName("All forty-five Charm sprites are distinct images, pixel for pixel")
    void noTwoCharmsShareASprite() throws IOException {
        Map<String, String> byPixels = new LinkedHashMap<>();

        for (String id : allCharmIds()) {
            String pixels = pixelHash(sprite(id), id);
            String owner = byPixels.put(pixels, id);
            assertNull(owner, id + " and " + owner + " are the same image, so one rung or one element is"
                    + " indistinguishable from another in the hotbar");
        }

        assertEquals(45, byPixels.size(), "Forty-five Charms, forty-five distinct images");
    }

    /**
     * No element wears another element's colour.
     *
     * <p>The check is on the most common opaque tone across an element's five rungs, which for these
     * sprites is the outline — derived from the element's own registered colour, so a sprite that carries
     * the wrong element's palette reports the wrong element's tone here even after its geometry has been
     * changed. That is the failure this guards: Wind shipped in Water's blue, and a byte comparison stops
     * catching it the moment someone edits one pixel.
     */
    @Test
    @DisplayName("Each element's ladder is its own colour, not a neighbour's")
    void noElementWearsAnotherElementsColour() throws IOException {
        Map<Integer, String> byTone = new LinkedHashMap<>();

        for (String element : ELEMENTS) {
            Map<Integer, Integer> counts = new HashMap<>();
            for (ElementCharmTier tier : ElementCharmTier.values()) {
                BufferedImage image = decode(sprite(charmId(element, tier)), charmId(element, tier));
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int argb = image.getRGB(x, y);
                        if ((argb >>> 24) == 0) continue;
                        counts.merge(argb & 0xFFFFFF, 1, Integer::sum);
                    }
                }
            }

            int dominant = counts.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .orElseThrow(() -> new AssertionError(element + " ladder is entirely transparent"))
                    .getKey();

            String owner = byTone.put(dominant, element);
            assertNull(owner, element + " and " + owner + " share the dominant tone #"
                    + String.format("%06X", dominant) + ", so one of them is wearing the other's"
                    + " elemental identity");
        }

        assertEquals(ELEMENTS.size(), byTone.size(), "Nine elements, nine identities");
    }

    /**
     * Every Charm animates, and the shipped strip and its metadata agree on how.
     *
     * <p>A frame count that disagrees with the image height is the quiet way this breaks: Minecraft reads
     * the strip at {@code min(width, height)} per frame, so a {@code frames} array shorter than the strip
     * silently drops the tail of the animation and one longer than it indexes off the end.
     */
    @Test
    @DisplayName("Every Charm sprite is an animated strip with matching frame metadata")
    void everyCharmSpriteIsAnimated() throws IOException {
        for (String id : allCharmIds()) {
            byte[] png = sprite(id);
            int frames = height(png) / SPRITE;
            assertTrue(frames > 1, id + " is a single static frame, so the item never animates");

            JsonObject animation = json("assets/duality/textures/item/" + id + ".png.mcmeta")
                    .getAsJsonObject("animation");
            assertNotNull(animation, id + " has no animation block, so its strip renders as one tall"
                    + " squashed sprite rather than as frames");

            assertTrue(animation.get("frametime").getAsInt() > 0,
                    id + " animates at zero ticks per frame");

            JsonArray declared = animation.getAsJsonArray("frames");
            assertNotNull(declared, id + " declares no frame order");
            assertEquals(frames, declared.size(),
                    id + " declares " + declared.size() + " frames for a strip holding " + frames);
        }
    }

    /**
     * The ladder quickens as it rises, so a rung is legible from its animation alone.
     *
     * <p>Asserted strictly rather than as non-decreasing. The ladder's numeric half shipped with two
     * plateaus in it precisely because the old test asserted non-decreasing, which let a rung that bought
     * nothing pass as intentional; the same assertion here would let two rungs shimmer identically.
     */
    @Test
    @DisplayName("Each rung animates faster than the rung below it, and the top three interpolate")
    void theLadderQuickensAsItRises() throws IOException {
        for (String element : ELEMENTS) {
            int previous = Integer.MAX_VALUE;
            for (ElementCharmTier tier : ElementCharmTier.values()) {
                String id = charmId(element, tier);
                JsonObject animation = json("assets/duality/textures/item/" + id + ".png.mcmeta")
                        .getAsJsonObject("animation");

                int frametime = animation.get("frametime").getAsInt();
                assertTrue(frametime < previous,
                        id + " animates at " + frametime + " ticks per frame, no faster than the rung"
                                + " below it at " + previous + ", so the two rungs read the same");
                previous = frametime;

                // Interpolation is the second half of the same signal: the lower rungs step between
                // frames and the upper ones flow, which is visible without a tooltip.
                boolean shouldInterpolate = tier.getRung() >= ElementCharmTier.ADVANCED.getRung();
                assertEquals(shouldInterpolate, animation.get("interpolate").getAsBoolean(),
                        id + " interpolation does not match its position on the ladder");
            }
        }
    }

    @Test
    @DisplayName("Every rung is named, described and tier-labelled, not showing a raw translation key")
    void everyRungIsNamed() throws IOException {
        JsonObject lang = json("assets/duality/lang/en_us.json");

        for (String element : ELEMENTS) {
            String baseKey = "item.duality." + element + "_charm";
            assertTrue(lang.has(baseKey), "No display name for " + element + "_charm (" + baseKey + ")");
            assertTrue(lang.has(baseKey + ".desc"), "No tooltip line for " + element + "_charm");
        }

        for (ElementCharmTier tier : ElementCharmTier.values()) {
            // Basic deliberately has no name key: it shows the base Charm name unchanged, which is what
            // keeps the id every saved stack names from needing a translated prefix.
            String nameKey = tier.getNameKey();
            if (nameKey == null) {
                assertEquals(ElementCharmTier.BASIC, tier,
                        tier + " has no tier name key, so its items show the bare base name");
            } else {
                assertTrue(lang.has(nameKey), "No tier name for " + tier + " (" + nameKey + ")");
                assertTrue(lang.get(nameKey).getAsString().contains("%s"),
                        nameKey + " does not take the base Charm name as an argument, so the tier word"
                                + " cannot be placed by the translator");
            }

            String applicationKey = tier.getApplicationKey();
            if (applicationKey != null) {
                assertTrue(lang.has(applicationKey),
                        "No elemental application line for " + tier + " (" + applicationKey + ")");
            }

            assertTrue(lang.has(tier.getTierNameKey()),
                    "No rung label for " + tier + " (" + tier.getTierNameKey() + ")");
        }
    }

    @Test
    @DisplayName("Every rung is in the Curios tag, or the slot silently refuses it")
    void everyRungIsEquippable() throws IOException {
        JsonArray values = json("data/curios/tags/items/duality_element_charm.json")
                .getAsJsonArray("values");
        assertNotNull(values, "The element charm slot tag has no values array");

        List<String> ids = values.asList().stream().map(JsonElement::getAsString).toList();
        for (String id : allCharmIds()) {
            assertTrue(ids.contains("duality:" + id),
                    id + " is not in the element charm slot tag, so it cannot be equipped or cast at all");
        }
        assertEquals(ids.size(), ids.stream().distinct().count(),
                "A duplicated tag entry means the slot tag was edited twice");
    }

    private static BufferedImage decode(byte[] png, String name) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertNotNull(image, name + " texture is present but cannot be decoded as an image");
        return image;
    }

    /** Hash of the decoded ARGB pixels, so two icons that differ only in encoding still collide. */
    private static String pixelHash(byte[] png, String name) throws IOException {
        BufferedImage image = decode(png, name);
        ByteBuffer pixels = ByteBuffer.allocate(image.getWidth() * image.getHeight() * 4);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                pixels.putInt(image.getRGB(x, y));
            }
        }
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(pixels.array());
            StringBuilder out = new StringBuilder(digest.length * 2);
            for (byte b : digest) out.append(String.format("%02x", b));
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new AssertionError("SHA-256 is required by every JRE", e);
        }
    }

    private static int height(byte[] png) {
        return ByteBuffer.wrap(png, 20, 4).getInt();
    }

    /**
     * Reads the IHDR directly: a file that is present but not a usable sprite would still load as bytes.
     *
     * <p>Height is checked as a multiple of the sprite width rather than equal to it, because an animated
     * item texture is a vertical strip of frames and a strip whose height is not a whole number of frames
     * is misread by the sprite loader rather than rejected.
     */
    private static void assertPngStrip(byte[] png, String name) {
        assertTrue(png.length > 33, name + " texture is too short to be a PNG");
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        for (int i = 0; i < signature.length; i++) {
            assertEquals(signature[i], png[i], name + " texture is not a PNG");
        }
        assertEquals("IHDR", new String(png, 12, 4, StandardCharsets.US_ASCII),
                name + " texture has no image header");

        ByteBuffer header = ByteBuffer.wrap(png, 16, 10);
        assertEquals(SPRITE, header.getInt(), name + " texture is not 16 pixels wide");
        int height = header.getInt();
        assertEquals(0, height % SPRITE,
                name + " texture is " + height + " pixels tall, which is not a whole number of 16-pixel"
                        + " frames");
        assertEquals(8, header.get(), name + " texture is not 8-bit");
        assertEquals(6, header.get(),
                name + " texture has no alpha channel, so it renders on a black square");
    }
}
