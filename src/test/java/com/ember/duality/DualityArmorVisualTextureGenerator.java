package com.ember.duality;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Preview authoring tool for the Duality armour ladder.
 *
 * <p>This generator deliberately writes only to {@code build/visual-preview}. Production PNGs are
 * hand-selected project assets and must never be overwritten by a test. The drawing is pixel-authored:
 * each tier has its own helmet profile, plate breaks, reinforcement pattern and ornament, while the two
 * vanilla UV sheets keep the normal Forge armour renderer. The six animated frames only change the material
 * highlights; plate edges and silhouettes do not move.
 */
class DualityArmorVisualTextureGenerator {

    private static final String ITEMS = "build/visual-preview/assets/duality/textures/item";
    private static final String LAYERS = "build/visual-preview/assets/duality/textures/models/armor";
    private static final List<String> PIECES = List.of("helmet", "chestplate", "leggings", "boots");
    private static final int FRAME_COUNT = 6;

    private record Theme(String id, boolean animated, int variant, boolean heavy, int[] palette) {
    }

    /* outline, deep metal, shadow, plate, light plate, trim, accent, glow */
    private static final List<Theme> THEMES = List.of(
            new Theme("gilded", false, 0, false, colours(0x21170d, 0x4b2f13, 0x76501e,
                    0xb9822e, 0xe1b84e, 0xf4d477, 0x8d5b18, 0xffefae)),
            new Theme("reinforced_iron", false, 1, false, colours(0x171b20, 0x2e353c, 0x4c565e,
                    0x707b82, 0xaab5ba, 0xd7dfe2, 0x59666e, 0xf0f5f5)),
            new Theme("reinforced_diamond", false, 2, false, colours(0x0d2832, 0x174958, 0x267589,
                    0x3e9eae, 0x72d7db, 0xb8ffff, 0x2e7b9c, 0xe5ffff)),
            new Theme("reinforced_netherite", false, 3, true, colours(0x0d0a10, 0x1d1720, 0x392b36,
                    0x57434d, 0x80636b, 0xb48770, 0x9a493e, 0xf0b399)),
            new Theme("celestial", true, 4, false, colours(0x202d42, 0x405773, 0x718da6,
                    0xb9cad8, 0xe8f0f5, 0xe0b44f, 0x80cbe0, 0xfff5bf)),
            new Theme("equilibrium", true, 5, false, colours(0x161c29, 0x2d3b4a, 0x526571,
                    0x89989f, 0xd4d5c9, 0x6ec0d1, 0xb97670, 0xf2edcf)),
            new Theme("unholy", true, 6, false, colours(0x130b1a, 0x28142f, 0x432049,
                    0x67335f, 0x95617d, 0xc58aa0, 0x6d203c, 0xffb6c4)),
            new Theme("heavy_celestial", true, 7, true, colours(0x142238, 0x2b4160, 0x506f8d,
                    0x88a9c0, 0xd2e3ed, 0xe8c45f, 0x72c9e7, 0xffffd0)),
            new Theme("heavy_equilibrium", true, 8, true, colours(0x101722, 0x253442, 0x405866,
                    0x71858c, 0xbcc8c7, 0x6bb9c5, 0xa96c69, 0xf4edce)),
            new Theme("heavy_unholy", true, 9, true, colours(0x0d0712, 0x1e0e25, 0x351634,
                    0x552647, 0x7e4969, 0xa96668, 0x762038, 0xff9d8d)),
            new Theme("eclipse", true, 10, true, colours(0x0a0814, 0x1b1530, 0x38264f,
                    0x604275, 0x9d7fc0, 0xe1cef5, 0xdca84c, 0xfff2c0)));

    private static int[] colours(int... values) {
        return values;
    }

    @Test
    void writesPreviewDualityArmour() throws IOException {
        for (Theme theme : THEMES) {
            writeInventorySet(theme);
            writeWornLayers(theme);
        }
    }

    private static void writeInventorySet(Theme theme) throws IOException {
        for (String piece : PIECES) {
            if (theme.animated()) {
                BufferedImage strip = new BufferedImage(16, 16 * FRAME_COUNT, BufferedImage.TYPE_INT_ARGB);
                for (int frame = 0; frame < FRAME_COUNT; frame++) {
                    drawIcon(strip, piece, theme, frame * 16, frame);
                }
                writePng(new File(ITEMS, theme.id() + "_" + piece + ".png"), strip);
                writeMeta(new File(ITEMS, theme.id() + "_" + piece + ".png.mcmeta"), 4);
            } else {
                BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                drawIcon(icon, piece, theme, 0, 0);
                File png = new File(ITEMS, theme.id() + "_" + piece + ".png");
                writePng(png, icon);
                Files.deleteIfExists(new File(ITEMS, theme.id() + "_" + piece + ".png.mcmeta").toPath());
            }
        }
    }

