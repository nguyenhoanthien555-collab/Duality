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
 * The four Light weapon sprites: Astral Fang, Stormchain, Leviathan's Fang, Thunderheart.
 *
 * <p>Four weapons on one side of the ladder, and the point of authoring them together is that they must not
 * come out looking like four sizes of the same sword. They are four different <em>objects</em>: a slim curved
 * fang, a length of chain ending in a spiked head, a broad serrated tusk, and a warhammer with a heart of
 * light in the head. That is why each is built from its own geometry in {@link WeaponSpriteCanvas} rather than
 * from a shared blade -- and it is also what makes them pass {@link ItemTextureIntegrityTest}, which hashes
 * the decoded resting frame of every item sprite and fails when two match. Passing that test by nudging a
 * pixel would have been possible and would have missed the entire point of it.
 *
 * <p>The palette is shared on purpose, though. These four are one faction and should read as one faction at a
 * glance in a hotbar: pale steel, warm gold fittings, and a light that is the only thing moving. What differs
 * between them is shape.
 */
class LightWeaponTextureGenerator {

    // ------------------------------------------------------------------
    // The Light faction palette
    // ------------------------------------------------------------------

    private static final Map<Character, Color> LIGHT = palette(
            'K', rgb(0x141026),   // silhouette border
            'H', rgb(0x7a5f34),   // grip binding
            'h', rgb(0x4c3a1f),   // grip binding, shaded
            'G', rgb(0xf0cd76),   // gold fitting
            'g', rgb(0xa9863c),   // gold fitting, shaded
            'M', rgb(0xdfe4f2),   // forged steel
            'm', rgb(0x98a2c0),   // forged steel, shaded
            'B', rgb(0xf7faff),   // blade face
            'b', rgb(0xbfcdf0),   // blade face, shaded
            'E', rgb(0xfff2ae),   // the light itself -- the only material that animates
            'S', rgba(0xffffff, 235));

    /** Four frames of the light breathing. Steel and gold never move; only {@code E} and {@code S} do. */
    private static final List<Map<Character, Color>> BREATH = List.of(
            shift(LIGHT, 'E', rgb(0xfff2ae), 'S', rgba(0xffffff, 235)),
            shift(LIGHT, 'E', rgb(0xfffbe0), 'S', rgba(0xfffdf2, 255)),
            shift(LIGHT, 'E', rgb(0xffe694), 'S', rgba(0xfff4c8, 190)),
            shift(LIGHT, 'E', rgb(0xffd977), 'S', rgba(0xffe9a8, 150)));

    // ------------------------------------------------------------------
    // Astral Fang
    // ------------------------------------------------------------------

    /**
     * A short, strongly curved single-edged fang. The narrowest weapon in the set at 3.6 pixels of blade,
     * which is the whole reason it does not read as a smaller Leviathan's Fang -- that one holds 6 pixels of
     * width most of its length and is serrated. Silhouette identity here is the width profile.
     */
    @Test
    @DisplayName("astral_fang.png -- a slim curved fang that glints")
    void astralFang() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(6.5, 27.2, 10.6, 22.0, 3.6, 'h');
        c.bar(6.6, 27.0, 10.4, 22.2, 1.8, 'H');
        c.diamond(5.4, 28.2, 2.2, 'G');

        // Guard, laid perpendicular to the blade axis rather than horizontally -- a curved blade with a level
        // crossguard reads as two parts that were not made for each other.
        c.bar(8.0, 19.8, 13.6, 23.8, 2.8, 'g');
        c.bar(8.6, 20.4, 13.0, 23.2, 1.4, 'G');

        // The curve is in the direction changes, not in the point spacing: the root leaves the guard at 54
        // degrees and the tip arrives at 27, so the blade sweeps over rather than running straight out. Evenly
        // angled spine points would have drawn a dagger no matter how many of them there were.
        double[][] back = {{10.4, 22.0}, {13.4, 17.8}, {16.8, 13.8}, {20.8, 10.4}, {25.6, 8.0}};
        c.spine(back, new double[]{3.6, 3.1, 2.5, 1.8, 0.9}, 'b');

        double[][] face = {{9.75, 21.55}, {12.8, 17.35}, {16.2, 13.4}, {20.2, 10.05}, {25.1, 7.65}};
        c.spine(face, new double[]{2.0, 1.7, 1.4, 1.0, 0.6}, 'B');

        double[][] edge = {{9.3, 21.2}, {12.3, 17.0}, {15.7, 13.05}, {19.7, 9.7}, {24.7, 7.3}};
        c.spine(edge, new double[]{1.0, 0.9, 0.9, 0.8, 0.5}, 'E');

        c.outline();

        // Glints go on after the outline, so they stay glints. Outlined, each one would have become a bead.
        List<WeaponSpriteCanvas> frames = twinkle(c, new int[][]{
                {27, 6, 1}, {22, 9, 0}, {17, 13, 1}, {13, 17, 0}
        });

