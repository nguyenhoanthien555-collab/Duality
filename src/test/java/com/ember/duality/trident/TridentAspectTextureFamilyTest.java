package com.ember.duality.trident;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The nine-Aspect entity texture family, pinned as contracts on the pixels themselves.
 *
 * <p>An Aspect's visual identity is its entity texture — both renderers derive
 * {@code textures/entity/primordial_trident_<aspect>.png} from the Aspect id, and all nine share
 * the ONE production poly_mesh geo. The eight non-water textures are produced from the neutral
 * master by {@code tools/trident/generate_aspect_textures.py}, a pure colour-to-colour recolour
 * reverse-engineered from the shipped water reference; water itself is the shipped designer
 * artifact, kept as-is. What this suite pins is the FAMILY contract both halves satisfy: the atlas
 * void and the structural metal are constant pixel-for-pixel, none of the master's four mutable
 * anchor colours survives any recolour, each Aspect carries its four role targets in the master's
 * own proportions, the shading structure is preserved (dither lightness is monotone within a
 * role), and the nine accent palettes are pairwise distinct.
 */
@DisplayName("Primordial Trident per-Aspect texture family")
class TridentAspectTextureFamilyTest {

    private static final Path TEXTURES = Path.of("src", "main", "resources", "assets", "duality",
            "textures", "entity");

    private static final List<String> ASPECTS = List.of(
            "water", "fire", "earth", "lightning", "ice", "nature", "light", "darkness", "wind");

    // The master's two CONSTANT roles: the atlas void and the structural metal. They survive every
    // recolour untouched, pixel for pixel.
    private static final int BACKGROUND = rgb(0, 0, 0);
    private static final int DARK_METAL = rgb(11, 11, 14);

    // The master's four MUTABLE anchor roles, in generator order (first wins distance ties):
    private static final Map<String, Integer> ANCHORS = anchors();

    private static Map<String, Integer> anchors() {
        Map<String, Integer> anchors = new LinkedHashMap<>();
        anchors.put("wood", rgb(105, 77, 46));    // the shaft's base brown
        anchors.put("accent", rgb(86, 153, 191)); // the element core / inlays
        anchors.put("grey", rgb(138, 145, 157));  // prong metal
        anchors.put("light", rgb(119, 168, 191)); // prong highlight metal
        return anchors;
    }

    /**
     * The generator's per-Aspect role targets — the palette each Aspect's texture must carry.
     * Mirrors {@code ASPECTS} in {@code tools/trident/generate_aspect_textures.py}, the single
     * authority for the family; this table exists so the SHIPPED PIXELS are held to it.
     */
    private static final Map<String, Map<String, Integer>> ROLE_TARGETS = family();

    private static Map<String, Map<String, Integer>> family() {
        Map<String, Map<String, Integer>> family = new LinkedHashMap<>();
        // water is the shipped reference the model was fitted from.
        family.put("water", palette(42, 47, 57, 26, 119, 208, 103, 168, 208, 43, 142, 208));
        // Emberheart — volcanic: ember orange metal, charred coal-dark shaft.
        family.put("fire", palette(43, 38, 36, 208, 81, 26, 208, 135, 103, 208, 93, 43));
        // Worldshard — heavy earth: ochre metal, umber timber shaft.
        family.put("earth", palette(67, 52, 38, 208, 123, 26, 208, 159, 103, 208, 131, 43));
        // Stormcall — angular storm: electric gold on gunmetal, storm-charcoal shaft.
        family.put("lightning", palette(34, 37, 42, 208, 190, 26, 199, 188, 97, 208, 192, 43));
        // Frostveil — crystalline: pale glacial cyan, frost-silver metal, indigo frozen shaft.
        family.put("ice", palette(32, 34, 42, 47, 166, 213, 159, 195, 213, 118, 176, 204));
        // Verdant — nature: leaf-green metal, living bark shaft.
        family.put("nature", palette(41, 51, 33, 35, 208, 26, 108, 208, 103, 51, 208, 43));
        // Dawnpiercer — radiant: pale radiant gold, bright birch-ivory shaft.
        family.put("light", palette(113, 100, 61, 217, 192, 68, 212, 202, 150, 205, 189, 107));
        // Voidreaver — corrupted void: deep violet metal, near-black corrupted shaft.
        family.put("darkness", palette(30, 26, 38, 96, 26, 208, 143, 103, 208, 106, 43, 208));
        // Skydancer — feather-soft wind: desaturated sky-teal, dove-grey metal, grey-teal shaft.
        family.put("wind", palette(41, 50, 50, 52, 197, 173, 132, 200, 191, 85, 192, 178));
        return family;
    }

