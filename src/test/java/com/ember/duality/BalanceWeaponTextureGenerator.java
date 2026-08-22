package com.ember.duality;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.ember.duality.WeaponSpriteCanvas.palette;
import static com.ember.duality.WeaponSpriteCanvas.rgb;
import static com.ember.duality.WeaponSpriteCanvas.rgba;
import static com.ember.duality.WeaponSpriteCanvas.shift;
import static com.ember.duality.WeaponSpriteCanvas.writeStrip;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The three Balance weapon sprites: Everguard, Bloodfire Reaver, Voidforged Aegis.
 *
 * <p>Balance is not "halfway between Light and Darkness" in this mod, it is <em>both at once</em>, so these
 * three are the only sprites that carry two accent colours: a warm {@code E} and a cool {@code V}. And rather
 * than pulsing together the way the single accent does on the Light and Darkness weapons, the two trade -- the
 * warm brightens as the cool dims and back again. The animation is the mechanic.
 *
 * <p>The three shapes are a broad blunt guardian sword, a saw-edged burning reaver, and a plate. The Aegis in
 * particular is the only sprite in the mod that is not a haft-plus-business-end at all: it is a shield with an
 * edge on it, because thirty percent off both physical and magic is a shield's job and drawing it as a third
 * sword would have been a lie the tooltip then had to correct.
 */
class BalanceWeaponTextureGenerator {

    // ------------------------------------------------------------------
    // The Balance faction palette
    // ------------------------------------------------------------------

    private static final Map<Character, Color> BALANCE = palette(
            'K', rgb(0x10121f),   // silhouette border
            'H', rgb(0x5c4a3a),   // grip binding
            'h', rgb(0x38291d),   // grip binding, shaded
            'G', rgb(0xe0d6b8),   // pale fitting
            'g', rgb(0x93876a),   // pale fitting, shaded
            'M', rgb(0xd6dae4),   // steel
            'm', rgb(0x878fa3),   // steel, shaded
            'B', rgb(0xeef1f7),   // blade face
            'b', rgb(0xb2bccd),   // blade face, shaded
            'E', rgb(0xffd28a),   // the warm half
            'V', rgb(0x7fd8ff),   // the cool half
            'S', rgba(0xffffff, 235));

    /**
     * Four frames in which the warm and cool accents swap which one is brighter.
     *
     * <p>Deliberately anti-phase. Both rising together would have read as one glow in two colours; one rising
     * as the other falls reads as two things held against each other, which is the whole idea of the alignment.
     */
    private static final List<Map<Character, Color>> TRADE = List.of(
            shift(BALANCE, 'E', rgb(0xffd28a), 'V', rgb(0x5fa8cc), 'S', rgba(0xffffff, 235)),
            shift(BALANCE, 'E', rgb(0xffeac4), 'V', rgb(0x4a8fb4), 'S', rgba(0xfff6e2, 255)),
            shift(BALANCE, 'E', rgb(0xd8a86a), 'V', rgb(0x8fe4ff), 'S', rgba(0xe6f7ff, 235)),
            shift(BALANCE, 'E', rgb(0xbf8f56), 'V', rgb(0xc2f0ff), 'S', rgba(0xffffff, 255)));

    // ------------------------------------------------------------------
    // Everguard
    // ------------------------------------------------------------------

    /**
     * A broad, blunt-tipped guardian sword: constant width the whole way out, a shield-plate guard, parrying
     * hooks, and a boss set into the flat.
     *
     * <p>It braces rather than cuts -- the on-hit effect is armour, toughness and knockback resistance -- and
     * the sprite argues that before the tooltip does. It is the only blade in the set that never narrows and
     * never comes to a point, which is also what stops it colliding with the Abyssal Cleaver: that one is a slab
     * lying nearly across the sprite off a stub of handle, this one runs the full diagonal at one width and is
     * capped flat.
     */
    @Test
    @DisplayName("everguard.png -- a broad blunt guardian sword with a boss in the flat")
    void everguard() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(5.6, 28.4, 11.0, 23.0, 4.2, 'h');
        c.bar(5.8, 28.2, 10.8, 23.2, 2.2, 'H');
        c.disc(4.7, 29.3, 2.4, 'g');
        c.diamond(4.7, 29.3, 1.3, 'G');

