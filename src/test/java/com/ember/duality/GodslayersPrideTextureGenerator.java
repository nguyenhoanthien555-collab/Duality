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
 * The five sprites of Godslayer's Pride, one per trophy stage.
 *
 * <p>{@code GodslayersPrideItem.stage(int)} maps a trophy count onto 1..5 across the thresholds
 * {@code {0, 3, 7, 11, 15}}, and the item model swaps sprite on that value. So this is one weapon drawn five
 * times, and the whole point of authoring the five together in one file is that a stage has to be
 * <em>visible</em>: a player who has killed eleven distinct kinds of thing should be able to see that on the
 * blade in their hand without opening a tooltip.
 *
 * <p>Every stage therefore adds real geometry rather than a brighter colour ramp:
 * <ol>
 *   <li>the bare greatsword -- crossguard, dull gem, plain fuller;</li>
 *   <li>a pair of forward-swept trophy quillons off the guard ends, and the gem lights;</li>
 *   <li>a second, smaller trophy bar down the grip, and the fuller channel lights along the blade;</li>
 *   <li>a crown of three spikes down the blade's back edge, and a gem set into the pommel;</li>
 *   <li>two more crown spikes, wings off the guard, and the blade itself grown longer.</li>
 * </ol>
 * Stage five changes the outer silhouette, which is deliberate -- it is the one stage a player reaches by
 * finishing the set, and it should not be a stage you have to squint to identify. It also means five sprites
 * whose resting frames cannot collide in {@link ItemTextureIntegrityTest}: they differ in what is drawn, not
 * in how it is tinted.
 *
 * <p>The pulse grows with the stage as well. Stage one broods; stage five is nearly white at the top of its
 * cycle. That is a palette change, and it is the one thing here that <em>is</em> allowed to be one, because it
 * rides on top of five genuinely different drawings.
 */
class GodslayersPrideTextureGenerator {

    // ------------------------------------------------------------------
    // The mythic palette -- Darkness violet, but with gold fittings and paler steel than the
    // High-tier Darkness weapons, so the mythic does not read as a fourth Umbral Edge.
    // ------------------------------------------------------------------

    private static final Map<Character, Color> MYTH = palette(
            'K', rgb(0x070410),   // silhouette border
            'H', rgb(0x4a3559),   // grip binding
            'h', rgb(0x2d1f3c),   // grip binding, shaded
            'G', rgb(0xd9c98e),   // gold fitting -- the mythic marker
            'g', rgb(0x8e7a46),   // gold fitting, shaded
            'M', rgb(0xc9c4da),   // pale steel
            'm', rgb(0x6d6684),   // pale steel, shaded -- the unlit fuller
            'B', rgb(0x4a4066),   // blade face
            'b', rgb(0x2c2444),   // blade face, shaded
            'V', rgb(0xa06ad8),   // violet; replaced per frame
            'S', rgba(0xf1e2ff, 235));

    /** Blade axis normal, pointing down-right. The blade runs up-right at 45 degrees. */
    private static final double NX = 0.7071;
    private static final double NY = 0.7071;

    /**
     * Guard axis, which is the blade normal -- a crossguard is perpendicular to the blade by definition.
     *
     * <p>{@code GUARD_HALF} is 6.6 against a blade root half-width of 2.9, so the guard stands nearly four
     * pixels proud on each side. At 5.2 it stood barely one pixel proud, the blade root covered it, and all five
     * stages rendered as broad daggers with a couple of stray gold pixels near the hand. A greatsword is read
     * from its cross, so the cross has to clear the blade by more than the outline is thick.
     */
    private static final double GUARD_CX = 11.4;
    private static final double GUARD_CY = 22.0;
    private static final double GUARD_HALF = 6.6;

    // ------------------------------------------------------------------
    // The five stages
    // ------------------------------------------------------------------