    /** Twelve RGB components in {@link #ANCHORS} order: wood, accent, grey, light. */
    private static Map<String, Integer> palette(int... components) {
        List<String> roles = List.copyOf(ANCHORS.keySet());
        Map<String, Integer> palette = new LinkedHashMap<>();
        for (int i = 0; i < roles.size(); i++) {
            int base = i * 3;
            palette.put(roles.get(i), rgb(components[base], components[base + 1], components[base + 2]));
        }
        return palette;
    }

    // Quantization noise floor for the monotone-shading contract: 8-bit HLS->RGB->HLS round trips
    // can invert two adjacent dither steps by up to 0.002 lightness across the family, so the
    // contract tolerates 0.005 and still catches any real inversion (the shipped water's
    // light-metal family inverts by 0.196 where the designer tool blended position-dependently).
    private static final double MONOTONE_TOLERANCE = 0.005;

    /** Images decode once and the packed RGB pixels are shared by every test in the suite. */
    private static final Map<String, int[]> PIXEL_CACHE = new HashMap<>();

    // ----------------------------------------------------------------------------------------------------
    // wiring
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(wiring) the palette table covers exactly the nine registered Aspects")
    void paletteCoversExactlyTheRegisteredAspects() {
        List<String> registered = new ArrayList<>();
        for (TridentAspect aspect : TridentAspectRegistry.all()) {
            registered.add(aspect.id().getPath());
        }
        assertEquals(registered, ASPECTS, "the texture family must cover exactly the registered "
                + "Aspects - a new Aspect without a palette entry ships with no visual identity, "
                + "and a stale entry hides a retired one");
    }

    // ----------------------------------------------------------------------------------------------------
    // the family contracts
    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("(constants) the atlas void and structural metal survive every recolour, pixel for pixel")
    void constantsSurviveEveryRecolourPixelForPixel() throws IOException {
        int[] master = pixels("primordial_trident.png");
        for (String aspect : ASPECTS) {
            int[] texture = pixels("primordial_trident_" + aspect + ".png");
            assertEquals(master.length, texture.length, aspect + " is not the master's 512x512 size");
            int moved = 0;
            for (int i = 0; i < master.length; i++) {
                if ((master[i] == BACKGROUND || master[i] == DARK_METAL) && texture[i] != master[i]) {
                    moved++;
                }
            }
            assertEquals(0, moved, aspect + " recoloured " + moved + " atlas-void or structural-metal "
                    + "pixels - the two constant roles must survive every Aspect untouched");
        }
    }

    @Test
    @DisplayName("(anchors) none of the master's four mutable anchor colours survives any recolour")
    void noMutableAnchorSurvivesAnyRecolour() throws IOException {
        Set<Integer> anchorColours = new HashSet<>(ANCHORS.values());
        for (String aspect : ASPECTS) {
            int[] texture = pixels("primordial_trident_" + aspect + ".png");
            Map<Integer, Integer> survivors = new LinkedHashMap<>();
            for (int colour : texture) {
                if (anchorColours.contains(colour)) {
                    survivors.merge(colour, 1, Integer::sum);
                }
            }
            assertTrue(survivors.isEmpty(), aspect + " still carries un-recoloured neutral master "
                    + "pixels: " + survivors + " - a missed anchor reads as a neutral brown/blue "
                    + "patch on an elemental weapon");
        }
    }