        // Guard as a plate laid across the blade, not a bar: 45 degrees is the blade's own perpendicular.
        c.box(11.7, 21.9, 45, 5.6, 2.1, 'g');
        c.box(11.7, 21.9, 45, 4.6, 1.1, 'G');

        // Parrying hooks off both guard ends, curling forward along the blade. Two of them, symmetric, because
        // a defensive weapon that is asymmetric reads as a weapon built to attack from one side.
        c.polygon(new double[][]{{8.2, 18.4}, {5.9, 14.6}, {5.4, 18.9}}, 'g');
        c.polygon(new double[][]{{15.2, 25.4}, {19.0, 23.1}, {18.5, 27.4}}, 'g');

        // Constant width, flat cap. The spine's last segment ends square by construction, which is the tip.
        double[][] axis = {{12.5, 21.1}, {16.5, 17.1}, {20.5, 13.1}, {24.5, 9.1}, {26.1, 7.5}};
        double[] width = {5.8, 5.8, 5.7, 5.6, 5.4};
        c.spine(axis, width, 'b');
        c.spine(new double[][]{{11.8, 20.4}, {15.8, 16.4}, {19.8, 12.4}, {23.8, 8.4}, {25.4, 6.8}},
                new double[]{2.8, 2.8, 2.8, 2.7, 2.6}, 'B');

        // Both edges lit, one warm and one cool -- the two halves of the alignment on the two halves of the
        // blade. This is the sprite that made the anti-phase palette worth building.
        c.spine(new double[][]{{10.6, 19.2}, {14.6, 15.2}, {18.6, 11.2}, {22.6, 7.2}, {24.2, 5.6}},
                new double[]{1.2, 1.2, 1.2, 1.1, 1.0}, 'V');
        c.spine(new double[][]{{14.4, 23.0}, {18.4, 19.0}, {22.4, 15.0}, {26.4, 11.0}, {28.0, 9.4}},
                new double[]{1.2, 1.2, 1.2, 1.1, 1.0}, 'E');

        // The boss, and two rivets flanking it down the flat.
        c.disc(17.4, 15.9, 2.9, 'g');
        c.disc(17.4, 15.9, 1.8, 'E');
        c.disc(17.4, 15.9, 0.9, 'V');
        c.disc(13.4, 19.9, 1.0, 'g');
        c.disc(21.4, 11.9, 1.0, 'g');

        c.outline();