    @Test
    @DisplayName("godslayers_pride.png -- stage 1, the bare greatsword")
    void stageOne() {
        write("godslayers_pride", 1, 5);
    }

    @Test
    @DisplayName("godslayers_pride_2.png -- stage 2, trophy quillons and a lit gem")
    void stageTwo() {
        write("godslayers_pride_2", 2, 5);
    }

    @Test
    @DisplayName("godslayers_pride_3.png -- stage 3, a trophy bar and a lit fuller")
    void stageThree() {
        write("godslayers_pride_3", 3, 4);
    }

    @Test
    @DisplayName("godslayers_pride_4.png -- stage 4, a crown down the back edge")
    void stageFour() {
        write("godslayers_pride_4", 4, 4);
    }

    @Test
    @DisplayName("godslayers_pride_5.png -- stage 5, winged, crowned, and grown longer")
    void stageFive() {
        write("godslayers_pride_5", 5, 3);
    }

    // ------------------------------------------------------------------
    // The drawing
    // ------------------------------------------------------------------

    /**
     * Build the greatsword at {@code stage}.
     *
     * <p>Order matters and is not arbitrary: grip, then guard, then blade over the guard, then the trophy
     * additions over the blade, then {@code outline()} once at the end. Drawing the blade after the guard is
     * what makes the guard look like it is behind the blade rather than glued to its side.
     */
    private static WeaponSpriteCanvas greatsword(int stage) {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        double[][] axis = axisFor(stage);
        double[] width = widthFor(stage);

        // --- grip and pommel ---
        c.bar(4.8, 28.8, 10.6, 23.0, 4.2, 'h');
        c.bar(5.0, 28.6, 10.4, 23.2, 2.2, 'H');
        c.disc(3.9, 29.8, 2.5, 'g');
        c.disc(3.9, 29.8, 1.5, 'G');
        if (stage >= 4) {
            // Stage 4 sets a stone in the pommel. Small, but it is on the part of the sprite a player's own
            // hand does not cover in third person, which is where a stage marker is actually seen.
            c.diamond(3.9, 29.8, 1.2, 'V');
        }

        // --- crossguard ---
        double[] endA = guardEnd(-1);   // toward the blade's back edge
        double[] endB = guardEnd(+1);   // toward the blade's front edge
        c.bar(endA[0], endA[1], endB[0], endB[1], 2.8, 'g');
        c.bar(endA[0], endA[1], endB[0], endB[1], 1.4, 'G');
        c.diamond(GUARD_CX, GUARD_CY, 1.9, stage >= 2 ? 'V' : 'g');
        if (stage >= 5) {
            c.ring(GUARD_CX, GUARD_CY, 2.6, 1.0, 'G');
        }

        // --- blade: shade, lit face, fuller, and an edge down each side ---
        c.spine(axis, width, 'b');
        c.spine(offset(axis, width, -0.30, 0.0), scaled(width, 0.55, 0.0), 'B');

        char fuller = stage >= 3 ? 'V' : 'm';
        c.spine(offset(axis, width, 0.0, 0.35), scaled(width, 0.16, 0.55), fuller);

        double edge = stage >= 5 ? 1.4 : 1.0;
        c.spine(offset(axis, width, -1.0, 0.6), constant(width.length, edge), 'V');
        c.spine(offset(axis, width, 1.0, -0.6), constant(width.length, edge), 'V');

        // --- stage 2: trophy quillons rising off the guard ends ---
        if (stage >= 2) {
            c.polygon(new double[][]{{5.0, 12.6}, {8.6, 17.0}, {5.4, 18.8}}, 'g');
            c.polygon(new double[][]{{5.6, 14.3}, {7.8, 17.1}, {5.9, 18.1}}, 'G');
            c.polygon(new double[][]{{21.2, 24.6}, {16.0, 24.4}, {17.6, 28.2}}, 'g');
            c.polygon(new double[][]{{19.4, 25.1}, {16.8, 25.0}, {17.7, 27.0}}, 'G');
        }

        // --- stage 3: a second, smaller bar down the grip ---
        if (stage >= 3) {
            c.bar(6.3, 22.9, 10.9, 27.5, 2.2, 'g');
            c.bar(6.6, 23.2, 10.6, 27.2, 1.0, 'G');
        }

        // --- stages 4 and 5: a crown of spikes down the blade's back edge ---
        if (stage >= 4) {
            crown(c, axis, width, stage >= 5 ? 5 : 3);
        }

        // --- stage 5: wings off the guard ---
        if (stage >= 5) {
            c.polygon(new double[][]{{6.6, 17.6}, {2.9, 9.8}, {7.8, 14.4}}, 'g');
            c.polygon(new double[][]{{6.7, 16.8}, {4.4, 12.2}, {7.5, 15.2}}, 'G');
            c.polygon(new double[][]{{16.3, 26.5}, {24.4, 23.2}, {18.8, 21.8}}, 'g');
            c.polygon(new double[][]{{17.0, 25.7}, {22.4, 23.6}, {18.8, 22.7}}, 'G');
        }

        c.outline();
        return c;
    }

