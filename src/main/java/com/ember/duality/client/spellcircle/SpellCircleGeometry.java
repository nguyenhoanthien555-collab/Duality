package com.ember.duality.client.spellcircle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * Every mark a spell circle is made of, emitted as quads on demand.
 *
 * <p>Authored in the XY plane at {@code z = 0} in units where {@code 1.0} is the circle's radius. The
 * caller's matrix decides where that plane lands in the world and how large it is, which is what lets one
 * set of emitters draw a footprint on the ground and a hand-sized disc in front of a caster's eyes.
 *
 * <p>Nothing here allocates. Ring walks advance around the circle with a rotation recurrence rather than
 * calling trigonometry per step or building coordinate tables, so a frame full of circles costs no
 * garbage and a handful of {@code Math.cos} calls per layer. Geometry is rebuilt each frame because it
 * genuinely changes each frame — layers rotate at different rates, glyphs reveal with charge, alpha and
 * scale move — but it is rebuilt into a shared buffer under one render type and drawn in a single batch.
 */
@OnlyIn(Dist.CLIENT)
public final class SpellCircleGeometry {

    private SpellCircleGeometry() {}

    /** Quads are emitted flat; the pose matrix orients the plane. */
    private static final float PLANE_Z = 0.0f;
    /** Floor on stroke half-width so a thin authored stroke never collapses to nothing. */
    private static final float MIN_HALF_WIDTH = 0.0005f;

    /** A band between two radii, walked as a quad strip. The workhorse behind every ring. */
    public static void annulus(VertexConsumer vc, Matrix4f pose, float inner, float outer,
                               int segments, int rgb, float alpha, float rotation) {
        arc(vc, pose, inner, outer, segments, rgb, alpha, rotation, (float) (Math.PI * 2.0));
    }

    /**
     * A partial band, swept from {@code startAngle} by {@code sweep} radians.
     *
     * <p>Step count follows the sweep so a quarter arc costs a quarter of the vertices, which is what
     * makes an arc usable as a charge readout: it is redrawn every frame at a new length.
     */
    public static void arc(VertexConsumer vc, Matrix4f pose, float inner, float outer, int segments,
                           int rgb, float alpha, float startAngle, float sweep) {
        if (outer <= 0.0f || segments < 3 || Math.abs(sweep) < 1.0e-4f) return;
        float in = Math.max(0.0f, inner);

        // The epsilon is why a full ring costs exactly its authored segment count: a sweep of 2π arrives
        // here as a float, so the exact ratio lands a hair above the integer and would round up to an
        // extra overlapping quad on every ring of every circle.
        double fraction = segments * Math.abs(sweep) / (Math.PI * 2.0) - 1.0e-3;
        int steps = Math.max(2, (int) Math.ceil(fraction));
        float delta = sweep / steps;
        float cosD = (float) Math.cos(delta);
        float sinD = (float) Math.sin(delta);
        float c = (float) Math.cos(startAngle);
        float s = (float) Math.sin(startAngle);

        for (int i = 0; i < steps; i++) {
            float nc = c * cosD - s * sinD;
            float ns = c * sinD + s * cosD;
            quad(vc, pose,
                    c * in, s * in,
                    c * outer, s * outer,
                    nc * outer, ns * outer,
                    nc * in, ns * in,
                    rgb, alpha);
            c = nc;
            s = ns;
        }
    }

    /** A stroked circle of the given radius. */
    public static void ring(VertexConsumer vc, Matrix4f pose, float radius, float stroke,
                            int segments, int rgb, float alpha, float rotation) {
        float half = Math.max(MIN_HALF_WIDTH, stroke * 0.5f);
        annulus(vc, pose, radius - half, radius + half, segments, rgb, alpha, rotation);
    }

    /** A stroked circle drawn only part of the way round: the charge readout. */
    public static void arcRing(VertexConsumer vc, Matrix4f pose, float radius, float stroke,
                               int segments, int rgb, float alpha, float startAngle, float sweep) {
        float half = Math.max(MIN_HALF_WIDTH, stroke * 0.5f);
        arc(vc, pose, radius - half, radius + half, segments, rgb, alpha, startAngle, sweep);
    }

    /**
     * Short strokes standing outward from a ring — the fringe that gives an element its cadence.
     *
     * <p>Density is the whole point: eight heavy ticks read as Earth, sixty-four fine ones as Light.
     */
    public static void radialTicks(VertexConsumer vc, Matrix4f pose, float radius, float length,
                                   float stroke, int count, int rgb, float alpha, float rotation) {
        if (count <= 0 || length <= 0.0f) return;
        float half = Math.max(MIN_HALF_WIDTH, stroke * 0.5f);
        float outer = radius + length;

        float delta = (float) (Math.PI * 2.0 / count);
        float cosD = (float) Math.cos(delta);
        float sinD = (float) Math.sin(delta);
        float c = (float) Math.cos(rotation);
        float s = (float) Math.sin(rotation);

        for (int i = 0; i < count; i++) {
            segment(vc, pose, c * radius, s * radius, c * outer, s * outer, half, rgb, alpha);
            float nc = c * cosD - s * sinD;
            s = c * sinD + s * cosD;
            c = nc;
        }
    }

