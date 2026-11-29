package com.ember.duality;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A 32x32 pixel-art surface, and the writer that turns a stack of them into a shipped animation strip.
 *
 * <p>This exists because eleven weapons had to be eleven <em>pictures</em>, not eleven recolours, and because
 * {@link ItemTextureIntegrityTest} enforces exactly that: it hashes the decoded resting frame of every sprite
 * in the item folder and fails if two match. The only honest way to pass that is for the silhouettes to
 * genuinely differ, so the drawing here is structural -- each weapon is built from polygons and discs that
 * describe its actual shape -- rather than a shared blade with a different colour ramp.
 *
 * <h2>Why a character grid and not a BufferedImage</h2>
 * {@link ColossusTextureGenerator} draws straight into pixels, which is fine for one 16px relic. Eleven
 * weapons that each animate over four frames need the shape and the colour separated, because most of the
 * animation is a palette shift on one material -- an ember reheating, a rune brightening -- while the steel
 * underneath must not move at all. So geometry is stamped as material characters into {@link #cell}, and a
 * per-frame {@code Map<Character, Color>} decides what each material looks like in that frame. A frame that
 * genuinely needs different geometry gets its own canvas instead; {@link #writeStrip} accepts a list of both.
 *
 * <h2>Why the outline pass is separate</h2>
 * {@link #outline()} runs after every stroke, and only where an opaque cell touches an empty one. Outlining as
 * each shape is drawn would have drawn borders along the seams <em>inside</em> a weapon -- between a blade and
 * its own fuller -- which is what makes hand-drawn sprites look assembled from parts. Doing it once at the end
 * means the dark border traces the silhouette and nothing else, which is also what makes each of these
 * readable at the 16-pixel size an inventory slot actually renders them at.
 */
final class WeaponSpriteCanvas {

    /** Frame edge, in pixels. Matches the shipped legendary weapons -- {@code eclipse_blade} is 32x128. */
    static final int SIZE = 32;

    /** Nothing drawn here; renders fully transparent. */
    static final char EMPTY = ' ';

    /** The silhouette border, laid down by {@link #outline()} rather than by hand. */
    static final char OUTLINE = 'K';

    /** Where the shipped item sprites live, relative to the project root Gradle runs tests from. */
    /** Tests may render previews, but must never mutate production resources. */
    private static final String TEXTURE_DIR = "build/visual-preview/assets/duality/textures/item";

    private final char[][] cell = new char[SIZE][SIZE];

    WeaponSpriteCanvas() {
        for (char[] row : cell) {
            Arrays.fill(row, EMPTY);
        }
    }

    /** A deep copy, so a frame can diverge from the one before it without redrawing the shared parts. */
    WeaponSpriteCanvas copy() {
        WeaponSpriteCanvas clone = new WeaponSpriteCanvas();
        for (int y = 0; y < SIZE; y++) {
            System.arraycopy(cell[y], 0, clone.cell[y], 0, SIZE);
        }
        return clone;
    }

    // ------------------------------------------------------------------
    // Cells
    // ------------------------------------------------------------------

    boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < SIZE && y < SIZE;
    }

    char at(int x, int y) {
        return inside(x, y) ? cell[y][x] : EMPTY;
    }

    /** Stamp {@code material}, overwriting whatever was there. */
    void put(int x, int y, char material) {
        if (inside(x, y)) cell[y][x] = material;
    }

    /** Stamp {@code material} only into empty space, so an earlier stroke stays in front of a later one. */
    void under(int x, int y, char material) {
        if (inside(x, y) && cell[y][x] == EMPTY) cell[y][x] = material;
    }

    /** Erase, used to cut a notch or a fuller out of a shape already drawn. */
    void clear(int x, int y) {
        if (inside(x, y)) cell[y][x] = EMPTY;
    }

    // ------------------------------------------------------------------
    // Shapes
    // ------------------------------------------------------------------

    /**
     * Fill a polygon given as {@code {x, y}} pairs in pixel space, by even-odd test on each pixel centre.
     *
     * <p>The workhorse. Every blade in this set is a polygon, because a polygon is how you say "this weapon is
     * a broad trapezoid and that one is a narrow taper" precisely enough that the two cannot come out looking
     * like each other.
     */
    void polygon(double[][] points, char material) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (containsPoint(points, x + 0.5, y + 0.5)) put(x, y, material);
            }
        }
    }

    /** As {@link #polygon} but carving a hole -- a fuller groove, a chain gap, a shield cut-out. */
    void polygonClear(double[][] points) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (containsPoint(points, x + 0.5, y + 0.5)) clear(x, y);
            }
        }
    }

    /** As {@link #polygon} but only into empty space. */
    void polygonUnder(double[][] points, char material) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (containsPoint(points, x + 0.5, y + 0.5)) under(x, y, material);
            }
        }
    }

    private static boolean containsPoint(double[][] pts, double px, double py) {
        boolean in = false;
        for (int i = 0, j = pts.length - 1; i < pts.length; j = i++) {
            double xi = pts[i][0], yi = pts[i][1];
            double xj = pts[j][0], yj = pts[j][1];
            boolean straddles = (yi > py) != (yj > py);
            if (straddles && px < (xj - xi) * (py - yi) / (yj - yi) + xi) in = !in;
        }
        return in;
    }

    void rect(int x, int y, int w, int h, char material) {
        for (int dy = 0; dy < h; dy++) {
            for (int dx = 0; dx < w; dx++) put(x + dx, y + dy, material);
        }
    }

    void rectClear(int x, int y, int w, int h) {
        for (int dy = 0; dy < h; dy++) {
            for (int dx = 0; dx < w; dx++) clear(x + dx, y + dy);
        }
    }

    void disc(double cx, double cy, double r, char material) {
        double rr = r * r;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
                if (dx * dx + dy * dy <= rr) put(x, y, material);
            }
        }
    }

    void discUnder(double cx, double cy, double r, char material) {
        double rr = r * r;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
                if (dx * dx + dy * dy <= rr) under(x, y, material);
            }
        }
    }

    void discClear(double cx, double cy, double r) {
        double rr = r * r;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
                if (dx * dx + dy * dy <= rr) clear(x, y);
            }
        }
    }

    /**
     * A tapering ribbon following {@code pts}, {@code widths[i]} wide at {@code pts[i]}.
     *
     * <p>This is what makes the blades in this set different objects rather than the same object at different
     * scales. A weapon's identity at 32 pixels is almost entirely its width profile and its curvature -- the
     * Astral Fang narrows from 3 pixels to a point over a short curve, the Leviathan's Fang stays 5 wide most
     * of its length, the Umbral Edge is straight and even -- and both of those are exactly what a spine plus a
     * width list says. Joints get a disc so a sharp bend cannot open a gap on the outside of the corner.
     */
    void spine(double[][] pts, double[] widths, char material) {
        if (pts.length != widths.length) {
            throw new IllegalArgumentException("spine needs one width per point");
        }
        for (int i = 0; i < pts.length - 1; i++) {
            double x0 = pts[i][0], y0 = pts[i][1], x1 = pts[i + 1][0], y1 = pts[i + 1][1];
            double dx = x1 - x0, dy = y1 - y0;
            double len = Math.hypot(dx, dy);
            if (len == 0) continue;
            double nx = -dy / len, ny = dx / len;
            double w0 = widths[i] / 2, w1 = widths[i + 1] / 2;
            polygon(new double[][]{
                    {x0 + nx * w0, y0 + ny * w0},
                    {x1 + nx * w1, y1 + ny * w1},
                    {x1 - nx * w1, y1 - ny * w1},
                    {x0 - nx * w0, y0 - ny * w0}
            }, material);
        }
        for (int i = 1; i < pts.length - 1; i++) {
            if (widths[i] > 1.6) disc(pts[i][0], pts[i][1], widths[i] / 2, material);
        }
    }

    /** An annulus of thickness {@code w} centred on radius {@code r}. */
    void ring(double cx, double cy, double r, double w, char material) {
        double outer = (r + w / 2) * (r + w / 2);
        double inner = (r - w / 2) * (r - w / 2);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
                double d = dx * dx + dy * dy;
                if (d <= outer && d >= inner) put(x, y, material);
            }
        }
    }

    /**
     * An arc of thickness {@code w} from {@code fromDeg} to {@code toDeg}, measured clockwise from east with
     * screen-space y running down. Used for the Soulreaper's sweep and the Leviathan's crescent.
     */
    void arc(double cx, double cy, double r, double w, double fromDeg, double toDeg, char material) {
        double outer = (r + w / 2) * (r + w / 2);
        double inner = (r - w / 2) * (r - w / 2);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
                double d = dx * dx + dy * dy;
                if (d > outer || d < inner) continue;
                double a = Math.toDegrees(Math.atan2(dy, dx));
                if (a < 0) a += 360;
                double lo = ((fromDeg % 360) + 360) % 360;
                double hi = ((toDeg % 360) + 360) % 360;
                boolean within = lo <= hi ? (a >= lo && a <= hi) : (a >= lo || a <= hi);
                if (within) put(x, y, material);
            }
        }
    }

    /** A straight run of thickness {@code w}, for hafts, shafts and grip wraps. */
    void bar(double x0, double y0, double x1, double y1, double w, char material) {
        double dx = x1 - x0, dy = y1 - y0;
        double len = Math.hypot(dx, dy);
        if (len == 0) return;
        double nx = -dy / len * (w / 2), ny = dx / len * (w / 2);
        polygon(new double[][]{
                {x0 + nx, y0 + ny}, {x1 + nx, y1 + ny}, {x1 - nx, y1 - ny}, {x0 - nx, y0 - ny}
        }, material);
    }

    /** A diamond, for pommels and set gems. */
    void diamond(double cx, double cy, double r, char material) {
        polygon(new double[][]{{cx, cy - r}, {cx + r, cy}, {cx, cy + r}, {cx - r, cy}}, material);
    }

    /**
     * A rectangle rotated to {@code angleDeg}, {@code halfLong} along that axis and {@code halfShort} across it.
     *
     * <p>Needed because a hammer head is not axis-aligned. The Thunderheart's first head was an upright block
     * on a diagonal haft, and the mismatch between the two made it read as a jug rather than as a maul -- a
     * forged head is squared to the shaft it is mounted on, and at this size the eye notices that immediately
     * even when it cannot say why.
     */
    void box(double cx, double cy, double angleDeg, double halfLong, double halfShort, char material) {
        double a = Math.toRadians(angleDeg);
        double ux = Math.cos(a), uy = Math.sin(a);
        double vx = -uy, vy = ux;
        polygon(new double[][]{
                {cx + ux * halfLong + vx * halfShort, cy + uy * halfLong + vy * halfShort},
                {cx + ux * halfLong - vx * halfShort, cy + uy * halfLong - vy * halfShort},
                {cx - ux * halfLong - vx * halfShort, cy - uy * halfLong - vy * halfShort},
                {cx - ux * halfLong + vx * halfShort, cy - uy * halfLong + vy * halfShort}
        }, material);
    }

    /** A four-armed spark, for the Light weapons' idle glints. */
    void spark(int cx, int cy, int arm, char material) {
        put(cx, cy, material);
        for (int i = 1; i <= arm; i++) {
            put(cx + i, cy, material);
            put(cx - i, cy, material);
            put(cx, cy + i, material);
            put(cx, cy - i, material);
        }
    }

    // ------------------------------------------------------------------
    // Finishing
    // ------------------------------------------------------------------

    /**
     * Trace {@link #OUTLINE} around the silhouette.
     *
     * <p>Reads from a snapshot so the border it is laying down cannot itself be outlined -- otherwise the
     * first pass would grow a second border on the next column and the sprite would bloat by a pixel in every
     * direction it was scanned in.
     */
    void outline() {
        char[][] before = new char[SIZE][SIZE];
        for (int y = 0; y < SIZE; y++) System.arraycopy(cell[y], 0, before[y], 0, SIZE);

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (before[y][x] != EMPTY) continue;
                boolean touches = neighbourFilled(before, x + 1, y) || neighbourFilled(before, x - 1, y)
                        || neighbourFilled(before, x, y + 1) || neighbourFilled(before, x, y - 1);
                if (touches) cell[y][x] = OUTLINE;
            }
        }
    }

    private static boolean neighbourFilled(char[][] grid, int x, int y) {
        return x >= 0 && y >= 0 && x < SIZE && y < SIZE && grid[y][x] != EMPTY;
    }

    /** How many cells are drawn. Used by the generators to assert they actually drew something. */
    int filled() {
        int n = 0;
        for (char[] row : cell) {
            for (char c : row) if (c != EMPTY) n++;
        }
        return n;
    }

    private BufferedImage renderInto(BufferedImage target, int yOffset, Map<Character, Color> palette) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                char c = cell[y][x];
                if (c == EMPTY) {
                    target.setRGB(x, yOffset + y, 0);
                    continue;
                }
                Color colour = palette.get(c);
                if (colour == null) {
                    throw new IllegalStateException(
                            "sprite uses material '" + c + "' with no colour in the frame palette");
                }
                target.setRGB(x, yOffset + y, colour.getRGB());
            }
        }
        return target;
    }

    // ------------------------------------------------------------------
    // Writing
    // ------------------------------------------------------------------

    /** The same canvas repeated {@code n} times, for sprites whose animation is purely a palette shift. */
    static List<WeaponSpriteCanvas> still(WeaponSpriteCanvas canvas, int n) {
        List<WeaponSpriteCanvas> frames = new ArrayList<>(n);
        for (int i = 0; i < n; i++) frames.add(canvas);
        return frames;
    }

    /**
     * Write {@code name}.png as a vertical strip and {@code name}.png.mcmeta beside it.
     *
     * <p>Both files, always, and in one call -- {@link ItemTextureIntegrityTest} asserts a strip without a
     * sidecar is a failure and so is a sidecar without a strip, and the cheapest way to keep that true is to
     * make it impossible to produce one without the other.
     *
     * @param frames    one canvas per frame; may be the same instance repeated
     * @param palettes  one palette per frame, same length as {@code frames}
     * @param frametime ticks per frame; must be positive, which the integrity test also checks
     * @param smooth    whether the sidecar asks Minecraft to interpolate between frames. True for a palette
     *                  pulse, where interpolation is the point; false where the geometry moves, because
     *                  interpolating between two positions of a chain link reads as a double exposure.
     */
    static File writeStrip(String name, List<WeaponSpriteCanvas> frames,
                           List<Map<Character, Color>> palettes, int frametime, boolean smooth) {
        if (frames.size() != palettes.size()) {
            throw new IllegalArgumentException(name + ": " + frames.size() + " frames but "
                    + palettes.size() + " palettes");
        }
        if (frames.size() < 2) {
            throw new IllegalArgumentException(name + ": an item sprite must animate, so it needs 2+ frames");
        }
        if (frametime <= 0) {
            throw new IllegalArgumentException(name + ": frametime must be positive");
        }

        BufferedImage strip = new BufferedImage(SIZE, SIZE * frames.size(), BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < frames.size(); i++) {
            frames.get(i).renderInto(strip, i * SIZE, palettes.get(i));
        }

        File png = new File(TEXTURE_DIR, name + ".png");
        File mcmeta = new File(TEXTURE_DIR, name + ".png.mcmeta");
        try {
            File parent = png.getParentFile();
            if (parent != null) parent.mkdirs();
            ImageIO.write(strip, "png", png);
            Files.writeString(mcmeta.toPath(), sidecar(frametime, smooth), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("could not write sprite " + name, e);
        }
        return png;
    }

    private static String sidecar(int frametime, boolean smooth) {
        return "{\n"
                + "  \"animation\": {\n"
                + "    \"frametime\": " + frametime + ",\n"
                + "    \"interpolate\": " + smooth + "\n"
                + "  }\n"
                + "}\n";
    }

    /** A palette builder, so a frame reads as a list of material-to-colour pairs at the call site. */
    static Map<Character, Color> palette(Object... pairs) {
        if (pairs.length % 2 != 0) throw new IllegalArgumentException("palette takes char, Color pairs");
        Map<Character, Color> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Character) pairs[i], (Color) pairs[i + 1]);
        }
        return map;
    }

    /** {@code base} with {@code overrides} applied on top -- how a frame says "only the ember changed". */
    static Map<Character, Color> shift(Map<Character, Color> base, Object... overrides) {
        Map<Character, Color> map = new LinkedHashMap<>(base);
        map.putAll(palette(overrides));
        return map;
    }

    static Color rgb(int hex) {
        return new Color(hex, false);
    }

    static Color rgba(int hex, int alpha) {
        Color c = new Color(hex, false);
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }
}