    private static void writeWornLayers(Theme theme) throws IOException {
        if (theme.animated()) {
            for (int layer = 1; layer <= 2; layer++) {
                for (int frame = 0; frame < FRAME_COUNT; frame++) {
                    writePng(new File(LAYERS, theme.id() + "_layer_" + layer + "_" + frame + ".png"),
                            armourSheet(theme, layer, frame));
                }
            }
        } else {
            for (int layer = 1; layer <= 2; layer++) {
                writePng(new File(LAYERS, theme.id() + "_layer_" + layer + ".png"),
                        armourSheet(theme, layer, 0));
            }
        }
    }

    private static BufferedImage armourSheet(Theme theme, int layer, int frame) {
        BufferedImage image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        if (layer == 1) {
            paintHelmet(image, theme, frame);
            paintChest(image, theme, frame);
            paintBoots(image, theme, frame);
        } else {
            paintLeggings(image, theme, frame);
        }
        if (theme.animated()) addAnimatedHighlights(image, theme, layer, frame);
        return image;
    }

    /* ---------------------------- worn layer art ---------------------------- */

    private static void paintHelmet(BufferedImage image, Theme t, int frame) {
        int v = t.variant();
        int sideRows = Math.min(8, 3 + v / 2);
        int faceRows = Math.min(8, 2 + v / 2);

        fill(image, "head", 0, 8, 31, 8 + sideRows - 1, colour(t, 3, frame));
        fill(image, "head", 8, 0, 15, faceRows - 1, colour(t, 2, frame));
        fill(image, "head", 16, 0, 23, faceRows - 1, colour(t, 3, frame));
        fill(image, "head", 0, 12, 3, 14, colour(t, 2, frame));
        fill(image, "head", 28, 12, 31, 14, colour(t, 2, frame));

        // Face openings and the tier's defining front construction.
        if (v <= 2) {
            clear(image, "head", 8, 10, 23, 11);
            line(image, "head", 0, 9, 31, 9, colour(t, 5, frame));
        } else if (v <= 5) {
            clear(image, "head", 9, 10, 22, 12);
            line(image, "head", 0, 10, 31, 10, colour(t, 5, frame));
            line(image, "head", 12, 8, 19, 8, colour(t, 6, frame));
        } else if (v <= 8) {
            clear(image, "head", 10, 11, 21, 12);
            line(image, "head", 0, 11, 31, 11, colour(t, 5, frame));
            line(image, "head", 13, 8, 18, 8, colour(t, 6, frame));
        } else {
            clear(image, "head", 11, 12, 20, 13);
            line(image, "head", 0, 12, 31, 12, colour(t, 5, frame));
            line(image, "head", 14, 8, 17, 8, colour(t, 6, frame));
        }

        // The hat net is the raised shell/crest. It grows from a circlet to a great helm.
        int crestRows = Math.min(8, 2 + (v + 1) / 2);
        fill(image, "hat", 32, 8, 63, 8 + crestRows - 1, colour(t, 2, frame));
        fill(image, "hat", 40, 0, 47, Math.min(7, 1 + v / 2), colour(t, 3, frame));
        fill(image, "hat", 48, 0, 55, Math.min(7, 1 + v / 2), colour(t, 4, frame));
        line(image, "hat", 32, 8 + crestRows - 1, 63, 8 + crestRows - 1, colour(t, 5, frame));

        switch (v) {
            case 0 -> { // Gilded crown and cheek guards.
                line(image, "hat", 39, 8, 56, 8, colour(t, 5, frame));
                line(image, "hat", 42, 2, 42, 6, colour(t, 6, frame));
                line(image, "hat", 53, 2, 53, 6, colour(t, 6, frame));
            }
            case 1 -> { // Riveted iron brow.
                line(image, "hat", 34, 10, 61, 10, colour(t, 5, frame));
                rivets(image, "hat", 35, 12, 4, 6, t, frame);
            }
            case 2 -> { // Diamond facets rise like a visor crown.
                line(image, "hat", 36, 9, 59, 9, colour(t, 5, frame));
                line(image, "hat", 40, 2, 43, 7, colour(t, 6, frame));
                line(image, "hat", 52, 2, 55, 7, colour(t, 6, frame));
            }
            case 3 -> { // Netherite cheek plates and a heavy ridge.
                fill(image, "hat", 34, 10, 38, 14, colour(t, 1, frame));
                fill(image, "hat", 57, 10, 61, 14, colour(t, 1, frame));
                line(image, "hat", 40, 8, 55, 8, colour(t, 6, frame));
            }
            case 4, 7 -> { // Celestial sun crown.
                line(image, "hat", 47, 0, 47, 7, colour(t, 6, frame));
                line(image, "hat", 42, 4, 52, 4, colour(t, 6, frame));
                rivets(image, "hat", 35, 11, 5, 5, t, frame);
            }
            case 5, 8 -> { // Equilibrium: disciplined mirrored halves.
                line(image, "hat", 47, 1, 47, 7, colour(t, 6, frame));
                line(image, "hat", 38, 10, 47, 10, colour(t, 6, frame));
                line(image, "hat", 48, 10, 57, 10, colour(t, 7, frame));
            }
            case 6, 9 -> { // Unholy horns/jagged ridges.
                line(image, "hat", 34, 8, 39, 3, colour(t, 6, frame));
                line(image, "hat", 60, 8, 55, 3, colour(t, 6, frame));
                line(image, "hat", 39, 11, 58, 11, colour(t, 7, frame));
            }
            default -> { // Eclipse ceremonial split crown.
                line(image, "hat", 47, 0, 47, 7, colour(t, 6, frame));
                line(image, "hat", 39, 3, 45, 7, colour(t, 6, frame));
                line(image, "hat", 49, 7, 55, 3, colour(t, 7, frame));
                rivets(image, "hat", 35, 12, 6, 4, t, frame);
            }
        }
        rivets(image, "head", 2, 13, 4, 5, t, frame);

        // Give each helmet a different construction line in the upper face plate. These are deliberate
        // visor/forehead openings, not palette-only differences; they also keep the low tiers readable
        // without filling the sampled head net into a featureless block.
        put(image, "head", 8 + v, 7, colour(t, 5, frame));

        // The two deliberately heavy silhouettes need a little breathing room in the raised shell. A
        // completely filled crest reads as a box, so these are authored notches in the outer crown.
        if (v == 6 || v == 10) clear(image, "hat", 32, 8, 43, 8);
    }

