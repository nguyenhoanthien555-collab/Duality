package com.ember.duality.armor;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reads the shipped armour art as pixels, so tests can talk about shape rather than about file names.
 *
 * <p>Every worn armour sheet is one 64×32 image carrying the regions of the vanilla player model net, and
 * vanilla decides which regions a slot draws — helmet, chestplate and boots all render from
 * {@code _layer_1}, separated only by which part of that one sheet they occupy. So "the boots" is not a
 * file, it is a rectangle, and any test about per-piece design has to be a test about rectangles. This
 * holds the rectangle definitions and the three measurements worth making of one: how much of it is
 * painted, what shape the painted part is, and which colours it uses.
 *
 * <p>Decoding is {@link ImageIO}, matching {@code ItemTextureIntegrityTest}.
 */
final class ArmorPixels {

    /** A rectangle of the 64×32 sheet, named for the model box it feeds. */
    record Region(String name, int x, int y, int width, int height) {

        int rectPixels() {
            return width * height;
        }
    }

    // The HD 128x64 armor UV net (exact 2x scale of vanilla 64x32), partitioned.
    static final Region HEAD = new Region("head", 0, 0, 64, 32);
    static final Region HAT = new Region("hat", 64, 0, 64, 32);
    static final Region LEGS = new Region("legs", 0, 32, 32, 32);
    static final Region BODY = new Region("body", 32, 32, 48, 32);
    static final Region ARMS = new Region("arms", 80, 32, 32, 32);
    static final Region SPARE = new Region("spare", 112, 32, 16, 32);

    /** Every region of layer 1, which carries the helmet, the chestplate and the boots at once. */
    static final List<Region> LAYER_ONE = List.of(HEAD, HAT, LEGS, BODY, ARMS, SPARE);

    /** The regions layer 2 draws: the belt and tassets, and the greaves. */
    static final List<Region> LAYER_TWO_DRAWN = List.of(BODY, LEGS);

    /**
     * The regions layer 2 never draws.
     *
     * <p>Leggings render on the inner model, which shows {@code body} and both legs and nothing else. Paint
     * anywhere else on the sheet is invisible, and its absence is worth holding onto: it is the difference
     * between a sheet that was authored and one that was filled.
     */
    static final List<Region> LAYER_TWO_UNDRAWN = List.of(HEAD, HAT, ARMS, SPARE);

    /** Frames per animated worn set, matching {@code DualityArmorItem.FRAME_COUNT}. */
    static final int FRAME_COUNT = 6;

    private static final String ARMOR_LAYERS = "assets/duality/textures/models/armor";
    private static final String ITEM_TEXTURES = "assets/duality/textures/item";

    private ArmorPixels() {
    }

    /**
     * Root of the shipped resource tree, found by anchoring on a file known to be in it, so this works
     * against {@code src/main/resources} or {@code build/resources/main} — whichever is on the classpath.
     */
    static Path resourceRoot() throws URISyntaxException {
        URL anchor = ArmorPixels.class.getClassLoader().getResource("assets/duality/sounds.json");
        assertNotNull(anchor, "assets/duality/sounds.json is not on the test classpath");
        return Path.of(anchor.toURI()).getParent().getParent().getParent();
    }

    /**
     * The worn sheet for one tier, layer and frame.
     *
     * <p>Static tiers ship {@code <tier>_layer_N.png} and animated ones ship {@code <tier>_layer_N_F.png};
     * which form a tier ships is coupled to its {@code isAnimated()} flag by
     * {@code ItemTextureIntegrityTest}, so this takes the flag rather than probing the filesystem.
     */
    static Path wornLayer(String tier, int layer, boolean animated, int frame)
            throws URISyntaxException {
        String name = animated
                ? tier + "_layer_" + layer + "_" + frame + ".png"
                : tier + "_layer_" + layer + ".png";
        Path file = resourceRoot().resolve(ARMOR_LAYERS).resolve(name);
        assertTrue(java.nio.file.Files.isRegularFile(file), "Missing worn armour layer: " + name);
        return file;
    }

    /** The item sprite for one tier and piece. */
    static Path itemIcon(String tier, String piece) throws URISyntaxException {
        Path file = resourceRoot().resolve(ITEM_TEXTURES).resolve(tier + "_" + piece + ".png");
        assertTrue(java.nio.file.Files.isRegularFile(file),
                "Missing item sprite: " + tier + "_" + piece + ".png");
        return file;
    }

