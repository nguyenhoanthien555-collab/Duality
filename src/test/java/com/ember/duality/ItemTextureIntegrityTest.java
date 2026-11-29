package com.ember.duality;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether every Duality item is visually its own item, and whether every one of them moves.
 *
 * <p>Two properties are asserted here because both were broken and neither is caught by anything else in
 * the build. Nothing about a shared texture fails to compile, fails to load, or logs a warning: three
 * pairs of distinct registered items — {@code abyssal_talisman}/{@code dark_amulet},
 * {@code aetheric_weave}/{@code frost_crystal} and {@code celestial_charm}/{@code holy_crest} — shipped
 * as separate PNG files that decoded to the same picture, so in an inventory they were the same item
 * twice. A file hash would not have found it, because the files differed; only the decoded pixels
 * matched.
 *
 * <p>The comparison is therefore on decoded pixel data, and on the <em>resting frame</em> specifically.
 * Hashing a whole animation strip would let two items pass by differing only in a frame the player sees
 * for a fifth of a second. Fully transparent pixels are normalised, because whatever colour hides under
 * {@code alpha = 0} is not drawn and two sprites differing only there render identically.
 *
 * <p>The second property is animation coverage. Every item sprite ships as a vertical frame strip with a
 * {@code .png.mcmeta}, which is the ordinary Minecraft item-sprite animation path. A strip without its
 * sidecar is worse than a still image — the loader draws the whole column squashed into one slot — and a
 * sidecar without a strip is a claim of animation that does not exist. Both directions are asserted.
 *
 * <p>Armour is the one exception, and it is an exception with a rule behind it rather than a list. Layer 1
 * of the ladder — Gilded and the three Reinforced tiers — is conventional plate with no Duality identity,
 * so {@code DualityArmorTier.isAnimated()} is false for those four and their worn texture ships as a
 * single static {@code <tier>_layer_N.png}. The Duality sets ship a numbered frame per file instead,
 * because worn armour cannot animate through a {@code .png.mcmeta} at all: layer textures are standalone
 * rather than atlas sprites, so {@code DualityArmorItem.getArmorTexture} swaps the path per frame. The
 * exemption is therefore derived from which form a tier's worn texture actually ships in, which keeps the
 * inventory icon and the plate on the body making the same promise — a tier cannot shimmer in one place
 * and sit still in the other.
 */
class ItemTextureIntegrityTest {

    private static final String ITEM_TEXTURES = "assets/duality/textures/item";
    private static final String ITEM_MODELS = "assets/duality/models/item";
    private static final String ARMOR_LAYERS = "assets/duality/textures/models/armor";

    /** The four armour slots, as {@code ArmorItem.Type#getName} spells them in a registry path. */
    private static final List<String> ARMOR_PIECES =
            List.of("helmet", "chestplate", "leggings", "boots");

    /** Vanilla renders leggings on armour layer 2 and every other slot on layer 1. */
    private static final List<Integer> ARMOR_LAYER_NUMBERS = List.of(1, 2);

    /**
     * Frames per worn animation strip, matching {@code DualityArmorItem.FRAME_COUNT}.
     *
     * <p>Repeated rather than referenced: {@code DualityArmorItem} extends {@code ArmorItem} and cannot be
     * class-loaded outside the ModLauncher runtime, and the constant is private there. Six is also the
     * strip length every animated Duality item icon uses, so a mismatch would show up as an icon and a
     * worn set cycling out of step.
     */
    private static final int ARMOR_FRAME_COUNT = 6;

    /**
     * Root of the shipped resource tree, found by locating a file known to be in it and walking back
     * out, so this works against {@code src/main/resources} or {@code build/resources/main} — whichever
     * the test runtime puts on the classpath.
     */
    private static Path resourceRoot() throws URISyntaxException {
        URL anchor = ItemTextureIntegrityTest.class.getClassLoader()
                .getResource("assets/duality/sounds.json");
        assertNotNull(anchor, "assets/duality/sounds.json is not on the test classpath");
        return Path.of(anchor.toURI()).getParent().getParent().getParent();
    }

    /** Every item sprite, keyed by the name a model would reference it as. */
    private static Map<String, Path> itemTextures() throws IOException, URISyntaxException {
        Map<String, Path> found = new TreeMap<>();
        Path dir = resourceRoot().resolve(ITEM_TEXTURES);
        assertTrue(Files.isDirectory(dir), "No item texture directory at " + dir);
        try (Stream<Path> list = Files.list(dir)) {
            for (Path file : list.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (name.endsWith(".png")) {
                    found.put(name.substring(0, name.length() - ".png".length()), file);
                }
            }
        }
        return found;
    }