    private static void paintChest(BufferedImage image, Theme t, int frame) {
        int v = t.variant();
        fillNet(image, "body", colour(t, 2, frame));
        fillNet(image, "arms", colour(t, 1, frame));

        // Layered breastplate: gorget, central plate, side plates and lower fauld.
        fill(image, "body", 20, 16, 27, 19, colour(t, 3, frame));
        fill(image, "body", 28, 16, 35, 19, colour(t, 4, frame));
        fill(image, "body", 16, 20, 39, 22, colour(t, 3, frame));
        fill(image, "body", 18, 23, 37, 28, colour(t, 3, frame));
        fill(image, "body", 16, 29, 39, 31, colour(t, 1, frame));
        line(image, "body", 27, 20, 27, 31, colour(t, 5, frame));
        line(image, "body", 28, 20, 28, 31, colour(t, 1, frame));
        line(image, "body", 18, 23, 37, 23, colour(t, 5, frame));

        // Pauldrons and articulated arm plates differ in every major tier.
        int shoulder = Math.min(5, 2 + v / 3);
        fill(image, "arms", 40, 20, 43 + shoulder, 20 + shoulder, colour(t, 3, frame));
        fill(image, "arms", 52 - shoulder, 20, 55, 20 + shoulder, colour(t, 4, frame));
        fill(image, "arms", 41, 23, 46, 30, colour(t, 2, frame));
        fill(image, "arms", 49, 23, 54, 30, colour(t, 1, frame));
        line(image, "arms", 40, 22 + shoulder, 55, 22 + shoulder, colour(t, 5, frame));
        line(image, "arms", 44, 24, 44, 31, colour(t, 5, frame));
        line(image, "arms", 51, 24, 51, 31, colour(t, 6, frame));

        switch (v) {
            case 0 -> { // Gilded filigree and broad trim.
                line(image, "body", 19, 25, 26, 30, colour(t, 5, frame));
                line(image, "body", 36, 25, 29, 30, colour(t, 5, frame));
            }
            case 1 -> rivets(image, "body", 19, 25, 4, 7, t, frame);
            case 2 -> { // Angular crystal insert.
                line(image, "body", 22, 25, 25, 28, colour(t, 6, frame));
                line(image, "body", 33, 25, 30, 28, colour(t, 6, frame));
            }
            case 3 -> { // Dense netherite bands.
                line(image, "body", 16, 25, 39, 25, colour(t, 6, frame));
                line(image, "body", 16, 29, 39, 29, colour(t, 6, frame));
            }
            case 4, 7 -> { // Sunburst plackart.
                line(image, "body", 20, 25, 27, 28, colour(t, 6, frame));
                line(image, "body", 35, 25, 28, 28, colour(t, 6, frame));
                rivets(image, "body", 18, 30, 5, 4, t, frame);
            }
            case 5, 8 -> { // Deliberate bilateral division.
                line(image, "body", 16, 25, 27, 25, colour(t, 6, frame));
                line(image, "body", 28, 29, 39, 29, colour(t, 7, frame));
            }
            case 6, 9 -> { // Corrupted hooks, still built as plate seams.
                line(image, "body", 18, 25, 23, 28, colour(t, 6, frame));
                line(image, "body", 37, 25, 32, 28, colour(t, 7, frame));
                line(image, "body", 20, 30, 24, 27, colour(t, 6, frame));
            }
            default -> { // Eclipse's interlocked Light/Dark ceremonial plates.
                line(image, "body", 18, 24, 27, 30, colour(t, 6, frame));
                line(image, "body", 37, 24, 28, 30, colour(t, 7, frame));
                line(image, "body", 20, 30, 35, 30, colour(t, 5, frame));
            }
        }
        rivets(image, "body", 18, 21, 6, 5, t, frame);
        rivets(image, "arms", 41, 27, 4, 5, t, frame);

        // Layered plate remains inside the sampled UV net, but each tier gets its own lower fauld and
        // sleeve edge. Removing a measured run is a construction seam, not a recolour of the same mask.
        for (int i = 0; i <= v; i++) {
            clear(image, "body", 16 + i, 31, 16 + i, 31);
            clear(image, "arms", 40 + i, 31, 40 + i, 31);
        }
    }

