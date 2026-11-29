package com.ember.duality.element.skill.circle;

/**
 * The Duality arcane script: sixteen composable sigils used to build glyph rings.
 *
 * <p>Each sigil is stored as flat stroke geometry — {@code {x1,y1,x2,y2, ...}} line segments in a
 * normalised box spanning -1..1 on both axes — rather than as an image. Circles therefore compose
 * from reusable parts (any sequence, any ring radius, any scale, any rotation) instead of shipping one
 * baked picture per spell, and the renderer emits the same stroke quads for every sigil.
 *
 * <p>The shapes are original abstract marks. No sigil is a letter, digit or codepoint from any real
 * writing system, and none is rendered through a font: they exist only as the coordinates below.
 */
public final class SpellGlyphs {

    private SpellGlyphs() {}

    public static final int ASCEND = 0;
    public static final int DESCEND = 1;
    public static final int BIND = 2;
    public static final int SEVER = 3;
    public static final int KINDLE = 4;
    public static final int FLOW = 5;
    public static final int ROOT = 6;
    public static final int CROWN = 7;
    public static final int FRACTURE = 8;
    public static final int WARD = 9;
    public static final int LENS = 10;
    public static final int VEIL = 11;
    public static final int COIL = 12;
    public static final int ANVIL = 13;
    public static final int NEXUS = 14;
    public static final int GATE = 15;

    private static final float[][] STROKES = {
            // ASCEND — upward stem crowned by a rising chevron
            {0f, -1f, 0f, 1f, -0.5f, 0.4f, 0f, 1f, 0.5f, 0.4f, 0f, 1f},
            // DESCEND — the same mark inverted
            {0f, -1f, 0f, 1f, -0.5f, -0.4f, 0f, -1f, 0.5f, -0.4f, 0f, -1f},
            // BIND — a bar clamped between two posts
            {-0.8f, 0f, 0.8f, 0f, -0.5f, -0.7f, -0.5f, 0.7f, 0.5f, -0.7f, 0.5f, 0.7f},
            // SEVER — a cut across a shorter counter-stroke
            {-0.8f, -0.8f, 0.8f, 0.8f, -0.3f, 0.5f, 0.3f, -0.1f},
            // KINDLE — three tongues converging upward
            {-0.6f, -0.9f, -0.2f, 0.9f, 0f, -0.9f, 0f, 0.9f, 0.6f, -0.9f, 0.2f, 0.9f},
            // FLOW — two offset waves
            {-0.8f, 0.6f, -0.2f, 0.1f, -0.2f, 0.1f, 0.2f, 0.6f, 0.2f, 0.6f, 0.8f, 0.1f,
             -0.8f, -0.2f, -0.2f, -0.7f, -0.2f, -0.7f, 0.2f, -0.2f, 0.2f, -0.2f, 0.8f, -0.7f},
            // ROOT — a stem splitting downward
            {0f, 1f, 0f, -0.4f, 0f, -0.4f, -0.7f, -1f, 0f, -0.4f, 0.7f, -1f},
            // CROWN — an open apex
            {-0.8f, -0.6f, 0f, 0.9f, 0f, 0.9f, 0.8f, -0.6f},
            // FRACTURE — a line broken out of true
            {-0.9f, 0.2f, -0.2f, 0.6f, -0.2f, 0.6f, 0.1f, -0.3f, 0.1f, -0.3f, 0.9f, 0.1f},
            // WARD — stacked deflecting chevrons
            {-0.8f, 0.5f, 0f, -0.2f, 0f, -0.2f, 0.8f, 0.5f, -0.6f, -0.3f, 0f, -0.9f, 0f, -0.9f, 0.6f, -0.3f},
            // LENS — a closed eye of four strokes
            {-0.9f, 0f, 0f, 0.5f, 0f, 0.5f, 0.9f, 0f, 0.9f, 0f, 0f, -0.5f, 0f, -0.5f, -0.9f, 0f},
            // VEIL — three staggered bars
            {-0.9f, 0.6f, 0.5f, 0.6f, -0.5f, 0f, 0.9f, 0f, -0.9f, -0.6f, 0.5f, -0.6f},
            // COIL — a polyline turning inward
            {0.8f, 0f, 0f, 0.8f, 0f, 0.8f, -0.7f, 0f, -0.7f, 0f, 0f, -0.6f, 0f, -0.6f, 0.5f, 0f, 0.5f, 0f, 0f, 0.3f},
            // ANVIL — a weighted axis
            {-0.8f, 0.7f, 0.8f, 0.7f, 0f, 0.7f, 0f, -0.8f, -0.6f, -0.8f, 0.6f, -0.8f},
            // NEXUS — eight-way crossing
            {0f, -0.9f, 0f, 0.9f, -0.9f, 0f, 0.9f, 0f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f},
            // GATE — two posts under an arch
            {-0.7f, -0.9f, -0.7f, 0.3f, 0.7f, -0.9f, 0.7f, 0.3f, -0.7f, 0.3f, 0f, 0.8f, 0f, 0.8f, 0.7f, 0.3f},
    };

    public static int count() {
        return STROKES.length;
    }

    /**
     * Stroke geometry for one sigil, as {@code {x1,y1,x2,y2, ...}} in -1..1 space.
     *
     * <p>Returns the live array: this is read every frame for every glyph on every active circle, and
     * copying here would allocate per frame. Callers must treat it as read-only.
     */
    public static float[] strokes(int glyphIndex) {
        if (glyphIndex < 0 || glyphIndex >= STROKES.length) return STROKES[NEXUS];
        return STROKES[glyphIndex];
    }
}