    @Test
    @DisplayName("(palette) every Aspect carries its four role targets in the master's own proportions")
    void everyAspectCarriesItsTargetPaletteInMasterProportions() throws IOException {
        // The master's anchor pixel counts, measured — the proportions the recolour must preserve.
        // Every anchor pixel maps 1:1 onto its role target, and on the three metal roles nothing
        // else ever rounds onto a target, so those counts are exact. The wood target sits at the
        // bottom of its ramp, so the darkest wood-family dither pixels round onto it (surplus
        // observed: at most 42 of 35,009 across the nine); wood is therefore held to a bounded
        // surplus instead of an exact count.
        int[] master = pixels("primordial_trident.png");
        Map<String, Integer> anchorCounts = new LinkedHashMap<>();
        for (int colour : master) {
            for (Map.Entry<String, Integer> anchor : ANCHORS.entrySet()) {
                if (colour == anchor.getValue()) {
                    anchorCounts.merge(anchor.getKey(), 1, Integer::sum);
                }
            }
        }
        assertEquals(ANCHORS.keySet(), anchorCounts.keySet(),
                "the neutral master must still carry all four anchors - the generator refuses to "
                        + "run against a master it cannot classify");

        for (String aspect : ASPECTS) {
            int[] texture = pixels("primordial_trident_" + aspect + ".png");
            Map<String, Integer> targets = ROLE_TARGETS.get(aspect);
            for (Map.Entry<String, Integer> role : ANCHORS.entrySet()) {
                int target = targets.get(role.getKey());
                int count = 0;
                for (int colour : texture) {
                    if (colour == target) {
                        count++;
                    }
                }
                int expected = anchorCounts.get(role.getKey());
                if (role.getKey().equals("wood")) {
                    assertTrue(count >= expected && count <= expected + 1000,
                            aspect + "'s wood target appears " + count + " times but the master's "
                                    + "wood anchor appears " + expected + " - the shaft target must "
                                    + "carry the anchor pixels and only a bounded dither surplus");
                } else {
                    assertEquals(expected, count, aspect + "'s " + role.getKey() + " target must "
                            + "appear exactly as often as the master's " + role.getKey() + " anchor "
                            + "(" + expected + " pixels, 1:1) - a shortfall means the recolour "
                            + "missed part of the role, a surplus means another role bled onto it");
                }
            }
        }
    }

    @Test
    @DisplayName("(shading) within every role, a brighter master dither pixel never reads darker")
    void ditherLightnessIsMonotoneWithinEveryRole() throws IOException {
        // The recolour preserves the weapon's shading structure: within a role family (pixels
        // classified by nearest master anchor, the generator's own classification), output
        // lightness never steps backwards as input lightness rises. Water is exempt on one role
        // only: its light-metal family carries the designer tool's position-dependent
        // anti-aliasing (141 of its 173 input lightnesses participate in inversions, worst 0.196)
        // — the generator's pure-function model reproduces the shipped file at 96.2% similarity
        // (tools/trident/generate_aspect_textures.py --validate) — and the eight generated Aspects
        // extend strict monotonicity to all four roles.
        int[] master = pixels("primordial_trident.png");
        for (String aspect : ASPECTS) {
            int[] texture = pixels("primordial_trident_" + aspect + ".png");
            assertEquals(master.length, texture.length, aspect + " is not the master's 512x512 size");
            Map<String, TreeMap<Double, TreeSet<Double>>> ramps = new HashMap<>();
            for (int i = 0; i < master.length; i++) {
                int input = master[i];
                if (input == BACKGROUND || input == DARK_METAL) {
                    continue;
                }
                ramps.computeIfAbsent(nearestRole(input), role -> new TreeMap<>())
                        .computeIfAbsent(lightness(input), value -> new TreeSet<>())
                        .add(lightness(texture[i]));
            }
            for (Map.Entry<String, TreeMap<Double, TreeSet<Double>>> ramp : ramps.entrySet()) {
                if (aspect.equals("water") && ramp.getKey().equals("light")) {
                    continue;
                }
                double worstInversion = 0.0;
                for (Map.Entry<Double, TreeSet<Double>> dimmer : ramp.getValue().entrySet()) {
                    for (Map.Entry<Double, TreeSet<Double>> brighter :
                            ramp.getValue().tailMap(dimmer.getKey(), false).entrySet()) {
                        for (double bright : brighter.getValue()) {
                            for (double dim : dimmer.getValue()) {
                                worstInversion = Math.max(worstInversion, dim - bright);
                            }
                        }
                    }
                }
                assertTrue(worstInversion <= MONOTONE_TOLERANCE,
                        aspect + "/" + ramp.getKey() + " inverts its shading by " + worstInversion
                                + " lightness - a brighter master dither pixel reads darker, so the "
                                + "weapon's sculpted highlights collapse");
            }
        }
    }

