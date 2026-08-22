package com.ember.duality.armor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the armour in the inventory is the armour on the body.
 *
 * <p>A player meets a set twice — once as a sprite in a slot, once as pixels on a model — and those two
 * are authored in different files, at different scales, from different projections. Nothing in the game
 * checks that they agree, so they can drift until the boots a player crafted from a picture of boots turn
 * out to look like something else entirely when worn. That is the failure this file exists to catch.
 *
 * <p>Shape cannot be compared across the two directly and this makes no pretence otherwise: a 16×16 icon
 * is a drawn front view while a worn sheet is a UV net, so no honest transform takes one to the other.
 * What can be compared is the material — the palette a set is built from — and that is exactly what drifts
 * when two artists, or one artist twice, work from different references. Alongside it, the icons are
 * checked against each other for the property the material test cannot see: that four pieces of one tier
 * are four different drawings, and that eleven tiers are eleven different sets.
 */
public class ItemIconIdentityTest {

    /** Icon colours that must also appear on the body, as a fraction of the icon's palette. */
    private static final double ICON_COLOURS_FOUND_ON_BODY = 0.70;

    /** Body colours that must also appear in the icon, as a fraction of the worn palette. */
    private static final double BODY_COLOURS_FOUND_IN_ICON = 0.45;

    /** Below this, agreement is coincidence — two greys and a black are not a shared design. */
    private static final int SHARED_COLOURS_MIN = 5;

    /** How much of a 16×16 frame a piece of armour should occupy: enough to read, not a full square. */
    private static final int ICON_COVERAGE_MIN = 60;
    private static final int ICON_COVERAGE_MAX = 210;

    /** Slots whose icon is drawn from the shoulders up, so its weight belongs in the upper half. */
    private static final Set<String> TOP_HEAVY = Set.of("helmet", "chestplate");

    /** Slots that come in pairs, so the lower rows must show two of them with a gap between. */
    private static final Set<String> PAIRED = Set.of("leggings", "boots");

    /** Rows of a frame counted as its lower band when looking for that gap. */
    private static final int PAIR_BAND_TOP = 11;

    @Test
    @DisplayName("The four pieces of a tier are four different drawings")
    void everyPieceOfATierLooksDifferent() throws IOException, URISyntaxException {
        // The cheapest way to ship a set is to draw one plate and paste it four times, and it is invisible
        // in a file listing: four names, four files, four sprites, one design. Comparing a tier's pieces
        // against each other is the only place that shows up.
        Map<String, String> duplicates = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            Map<String, List<String>> byMask = new LinkedHashMap<>();
            for (String piece : ArmorTierSource.PIECES) {
                BufferedImage icon = ArmorPixels.decode(ArmorPixels.itemIcon(tier, piece));
                byMask.computeIfAbsent(ArmorPixels.alphaMask(icon, ArmorPixels.iconFrame(0)),
                        k -> new java.util.ArrayList<>()).add(piece);
            }
            byMask.forEach((mask, pieces) -> {
                if (pieces.size() > 1) duplicates.put(tier, String.join(" = ", pieces));
            });
        }

