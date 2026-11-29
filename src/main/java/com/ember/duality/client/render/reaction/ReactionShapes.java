package com.ember.duality.client.render.reaction;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Quad primitives for the mod's coded reaction visuals, drawn additively through
 * {@link ReactionRenderTypes#REACTION_GLOW} - an untextured, full-bright, depth-tested
 * position-colour vertex path bound to the main render target, so reaction geometry occludes
 * behind terrain instead of glowing through it.
 *
 * <p><b>Why geometry instead of particles.</b> The reaction visuals are gameplay-critical
 * feedback, and the client's particle setting culls every non-forced particle when it is set to
 * Minimal ({@code LevelRenderer#addParticleInternal} returns {@code null} before the particle is
 * ever created). A quad drawn in the render pass is not a particle: it renders identically at
 * every setting, which is why every shape here is emitted as geometry and the particle palettes
 * are reduced to forced accents.
 *
 * <p>Every shape is emitted with both windings, because the reaction glow render type culls back
 * faces: a puddle seen from below, a storm column seen from inside, or a burst on the far side of
 * a hill must all still render. Additive blending makes the doubled faces read as glow, not as a
 * modelling error.
 *
 * <p>All shapes are emitted in the caller's local space: the caller translates the pose stack to
 * the shape's centre before calling, which is what keeps these helpers side-agnostic - the entity
 * renderers hand them a pose already positioned at the entity, and the world-space flash renderer
 * translates by the camera-relative offset itself.
 */
public final class ReactionShapes {

    private ReactionShapes() {}

    /**
     * One quad, emitted twice with opposite windings so it renders from both sides. The whole
     * library funnels through this - one place to get the vertex order and the double-sided rule
     * right.
     */
    public static void quad(PoseStack.Pose pose, VertexConsumer consumer,
                            double x1, double y1, double z1,
                            double x2, double y2, double z2,
                            double x3, double y3, double z3,
                            double x4, double y4, double z4,
                            float red, float green, float blue, float alpha) {
        consumer.vertex(pose.pose(), (float) x1, (float) y1, (float) z1).color(red, green, blue, alpha).endVertex();
        consumer.vertex(pose.pose(), (float) x2, (float) y2, (float) z2).color(red, green, blue, alpha).endVertex();
        consumer.vertex(pose.pose(), (float) x3, (float) y3, (float) z3).color(red, green, blue, alpha).endVertex();
        consumer.vertex(pose.pose(), (float) x4, (float) y4, (float) z4).color(red, green, blue, alpha).endVertex();

        consumer.vertex(pose.pose(), (float) x4, (float) y4, (float) z4).color(red, green, blue, alpha).endVertex();
        consumer.vertex(pose.pose(), (float) x3, (float) y3, (float) z3).color(red, green, blue, alpha).endVertex();
        consumer.vertex(pose.pose(), (float) x2, (float) y2, (float) z2).color(red, green, blue, alpha).endVertex();
        consumer.vertex(pose.pose(), (float) x1, (float) y1, (float) z1).color(red, green, blue, alpha).endVertex();
    }

    /**
     * A filled flat disc on the local XZ plane at height {@code y}, built as wedges from the
     * centre so the fan works under the QUADS mode of the lightning render type.
     */
    public static void disc(PoseStack.Pose pose, VertexConsumer consumer, double y, double radius,
                            int segments, float red, float green, float blue, float alpha) {
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            quad(pose, consumer,
                    0.0, y, 0.0,
                    Math.cos(a0) * radius, y, Math.sin(a0) * radius,
                    Math.cos(a1) * radius, y, Math.sin(a1) * radius,
                    0.0, y, 0.0,
                    red, green, blue, alpha);
        }
    }

    /**
     * A flat ring band on the local XZ plane at height {@code y}, between {@code innerRadius} and
     * {@code outerRadius}. The shockwave of an instant reaction and the telegraph edge of a
     * hazard's reach are both this shape.
     */
    public static void ring(PoseStack.Pose pose, VertexConsumer consumer, double y,
                            double innerRadius, double outerRadius, int segments,
                            float red, float green, float blue, float alpha) {
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            quad(pose, consumer,
                    Math.cos(a0) * innerRadius, y, Math.sin(a0) * innerRadius,
                    Math.cos(a0) * outerRadius, y, Math.sin(a0) * outerRadius,
                    Math.cos(a1) * outerRadius, y, Math.sin(a1) * outerRadius,
                    Math.cos(a1) * innerRadius, y, Math.sin(a1) * innerRadius,
                    red, green, blue, alpha);
        }
    }

    /**
     * A partial ring band sweeping {@code sweep} radians from {@code startAngle} - the moving arc
     * that makes a storm cell's column read as spinning rather than standing.
     */
    public static void arc(PoseStack.Pose pose, VertexConsumer consumer, double y, double radius,
                           double thickness, double startAngle, double sweep, int segments,
                           float red, float green, float blue, float alpha) {
        for (int i = 0; i < segments; i++) {
            double a0 = startAngle + sweep * i / segments;
            double a1 = startAngle + sweep * (i + 1) / segments;
            quad(pose, consumer,
                    Math.cos(a0) * (radius - thickness), y, Math.sin(a0) * (radius - thickness),
                    Math.cos(a0) * radius, y, Math.sin(a0) * radius,
                    Math.cos(a1) * radius, y, Math.sin(a1) * radius,
                    Math.cos(a1) * (radius - thickness), y, Math.sin(a1) * (radius - thickness),
                    red, green, blue, alpha);
        }
    }

    /**
     * A sphere shell centred at {@code (0, cy, 0)}, built as latitude/longitude quads. The polar
     * caps collapse to degenerate quads, which is harmless under additive blending.
     */
    public static void sphereShell(PoseStack.Pose pose, VertexConsumer consumer, double cy, double radius,
                                   int latBands, int lonBands,
                                   float red, float green, float blue, float alpha) {
        for (int lat = 0; lat < latBands; lat++) {
            double theta0 = Math.PI * lat / latBands;
            double theta1 = Math.PI * (lat + 1) / latBands;
            double y0 = cy + Math.cos(theta0) * radius;
            double y1 = cy + Math.cos(theta1) * radius;
            double ringR0 = Math.sin(theta0) * radius;
            double ringR1 = Math.sin(theta1) * radius;

            for (int lon = 0; lon < lonBands; lon++) {
                double phi0 = Math.PI * 2 * lon / lonBands;
                double phi1 = Math.PI * 2 * (lon + 1) / lonBands;
                quad(pose, consumer,
                        Math.cos(phi0) * ringR0, y0, Math.sin(phi0) * ringR0,
                        Math.cos(phi1) * ringR0, y0, Math.sin(phi1) * ringR0,
                        Math.cos(phi1) * ringR1, y1, Math.sin(phi1) * ringR1,
                        Math.cos(phi0) * ringR1, y1, Math.sin(phi0) * ringR1,
                        red, green, blue, alpha);
            }
        }
    }

    /**
     * A vertical cylinder wall between heights {@code y0} and {@code y1} - the storm cell's
     * restless column and the vapor cloud's containing wall.
     */
    public static void cylinderWall(PoseStack.Pose pose, VertexConsumer consumer, double y0, double y1,
                                    double radius, int segments,
                                    float red, float green, float blue, float alpha) {
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            quad(pose, consumer,
                    Math.cos(a0) * radius, y0, Math.sin(a0) * radius,
                    Math.cos(a0) * radius, y1, Math.sin(a0) * radius,
                    Math.cos(a1) * radius, y1, Math.sin(a1) * radius,
                    Math.cos(a1) * radius, y0, Math.sin(a1) * radius,
                    red, green, blue, alpha);
        }
    }

    /**
     * A camera-facing square centred at {@code (0, cy, 0)} in the local XY plane. Both render
     * paths that use this library - the entity render pass and the level render stage - hand over
     * pose stacks that already carry the camera rotation, so a quad laid in XY faces the viewer
     * without any billboarding math.
     */
    public static void billboard(PoseStack.Pose pose, VertexConsumer consumer, double cy, double size,
                                 float red, float green, float blue, float alpha) {
        quad(pose, consumer,
                -size, cy - size, 0.0,
                size, cy - size, 0.0,
                size, cy + size, 0.0,
                -size, cy + size, 0.0,
                red, green, blue, alpha);
    }
}