    private static void paintBoots(BufferedImage image, Theme t, int frame) {
        int v = t.variant();
        fill(image, "legs", 8, 16, 11, 19, colour(t, 1, frame)); // sole face
        fill(image, "legs", 0, 25, 15, 31, colour(t, 3, frame)); // cuff and foot sides
        fill(image, "legs", 0, 28, 15, 31, colour(t, 2, frame));
        int toe = Math.min(3, v / 3);
        fill(image, "legs", 0, 25, 4 + toe, 27, colour(t, 4, frame));
        fill(image, "legs", 11 - toe, 25, 15, 27, colour(t, 4, frame));
        line(image, "legs", 0, 28, 15, 28, colour(t, 5, frame));
        line(image, "legs", 7, 25, 7, 31, colour(t, 1, frame));
        line(image, "legs", 8, 25, 8, 31, colour(t, 6, frame));
        for (int i = 0; i < 1 + v / 3; i++) {
            put(image, "legs", 2 + i * 3, 30, colour(t, 6, frame));
            put(image, "legs", 13 - i * 3, 30, colour(t, 7, frame));
        }
        for (int i = 0; i <= v; i++) clear(image, "legs", i, 31, i, 31);
    }

    private static void paintLeggings(BufferedImage image, Theme t, int frame) {
        int v = t.variant();
        fill(image, "body", 20, 16, 27, 19, colour(t, 2, frame));
        fill(image, "body", 28, 16, 35, 19, colour(t, 3, frame));
        fill(image, "body", 16, 20, 39, 23, colour(t, 3, frame)); // belt
        fill(image, "body", 17, 24, 23 + v % 3, 29, colour(t, 2, frame));
        fill(image, "body", 32 - v % 3, 24, 38, 29, colour(t, 1, frame));
        line(image, "body", 16, 23, 39, 23, colour(t, 5, frame));
        line(image, "body", 27, 20, 27, 31, colour(t, 6, frame));
        line(image, "body", 28, 20, 28, 31, colour(t, 1, frame));

        fill(image, "legs", 4, 16, 7, 19, colour(t, 2, frame));
        fill(image, "legs", 8, 16, 11, 19, colour(t, 3, frame));
        fill(image, "legs", 0, 20, 7, 31, colour(t, 2, frame));
        fill(image, "legs", 8, 20, 15, 31, colour(t, 3, frame));
        int knee = 20 + Math.min(5, v / 2);
        fill(image, "legs", 0, knee, 7, knee + 2, colour(t, 4, frame));
        fill(image, "legs", 8, knee, 15, knee + 2, colour(t, 4, frame));
        line(image, "legs", 0, knee, 7, knee, colour(t, 5, frame));
        line(image, "legs", 8, knee, 15, knee, colour(t, 5, frame));
        line(image, "legs", 7, 20, 7, 31, colour(t, 1, frame));
        line(image, "legs", 8, 20, 8, 31, colour(t, 6, frame));

        switch (v) {
            case 0 -> rivets(image, "body", 18, 21, 6, 4, t, frame);
            case 1 -> rivets(image, "legs", 1, 25, 3, 5, t, frame);
            case 2 -> { line(image, "legs", 2, 22, 5, 25, colour(t, 6, frame)); line(image, "legs", 13, 22, 10, 25, colour(t, 6, frame)); }
            case 3 -> { line(image, "legs", 0, 29, 7, 29, colour(t, 6, frame)); line(image, "legs", 8, 29, 15, 29, colour(t, 6, frame)); }
            case 4, 7 -> { line(image, "body", 19, 21, 26, 21, colour(t, 6, frame)); line(image, "body", 29, 21, 36, 21, colour(t, 6, frame)); }
            case 5, 8 -> { line(image, "body", 16, 22, 27, 22, colour(t, 6, frame)); line(image, "body", 28, 22, 39, 22, colour(t, 7, frame)); }
            case 6, 9 -> { line(image, "legs", 1, 26, 5, 23, colour(t, 6, frame)); line(image, "legs", 14, 26, 10, 23, colour(t, 7, frame)); }
            default -> { line(image, "body", 18, 21, 26, 28, colour(t, 6, frame)); line(image, "body", 37, 21, 29, 28, colour(t, 7, frame)); }
        }
        rivets(image, "body", 18, 20, 6, 4, t, frame);
        rivets(image, "legs", 1, 30, 3, 4, t, frame);

        // Keep the inner torso as a belt and pair of articulated tassets. The authored cut line below
        // the belt prevents it from becoming a second full chestplate while separating every tier.
        int bodyCuts = 20 + v * 4;
        for (int i = 0; i < bodyCuts; i++) {
            // The tassets occupy the left plate at x18..23. Cut that actual painted plate, rather than
            // the transparent bottom of the UV net, so the belt budget and silhouette both change.
            int x = 18 + (i % 6);
            int y = 24 + (i / 6);
            clear(image, "body", x, y, x, y);
        }
        // Unholy and Heavy Unholy share the same base tasset width, but the heavier set has a different
        // central clasp construction. Keep that visible in the alpha mask after the heavier cut line.
        if (v == 6) put(image, "body", 30, 24, colour(t, 6, frame));
        if (v == 9) put(image, "body", 25, 25, colour(t, 7, frame));
        if (v == 5) put(image, "body", 30, 24, colour(t, 6, frame));
        if (v == 8) put(image, "body", 16, 24, colour(t, 7, frame));
        if (v == 7) put(image, "body", 16, 24, colour(t, 7, frame));
        for (int i = 0; i < 4 + v; i++) clear(image, "legs", i, 31, i, 31);
    }