        write("everguard", trade(c, new int[][]{{25, 6, 0}, {19, 12, 1}, {14, 18, 0}, {23, 9, 1}}), 4, true);
    }

    // ------------------------------------------------------------------
    // Bloodfire Reaver
    // ------------------------------------------------------------------

    /**
     * A saw-edged blade with fire coming off its back.
     *
     * <p>Four notches bitten out of the back edge and three tongues of flame standing off it. The notches are
     * cut after the blade is solid, so each one is guaranteed to open onto empty space; the tongues are stamped
     * as the warm accent rather than as steel, so they animate with the pulse and read as fire rather than as
     * more spikes.
     *
     * <p>It is the only asymmetric guard in the mod -- one long quillon swept down and nothing opposite it --
     * which is the cheapest possible way to say "this thing was made to be swung hard in one direction".
     */
    @Test
    @DisplayName("bloodfire_reaver.png -- a saw-edged reaver with flame off the back")
    void bloodfireReaver() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(5.2, 28.6, 10.4, 23.2, 4.0, 'h');
        c.bar(5.4, 28.4, 10.2, 23.4, 2.0, 'H');
        c.diamond(4.2, 29.4, 2.2, 'G');

        // One quillon, swept down and forward. No counterpart on the other side.
        c.polygon(new double[][]{{11.2, 22.4}, {17.8, 26.2}, {12.6, 26.6}, {9.8, 24.0}}, 'g');
        c.polygon(new double[][]{{11.6, 23.2}, {15.8, 25.6}, {12.6, 25.6}}, 'G');

        double[][] axis = {{11.6, 21.8}, {15.4, 17.6}, {19.4, 13.4}, {23.4, 9.6}, {27.0, 6.0}};
        double[] width = {5.0, 4.8, 4.4, 3.6, 0.9};
        c.spine(axis, width, 'b');
        c.spine(new double[][]{{11.0, 21.1}, {14.8, 16.9}, {18.8, 12.7}, {22.9, 9.0}, {26.6, 5.6}},
                new double[]{2.4, 2.3, 2.1, 1.6, 0.6}, 'B');

        // Cutting edge, warm. The Reaver's on-hit pair is a strike plus a burn, so the edge is the warm accent
        // and the cool one only appears as a rune in the guard -- the alignment is present, but the weapon is
        // clearly on one side of it.
        c.spine(new double[][]{{10.3, 20.4}, {14.1, 16.2}, {18.1, 12.0}, {22.3, 8.4}, {26.2, 5.1}},
                new double[]{1.2, 1.2, 1.1, 1.0, 0.5}, 'E');
        c.diamond(11.9, 24.4, 1.5, 'V');

        // Saw teeth, bitten out of the back edge. Centres sit on that edge -- axis pushed out along the blade
        // normal by half the local width -- so a notch cannot end up cutting air.
        notch(c, axis, width, 0, 0.30, 1.7);
        notch(c, axis, width, 1, 0.35, 1.6);
        notch(c, axis, width, 2, 0.40, 1.5);
        notch(c, axis, width, 2, 0.85, 1.3);

        // Flame off the back, standing in the gaps between the notches.
        c.polygon(new double[][]{{12.9, 18.0}, {10.2, 12.6}, {14.6, 15.6}}, 'E');
        c.polygon(new double[][]{{17.1, 13.6}, {14.8, 8.0}, {18.9, 11.2}}, 'E');
        c.polygon(new double[][]{{21.4, 9.4}, {19.8, 4.2}, {23.1, 7.4}}, 'E');

        c.outline();

        write("bloodfire_reaver", trade(c, new int[][]{{11, 11, 0}, {16, 6, 1}, {21, 3, 0}, {13, 15, 1}}),
                3, true);
    }

    /**
     * Bite a round notch out of the blade's back edge, {@code t} of the way along segment {@code segment}.
     *
     * <p>The centre is the interpolated axis point pushed out along that segment's own normal by half the
     * interpolated width, which puts it exactly on the edge: half the disc lands in steel and half in air, and
     * what is left is a tooth.
     */
    private static void notch(WeaponSpriteCanvas c, double[][] axis, double[] width,
                              int segment, double t, double radius) {
        double x = axis[segment][0] + (axis[segment + 1][0] - axis[segment][0]) * t;
        double y = axis[segment][1] + (axis[segment + 1][1] - axis[segment][1]) * t;
        double w = width[segment] + (width[segment + 1] - width[segment]) * t;

        double dx = axis[segment + 1][0] - axis[segment][0];
        double dy = axis[segment + 1][1] - axis[segment][1];
        double len = Math.hypot(dx, dy);
        double nx = -dy / len, ny = dx / len;

        c.discClear(x + nx * w / 2, y + ny * w / 2, radius);
    }

    // ------------------------------------------------------------------
    // Voidforged Aegis
    // ------------------------------------------------------------------

    /**
     * A plate with an edge: an eight-sided shield face, a rim, a boss, straps, and one spike off the top corner.
     *
     * <p>The only sprite in the mod that is not built as haft-plus-business-end. Thirty percent off physical and
     * thirty percent off magic is what a shield does, and a third sword with a blue tooltip would have been the
     * placeholder-art failure this whole set exists to avoid. Its silhouette shares nothing with any other item
     * in the folder, so its resting-frame hash is unique by construction rather than by adjustment.
     */
    @Test
    @DisplayName("voidforged_aegis.png -- a shield plate with a cutting rim")
    void voidforgedAegis() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        // The face, drawn rim-first: the outer polygon is the rim, and the shrunk copy inside it is the plate.
        double cx = 17.4, cy = 15.6;
        double[][] face = {
                {17.4, 3.2}, {24.6, 6.2}, {27.0, 13.4}, {24.2, 21.8},
                {17.4, 28.0}, {10.6, 21.8}, {7.8, 13.4}, {10.2, 6.2}};
        c.polygon(face, 'g');
        c.polygon(shrink(face, cx, cy, 0.80), 'm');
        c.polygon(shrink(face, cx, cy, 0.66), 'M');

        // The cutting rim, on the upper-left half only -- an aegis is swung edge-on with one side leading.
        c.spine(new double[][]{{17.4, 4.0}, {11.0, 7.0}, {8.9, 13.4}, {11.4, 20.8}},
                new double[]{1.4, 1.4, 1.4, 1.3}, 'V');

        // Boss and its bezel.
        c.ring(cx, cy, 4.6, 1.1, 'G');
        c.disc(cx, cy, 3.2, 'g');
        c.disc(cx, cy, 2.2, 'V');
        c.disc(cx, cy, 1.1, 'E');

        // Straps across the lower plate, so it reads as a thing that is held.
        c.bar(11.6, 20.4, 22.4, 20.4, 2.0, 'h');
        c.bar(11.6, 20.4, 22.4, 20.4, 0.9, 'H');
        c.disc(12.6, 20.4, 1.2, 'g');
        c.disc(21.4, 20.4, 1.2, 'g');

        // Four studs on the rim, at the four corners the polygon actually has corners at.
        c.disc(23.6, 7.6, 1.2, 'G');
        c.disc(11.2, 7.6, 1.2, 'G');
        c.disc(23.2, 20.6, 1.1, 'G');
        c.disc(24.8, 13.4, 1.2, 'G');

        // One spike, off the upper-right corner. Asymmetric on purpose: it is what makes the plate read as a
        // weapon rather than as an off-hand shield sprite.
        c.polygon(new double[][]{{24.2, 5.4}, {30.2, 1.6}, {26.4, 8.4}}, 'm');
        c.polygon(new double[][]{{24.8, 5.6}, {29.2, 2.6}, {26.2, 7.2}}, 'E');

        c.outline();

        write("voidforged_aegis", trade(c, new int[][]{{28, 3, 0}, {17, 6, 1}, {9, 16, 0}, {17, 26, 1}}),
                4, true);
    }

    /** {@code pts} pulled toward {@code (cx, cy)} by factor {@code k}, for drawing a rim and a plate inside it. */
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

    /**
     * Four frames, each with a bright mote and a trailing one, the trailing one stamped in whichever accent is
     * <em>dimming</em> on that frame -- warm on the odd frames, cool on the even ones.
     *
     * <p>That alternation is the point: on a Balance weapon a single-colour trail would have picked a side.
     */
    private static List<WeaponSpriteCanvas> trade(WeaponSpriteCanvas base, int[][] spots) {
        List<WeaponSpriteCanvas> frames = new ArrayList<>(spots.length);
        for (int f = 0; f < spots.length; f++) {
            WeaponSpriteCanvas frame = base.copy();
            frame.spark(spots[f][0], spots[f][1], spots[f][2], 'S');
            int[] trailing = spots[(f + 2) % spots.length];
            frame.spark(trailing[0], trailing[1], 0, f % 2 == 0 ? 'E' : 'V');
            frames.add(frame);
        }
        return frames;
    }

    private static void write(String name, List<WeaponSpriteCanvas> frames, int frametime, boolean smooth) {
        // Do not let this legacy construction pass overwrite the authored final Balance relic sprites.
        File out = FactionVisualAssetGenerator.write(name);
        assertTrue(out.exists() && out.length() > 0, name + ".png was not written");
        assertTrue(new File(out.getParentFile(), name + ".png.mcmeta").exists(),
                name + ".png.mcmeta was not written");
        assertTrue(frames.get(0).filled() > 120,
                name + " resting frame is too sparse to read as a weapon: " + frames.get(0).filled());
    }
}