    /**
     * Spikes standing off the blade's back edge, evenly spaced along it.
     *
     * <p>Each spike's base sits <em>on</em> the back edge -- computed from that segment's own half-width rather
     * than guessed -- for the same reason the Leviathan's Fang's serrations had to be: a trophy spike floating a
     * pixel and a half off the blade reads as a rendering fault, not as a trophy.
     */
    private static void crown(WeaponSpriteCanvas c, double[][] axis, double[] width, int spikes) {
        double ux = 0.667, uy = -0.745;   // along the blade, outward
        for (int i = 0; i < spikes && i < axis.length - 1; i++) {
            double mx = (axis[i][0] + axis[i + 1][0]) / 2;
            double my = (axis[i][1] + axis[i + 1][1]) / 2;
            double half = (width[i] + width[i + 1]) / 4;
            double bx = mx - NX * half, by = my - NY * half;
            double reach = Math.max(2.0, half * 0.9);
            c.polygon(new double[][]{
                    {bx - NX * reach, by - NY * reach},
                    {bx + ux * 1.5, by + uy * 1.5},
                    {bx - ux * 1.5, by - uy * 1.5}
            }, 'G');
        }
    }

    // ------------------------------------------------------------------
    // Blade geometry, which grows at stage 5
    // ------------------------------------------------------------------

    private static double[][] axisFor(int stage) {
        if (stage >= 5) {
            return new double[][]{
                    {12.2, 21.2}, {16.2, 17.2}, {20.2, 13.2}, {24.0, 9.4}, {27.0, 6.4}, {29.0, 3.9}};
        }
        return new double[][]{{12.2, 21.2}, {16.2, 17.2}, {20.2, 13.2}, {24.0, 9.4}, {27.4, 5.6}};
    }

    private static double[] widthFor(int stage) {
        if (stage >= 5) {
            return new double[]{5.8, 5.8, 5.4, 4.4, 2.4, 0.8};
        }
        return new double[]{5.8, 5.8, 5.4, 4.4, 1.0};
    }

    private static double[] guardEnd(int sign) {
        return new double[]{GUARD_CX + NX * GUARD_HALF * sign, GUARD_CY + NY * GUARD_HALF * sign};
    }

    /**
     * {@code axis} shifted along the blade normal by {@code halfWidthFactor} of each point's own half-width,
     * plus a flat {@code extra}.
     *
     * <p>A factor of {@code -1.0} lands exactly on the back edge and {@code +1.0} on the front edge, so the two
     * cutting edges and the fuller are all expressed as offsets of the one axis. Doing it any other way means
     * five hand-typed point lists that have to be kept in step, and stage 5 lengthens the blade, so they would
     * not have stayed in step.
     */
    private static double[][] offset(double[][] axis, double[] width, double halfWidthFactor, double extra) {
        double[][] out = new double[axis.length][2];
        for (int i = 0; i < axis.length; i++) {
            double d = width[i] / 2 * halfWidthFactor + extra;
            out[i][0] = axis[i][0] + NX * d;
            out[i][1] = axis[i][1] + NY * d;
        }
        return out;
    }