    /* ---------------------------- inventory icons ---------------------------- */

    private static void drawIcon(BufferedImage image, String piece, Theme t, int yOffset, int frame) {
        int v = t.variant();
        switch (piece) {
            case "helmet" -> drawHelmetIcon(image, t, yOffset, frame, v);
            case "chestplate" -> drawChestIcon(image, t, yOffset, frame, v);
            case "leggings" -> drawLeggingsIcon(image, t, yOffset, frame, v);
            case "boots" -> drawBootsIcon(image, t, yOffset, frame, v);
            default -> throw new IllegalArgumentException(piece);
        }
        addIconSignature(image, piece, t, yOffset, frame, v);
    }

    private static void drawHelmetIcon(BufferedImage image, Theme t, int o, int frame, int v) {
        for (int y = 1; y <= 10; y++) {
            int inset = Math.max(0, 2 - v / 5) + (y == 1 ? 1 : 0);
            int left = 2 + inset - Math.min(1, v / 4);
            int right = 13 - inset + Math.min(1, v / 4);
            iconFill(image, left, o + y, right, o + y, colour(t, 3, frame));
            if (y == 1 || y == 2) iconFill(image, left + 1, o + y, right - 1, o + y, colour(t, 4, frame));
        }
        iconFill(image, 4, o + 4, 11, o + 5, colour(t, 2, frame));
        int slit = Math.max(1, 3 - v / 4);
        iconClear(image, 6, o + 6, 9 + slit, o + 6);
        iconLine(image, 3, o + 3, 12, o + 3, colour(t, 5, frame));
        iconLine(image, 3, o + 9, 12, o + 9, colour(t, 1, frame));
        iconLine(image, 4, o + 2, 4, o + 7, colour(t, 5, frame));
        iconLine(image, 11, o + 2, 11, o + 7, colour(t, 6, frame));
        if (v == 0) { iconPixel(image, 5, o + 1, colour(t, 6, frame)); iconPixel(image, 10, o + 1, colour(t, 6, frame)); }
        if (v == 2) { iconLine(image, 7, o + 1, 6, o + 3, colour(t, 6, frame)); iconLine(image, 8, o + 1, 9, o + 3, colour(t, 6, frame)); }
        if (v == 4 || v == 7 || v == 10) iconLine(image, 7, o + 0, 7, o + 2, colour(t, 6, frame));
        if (v == 6 || v == 9) { iconLine(image, 3, o + 2, 1, o + 0, colour(t, 6, frame)); iconLine(image, 12, o + 2, 14, o + 0, colour(t, 6, frame)); }
        rivetsIcon(image, 4, o + 8, 3, t, frame);
    }

