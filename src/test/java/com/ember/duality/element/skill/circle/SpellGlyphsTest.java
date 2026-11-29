package com.ember.duality.element.skill.circle;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Invariants the sigil script must hold for the renderer to be able to draw it.
 *
 * <p>Each sigil is stroke coordinates, not an image or a font glyph, so the guarantees the renderer
 * relies on are structural: pairs of points, inside the normalised box that the glyph scale multiplies,
 * and never a null or an out-of-range read on the hot path.
 */
class SpellGlyphsTest {

    @Test
    @DisplayName("Every sigil is whole line segments, so no stroke is left without an end point")
    void everySigilIsCompleteSegments() {
        assertEquals(16, SpellGlyphs.count(), "The script is a fixed set of composable marks");

        for (int glyph = 0; glyph < SpellGlyphs.count(); glyph++) {
            float[] strokes = SpellGlyphs.strokes(glyph);
            assertNotNull(strokes, "Sigil " + glyph + " must exist");
            assertEquals(0, strokes.length % 4,
                    "Sigil " + glyph + " must be {x1,y1,x2,y2} groups, got " + strokes.length + " floats");
            assertTrue(strokes.length >= 4, "Sigil " + glyph + " must have at least one stroke");
        }
    }

    @Test
    @DisplayName("Every stroke stays inside the normalised box the glyph scale is applied to")
    void everyStrokeStaysInsideTheBox() {
        for (int glyph = 0; glyph < SpellGlyphs.count(); glyph++) {
            float[] strokes = SpellGlyphs.strokes(glyph);
            for (int i = 0; i < strokes.length; i++) {
                assertTrue(Float.isFinite(strokes[i]),
                        "Sigil " + glyph + " coordinate " + i + " must be a real number");
                assertTrue(strokes[i] >= -1.0f && strokes[i] <= 1.0f,
                        "Sigil " + glyph + " coordinate " + i + " leaves the -1..1 box: " + strokes[i]);
            }
        }
    }

    @Test
    @DisplayName("No sigil is a zero-length mark: a stroke with no direction has no quad to emit")
    void noSigilIsAllZeroLengthStrokes() {
        for (int glyph = 0; glyph < SpellGlyphs.count(); glyph++) {
            float[] strokes = SpellGlyphs.strokes(glyph);
            boolean drawable = false;
            for (int i = 0; i + 3 < strokes.length; i += 4) {
                float dx = strokes[i + 2] - strokes[i];
                float dy = strokes[i + 3] - strokes[i + 1];
                if (Math.sqrt(dx * dx + dy * dy) > 1.0e-3) {
                    drawable = true;
                    break;
                }
            }
            assertTrue(drawable, "Sigil " + glyph + " would emit nothing at all");
        }
    }

    @Test
    @DisplayName("An out-of-range index reads back as a real sigil rather than throwing on the hot path")
    void outOfRangeIndexFallsBack() {
        float[] fallback = SpellGlyphs.strokes(SpellGlyphs.NEXUS);
        assertSame(fallback, SpellGlyphs.strokes(-1));
        assertSame(fallback, SpellGlyphs.strokes(SpellGlyphs.count()));
        assertSame(fallback, SpellGlyphs.strokes(Integer.MIN_VALUE));
        assertSame(fallback, SpellGlyphs.strokes(Integer.MAX_VALUE));
    }

    @Test
    @DisplayName("Reading a sigil allocates nothing: this happens per glyph, per circle, per frame")
    void strokesAreNotCopiedPerRead() {
        assertSame(SpellGlyphs.strokes(SpellGlyphs.GATE), SpellGlyphs.strokes(SpellGlyphs.GATE),
                "A copy here would allocate every frame for every glyph on screen");
    }

    @Test
    @DisplayName("The named constants address distinct sigils across the whole script")
    void namedConstantsCoverTheScript() {
        int[] named = {
                SpellGlyphs.ASCEND, SpellGlyphs.DESCEND, SpellGlyphs.BIND, SpellGlyphs.SEVER,
                SpellGlyphs.KINDLE, SpellGlyphs.FLOW, SpellGlyphs.ROOT, SpellGlyphs.CROWN,
                SpellGlyphs.FRACTURE, SpellGlyphs.WARD, SpellGlyphs.LENS, SpellGlyphs.VEIL,
                SpellGlyphs.COIL, SpellGlyphs.ANVIL, SpellGlyphs.NEXUS, SpellGlyphs.GATE
        };
        assertEquals(SpellGlyphs.count(), named.length, "Every sigil must be nameable from an authored circle");

        for (int i = 0; i < named.length; i++) {
            assertEquals(i, named[i], "Constants must stay aligned with the stroke table");
        }
    }
}
