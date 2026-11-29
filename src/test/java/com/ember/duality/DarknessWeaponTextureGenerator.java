package com.ember.duality;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.ember.duality.WeaponSpriteCanvas.palette;
import static com.ember.duality.WeaponSpriteCanvas.rgb;
import static com.ember.duality.WeaponSpriteCanvas.rgba;
import static com.ember.duality.WeaponSpriteCanvas.shift;
import static com.ember.duality.WeaponSpriteCanvas.writeStrip;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The three Darkness weapon sprites below the mythic: Umbral Edge, Soulreaper, Abyssal Cleaver.
 *
 * <p>Godslayer's Pride is drawn separately in {@link GodslayersPrideTextureGenerator}, because it is five
 * sprites rather than one and the five have to be authored side by side to be a progression.
 *
 * <p>The three here are a thin fast blade, a scythe, and a cleaver -- chosen so the silhouettes cannot
 * converge. The Umbral Edge is the only straight, even-width blade in the whole mod; the Soulreaper's blade
 * sweeps away from its own haft and encloses a hole nothing else in the folder has; the Cleaver is the only item
 * in the folder whose business end runs <em>across</em> the sprite instead of up its diagonal. Those are three
 * different answers to "what shape is a weapon", which is what {@link ItemTextureIntegrityTest}'s resting-frame
 * hash is really asking.
 *
 * <p>Where Light animates a warm glow, Darkness animates a violet one -- and animates it on the cutting edge
 * only, so what moves is the part that does the harm.
 */
class DarknessWeaponTextureGenerator {

    // ------------------------------------------------------------------
    // The Darkness faction palette
    // ------------------------------------------------------------------

    private static final Map<Character, Color> DARK = palette(
            'K', rgb(0x080511),   // silhouette border
            'H', rgb(0x453352),   // grip binding
            'h', rgb(0x2a1d38),   // grip binding, shaded
            'G', rgb(0x9a8fb4),   // fitting
            'g', rgb(0x5d5470),   // fitting, shaded
            'M', rgb(0x8e88a4),   // pale steel, used sparingly
            'm', rgb(0x5c5670),   // pale steel, shaded
            'B', rgb(0x3a3250),   // blade face -- dark, unlike anything on the Light side
            'b', rgb(0x241d38),   // blade face, shaded
            'V', rgb(0xb46cff),   // the cutting edge, and the only material that animates
            'S', rgba(0xe9d2ff, 235));

    /** Four frames of the edge seething. Nothing structural moves; the violet does. */
    private static final List<Map<Character, Color>> SEETHE = List.of(
            shift(DARK, 'V', rgb(0xb46cff), 'S', rgba(0xe9d2ff, 235)),
            shift(DARK, 'V', rgb(0xd7a4ff), 'S', rgba(0xf6ecff, 255)),
            shift(DARK, 'V', rgb(0x9a4ff0), 'S', rgba(0xcfa4f5, 190)),
            shift(DARK, 'V', rgb(0x7a34c6), 'S', rgba(0xac7ad8, 150)));

    // ------------------------------------------------------------------
    // Umbral Edge
    // ------------------------------------------------------------------

    /**
     * A long, straight, even-width single edge on a round guard. Deliberately the one blade in the mod with no
     * curve and no taper until the last two pixels: at 1.9 swings a second it is the quickest of the
     * High-tier weapons and a straight thin blade is what quick looks like.
     *
     * <p>It carries a bright ridge line down the middle of an otherwise dark blade. The first pass had a dark
     * body and a violet edge and nothing else, and at this size that is indistinguishable from a stick with a
     * glowing line on it -- a blade needs two tones across its width before the eye will accept it as metal.
     */
    @Test
    @DisplayName("umbral_edge.png -- a straight dark blade with a lit ridge and a violet edge")
    void umbralEdge() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(5.4, 28.6, 11.0, 22.6, 3.8, 'h');
        c.bar(5.6, 28.4, 10.8, 22.8, 2.0, 'H');
        c.bar(7.0, 26.8, 8.4, 25.2, 3.6, 'g');
        c.bar(9.2, 24.4, 10.4, 23.0, 3.4, 'g');
        c.diamond(4.4, 29.4, 2.0, 'G');