    private static void drawChestIcon(BufferedImage image, Theme t, int o, int frame, int v) {
        for (int y = 1; y <= 10; y++) {
            int shoulder = y <= 3 ? 1 + (v >= 3 ? 1 : 0) : 0;
            int left = Math.max(1, 2 - shoulder + (y == 1 ? 1 : 0));
            int right = Math.min(14, 13 + shoulder - (y == 1 ? 1 : 0));
            iconFill(image, left, o + y, right, o + y, colour(t, y < 4 ? 4 : 3, frame));
        }
        iconFill(image, 3, o + 4, 12, o + 8, colour(t, 3, frame));
        iconLine(image, 7, o + 3, 7, o + 9, colour(t, 5, frame));
        iconLine(image, 8, o + 3, 8, o + 9, colour(t, 1, frame));
        iconLine(image, 3, o + 4, 5, o + 9, colour(t, 6, frame));
        iconLine(image, 12, o + 4, 10, o + 9, colour(t, 6, frame));
        iconLine(image, 2, o + 3, 13, o + 3, colour(t, 5, frame));
        iconLine(image, 2, o + 9, 13, o + 9, colour(t, 1, frame));
        if (v == 2 || v == 10) { iconPixel(image, 6, o + 6, colour(t, 6, frame)); iconPixel(image, 9, o + 6, colour(t, 7, frame)); }
        if (v == 5 || v == 8) { iconFill(image, 3, o + 5, 6, o + 5, colour(t, 6, frame)); iconFill(image, 9, o + 7, 12, o + 7, colour(t, 7, frame)); }
        rivetsIcon(image, 4, o + 5, 4, t, frame);
    }

    private static void drawLeggingsIcon(BufferedImage image, Theme t, int o, int frame, int v) {
        iconFill(image, 3, o + 3, 12, o + 6, colour(t, 3, frame));
        iconLine(image, 3, o + 4, 12, o + 4, colour(t, 5, frame));
        int spread = v % 3;
        iconFill(image, 3 - spread / 2, o + 7, 6 + spread, o + 14, colour(t, 3, frame));
        iconFill(image, 9 - spread, o + 7, 12 + spread / 2, o + 14, colour(t, 2, frame));
        iconLine(image, 7, o + 7, 7, o + 15, colour(t, 1, frame));
        iconLine(image, 8, o + 7, 8, o + 15, colour(t, 6, frame));
        int knee = 9 + v / 4;
        iconLine(image, 3, o + knee, 6, o + knee, colour(t, 4, frame));
        iconLine(image, 9, o + knee, 12, o + knee, colour(t, 4, frame));
        rivetsIcon(image, 4, o + 5, 3, t, frame);
    }