    @Test
    @DisplayName("(identity) the nine accents are pairwise distinct and none echoes the neutral master")
    void accentsArePairwiseDistinct() {
        // The accent is the element core — the role that carries the Aspect's identity. The
        // closest designed pair is fire/earth at 42.0 (two sibling orange families, deliberately
        // split between red-orange ember and yellow-orange ochre), so the family holds every pair
        // at 40.0 or more, the neutral master's accent included.
        Map<String, Integer> accents = new LinkedHashMap<>();
        accents.put("neutral", ANCHORS.get("accent"));
        for (String aspect : ASPECTS) {
            accents.put(aspect, ROLE_TARGETS.get(aspect).get("accent"));
        }
        double closest = Double.MAX_VALUE;
        String closestPair = "";
        List<String> names = new ArrayList<>(accents.keySet());
        for (int i = 0; i < names.size(); i++) {
            for (int j = i + 1; j < names.size(); j++) {
                double distance = colourDistance(accents.get(names.get(i)), accents.get(names.get(j)));
                if (distance < closest) {
                    closest = distance;
                    closestPair = names.get(i) + "/" + names.get(j);
                }
            }
        }
        assertTrue(closest >= 40.0, "the closest accent pair (" + closestPair + ", distance "
                + String.format(java.util.Locale.ROOT, "%.1f", closest) + ") is too close - two "
                + "Aspects would read as the same element in the hand; the closest designed pair "
                + "(fire/earth) already sits at the deliberate 42.0 minimum");
    }

    // ----------------------------------------------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------------------------------------------

    private static int rgb(int r, int g, int b) {
        return (r << 16) | (g << 8) | b;
    }

    /** colorsys HLS lightness, (max + min) / 2 — the lightness the generator's model is fitted in. */
    private static double lightness(int colour) {
        int r = (colour >> 16) & 0xFF;
        int g = (colour >> 8) & 0xFF;
        int b = colour & 0xFF;
        return (Math.max(r, Math.max(g, b)) + Math.min(r, Math.min(g, b))) / 510.0;
    }

    /** The generator's classification: the nearest mutable anchor role in squared RGB distance. */
    private static String nearestRole(int colour) {
        String nearest = null;
        int best = Integer.MAX_VALUE;
        for (Map.Entry<String, Integer> anchor : ANCHORS.entrySet()) {
            int dr = ((colour >> 16) & 0xFF) - ((anchor.getValue() >> 16) & 0xFF);
            int dg = ((colour >> 8) & 0xFF) - ((anchor.getValue() >> 8) & 0xFF);
            int db = (colour & 0xFF) - (anchor.getValue() & 0xFF);
            int distance = dr * dr + dg * dg + db * db;
            if (distance < best) {
                best = distance;
                nearest = anchor.getKey();
            }
        }
        return nearest;
    }

    private static double colourDistance(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        int dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        int db = (a & 0xFF) - (b & 0xFF);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    private static int[] pixels(String name) throws IOException {
        int[] cached = PIXEL_CACHE.get(name);
        if (cached != null) {
            return cached;
        }
        Path path = TEXTURES.resolve(name);
        try (InputStream in = Files.newInputStream(path)) {
            BufferedImage image = ImageIO.read(in);
            assertNotNull(image, path + " is not a readable PNG");
            int[] colours = new int[image.getWidth() * image.getHeight()];
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    colours[y * image.getWidth() + x] = image.getRGB(x, y) & 0xFFFFFF;
                }
            }
            PIXEL_CACHE.put(name, colours);
            return colours;
        }
    }
}