    static BufferedImage decode(Path file) throws IOException {
        BufferedImage image = ImageIO.read(file.toFile());
        assertNotNull(image, file.getFileName() + " is not a decodable image");
        return image;
    }

    /** How many pixels of a region are painted at all. */
    static int opaqueCount(BufferedImage image, Region region) {
        int count = 0;
        for (int y = region.y(); y < region.y() + region.height(); y++) {
            for (int x = region.x(); x < region.x() + region.width(); x++) {
                if (isOpaque(image, x, y)) count++;
            }
        }
        return count;
    }

    /**
     * The shape of a region as a string, ignoring colour entirely.
     *
     * <p>Two tiers can be told apart by palette alone, which is what recolouring one sheet eleven times
     * produces. Comparing these instead asks the harder question: is this a different piece of armour, or
     * the same piece of armour in a different colour.
     */
    static String alphaMask(BufferedImage image, Region region) {
        StringBuilder mask = new StringBuilder(region.rectPixels());
        for (int y = region.y(); y < region.y() + region.height(); y++) {
            for (int x = region.x(); x < region.x() + region.width(); x++) {
                mask.append(isOpaque(image, x, y) ? '#' : '.');
            }
        }
        return mask.toString();
    }

    /** Every distinct opaque colour in a region, as packed RGB with alpha discarded. */
    static Set<Integer> palette(BufferedImage image, Region region) {
        Set<Integer> colours = new LinkedHashSet<>();
        for (int y = region.y(); y < region.y() + region.height(); y++) {
            for (int x = region.x(); x < region.x() + region.width(); x++) {
                if (isOpaque(image, x, y)) colours.add(image.getRGB(x, y) & 0x00FFFFFF);
            }
        }
        return colours;
    }

    /** Every distinct opaque colour across a whole image. */
    static Set<Integer> palette(BufferedImage image) {
        return palette(image, new Region("all", 0, 0, image.getWidth(), image.getHeight()));
    }

    /**
     * Whether a pixel is painted. Anything below fully opaque is treated as unpainted: these sheets carry
     * no intentional partial transparency, and a stray low alpha is a mistake rather than a design.
     */
    static boolean isOpaque(BufferedImage image, int x, int y) {
        return ((image.getRGB(x, y) >>> 24) & 0xFF) > 0;
    }

    /** The eleven tiers, in ladder order, each with the animation flag its tier table declares. */
    static Map<String, Boolean> ladder() throws IOException {
        Map<String, ArmorTierSource.Tier> tiers = ArmorTierSource.tiers();
        Map<String, Boolean> ladder = new LinkedHashMap<>();
        for (String id : ArmorTierSource.LADDER) {
            ArmorTierSource.Tier tier = tiers.get(id);
            assertNotNull(tier, "No such tier in the enum: " + id);
            ladder.put(id, tier.animated());
        }
        return ladder;
    }

    /** Every frame of one tier's layer, or the single static sheet as a one-element list. */
    static List<BufferedImage> frames(String tier, int layer, boolean animated)
            throws IOException, URISyntaxException {
        List<BufferedImage> frames = new ArrayList<>();
        int count = animated ? FRAME_COUNT : 1;
        for (int frame = 0; frame < count; frame++) {
            frames.add(decode(wornLayer(tier, layer, animated, frame)));
        }
        return frames;
    }

    /**
     * One rectangle of one worn layer — enough to say where a slot's armour is drawn.
     *
     * <p>Needed because a slot is not a file and not a single region either: a helmet occupies the head
     * box and the hat box of layer 1, while leggings occupy the body box and the legs box of layer 2.
     */
    record Area(int layer, Region region) {
    }

    /**
     * Where the game draws each slot.
     *
     * <p>Vanilla's {@code HumanoidArmorLayer} decides this, not the mod: helmet, chestplate and boots all
     * sample {@code _layer_1} and are separated only by which boxes of it their model parts use, and
     * leggings sample {@code _layer_2}. Anything asking "what does the chestplate look like" has to ask
     * about these rectangles.
     */
    static List<Area> areasOf(String piece) {
        return switch (piece) {
            case "helmet" -> List.of(new Area(1, HEAD), new Area(1, HAT));
            case "chestplate" -> List.of(new Area(1, BODY), new Area(1, ARMS));
            case "leggings" -> List.of(new Area(2, BODY), new Area(2, LEGS));
            case "boots" -> List.of(new Area(1, LEGS));
            default -> throw new IllegalArgumentException("Not an armour slot: " + piece);
        };
    }