    /**
     * One sigil from {@code SpellGlyphs}, placed on a ring.
     *
     * <p>Reads the sigil's stroke list as {@code {x1,y1,x2,y2, ...}} in -1..1 space and emits each
     * segment rotated, scaled and translated into place. Because a sigil is geometry rather than a
     * texture, the same sixteen marks compose into every circle in the game at any size or angle.
     */
    public static void glyph(VertexConsumer vc, Matrix4f pose, float[] strokes, float centerX, float centerY,
                             float scale, float rotation, float stroke, int rgb, float alpha) {
        if (strokes == null || strokes.length < 4 || scale <= 0.0f) return;
        float half = Math.max(MIN_HALF_WIDTH, stroke * 0.5f);
        float c = (float) Math.cos(rotation);
        float s = (float) Math.sin(rotation);

        for (int i = 0; i + 3 < strokes.length; i += 4) {
            float x1 = strokes[i] * scale;
            float y1 = strokes[i + 1] * scale;
            float x2 = strokes[i + 2] * scale;
            float y2 = strokes[i + 3] * scale;
            segment(vc, pose,
                    centerX + x1 * c - y1 * s, centerY + x1 * s + y1 * c,
                    centerX + x2 * c - y2 * s, centerY + x2 * s + y2 * c,
                    half, rgb, alpha);
        }
    }

    /**
     * A star polygon {@code {points/skip}} — the spell symbol at the heart of a circle.
     *
     * <p>{@code skip} is what makes two spells of one element distinguishable at a glance: a
     * {@code {12/5}} figure and a {@code {12/1}} dodecagon share a vertex count and look nothing alike.
     */
    public static void starPolygon(VertexConsumer vc, Matrix4f pose, int points, int skip, float radius,
                                   float stroke, int rgb, float alpha, float rotation) {
        if (points < 3 || radius <= 0.0f) return;
        int step = Math.max(1, Math.min(skip, points / 2));
        float half = Math.max(MIN_HALF_WIDTH, stroke * 0.5f);
        float delta = (float) (Math.PI * 2.0 / points);

        for (int i = 0; i < points; i++) {
            float a0 = rotation + delta * i;
            float a1 = rotation + delta * ((i + step) % points);
            segment(vc, pose,
                    (float) Math.cos(a0) * radius, (float) Math.sin(a0) * radius,
                    (float) Math.cos(a1) * radius, (float) Math.sin(a1) * radius,
                    half, rgb, alpha);
        }
    }

    /** Chords strung between evenly spaced points on a ring: the faceted lattice inside a circle. */
    public static void chordLattice(VertexConsumer vc, Matrix4f pose, float radius, int count,
                                    float stroke, int rgb, float alpha, float rotation) {
        if (count < 3) return;
        starPolygon(vc, pose, count, 2, radius, stroke, rgb, alpha, rotation);
    }

    /** A filled disc, walked as a fan of quads collapsed to triangles. The arcane core. */
    public static void disc(VertexConsumer vc, Matrix4f pose, float radius, int segments, int rgb, float alpha) {
        if (radius <= 0.0f || segments < 3) return;

        float delta = (float) (Math.PI * 2.0 / segments);
        float cosD = (float) Math.cos(delta);
        float sinD = (float) Math.sin(delta);
        float c = 1.0f;
        float s = 0.0f;

        for (int i = 0; i < segments; i++) {
            float nc = c * cosD - s * sinD;
            float ns = c * sinD + s * cosD;
            quad(vc, pose, 0.0f, 0.0f, c * radius, s * radius, nc * radius, ns * radius, 0.0f, 0.0f, rgb, alpha);
            c = nc;
            s = ns;
        }
    }

    /** A thick line between two points, as a quad offset along the segment's normal. */
    public static void segment(VertexConsumer vc, Matrix4f pose, float x1, float y1, float x2, float y2,
                               float halfWidth, int rgb, float alpha) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 1.0e-6f) return;

        float nx = -dy / length * halfWidth;
        float ny = dx / length * halfWidth;
        quad(vc, pose, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x2 - nx, y2 - ny, x2 + nx, y2 + ny, rgb, alpha);
    }

    private static void quad(VertexConsumer vc, Matrix4f pose,
                             float ax, float ay, float bx, float by,
                             float cx, float cy, float dx, float dy,
                             int rgb, float alpha) {
        int a = (int) (Math.max(0.0f, Math.min(1.0f, alpha)) * 255.0f);
        if (a <= 0) return;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        vc.vertex(pose, ax, ay, PLANE_Z).color(r, g, b, a).endVertex();
        vc.vertex(pose, bx, by, PLANE_Z).color(r, g, b, a).endVertex();
        vc.vertex(pose, cx, cy, PLANE_Z).color(r, g, b, a).endVertex();
        vc.vertex(pose, dx, dy, PLANE_Z).color(r, g, b, a).endVertex();
    }
}
