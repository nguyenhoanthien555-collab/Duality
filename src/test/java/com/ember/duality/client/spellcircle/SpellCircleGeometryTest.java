package com.ember.duality.client.spellcircle;

import com.ember.duality.element.skill.circle.SpellGlyphs;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Behavioural coverage for the procedural circle geometry.
 *
 * <p>Emits into a recording {@link VertexConsumer} and asserts what actually reached the buffer: quad
 * counts, the plane the marks land on, the radius they stay inside, and the colour they carry. No GL,
 * no render type and no Minecraft bootstrap is involved — the emitters are pure vertex arithmetic.
 */
class SpellCircleGeometryTest {

    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final int WHITE = 0xFFFFFF;

    /** Records everything written so a test can assert on geometry rather than on call counts. */
    private static final class Recorder implements VertexConsumer {
        int vertices;
        int endVertexCalls;
        double maxRadius;
        double maxAbsZ;
        int lastRed = -1;
        int lastGreen = -1;
        int lastBlue = -1;
        int lastAlpha = -1;

        int quads() {
            return vertices / 4;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            vertices++;
            maxRadius = Math.max(maxRadius, Math.sqrt(x * x + y * y));
            maxAbsZ = Math.max(maxAbsZ, Math.abs(z));
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            lastRed = red;
            lastGreen = green;
            lastBlue = blue;
            lastAlpha = alpha;
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
            endVertexCalls++;
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    @Test
    @DisplayName("A full annulus emits one quad per segment and finishes every vertex")
    void fullAnnulusEmitsOneQuadPerSegment() {
        Recorder recorder = new Recorder();
        SpellCircleGeometry.annulus(recorder, IDENTITY, 0.5f, 1.0f, 32, WHITE, 1.0f, 0.0f);

        assertEquals(32, recorder.quads(), "A 32-segment annulus must close with 32 quads");
        assertEquals(128, recorder.vertices);
        assertEquals(128, recorder.endVertexCalls, "Every vertex must be ended or the buffer corrupts");
    }

    @Test
    @DisplayName("An arc costs vertices in proportion to its sweep, which is what makes it a charge readout")
    void arcCostScalesWithSweep() {
        Recorder half = new Recorder();
        SpellCircleGeometry.arc(half, IDENTITY, 0.5f, 1.0f, 32, WHITE, 1.0f, 0.0f, (float) Math.PI);
        assertEquals(16, half.quads(), "Half a sweep must cost half the segments");

        Recorder quarter = new Recorder();
        SpellCircleGeometry.arc(quarter, IDENTITY, 0.5f, 1.0f, 32, WHITE, 1.0f, 0.0f, (float) (Math.PI / 2.0));
        assertEquals(8, quarter.quads(), "A quarter sweep must cost a quarter of the segments");
    }

    @Test
    @DisplayName("Degenerate geometry emits nothing at all")
    void degenerateInputsEmitNothing() {
        Recorder zeroSweep = new Recorder();
        SpellCircleGeometry.arc(zeroSweep, IDENTITY, 0.5f, 1.0f, 32, WHITE, 1.0f, 0.0f, 0.0f);
        assertEquals(0, zeroSweep.vertices, "A zero sweep is not a mark");

        Recorder zeroRadius = new Recorder();
        SpellCircleGeometry.disc(zeroRadius, IDENTITY, 0.0f, 24, WHITE, 1.0f);
        assertEquals(0, zeroRadius.vertices, "A zero-radius disc is not a mark");

        Recorder tooFewSegments = new Recorder();
        SpellCircleGeometry.annulus(tooFewSegments, IDENTITY, 0.5f, 1.0f, 2, WHITE, 1.0f, 0.0f);
        assertEquals(0, tooFewSegments.vertices, "Fewer than three segments cannot form a ring");

        Recorder zeroLengthSegment = new Recorder();
        SpellCircleGeometry.segment(zeroLengthSegment, IDENTITY, 0.4f, 0.4f, 0.4f, 0.4f, 0.01f, WHITE, 1.0f);
        assertEquals(0, zeroLengthSegment.vertices, "A segment with no length has no normal to offset along");

        Recorder noGlyph = new Recorder();
        SpellCircleGeometry.glyph(noGlyph, IDENTITY, null, 0.0f, 0.0f, 0.1f, 0.0f, 0.01f, WHITE, 1.0f);
        assertEquals(0, noGlyph.vertices, "A null stroke list must be survivable");
    }

    @Test
    @DisplayName("A fully transparent mark is skipped before any vertex is written")
    void transparentMarksAreSkipped() {
        Recorder recorder = new Recorder();
        SpellCircleGeometry.annulus(recorder, IDENTITY, 0.5f, 1.0f, 32, WHITE, 0.0f, 0.0f);
        SpellCircleGeometry.disc(recorder, IDENTITY, 0.5f, 24, WHITE, 0.001f);

        assertEquals(0, recorder.vertices, "Invisible geometry must not reach the buffer");
    }

    @Test
    @DisplayName("Each emitter produces the number of marks its authored counts promise")
    void markCountsFollowAuthoredCounts() {
        Recorder disc = new Recorder();
        SpellCircleGeometry.disc(disc, IDENTITY, 0.2f, 24, WHITE, 1.0f);
        assertEquals(24, disc.quads(), "A 24-segment core disc is a 24-quad fan");

        Recorder ticks = new Recorder();
        SpellCircleGeometry.radialTicks(ticks, IDENTITY, 0.95f, 0.05f, 0.01f, 12, WHITE, 1.0f, 0.0f);
        assertEquals(12, ticks.quads(), "Twelve authored ticks means twelve strokes");

        Recorder star = new Recorder();
        SpellCircleGeometry.starPolygon(star, IDENTITY, 7, 3, 0.35f, 0.02f, WHITE, 1.0f, 0.0f);
        assertEquals(7, star.quads(), "A {7/3} figure closes after seven chords");

        Recorder lattice = new Recorder();
        SpellCircleGeometry.chordLattice(lattice, IDENTITY, 0.5f, 9, 0.01f, WHITE, 1.0f, 0.0f);
        assertEquals(9, lattice.quads(), "A nine-point lattice draws nine chords");

        Recorder glyph = new Recorder();
        float[] strokes = SpellGlyphs.strokes(SpellGlyphs.NEXUS);
        SpellCircleGeometry.glyph(glyph, IDENTITY, strokes, 0.7f, 0.0f, 0.1f, 0.0f, 0.01f, WHITE, 1.0f);
        assertEquals(strokes.length / 4, glyph.quads(), "One quad per authored stroke pair");
    }

    @Test
    @DisplayName("A figure with too few points, or a skip past its own span, still cannot corrupt the buffer")
    void starPolygonToleratesHostileParameters() {
        Recorder tooFew = new Recorder();
        SpellCircleGeometry.starPolygon(tooFew, IDENTITY, 2, 1, 0.35f, 0.02f, WHITE, 1.0f, 0.0f);
        assertEquals(0, tooFew.vertices, "Two points cannot form a polygon");

        Recorder hugeSkip = new Recorder();
        SpellCircleGeometry.starPolygon(hugeSkip, IDENTITY, 8, 99, 0.35f, 0.02f, WHITE, 1.0f, 0.0f);
        assertEquals(8, hugeSkip.quads(), "An over-large skip clamps instead of degenerating");
        assertEquals(0, hugeSkip.vertices % 4, "Vertices must always come in complete quads");
    }

    @Test
    @DisplayName("Every mark lands on the authored plane and inside the radius the circle promises")
    void marksStayOnPlaneAndInsideRadius() {
        Recorder recorder = new Recorder();
        float stroke = 0.02f;

        // The full outer layer as the renderer emits it: boundary ring plus the fringe turned inward.
        SpellCircleGeometry.ring(recorder, IDENTITY, 1.0f, stroke, 64, WHITE, 1.0f, 0.4f);
        SpellCircleGeometry.radialTicks(recorder, IDENTITY, 0.945f, 0.055f, stroke, 24, WHITE, 1.0f, 0.4f);
        SpellCircleGeometry.starPolygon(recorder, IDENTITY, 12, 5, 0.35f, stroke, WHITE, 1.0f, 0.0f);
        SpellCircleGeometry.disc(recorder, IDENTITY, 0.16f, 24, WHITE, 1.0f);

        assertEquals(0.0, recorder.maxAbsZ, 1.0e-6, "Geometry is authored flat; the pose matrix orients it");
        assertTrue(recorder.maxRadius <= 1.0 + stroke,
                "A circle must not spill past the area it promises, got " + recorder.maxRadius);
    }

    @Test
    @DisplayName("Packed RGB and float alpha reach the buffer as separate byte channels")
    void colorIsUnpackedPerChannel() {
        Recorder recorder = new Recorder();
        SpellCircleGeometry.annulus(recorder, IDENTITY, 0.5f, 1.0f, 12, 0x336699, 0.5f, 0.0f);

        assertEquals(0x33, recorder.lastRed);
        assertEquals(0x66, recorder.lastGreen);
        assertEquals(0x99, recorder.lastBlue);
        assertEquals(127, recorder.lastAlpha, "Alpha is the clamped 0..1 fraction scaled to a byte");
    }
}