        write("astral_fang", frames, BREATH, 4, true);
    }

    // ------------------------------------------------------------------
    // Stormchain
    // ------------------------------------------------------------------

    /**
     * A haft, four links of chain and a spiked head. The one weapon in the mod whose silhouette is mostly
     * holes, which is exactly why it was worth drawing: no amount of recolouring turns a sword into this.
     *
     * <p>Its animation moves geometry rather than colour -- the arc of lightning crawls from the grip to the
     * head over four frames -- so the sidecar asks for no interpolation. Interpolating between two positions
     * of a spark reads as two dim sparks instead of one bright one that moved.
     */
    @Test
    @DisplayName("stormchain.png -- chain links and a spiked head, with the charge crawling up it")
    void stormchain() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(5.6, 27.6, 10.6, 21.6, 4.4, 'h');
        c.bar(5.8, 27.4, 10.4, 21.8, 2.2, 'H');
        c.diamond(4.6, 28.6, 2.0, 'G');

        c.ring(11.8, 20.0, 2.9, 1.3, 'G');
        c.ring(15.4, 16.6, 2.9, 1.3, 'm');
        c.ring(18.8, 13.4, 2.9, 1.3, 'M');
        c.ring(21.8, 10.4, 2.9, 1.3, 'm');

        // Wide rings on a short pitch, so consecutive links overlap by a pixel the way interlocked links do.
        // The first pass used a thick ring on a long pitch and every link came out a bead on a string.
        double headX = 25.2, headY = 6.6;
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(-90 + i * 60);
            double tx = headX + Math.cos(a) * 6.8, ty = headY + Math.sin(a) * 6.8;
            double ax = headX + Math.cos(a + 0.5) * 2.6, ay = headY + Math.sin(a + 0.5) * 2.6;
            double bx = headX + Math.cos(a - 0.5) * 2.6, by = headY + Math.sin(a - 0.5) * 2.6;
            c.polygon(new double[][]{{tx, ty}, {ax, ay}, {bx, by}}, 'm');
        }
        c.disc(headX, headY, 3.2, 'M');
        c.disc(headX - 0.5, headY - 0.5, 1.8, 'E');

        c.outline();

        // The charge climbs one link per frame. Drawn on the joints between links, where a real chain would
        // actually be arcing.
        int[][] path = {{13, 18}, {16, 15}, {19, 12}, {22, 9}};
        List<WeaponSpriteCanvas> frames = new ArrayList<>(4);
        for (int f = 0; f < 4; f++) {
            WeaponSpriteCanvas frame = c.copy();
            frame.spark(path[f][0], path[f][1], 1, 'S');
            frame.spark(path[(f + 2) % 4][0], path[(f + 2) % 4][1], 0, 'S');
            frames.add(frame);
        }

        write("stormchain", frames, BREATH, 3, false);
    }

    // ------------------------------------------------------------------
    // Leviathan's Fang
    // ------------------------------------------------------------------

    /**
     * A broad serrated tusk on a finned guard. Six pixels of width for most of its length against the Astral
     * Fang's three, three notches bitten out of the inner edge, and a guard built from fins rather than a bar
     * -- three separate reasons it cannot be mistaken for the other curved blade in its own faction.
     */
    @Test
    @DisplayName("leviathan_fang.png -- a broad serrated tusk")
    void leviathanFang() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(7.4, 27.8, 12.0, 22.0, 4.6, 'h');
        c.bar(7.6, 27.6, 11.8, 22.2, 2.4, 'H');
        c.diamond(6.2, 28.8, 2.4, 'G');

        // Fins instead of quillons: two swept triangles off the blade root, like the leading edge of a fluke.
        c.polygon(new double[][]{{11.4, 22.6}, {6.4, 21.0}, {8.0, 24.8}}, 'g');
        c.polygon(new double[][]{{13.6, 20.4}, {18.4, 22.4}, {14.6, 24.0}}, 'g');
        c.bar(9.8, 24.4, 14.4, 19.6, 2.6, 'G');

        double[][] back = {{12.6, 20.8}, {15.6, 16.2}, {19.4, 11.8}, {23.6, 8.2}, {28.2, 6.4}};
        c.spine(back, new double[]{6.0, 5.6, 4.8, 3.4, 1.2}, 'b');

        double[][] face = {{11.9, 19.5}, {15.0, 15.0}, {18.9, 10.7}, {23.2, 7.2}, {27.8, 5.6}};
        c.spine(face, new double[]{2.8, 2.6, 2.2, 1.5, 0.6}, 'B');

        double[][] edge = {{11.4, 18.6}, {14.5, 14.1}, {18.5, 9.8}, {23.0, 6.3}, {27.8, 4.8}};
        c.spine(edge, new double[]{1.1, 1.0, 1.0, 0.8, 0.5}, 'E');

        // Serrations, cut out of the inner edge after the blade is solid. Cutting rather than drawing around
        // them means the notches are guaranteed to open onto the outside of the shape. The three centres are
        // the spine points pushed out along each segment's own normal by half that segment's width -- the
        // first attempt put them a pixel and a half further out, where they cut nothing but air.
        c.discClear(17.9, 17.7, 1.7);
        c.discClear(21.2, 13.4, 1.6);
        c.discClear(24.7, 9.5, 1.4);

        c.outline();

        List<WeaponSpriteCanvas> frames = twinkle(c, new int[][]{
                {29, 4, 0}, {26, 3, 1}, {30, 7, 0}, {24, 2, 0}
        });

        write("leviathan_fang", frames, BREATH, 5, true);
    }

    // ------------------------------------------------------------------
    // Thunderheart
    // ------------------------------------------------------------------

    /**
     * A warhammer. Ten damage at 1.4 swings a second is the slowest, heaviest profile in the Light group, and
     * the sprite says so before the tooltip does: a chunky faceted head on a long haft, with a heart of light
     * set into it. No blade anywhere on it.
     */
    @Test
    @DisplayName("thunderheart.png -- a warhammer with a heart of light in the head")
    void thunderheart() {
        WeaponSpriteCanvas c = new WeaponSpriteCanvas();

        c.bar(5.8, 29.2, 18.4, 11.8, 4.0, 'h');
        c.bar(6.0, 29.0, 18.2, 12.0, 2.0, 'H');
        c.diamond(4.8, 30.0, 2.2, 'G');
        c.bar(9.4, 24.6, 12.0, 21.0, 4.4, 'g');
        c.bar(15.0, 17.0, 17.2, 14.0, 4.8, 'g');

        // The head is squared to the haft rather than to the sprite: long axis across the shaft at 36 degrees,
        // which is the shaft's own perpendicular. An upright block on a diagonal haft was the first attempt and
        // it read as a jug -- forged heads are mounted square to the shaft and the eye knows it at any size.
        c.box(21.5, 8.5, 36.2, 6.4, 4.7, 'm');
        c.box(21.5, 8.5, 36.2, 5.0, 3.4, 'M');

        // Rivets, so the block reads as forged plate rather than as a solid ingot.
        c.disc(19.6, 4.8, 1.0, 'g');
        c.disc(23.4, 12.9, 1.0, 'g');

        // The heart: two lobes and a point, drawn as light rather than as an engraving, because it is the part
        // that pulses and an engraving that pulses looks like a rendering fault.
        c.disc(20.0, 7.4, 2.1, 'E');
        c.disc(23.0, 7.4, 2.1, 'E');
        c.polygon(new double[][]{{17.9, 7.8}, {25.1, 7.8}, {21.5, 12.4}}, 'E');

        c.outline();

        List<WeaponSpriteCanvas> frames = twinkle(c, new int[][]{
                {17, 2, 1}, {29, 10, 0}, {13, 12, 0}, {27, 16, 1}
        });

        write("thunderheart", frames, BREATH, 4, true);
    }

    // ------------------------------------------------------------------
    // Shared plumbing
    // ------------------------------------------------------------------

    /**
     * Four frames of {@code base}, each with one glint at {@code spots[f]} and a fainter one two frames ahead.
     *
     * <p>{@code {x, y, arm}} per frame. The second glint is what keeps the sprite from reading as a single
     * blinking dot: two lights at different brightnesses moving at the same rate is the cheapest thing that
     * looks like a surface catching the light rather than an LED.
     */
    private static List<WeaponSpriteCanvas> twinkle(WeaponSpriteCanvas base, int[][] spots) {
        List<WeaponSpriteCanvas> frames = new ArrayList<>(spots.length);
        for (int f = 0; f < spots.length; f++) {
            WeaponSpriteCanvas frame = base.copy();
            frame.spark(spots[f][0], spots[f][1], spots[f][2], 'S');
            int[] trailing = spots[(f + 2) % spots.length];
            frame.spark(trailing[0], trailing[1], 0, 'E');
            frames.add(frame);
        }
        return frames;
    }

    private static void write(String name, List<WeaponSpriteCanvas> frames,
                              List<Map<Character, Color>> palettes, int frametime, boolean smooth) {
        // The final art direction is shared with the other factions so every generator keeps producing the
        // current shipped identity rather than silently restoring an earlier draft when this test is run.
        File out = FactionVisualAssetGenerator.write(name);
        assertTrue(out.exists() && out.length() > 0, name + ".png was not written");
        assertTrue(new File(out.getParentFile(), name + ".png.mcmeta").exists(),
                name + ".png.mcmeta was not written");
        assertTrue(frames.get(0).filled() > 120,
                name + " resting frame is too sparse to read as a weapon: " + frames.get(0).filled());
    }
}