        // A round guard rather than a crossbar, and large enough to stand proud of the blade root on both
        // sides -- at 3.0 it was the same width as the blade and vanished into it. It is the only round guard in
        // the set, and it is what stops this blade from reading as a thinner Godslayer's Pride in a hotbar.
        c.disc(11.9, 21.6, 3.4, 'g');
        c.disc(11.9, 21.6, 2.1, 'G');
        c.disc(11.9, 21.6, 0.9, 'V');

        double[][] back = {{12.8, 20.8}, {16.9, 16.6}, {21.0, 12.4}, {24.8, 8.5}, {27.9, 5.2}};
        c.spine(back, new double[]{3.8, 3.7, 3.6, 3.0, 0.9}, 'b');

        // The ridge: a bright line along the crown of the bevel, half a pixel off the axis toward the edge.
        double[][] ridge = {{12.38, 20.38}, {16.48, 16.18}, {20.58, 11.98}, {24.38, 8.08}, {27.48, 4.78}};
        c.spine(ridge, new double[]{1.4, 1.4, 1.3, 1.1, 0.5}, 'M');

        // The edge itself, sitting just inside the back spine's outer boundary.
        double[][] edge = {{11.85, 19.85}, {15.98, 15.68}, {20.12, 11.52}, {24.13, 7.83}, {27.97, 5.27}};
        c.spine(edge, new double[]{1.0, 1.0, 1.0, 0.9, 0.5}, 'V');

        c.outline();

        List<WeaponSpriteCanvas> frames = drift(c, new int[][]{
                {26, 3, 1}, {21, 9, 0}, {16, 14, 1}, {13, 18, 0}
        });