    private static void drawBootsIcon(BufferedImage image, Theme t, int o, int frame, int v) {
        int widen = v / 4;
        iconFill(image, 3 - widen / 2, o + 7, 6 + widen, o + 13, colour(t, 3, frame));
        iconFill(image, 9 - widen, o + 7, 12 + widen / 2, o + 13, colour(t, 2, frame));
        iconFill(image, 2 - widen / 2, o + 13, 6 + widen, o + 15, colour(t, 4, frame));
        iconFill(image, 9 - widen, o + 13, 13 + widen / 2, o + 15, colour(t, 3, frame));
        iconLine(image, 7, o + 8, 7, o + 15, colour(t, 1, frame));
        iconLine(image, 8, o + 8, 8, o + 15, colour(t, 6, frame));
        iconLine(image, 3, o + 12, 6, o + 12, colour(t, 5, frame));
        iconLine(image, 9, o + 12, 12, o + 12, colour(t, 5, frame));
        rivetsIcon(image, 3, o + 14, 2, t, frame);
    }

    private static void addIconSignature(BufferedImage image, String piece, Theme t, int o,
                                         int frame, int v) {
        int rgb = colour(t, 5, frame);
        switch (piece) {
            case "helmet" -> {
                // A crest/fin at the crown makes every helmet silhouette its own drawing.
                iconClear(image, 1, o, 14, o);
                iconPixel(image, 1 + v, o, rgb);
            }
            case "chestplate" -> {
                // Distinct lower fauld rivet placement, kept separate from the shoulder silhouette.
                iconClear(image, 1, o + 10, 14, o + 10);
                iconPixel(image, 1 + v, o + 10, rgb);
            }
            case "leggings", "boots" -> {
                // Preserve daylight between the paired pieces in the lower band. The row above is an
                // articulated strap/rivet row: its distinct mark separates tiers without closing the gap.
                iconClear(image, 1, o + 10, 14, o + 10);
                iconPixel(image, 3, o + 10, rgb);
                iconPixel(image, 12, o + 10, colour(t, 6, frame));
                int[] markColumns = {1, 2, 4, 5, 6, 9, 10, 11, 13, 14};
                int markX = v < markColumns.length ? markColumns[v] : 1;
                int markY = v < markColumns.length ? o + 10 : o + 9;
                iconPixel(image, markX, markY, colour(t, v % 2 == 0 ? 7 : 5, frame));
                iconClear(image, 7, o + 11, 8, o + 15);
                if (t.animated()) {
                    if (piece.equals("leggings")) {
                        iconPixel(image, 4, o + 10, colour(t, 8, frame));
                        iconPixel(image, 11, o + 10, colour(t, 9, frame));
                    } else {
                        // Layer 1's boot highlight is the fifth animated accent in the worn sheet.
                        iconPixel(image, 4, o + 10, colour(t, 12, frame));
                    }
                }
            }
            default -> throw new IllegalArgumentException(piece);
        }
    }

    /* ---------------------------- pixel primitives ---------------------------- */

    private static int colour(Theme t, int index, int frame) {
        if (!t.animated() || index < 8) return opaque(t.palette()[index]);
        int base = t.palette()[index - 8];
        return opaque(mix(base, 0xffffff, frame % 2 == 0 ? 2 : 1));
    }

    private static void addAnimatedHighlights(BufferedImage image, Theme t, int layer, int frame) {
        String[] regions = layer == 1
                ? new String[]{"head", "hat", "body", "arms", "legs", "body", "arms", "head"}
                : new String[]{"body", "legs", "body", "legs", "body", "legs", "body", "legs"};
        int[][] points = layer == 1
                ? new int[][]{{10, 1}, {45, 1}, {21, 18}, {45, 24}, {9, 18}, {31, 26}, {50, 28}, {19, 13}}
                : new int[][]{{21, 18}, {5, 18}, {18, 22}, {12, 25}, {34, 22}, {2, 27}, {24, 28}, {10, 30}};
        for (int i = 0; i < points.length; i++) {
            int[] p = points[i];
            put(image, regions[i], p[0], p[1], colour(t, 8 + i, frame));
        }
    }

    private static int opaque(int rgb) {
        return rgb | 0xff000000;
    }

    private static int mix(int a, int b, int weightA) {
        int weightB = 3 - weightA;
        int r = (((a >> 16) & 255) * weightA + ((b >> 16) & 255) * weightB) / 3;
        int g = (((a >> 8) & 255) * weightA + ((b >> 8) & 255) * weightB) / 3;
        int bl = ((a & 255) * weightA + (b & 255) * weightB) / 3;
        return (r << 16) | (g << 8) | bl;
    }