    private static double[] scaled(double[] width, double factor, double delta) {
        double[] out = new double[width.length];
        for (int i = 0; i < width.length; i++) {
            out[i] = Math.max(0.4, width[i] * factor + delta);
        }
        return out;
    }

    private static double[] constant(int n, double value) {
        double[] out = new double[n];
        Arrays.fill(out, value);
        return out;
    }

    // ------------------------------------------------------------------
    // Animation
    // ------------------------------------------------------------------

    /**
     * Four palettes cycling the violet, with an amplitude and a ceiling that both rise with the stage.
     *
     * <p>Stage 1 stays in the deep end of the ramp; stage 5 tops out nearly white. The four frames are not a
     * symmetric up-down, because a two-value flip reads as a fault light -- {@code 0, 1/3, 1, 2/3} of the ramp
     * gives a slow rise and a quicker fall, which is what a thing catching and losing light looks like.
     */
    private static List<Map<Character, Color>> pulse(int stage) {
        double lift = (stage - 1) / 4.0;
        Color low = mix(rgb(0x6f3fb0), rgb(0xa864f0), lift);
        Color high = mix(rgb(0xa06ad8), rgb(0xf3d8ff), lift);
        Color sparkLow = mix(rgb(0xbf9be8), rgb(0xe6c9ff), lift);
        Color sparkHigh = mix(rgb(0xe4ccff), rgb(0xffffff), lift);

        double[] ramp = {0.0, 1.0 / 3, 1.0, 2.0 / 3};
        List<Map<Character, Color>> frames = new ArrayList<>(ramp.length);
        for (double t : ramp) {
            Color v = mix(low, high, t);
            Color s = mix(sparkLow, sparkHigh, t);
            int alpha = 170 + (int) Math.round(85 * t);
            frames.add(shift(MYTH,
                    'V', v,
                    'S', new Color(s.getRed(), s.getGreen(), s.getBlue(), alpha)));
        }
        return frames;
    }

    private static Color mix(Color a, Color b, double t) {
        double k = Math.max(0.0, Math.min(1.0, t));
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * k),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * k),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * k));
    }

    /**
     * Motes along the blade, one bright and one trailing, spaced so a higher stage looks busier.
     *
     * <p>Stamped after {@code outline()} by construction -- {@link #greatsword(int)} has already outlined -- so
     * a mote stays a mote instead of picking up a dark border and becoming a bead.
     */
    private static List<WeaponSpriteCanvas> motes(WeaponSpriteCanvas base, int stage) {
        int[][] spots = {
                {25, 7, stage >= 4 ? 1 : 0},
                {21, 12, 0},
                {17, 16, stage >= 3 ? 1 : 0},
                {13, 20, 0}
        };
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

    // ------------------------------------------------------------------
    // Writing
    // ------------------------------------------------------------------

    private static void write(String name, int stage, int frametime) {
        WeaponSpriteCanvas base = greatsword(stage);
        // Trophy stages are a persistent stack state. Use the shared final artwork here so a resource-test
        // run cannot replace the visibly escalating mythic silhouette with an older draft.
        File out = FactionVisualAssetGenerator.writeGodslayer(name, stage);

        assertTrue(out.exists() && out.length() > 0, name + ".png was not written");
        assertTrue(new File(out.getParentFile(), name + ".png.mcmeta").exists(),
                name + ".png.mcmeta was not written");
        assertTrue(base.filled() > 150,
                name + " resting frame is too sparse for a greatsword: " + base.filled());
    }
}
