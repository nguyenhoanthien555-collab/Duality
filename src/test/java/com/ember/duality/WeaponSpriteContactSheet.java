package com.ember.duality;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Magnified previews of the weapon sprites, written to {@code build/} for a human to look at.
 *
 * <p>Pixel art that nobody looks at is not art, and a 32-pixel sprite is unreadable at 1:1 on a modern
 * display. Two views get written, because the two questions worth asking are different questions:
 *
 * <ul>
 *   <li>{@code silhouettes.png} -- every weapon's resting frame in one grid. This answers "do these read as
 *       fifteen different objects", which is the question {@link ItemTextureIntegrityTest}'s resting-frame hash
 *       asks numerically and cannot answer visually.</li>
 *   <li>{@code weapons-1.png} / {@code weapons-2.png} -- every frame of every strip, paginated. This answers
 *       "does the animation read as one thing moving", which needs the frames side by side.</li>
 * </ul>
 *
 * <p>Pagination exists because fifteen rows of four frames at six times magnification is three thousand pixels
 * tall, and anything that then downscales it to fit a screen has thrown away exactly the detail it was made to
 * show.
 *
 * <p>Everything lands in {@code build/sprite-preview} and never in {@code src/main/resources}: this is tooling
 * output, not a shipped asset, and putting it in the resource tree would have handed the integrity test a
 * thousand-pixel image to fail on.
 */
class WeaponSpriteContactSheet {

    private static final String TEXTURE_DIR = "src/main/resources/assets/duality/textures/item";
    private static final String OUT_DIR = "build/sprite-preview";

    private static final int GAP = 6;

    /** Rows per animation page. Eight keeps a page inside a screen at six times magnification. */
    private static final int ROWS_PER_PAGE = 8;

    /** Every weapon in the ladder, in the order {@code ModItems} registers them. */
    private static final List<String> LADDER = List.of(
            "astral_fang", "stormchain", "leviathan_fang", "thunderheart",
            "umbral_edge", "soulreaper", "abyssal_cleaver",
            "godslayers_pride", "godslayers_pride_2", "godslayers_pride_3",
            "godslayers_pride_4", "godslayers_pride_5",
            "everguard", "bloodfire_reaver", "voidforged_aegis");

    @Test
    @DisplayName("build/sprite-preview/silhouettes.png -- every resting frame in one grid, for shape")
    void silhouetteGrid() throws IOException {
        List<BufferedImage> strips = new ArrayList<>();
        List<String> present = new ArrayList<>();
        collect(strips, present);

        int zoom = 8;
        int columns = 5;
        int cell = 32 * zoom;
        int rows = (present.size() + columns - 1) / columns;
        int width = columns * cell + (columns + 1) * GAP;
        int height = rows * cell + (rows + 1) * GAP;

        BufferedImage sheet = checkerboard(width, height);
        for (int i = 0; i < strips.size(); i++) {
            BufferedImage strip = strips.get(i);
            int size = strip.getWidth();
            int ox = GAP + (i % columns) * (cell + GAP);
            int oy = GAP + (i / columns) * (cell + GAP);
            blit(sheet, strip, 0, size, ox, oy, zoom);
        }

        File out = write(sheet, "silhouettes.png");
        System.out.println("silhouettes: " + out.getAbsolutePath() + " " + present);
    }

    @Test
    @DisplayName("build/sprite-preview/weapons-N.png -- every frame of every strip, paginated")
    void animationPages() throws IOException {
        List<BufferedImage> strips = new ArrayList<>();
        List<String> present = new ArrayList<>();
        collect(strips, present);

        int zoom = 6;
        int cell = 32 * zoom;
        int maxFrames = 0;
        for (BufferedImage strip : strips) {
            maxFrames = Math.max(maxFrames, strip.getHeight() / strip.getWidth());
        }

        int pages = (strips.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE;
        for (int page = 0; page < pages; page++) {
            int first = page * ROWS_PER_PAGE;
            int last = Math.min(strips.size(), first + ROWS_PER_PAGE);
            int rows = last - first;

            int width = maxFrames * cell + (maxFrames + 1) * GAP;
            int height = rows * cell + (rows + 1) * GAP;
            BufferedImage sheet = checkerboard(width, height);

            for (int r = first; r < last; r++) {
                BufferedImage strip = strips.get(r);
                int size = strip.getWidth();
                int frames = strip.getHeight() / size;
                for (int f = 0; f < frames; f++) {
                    int ox = GAP + f * (cell + GAP);
                    int oy = GAP + (r - first) * (cell + GAP);
                    blit(sheet, strip, f * size, size, ox, oy, zoom);
                }
            }

            File out = write(sheet, "weapons-" + (page + 1) + ".png");
            System.out.println("page " + (page + 1) + ": " + out.getAbsolutePath()
                    + " " + present.subList(first, last));
        }
    }

    // ------------------------------------------------------------------
    // Plumbing
    // ------------------------------------------------------------------

    /** Load every ladder sprite that exists yet, so the preview works while the set is incomplete. */
    private static void collect(List<BufferedImage> strips, List<String> present) throws IOException {
        for (String name : LADDER) {
            File png = new File(TEXTURE_DIR, name + ".png");
            if (!png.isFile()) continue;
            strips.add(ImageIO.read(png));
            present.add(name);
        }
        assertTrue(!strips.isEmpty(), "no weapon sprites found to preview");
    }

    /**
     * Two greys rather than the conventional grey-and-white, because several of these sprites are nearly white
     * and a white check would have hidden their edges.
     */
    private static BufferedImage checkerboard(int width, int height) {
        BufferedImage sheet = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean dark = ((x / 8) + (y / 8)) % 2 == 0;
                sheet.setRGB(x, y, dark ? 0x3a3a44 : 0x52525e);
            }
        }
        return sheet;
    }

    /** Copy one {@code size}-square frame out of {@code strip} at {@code srcY}, magnified, alpha-composited. */
    private static void blit(BufferedImage sheet, BufferedImage strip,
                             int srcY, int size, int ox, int oy, int zoom) {
        int width = sheet.getWidth(), height = sheet.getHeight();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int argb = strip.getRGB(x, srcY + y);
                int a = (argb >>> 24) & 0xff;
                if (a == 0) continue;
                for (int dy = 0; dy < zoom; dy++) {
                    for (int dx = 0; dx < zoom; dx++) {
                        int px = ox + x * zoom + dx, py = oy + y * zoom + dy;
                        if (px >= width || py >= height) continue;
                        sheet.setRGB(px, py, blendOver(sheet.getRGB(px, py), argb, a));
                    }
                }
            }
        }
    }

    private static File write(BufferedImage sheet, String name) throws IOException {
        File out = new File(OUT_DIR, name);
        File parent = out.getParentFile();
        if (parent != null) parent.mkdirs();
        ImageIO.write(sheet, "png", out);
        assertTrue(out.exists() && out.length() > 0, name + " was not written");
        return out;
    }

    private static int blendOver(int under, int over, int alpha) {
        int ur = (under >> 16) & 0xff, ug = (under >> 8) & 0xff, ub = under & 0xff;
        int or = (over >> 16) & 0xff, og = (over >> 8) & 0xff, ob = over & 0xff;
        int r = (or * alpha + ur * (255 - alpha)) / 255;
        int g = (og * alpha + ug * (255 - alpha)) / 255;
        int b = (ob * alpha + ub * (255 - alpha)) / 255;
        return (r << 16) | (g << 8) | b;
    }
}