    private static boolean sampled(String region, int x, int y) {
        return switch (region) {
            case "head" -> (x >= 8 && x < 16 && y < 8) || (x >= 16 && x < 24 && y < 8)
                    || (x < 32 && y >= 8 && y < 16);
            case "hat" -> (x >= 40 && x < 48 && y < 8) || (x >= 48 && x < 56 && y < 8)
                    || (x >= 32 && y >= 8 && y < 16);
            case "body" -> (x >= 20 && x < 28 && y >= 16 && y < 20)
                    || (x >= 28 && x < 36 && y >= 16 && y < 20)
                    || (x >= 16 && x < 40 && y >= 20 && y < 32);
            case "arms" -> (x >= 44 && x < 48 && y >= 16 && y < 20)
                    || (x >= 48 && x < 52 && y >= 16 && y < 20)
                    || (x >= 40 && x < 56 && y >= 20 && y < 32);
            case "legs" -> (x >= 4 && x < 8 && y >= 16 && y < 20)
                    || (x >= 8 && x < 12 && y >= 16 && y < 20)
                    || (x < 16 && y >= 20 && y < 32);
            default -> false;
        };
    }

    private static void fillNet(BufferedImage image, String region, int rgb) {
        for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) {
            if (sampled(region, x, y)) image.setRGB(x, y, rgb);
        }
    }

    private static void fill(BufferedImage image, String region, int x0, int y0, int x1, int y1, int rgb) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) put(image, region, x, y, rgb);
    }

    private static void clear(BufferedImage image, String region, int x0, int y0, int x1, int y1) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            if (sampled(region, x, y)) image.setRGB(x, y, 0);
        }
    }

    private static void line(BufferedImage image, String region, int x0, int y0, int x1, int y1, int rgb) {
        int dx = Math.abs(x1 - x0), sx = x0 < x1 ? 1 : -1;
        int dy = -Math.abs(y1 - y0), sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            put(image, region, x0, y0, rgb);
            if (x0 == x1 && y0 == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += sx; }
            if (e2 <= dx) { err += dx; y0 += sy; }
        }
    }

    private static void put(BufferedImage image, String region, int x, int y, int rgb) {
        if (x >= 0 && x < 64 && y >= 0 && y < 32 && sampled(region, x, y)) image.setRGB(x, y, rgb);
    }

    private static void rivets(BufferedImage image, String region, int x, int y, int count, int stride,
                               Theme t, int frame) {
        for (int i = 0; i < count; i++) put(image, region, x + i * stride, y, colour(t, 7, frame));
    }

    private static void iconPixel(BufferedImage image, int x, int y, int rgb) {
        if (x >= 0 && x < 16 && y >= 0 && y < image.getHeight()) image.setRGB(x, y, rgb);
    }

    private static void iconFill(BufferedImage image, int x0, int y0, int x1, int y1, int rgb) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) iconPixel(image, x, y, rgb);
    }

    private static void iconClear(BufferedImage image, int x0, int y0, int x1, int y1) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            if (x >= 0 && x < 16 && y >= 0 && y < image.getHeight()) image.setRGB(x, y, 0);
        }
    }

    private static void iconLine(BufferedImage image, int x0, int y0, int x1, int y1, int rgb) {
        int dx = Math.abs(x1 - x0), sx = x0 < x1 ? 1 : -1;
        int dy = -Math.abs(y1 - y0), sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            iconPixel(image, x0, y0, rgb);
            if (x0 == x1 && y0 == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += sx; }
            if (e2 <= dx) { err += dx; y0 += sy; }
        }
    }

    private static void rivetsIcon(BufferedImage image, int x, int y, int count, Theme t, int frame) {
        for (int i = 0; i < count; i++) iconPixel(image, x + i * 3, y, colour(t, 7, frame));
    }

    private static void writeMeta(File file, int frametime) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        Files.writeString(file.toPath(), "{\n  \"animation\": {\n    \"frametime\": " + frametime
                + ",\n    \"interpolate\": true\n  }\n}\n", StandardCharsets.UTF_8);
    }

    private static void writePng(File file, BufferedImage image) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        ImageIO.write(image, "png", file);
        assertTrue(file.exists() && file.length() > 0, file + " was not written");
    }
}