        assertTrue(duplicates.isEmpty(),
                "Tiers whose pieces share one silhouette, so the set is one drawing reused: " + duplicates);
    }

    @Test
    @DisplayName("Every tier has its own icon silhouette for every piece")
    void everyTierHasItsOwnIconSilhouette() throws IOException, URISyntaxException {
        // The other axis of the same problem: eleven helmets that differ only in hue are eleven names for
        // one helmet. Before the redesign every piece collapsed to a single silhouette across all eleven
        // tiers — one helmet shape at 98 pixels, one chestplate at 133, one leggings at 126, one boots
        // at 122 — so this is the assertion the icon set most needed and least had.
        Map<String, String> shared = new TreeMap<>();

        for (String piece : ArmorTierSource.PIECES) {
            Map<String, List<String>> byMask = new LinkedHashMap<>();
            for (String tier : ArmorTierSource.LADDER) {
                BufferedImage icon = ArmorPixels.decode(ArmorPixels.itemIcon(tier, piece));
                byMask.computeIfAbsent(ArmorPixels.alphaMask(icon, ArmorPixels.iconFrame(0)),
                        k -> new java.util.ArrayList<>()).add(tier);
            }
            byMask.forEach((mask, tiers) -> {
                if (tiers.size() > 1) shared.put(piece, String.join(", ", tiers));
            });
        }

        assertTrue(shared.isEmpty(),
                "Pieces whose icon is the same shape on more than one tier: " + shared);
    }

    @Test
    @DisplayName("An icon is made of the same material as the armour it becomes")
    void iconAndWornPlateShareADesign() throws IOException, URISyntaxException {
        // Palette rather than shape, for the reason given in the class comment. The two directions ask
        // different questions and both matter: a colour in the icon that never appears on the body means
        // the sprite was drawn from a different reference, and a colour on the body that never appears in
        // the icon means the sprite is missing the trim or the glow that identifies the set.
        Map<String, String> divergences = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            String tier = entry.getKey();
            boolean animated = entry.getValue();

            for (String piece : ArmorTierSource.PIECES) {
                Set<Integer> icon = ArmorPixels.palette(
                        ArmorPixels.decode(ArmorPixels.itemIcon(tier, piece)),
                        ArmorPixels.iconFrame(0));
                Set<Integer> body = ArmorPixels.wornPalette(tier, piece, animated);

                Set<Integer> shared = new LinkedHashSet<>(icon);
                shared.retainAll(body);
                String where = tier + " " + piece;

                if (shared.size() < SHARED_COLOURS_MIN) {
                    divergences.put(where + " shares almost no colour with the body",
                            shared.size() + " of " + icon.size() + " icon / " + body.size() + " worn");
                    continue;
                }
                if ((double) shared.size() / icon.size() < ICON_COLOURS_FOUND_ON_BODY) {
                    divergences.put(where + " icon uses colours the armour does not",
                            shared.size() + " of " + icon.size() + " icon colours are on the body");
                }
                if ((double) shared.size() / body.size() < BODY_COLOURS_FOUND_IN_ICON) {
                    divergences.put(where + " icon is missing the armour's own colours",
                            shared.size() + " of " + body.size() + " worn colours are in the icon");
                }
            }
        }

        assertTrue(divergences.isEmpty(), "Sprites and worn armour that are not the same design. The "
                + "inventory icon and the on-body appearance must read as one object: " + divergences);
    }

    @Test
    @DisplayName("An icon depicts the slot it belongs to")
    void iconsDepictTheirSlot() throws IOException, URISyntaxException {
        // Weak on purpose, and still worth having: a test cannot tell a greave from a gauntlet, but it can
        // tell that a helmet's weight sits above its middle and that boots come in twos. Both catch the
        // specific mistake of pasting the wrong piece into the wrong file, which is silent otherwise.
        Map<String, String> problems = new TreeMap<>();

        for (String tier : ArmorTierSource.LADDER) {
            for (String piece : ArmorTierSource.PIECES) {
                BufferedImage icon = ArmorPixels.decode(ArmorPixels.itemIcon(tier, piece));
                ArmorPixels.Region frame = ArmorPixels.iconFrame(0);
                String where = tier + " " + piece;

                int covered = ArmorPixels.opaqueCount(icon, frame);
                if (covered < ICON_COVERAGE_MIN || covered > ICON_COVERAGE_MAX) {
                    problems.put(where + " coverage",
                            covered + " px, wanted " + ICON_COVERAGE_MIN + "-" + ICON_COVERAGE_MAX);
                }

                if (TOP_HEAVY.contains(piece)) {
                    int top = band(icon, 0, 8);
                    int bottom = band(icon, 8, 16);
                    if (top < bottom) {
                        problems.put(where + " is drawn bottom-heavy",
                                top + " px above the middle against " + bottom + " below");
                    }
                }

                if (PAIRED.contains(piece) && !hasAGap(icon)) {
                    problems.put(where + " shows one leg where it should show two",
                            "no gap in rows " + PAIR_BAND_TOP + "-15");
                }
            }
        }

        assertTrue(problems.isEmpty(), "Icons that do not depict their slot: " + problems);
    }

    @Test
    @DisplayName("Animated icons shimmer without changing shape")
    void animatedIconFramesShareASilhouette() throws IOException, URISyntaxException {
        // Same rule as the worn sheets, for the same reason: an item whose outline moves in the hotbar
        // reads as a glitch. The strips run the same six frames the armour does.
        Map<String, String> wobbles = new TreeMap<>();

        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            if (!entry.getValue()) continue;
            for (String piece : ArmorTierSource.PIECES) {
                BufferedImage strip = ArmorPixels.decode(
                        ArmorPixels.itemIcon(entry.getKey(), piece));
                String first = ArmorPixels.alphaMask(strip, ArmorPixels.iconFrame(0));
                for (int frame = 1; frame < ArmorPixels.FRAME_COUNT; frame++) {
                    if (!ArmorPixels.alphaMask(strip, ArmorPixels.iconFrame(frame)).equals(first)) {
                        wobbles.put(entry.getKey() + " " + piece, "frame " + frame + " changes shape");
                    }
                }
            }
        }

        assertTrue(wobbles.isEmpty(), "Animated icons whose outline moves between frames: " + wobbles);
    }

    @Test
    @DisplayName("Forty-four icons, sized and animated to match their tier")
    void everyIconIsSizedForItsTier() throws IOException, URISyntaxException {
        // The coupling this pins: a tier that animates on the body animates in the inventory too, which
        // means a 16x96 strip and an .mcmeta beside it. A static tier must have neither, or the game
        // renders the whole strip squashed into one slot.
        int seen = 0;
        for (Map.Entry<String, Boolean> entry : ArmorPixels.ladder().entrySet()) {
            boolean animated = entry.getValue();
            int expectedHeight = animated ? 16 * ArmorPixels.FRAME_COUNT : 16;

            for (String piece : ArmorTierSource.PIECES) {
                Path file = ArmorPixels.itemIcon(entry.getKey(), piece);
                BufferedImage icon = ArmorPixels.decode(file);
                String where = entry.getKey() + " " + piece;

                assertEquals(16, icon.getWidth(), where + " width");
                assertEquals(expectedHeight, icon.getHeight(), where + " height");
                assertEquals(animated, Files.isRegularFile(Path.of(file + ".mcmeta")),
                        where + (animated
                                ? " animates on the body, so its icon needs an .mcmeta"
                                : " is static, so its icon must not carry an .mcmeta"));
                seen++;
            }
        }
        assertEquals(44, seen, "Eleven tiers of four pieces is forty-four icons");
    }

    /** Opaque pixels of frame zero within a row band, measured from the top of the frame. */
    private static int band(BufferedImage icon, int fromRow, int toRow) {
        return ArmorPixels.opaqueCount(icon,
                new ArmorPixels.Region("band", 0, fromRow, 16, toRow - fromRow));
    }

    /**
     * Whether any row of the lower band breaks into two or more runs of paint.
     *
     * <p>Which is how a pair reads at this size: two boots or two greaves with daylight between them. One
     * unbroken run across the bottom is a skirt, a block, or a single boot — none of which is the item.
     */
    private static boolean hasAGap(BufferedImage icon) {
        for (int y = PAIR_BAND_TOP; y < 16; y++) {
            int runs = 0;
            boolean inRun = false;
            for (int x = 0; x < 16; x++) {
                boolean painted = ArmorPixels.isOpaque(icon, x, y);
                if (painted && !inRun) runs++;
                inRun = painted;
            }
            if (runs >= 2) return true;
        }
        return false;
    }
}