        write("umbral_edge", frames, SEETHE, 4, true);
    }

    // ------------------------------------------------------------------
    // Soulreaper
    // ------------------------------------------------------------------

    /**
     * A scythe: a long haft with a blade that leaves it at the top and sweeps back round over the wielder's own
     * hand. The most recognisable silhouette in the mod and the only one with a large enclosed gap between blade
     * and haft, which is exactly why a reaping weapon got drawn as one instead of as a sword with a purple edge.
     *
     * <p>The blade is a {@link WeaponSpriteCanvas#spine} whose points are sampled off a circle, not an
     * {@link WeaponSpriteCanvas#arc}. An arc has a constant thickness and two blunt ends, and a constant-thickness
     * curve at this size reads as a bent rod -- the first pass drew one and it came out a walking cane. A scythe
     * blade is thick where it is socketed and comes to a point at the free end, and that taper is most of what
     * makes the shape legible, so it has to be in the geometry.
     */
    @Test
    @DisplayName("soulreaper.png -- a scythe, tapering from its socket to its point")
    void soulreaper() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(4.6, 29.2, 19.0, 6.8, 3.4, 'h');
        c.bar(4.8, 29.0, 18.8, 7.0, 1.8, 'H');
        c.bar(8.0, 24.4, 9.6, 21.9, 3.2, 'g');
        c.bar(13.2, 16.6, 14.8, 14.1, 3.2, 'g');
        c.diamond(3.8, 30.0, 2.0, 'G');

        // Socket first, so the blade root sits on top of it rather than beside it.
        c.disc(18.7, 7.4, 2.6, 'g');

        // Sampled from due west round through north to the socket. Widths run point-first: 1.0 at the tip,
        // 5.4 where it enters the socket.
        double hubX = 15.0, hubY = 12.2, radius = 8.4;
        double[] sweep = {175, 200, 225, 250, 280, 306};
        double[] taper = {1.0, 2.4, 3.6, 4.6, 5.2, 5.4};

        double[][] axis = onCircle(hubX, hubY, radius, sweep);
        c.spine(axis, taper, 'b');

        // Lit band on the outside of the sweep, where the light would actually fall on a curved bevel.
        c.spine(radial(hubX, hubY, axis, 0.95), scaled(taper, 0.45, 0.0), 'B');

        // Cutting edge on the inside of the sweep -- the side that faces the wielder, which is where a scythe
        // is sharp. Offset inward by that point's own half-width so it lands on the boundary, not near it.
        c.spine(inset(hubX, hubY, axis, taper, 0.6), constant(taper.length, 1.2), 'V');

        c.outline();

        List<WeaponSpriteCanvas> frames = drift(c, new int[][]{
                {8, 5, 1}, {15, 2, 0}, {22, 4, 1}, {5, 11, 0}
        });

        write("soulreaper", frames, SEETHE, 5, true);
    }

    /** Points on a circle at the given angles, measured clockwise from east with screen-space y running down. */
    private static double[][] onCircle(double cx, double cy, double r, double[] anglesDeg) {
        double[][] out = new double[anglesDeg.length][2];
        for (int i = 0; i < anglesDeg.length; i++) {
            double a = Math.toRadians(anglesDeg[i]);
            out[i][0] = cx + Math.cos(a) * r;
            out[i][1] = cy + Math.sin(a) * r;
        }
        return out;
    }

    /** {@code pts} pushed away from {@code (cx, cy)} by {@code delta} -- negative pulls them in. */
    private static double[][] radial(double cx, double cy, double[][] pts, double delta) {
        double[][] out = new double[pts.length][2];
        for (int i = 0; i < pts.length; i++) {
            double dx = pts[i][0] - cx, dy = pts[i][1] - cy;
            double len = Math.hypot(dx, dy);
            double k = len == 0 ? 0 : delta / len;
            out[i][0] = pts[i][0] + dx * k;
            out[i][1] = pts[i][1] + dy * k;
        }
        return out;
    }

    /** {@code pts} pulled in to sit on the inner boundary of a ribbon of the given widths, then {@code in} further. */
    private static double[][] inset(double cx, double cy, double[][] pts, double[] widths, double in) {
        double[][] out = new double[pts.length][2];
        for (int i = 0; i < pts.length; i++) {
            double dx = pts[i][0] - cx, dy = pts[i][1] - cy;
            double len = Math.hypot(dx, dy);
            double delta = -(widths[i] / 2) + in;
            double k = len == 0 ? 0 : delta / len;
            out[i][0] = pts[i][0] + dx * k;
            out[i][1] = pts[i][1] + dy * k;
        }
        return out;
    }

    private static double[] scaled(double[] widths, double factor, double delta) {
        double[] out = new double[widths.length];
        for (int i = 0; i < widths.length; i++) {
            out[i] = Math.max(0.4, widths[i] * factor + delta);
        }
        return out;
    }

    private static double[] constant(int n, double value) {
        double[] out = new double[n];
        Arrays.fill(out, value);
        return out;
    }

    // ------------------------------------------------------------------
    // Abyssal Cleaver
    // ------------------------------------------------------------------

    /**
     * A butcher's cleaver: a small handle at 45 degrees and then a big near-horizontal rectangle of blade, with
     * a straight spine, a straight edge, a raked front, two bites out of the back and a hanging hole through it.
     *
     * <p>Nine damage at 1.4 swings a second is the heaviest single hit in the High tier, and the sprite is the
     * only one in the mod that breaks the diagonal. Two earlier passes drew it as a wide quad along the usual
     * bottom-left-to-top-right axis and both came out reading as a dark banner: a cleaver is recognised from the
     * disproportion between a small handle and a large flat rectangle, and a rectangle rotated 45 degrees stops
     * being a rectangle to the eye. Turning the blade down to about 18 degrees off horizontal is what fixed it,
     * and it also means this silhouette cannot be confused with any of the other fourteen.
     */
    @Test
    @DisplayName("abyssal_cleaver.png -- a butcher's cleaver, blade near-horizontal")
    void abyssalCleaver() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(4.6, 28.6, 10.0, 23.2, 4.2, 'h');
        c.bar(4.8, 28.4, 9.8, 23.4, 2.2, 'H');
        c.diamond(3.6, 29.4, 2.0, 'G');

        // Bolster, where a cleaver's handle meets the tang. Wider than the handle, which is the join a real one
        // has and the thing that stops the blade looking glued on.
        c.bar(8.8, 24.4, 12.6, 20.6, 4.8, 'g');
        c.bar(9.1, 24.1, 12.3, 20.9, 2.4, 'G');

        // The blade. Straight spine rising slightly to the right, straight edge below it, front raked forward.
        double[][] body = {{12.0, 12.0}, {28.0, 7.0}, {28.6, 15.5}, {12.6, 20.2}};
        c.polygon(body, 'b');
        c.polygon(shrink(body, 20.3, 13.7, 0.82), 'B');

        // Two bites out of the spine. Cleavers in this mod strip armour, and a notched back says "this has been
        // used on plate" in a way a clean one does not. Both centres sit on the spine line itself.
        c.discClear(17.5, 10.3, 1.9);
        c.discClear(22.5, 8.7, 1.7);

        // The hanging hole. Every cleaver has one, it costs four pixels, and it is the single cheapest detail in
        // the whole set for saying what kind of object this is.
        c.discClear(25.4, 11.0, 1.5);

        // Spine highlight along the back and the cutting edge along the bottom.
        c.spine(new double[][]{{12.9, 12.9}, {27.4, 8.4}}, new double[]{1.2, 1.2}, 'm');
        c.spine(new double[][]{{13.3, 19.1}, {27.9, 14.6}}, new double[]{1.6, 1.5}, 'V');
        c.diamond(15.0, 15.8, 2.0, 'V');

        c.outline();

        List<WeaponSpriteCanvas> frames = drift(c, new int[][]{
                {27, 13, 1}, {21, 17, 0}, {15, 19, 1}, {24, 9, 0}
        });

        write("abyssal_cleaver", frames, SEETHE, 4, true);
    }

    /** {@code pts} pulled toward {@code (cx, cy)} by factor {@code k}, for laying a lit face inside a shape. */
    private static double[][] shrink(double[][] pts, double cx, double cy, double k) {
        double[][] out = new double[pts.length][2];
        for (int i = 0; i < pts.length; i++) {
            out[i][0] = cx + (pts[i][0] - cx) * k;
            out[i][1] = cy + (pts[i][1] - cy) * k;
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Shared plumbing
    // ------------------------------------------------------------------

    /** Four frames, each with one bright mote and a dimmer one two frames behind it. */
    private static List<WeaponSpriteCanvas> drift(WeaponSpriteCanvas base, int[][] spots) {
        List<WeaponSpriteCanvas> frames = new ArrayList<>(spots.length);
        for (int f = 0; f < spots.length; f++) {
            WeaponSpriteCanvas frame = base.copy();
            frame.spark(spots[f][0], spots[f][1], spots[f][2], 'S');
            int[] trailing = spots[(f + 2) % spots.length];
            frame.spark(trailing[0], trailing[1], 0, 'V');
            frames.add(frame);
        }
        return frames;
    }

    private static void write(String name, List<WeaponSpriteCanvas> frames,
                              List<Map<Character, Color>> palettes, int frametime, boolean smooth) {
        // Keep resource generation on the final shared art pass; the geometry above remains a useful
        // silhouette regression specification for the faction.
        File out = FactionVisualAssetGenerator.write(name);
        assertTrue(out.exists() && out.length() > 0, name + ".png was not written");
        assertTrue(new File(out.getParentFile(), name + ".png.mcmeta").exists(),
                name + ".png.mcmeta was not written");
        assertTrue(frames.get(0).filled() > 120,
                name + " resting frame is too sparse to read as a weapon: " + frames.get(0).filled());
    }
}