    /**
     * One 16×16 frame of an item sprite.
     *
     * <p>Static icons are a single frame; animated ones are a 16×96 strip of six stacked vertically, which
     * is the same six-frame cycle the worn sheets run and the reason {@code frametime: 4} pairs with the
     * worn {@code FRAME_TICKS}.
     */
    static Region iconFrame(int frame) {
        return new Region("icon frame " + frame, 0, frame * 32, 32, 32);
    }

    /** Every distinct colour a slot uses on the body, across all the regions it draws. */
    static Set<Integer> wornPalette(String tier, String piece, boolean animated)
            throws IOException, URISyntaxException {
        Set<Integer> colours = new LinkedHashSet<>();
        for (Area area : areasOf(piece)) {
            BufferedImage sheet = decode(wornLayer(tier, area.layer(), animated, 0));
            colours.addAll(palette(sheet, area.region()));
        }
        return colours;
    }

    /**
     * The sub-rectangles of a region that the player model actually samples.
     *
     * <p>A region is a box of the net, and a box is six faces laid out in a cross — which does not tile a
     * rectangle. The head box is 32×16 but a head is two 8×8 caps over a 32×8 band of sides, so 128 of
     * those 512 pixels feed no face at all and are invisible in game no matter what is painted there. Every
     * region has some of this: 32 pixels in the body box, 32 in each of the arms and legs boxes, and the
     * whole 128-pixel spare box at the right-hand end of the lower half, which the vanilla 64×32 layout
     * leaves entirely unused.
     *
     * <p>Worth stating in code rather than in a comment because paint there is the clearest possible
     * evidence that a sheet was filled rather than drawn: it costs bytes, it survives every visual review,
     * and it can only have got there by a tool that did not know what the pixels were for.
     */
    static List<Region> netOf(Region region) {
        return switch (region.name()) {
            // Top and bottom of the skull, then the four sides in one band (2x HD UV coordinates).
            case "head" -> List.of(new Region("head top", 16, 0, 16, 16),
                    new Region("head bottom", 32, 0, 16, 16),
                    new Region("head sides", 0, 16, 64, 16));
            // The hat box is the head box again, shifted a half-sheet right.
            case "hat" -> List.of(new Region("hat top", 80, 0, 16, 16),
                    new Region("hat bottom", 96, 0, 16, 16),
                    new Region("hat sides", 64, 16, 64, 16));
            case "body" -> List.of(new Region("body top", 40, 32, 16, 8),
                    new Region("body bottom", 56, 32, 16, 8),
                    new Region("body sides", 32, 40, 48, 24));
            case "arms" -> List.of(new Region("arm top", 88, 32, 8, 8),
                    new Region("arm bottom", 96, 32, 8, 8),
                    new Region("arm sides", 80, 40, 32, 24));
            case "legs" -> List.of(new Region("leg top", 8, 32, 8, 8),
                    new Region("leg bottom", 16, 32, 8, 8),
                    new Region("leg sides", 0, 40, 32, 24));
            case "spare" -> List.of();
            default -> throw new IllegalArgumentException("No net defined for " + region.name());
        };
    }

    /** How many pixels of a region reach the screen at all. */
    static int netPixels(Region region) {
        return netOf(region).stream().mapToInt(Region::rectPixels).sum();
    }

    /** Whether a pixel of a region feeds a face of the model. */
    static boolean isSampled(Region region, int x, int y) {
        for (Region face : netOf(region)) {
            if (x >= face.x() && x < face.x() + face.width()
                    && y >= face.y() && y < face.y() + face.height()) {
                return true;
            }
        }
        return false;
    }

    /** Painted pixels of a region that the model samples: the coverage a player can see. */
    static int opaqueInNet(BufferedImage image, Region region) {
        return countIf(image, region, true);
    }

    /** Painted pixels of a region that the model never samples: paint that cannot be seen. */
    static int opaqueOutsideNet(BufferedImage image, Region region) {
        return countIf(image, region, false);
    }

    private static int countIf(BufferedImage image, Region region, boolean sampled) {
        int count = 0;
        for (int y = region.y(); y < region.y() + region.height(); y++) {
            for (int x = region.x(); x < region.x() + region.width(); x++) {
                if (isOpaque(image, x, y) && isSampled(region, x, y) == sampled) count++;
            }
        }
        return count;
    }
}