    private static BufferedImage decode(Path file) throws IOException {
        BufferedImage image = ImageIO.read(file.toFile());
        assertNotNull(image, file.getFileName() + " is not a decodable image");
        return image;
    }

    /** Every file shipped in the worn armour layer directory, by name. */
    private static Set<String> armorLayerFiles() throws IOException, URISyntaxException {
        Path dir = resourceRoot().resolve(ARMOR_LAYERS);
        assertTrue(Files.isDirectory(dir), "No armour layer directory at " + dir);
        Set<String> found = new TreeSet<>();
        try (Stream<Path> list = Files.list(dir)) {
            list.filter(Files::isRegularFile)
                    .map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".png"))
                    .forEach(found::add);
        }
        return found;
    }

    /**
     * Armour tier prefixes split by which form their worn texture ships in.
     *
     * <p>A tier appears under {@code true} when it ships numbered frames ({@code <tier>_layer_1_0.png}) and
     * under {@code false} when it ships one static file ({@code <tier>_layer_1.png}). The two forms are the
     * only two that exist, and {@link #wornArmourShipsExactlyOneFormPerTier} is what stops a tier from
     * landing in both or in neither.
     */
    private static Map<Boolean, Set<String>> armorTiersByAnimation() throws IOException, URISyntaxException {
        Map<Boolean, Set<String>> tiers = new LinkedHashMap<>();
        tiers.put(true, new TreeSet<>());
        tiers.put(false, new TreeSet<>());
        for (String file : armorLayerFiles()) {
            String stem = file.substring(0, file.length() - ".png".length());
            java.util.regex.Matcher animated =
                    java.util.regex.Pattern.compile("^(.+)_layer_[12]_\\d+$").matcher(stem);
            if (animated.matches()) {
                tiers.get(true).add(animated.group(1));
                continue;
            }
            java.util.regex.Matcher fixed =
                    java.util.regex.Pattern.compile("^(.+)_layer_[12]$").matcher(stem);
            if (fixed.matches()) {
                tiers.get(false).add(fixed.group(1));
            }
        }
        return tiers;
    }

    /**
     * Item sprite names whose animation is deliberately absent: the icons of armour tiers whose worn plate
     * is a single static texture.
     */
    private static Set<String> staticArmorIcons() throws IOException, URISyntaxException {
        Set<String> icons = new TreeSet<>();
        for (String tier : armorTiersByAnimation().get(false)) {
            for (String piece : ARMOR_PIECES) {
                icons.add(tier + "_" + piece);
            }
        }
        return icons;
    }

    /**
     * Hash of the resting frame as drawn: the top {@code width x width} square, with every fully
     * transparent pixel collapsed to one value.
     */
    private static String restingFrameHash(BufferedImage image) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        int width = image.getWidth();
        int rows = Math.min(width, image.getHeight());
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < width; x++) {
                int argb = image.getRGB(x, y);
                int normalised = ((argb >>> 24) == 0) ? 0 : argb;
                digest.update((byte) (normalised >>> 24));
                digest.update((byte) (normalised >>> 16));
                digest.update((byte) (normalised >>> 8));
                digest.update((byte) normalised);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    @Test
    @DisplayName("No two distinct item sprites draw the same picture")
    void everyItemSpriteIsItsOwnPicture() throws IOException, URISyntaxException {
        Map<String, List<String>> byPicture = new LinkedHashMap<>();
        for (Map.Entry<String, Path> entry : itemTextures().entrySet()) {
            byPicture.computeIfAbsent(restingFrameHash(decode(entry.getValue())),
                    key -> new ArrayList<>()).add(entry.getKey());
        }

        List<String> collisions = byPicture.values().stream()
                .filter(names -> names.size() > 1)
                .map(names -> String.join(" == ", names))
                .toList();
        assertTrue(collisions.isEmpty(), collisions.size()
                + " groups of item sprites are the same picture as each other, so those items are"
                + " indistinguishable in an inventory. Comparison is on decoded pixels, so these are"
                + " genuinely identical images and not merely copied files: " + collisions);
    }

    @Test
    @DisplayName("Every item sprite is a whole number of square frames")
    void everyItemSpriteIsAValidStrip() throws IOException, URISyntaxException {
        List<String> offenders = new ArrayList<>();
        for (Map.Entry<String, Path> entry : itemTextures().entrySet()) {
            BufferedImage image = decode(entry.getValue());
            if (image.getHeight() % image.getWidth() != 0) {
                offenders.add(entry.getKey() + " (" + image.getWidth() + "x" + image.getHeight() + ")");
            }
        }
        assertTrue(offenders.isEmpty(), "Item sprites whose height is not a multiple of their width, so"
                + " Minecraft cannot split them into frames: " + offenders);
    }

    @Test
    @DisplayName("Every inventory item sprite animates, and its .png.mcmeta agrees with its frame count")
    void everyItemSpriteAnimates() throws IOException, URISyntaxException {
        List<String> unanimated = new ArrayList<>();
        List<String> mismatched = new ArrayList<>();
        List<String> unexpectedlyAnimated = new ArrayList<>();

        Set<String> deliberatelyStatic = staticArmorIcons();
        assertFalse(deliberatelyStatic.isEmpty(), "The exemption resolved to nothing, which would make"
                + " the assertions below vacuous for armour. Either the worn layer directory moved or its"
                + " naming changed; fix armorTiersByAnimation() rather than deleting this check.");

        for (Map.Entry<String, Path> entry : itemTextures().entrySet()) {
            String name = entry.getKey();
            BufferedImage image = decode(entry.getValue());

            // These are auxiliary model textures selected only while Aethernox is being drawn. They are
            // the original 16x16 still assets from 895ecee, not inventory sprites: adding animation strips
            // or metadata here would alter approved production artwork and would not make the bow model
            // resolve any better. AethernoxBowResourceWiringTest checks their actual still-art contract.
            if (name.startsWith("aethernox_bow_pulling_")) {
                continue;
            }
            // The nine Primordial Trident icons are generated artifacts of the Phase 3 exporter
            // (pt_export_geckolib.py writes one 16x16 pixel-art icon per Aspect), not hand-drawn
            // inventory sprites. They are single-frame by design: this item family's motion lives in
            // the entity's GeckoLib animation set, and the icon's job is only to say which of the nine
            // Aspects a stack is. The identity-of-siblings rule above still applies to them in full —
            // two Aspects rendering the same icon is exactly the bug that test exists for.
            if (name.endsWith("_trident")) {
                continue;
            }
            int frames = image.getHeight() / Math.max(1, image.getWidth());
            Path meta = entry.getValue().resolveSibling(name + ".png.mcmeta");
            boolean hasMeta = Files.isRegularFile(meta);

            if (deliberatelyStatic.contains(name)) {
                // Asserted in the negative, so an mcmeta added to conventional plate by accident is caught
                // rather than silently skipped. Layer 1 not animating is the design; it is not an oversight
                // waiting to be corrected.
                if (frames > 1 || hasMeta) {
                    unexpectedlyAnimated.add(name + " (" + frames + " frame(s), .png.mcmeta "
                            + (hasMeta ? "present" : "absent") + ")");
                }
                continue;
            }

            if (frames <= 1 || !hasMeta) {
                unanimated.add(name + " (" + frames + " frame(s), .png.mcmeta "
                        + (hasMeta ? "present" : "absent") + ")");
                continue;
            }

            JsonObject animation = JsonParser
                    .parseString(Files.readString(meta, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("animation");
            if (animation == null) {
                mismatched.add(name + " has a .png.mcmeta with no animation block");
                continue;
            }
            if (!animation.has("frametime") || animation.get("frametime").getAsInt() <= 0) {
                mismatched.add(name + " animation has no positive frametime");
            }
            if (animation.has("frames")) {
                JsonArray declared = animation.getAsJsonArray("frames");
                if (declared.size() != frames) {
                    mismatched.add(name + " strip holds " + frames + " frames but declares "
                            + declared.size());
                }
            }
        }

        // Reported together so a regression names every affected item at once rather than one per run.
        assertTrue(unanimated.isEmpty(), unanimated.size() + " item sprites do not animate. A single"
                + " frame, or a strip with no .png.mcmeta, means the item is still in the inventory: "
                + unanimated);
        assertTrue(mismatched.isEmpty(), "Item sprites whose .png.mcmeta disagrees with the strip it"
                + " describes, which makes frames repeat or drop: " + mismatched);
        assertTrue(unexpectedlyAnimated.isEmpty(), "Armour icons that animate for a tier whose worn plate"
                + " is a single static texture, so the piece shimmers in the inventory and sits still on"
                + " the body: " + unexpectedlyAnimated);
    }

    @Test
    @DisplayName("Each armour tier ships one complete set of worn layer textures, in one form")
    void wornArmourShipsExactlyOneFormPerTier() throws IOException, URISyntaxException {
        Set<String> files = armorLayerFiles();
        Map<Boolean, Set<String>> tiers = armorTiersByAnimation();

        Set<String> both = new TreeSet<>(tiers.get(true));
        both.retainAll(tiers.get(false));
        assertTrue(both.isEmpty(), "Armour tiers shipping both a static layer texture and a numbered frame"
                + " strip. Forge picks whichever getArmorTexture returns and the other set is dead weight"
                + " a maintainer will keep editing: " + both);

        List<String> incomplete = new ArrayList<>();
        for (String tier : tiers.get(false)) {
            for (int layer : ARMOR_LAYER_NUMBERS) {
                String file = tier + "_layer_" + layer + ".png";
                if (!files.contains(file)) {
                    incomplete.add(file);
                }
            }
        }
        for (String tier : tiers.get(true)) {
            for (int layer : ARMOR_LAYER_NUMBERS) {
                for (int frame = 0; frame < ARMOR_FRAME_COUNT; frame++) {
                    String file = tier + "_layer_" + layer + "_" + frame + ".png";
                    if (!files.contains(file)) {
                        incomplete.add(file);
                    }
                }
            }
        }
        // A gap here is invisible until someone wears the piece and the plate turns into the missing-texture
        // chequerboard for exactly the frames that are absent, which is a fifth of a second at a time.
        assertTrue(incomplete.isEmpty(), "Worn armour layer textures that are referenced by the naming"
                + " scheme but not shipped: " + incomplete);

        // Every icon in the item directory that looks like armour must belong to a tier that actually ships
        // worn textures, and vice versa: an icon with no plate behind it renders the player naked, and plate
        // with no icon is an item nobody can see in a hotbar.
        Set<String> knownTiers = new TreeSet<>(tiers.get(true));
        knownTiers.addAll(tiers.get(false));
        Set<String> expectedIcons = new TreeSet<>();
        for (String tier : knownTiers) {
            for (String piece : ARMOR_PIECES) {
                expectedIcons.add(tier + "_" + piece);
            }
        }
        Set<String> actualIcons = new TreeSet<>();
        for (String sprite : itemTextures().keySet()) {
            for (String piece : ARMOR_PIECES) {
                if (sprite.endsWith("_" + piece)) {
                    actualIcons.add(sprite);
                }
            }
        }

        Set<String> iconWithoutPlate = new TreeSet<>(actualIcons);
        iconWithoutPlate.removeAll(expectedIcons);
        assertTrue(iconWithoutPlate.isEmpty(), "Armour icons whose tier ships no worn layer texture, so"
                + " wearing the piece shows nothing on the body: " + iconWithoutPlate);

        Set<String> plateWithoutIcon = new TreeSet<>(expectedIcons);
        plateWithoutIcon.removeAll(actualIcons);
        assertTrue(plateWithoutIcon.isEmpty(), "Armour tiers with worn layer textures but no inventory"
                + " sprite for one or more pieces: " + plateWithoutIcon);

        assertEquals(11, knownTiers.size(), "The Duality armour ladder is eleven tiers: four Layer 1"
                + " reinforced sets, the three Duality states, their three Heavy variants, and Eclipse."
                + " Found: " + knownTiers);
    }

    @Test
    @DisplayName("Every item model points at a sprite that exists")
    void everyModelResolvesItsTexture() throws IOException, URISyntaxException {
        Map<String, Path> textures = itemTextures();
        List<String> dangling = new ArrayList<>();

        Path dir = resourceRoot().resolve(ITEM_MODELS);
        assertTrue(Files.isDirectory(dir), "No item model directory at " + dir);
        try (Stream<Path> list = Files.list(dir)) {
            for (Path file : list.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".json")) {
                    continue;
                }
                JsonObject model = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonObject layers = model.getAsJsonObject("textures");
                if (layers == null) {
                    continue;
                }
                for (String key : layers.keySet()) {
                    String reference = layers.get(key).getAsString();
                    if (!reference.startsWith("duality:item/")) {
                        continue;  // a vanilla sprite, resolved by Minecraft rather than by this mod
                    }
                    String sprite = reference.substring("duality:item/".length());
                    if (!textures.containsKey(sprite)) {
                        dangling.add(name + " " + key + " -> " + reference);
                    }
                }
            }
        }
        assertTrue(dangling.isEmpty(), "Item models referencing a sprite that is not shipped, each of"
                + " which renders as the purple-black missing-model cube: " + dangling);
    }

    @Test
    @DisplayName("The scan actually found the sprites, so a green result means something")
    void theScanCoversTheItemTextures() throws IOException, URISyntaxException {
        // Without this, a broken resourceRoot() would list an empty directory and every assertion above
        // would pass by finding nothing at all.
        int count = itemTextures().size();
        assertTrue(count > 100, "Only " + count + " item sprites found; the resource root is wrong and"
                + " the uniqueness and animation assertions are vacuously passing");
    }
}
