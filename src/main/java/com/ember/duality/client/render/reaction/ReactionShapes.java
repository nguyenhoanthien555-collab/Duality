package com.ember.duality.client.render.reaction;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Quad primitives for Duality's coded-geometry VFX: reactions, hazards, elemental auras, and
 * projectiles.
 *
 * <p>All new primitives and {@code *Single} variants emit single-winding quads (4 vertices per
 * quad) tailored for {@link ReactionRenderTypes#REACTION_GLOW} and
 * {@link ReactionRenderTypes#REACTION_DARK_CORE}, both of which use {@code NO_CULL} — cutting
 * vertex count in half. The legacy {@link #quad} / {@link #disc} / {@link #ring} / {@link #arc} /
 * {@link #sphereShell} / {@link #cylinderWall} methods retain double-sided emission solely for
 * out-of-scope callers that still bind {@code CULL} (such as {@code WardenDragonVfxRenderer}).
 *
 * <p>All shapes emit in the caller's local space around {@code (0, cy, 0)}. Camera-facing
 * billboards take the camera {@link Quaternionf} explicitly so they never collapse into flat
 * world-aligned walls.
 */
public final class ReactionShapes {

    private ReactionShapes() {}

    private static float clamp01(float v) {
        return Math.max(0.0f, Math.min(1.0f, v));
    }

    /** Deterministic pseudo-random value in {@code [-1, 1]} with zero allocations. */
    private static float hashSigned(int seed, int step) {
        int h = seed * 374761393 + step * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return ((h & 0xFFFF) / 32767.5f) - 1.0f;
    }

    // ------------------------------------------------------------------
    // Core quad emitters
    // ------------------------------------------------------------------

    /** Single-winding quad (half vertex cost for {@code NO_CULL} render types). */
    public static void quadSingle(PoseStack.Pose pose, VertexConsumer consumer,
                                  double x1, double y1, double z1,
                                  double x2, double y2, double z2,
                                  double x3, double y3, double z3,
                                  double x4, double y4, double z4,
                                  float red, float green, float blue, float alpha) {
        float a = clamp01(alpha);
        if (a <= 0.002f) return;
        float r = clamp01(red);
        float g = clamp01(green);
        float b = clamp01(blue);
        consumer.vertex(pose.pose(), (float) x1, (float) y1, (float) z1).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x2, (float) y2, (float) z2).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x3, (float) y3, (float) z3).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x4, (float) y4, (float) z4).color(r, g, b, a).endVertex();
    }

    /** Single-winding quad with per-vertex alpha for smooth gradients and feathering. */
    public static void quadSingleAlpha(PoseStack.Pose pose, VertexConsumer consumer,
                                       double x1, double y1, double z1, float a1,
                                       double x2, double y2, double z2, float a2,
                                       double x3, double y3, double z3, float a3,
                                       double x4, double y4, double z4, float a4,
                                       float red, float green, float blue) {
        float ca1 = clamp01(a1);
        float ca2 = clamp01(a2);
        float ca3 = clamp01(a3);
        float ca4 = clamp01(a4);
        if (ca1 <= 0.002f && ca2 <= 0.002f && ca3 <= 0.002f && ca4 <= 0.002f) return;
        float r = clamp01(red);
        float g = clamp01(green);
        float b = clamp01(blue);
        consumer.vertex(pose.pose(), (float) x1, (float) y1, (float) z1).color(r, g, b, ca1).endVertex();
        consumer.vertex(pose.pose(), (float) x2, (float) y2, (float) z2).color(r, g, b, ca2).endVertex();
        consumer.vertex(pose.pose(), (float) x3, (float) y3, (float) z3).color(r, g, b, ca3).endVertex();
        consumer.vertex(pose.pose(), (float) x4, (float) y4, (float) z4).color(r, g, b, ca4).endVertex();
    }

    /**
     * Double-sided quad kept for legacy callers whose render type still enables {@code CULL}
     * (e.g. {@code WardenDragonVfxRenderer}). Prefer {@link #quadSingle} for {@code NO_CULL}
     * render types like {@link ReactionRenderTypes#REACTION_GLOW}.
     */
    public static void quad(PoseStack.Pose pose, VertexConsumer consumer,
                            double x1, double y1, double z1,
                            double x2, double y2, double z2,
                            double x3, double y3, double z3,
                            double x4, double y4, double z4,
                            float red, float green, float blue, float alpha) {
        float a = clamp01(alpha);
        if (a <= 0.002f) return;
        float r = clamp01(red);
        float g = clamp01(green);
        float b = clamp01(blue);
        consumer.vertex(pose.pose(), (float) x1, (float) y1, (float) z1).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x2, (float) y2, (float) z2).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x3, (float) y3, (float) z3).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x4, (float) y4, (float) z4).color(r, g, b, a).endVertex();

        consumer.vertex(pose.pose(), (float) x4, (float) y4, (float) z4).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x3, (float) y3, (float) z3).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x2, (float) y2, (float) z2).color(r, g, b, a).endVertex();
        consumer.vertex(pose.pose(), (float) x1, (float) y1, (float) z1).color(r, g, b, a).endVertex();
    }

    // ------------------------------------------------------------------
    // Classic primitives (double-sided for CULL compatibility)
    // ------------------------------------------------------------------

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

    // ------------------------------------------------------------------
    // Single-winding NO_CULL primitives (half vertex cost)
    // ------------------------------------------------------------------

    /** Camera-facing billboard oriented by the active camera rotation quaternion. */
    public static void billboard(PoseStack.Pose pose, VertexConsumer consumer,
                                 Quaternionf cameraRotation, double cy, double size,
                                 float red, float green, float blue, float alpha) {
        Vector3f c0 = new Vector3f((float) -size, (float) -size, 0.0f).rotate(cameraRotation);
        Vector3f c1 = new Vector3f((float) size, (float) -size, 0.0f).rotate(cameraRotation);
        Vector3f c2 = new Vector3f((float) size, (float) size, 0.0f).rotate(cameraRotation);
        Vector3f c3 = new Vector3f((float) -size, (float) size, 0.0f).rotate(cameraRotation);
        quadSingle(pose, consumer,
                c0.x, cy + c0.y, c0.z,
                c1.x, cy + c1.y, c1.z,
                c2.x, cy + c2.y, c2.z,
                c3.x, cy + c3.y, c3.z,
                red, green, blue, alpha);
    }

    /** Fallback billboard aligned to local XY; prefer the {@link Quaternionf} overload. */
    public static void billboard(PoseStack.Pose pose, VertexConsumer consumer, double cy, double size,
                                 float red, float green, float blue, float alpha) {
        quadSingle(pose, consumer,
                -size, cy - size, 0.0,
                size, cy - size, 0.0,
                size, cy + size, 0.0,
                -size, cy + size, 0.0,
                red, green, blue, alpha);
    }

    /** Single-winding soft radial sphere shell fading gently toward poles to eliminate hotspots. */
    public static void sphereShellSingle(PoseStack.Pose pose, VertexConsumer consumer, double cy, double radius,
                                         int latBands, int lonBands,
                                         float red, float green, float blue, float alpha) {
        for (int lat = 0; lat < latBands; lat++) {
            double theta0 = Math.PI * lat / latBands;
            double theta1 = Math.PI * (lat + 1) / latBands;
            double y0 = cy + Math.cos(theta0) * radius;
            double y1 = cy + Math.cos(theta1) * radius;
            double ringR0 = Math.sin(theta0) * radius;
            double ringR1 = Math.sin(theta1) * radius;
            float a0 = alpha * (float) (0.30 + 0.70 * Math.sin(theta0));
            float a1 = alpha * (float) (0.30 + 0.70 * Math.sin(theta1));

            for (int lon = 0; lon < lonBands; lon++) {
                double phi0 = Math.PI * 2 * lon / lonBands;
                double phi1 = Math.PI * 2 * (lon + 1) / lonBands;
                double c0 = Math.cos(phi0);
                double s0 = Math.sin(phi0);
                double c1 = Math.cos(phi1);
                double s1 = Math.sin(phi1);
                quadSingleAlpha(pose, consumer,
                        c0 * ringR0, y0, s0 * ringR0, a0,
                        c1 * ringR0, y0, s1 * ringR0, a0,
                        c1 * ringR1, y1, s1 * ringR1, a1,
                        c0 * ringR1, y1, s0 * ringR1, a1,
                        red, green, blue);
            }
        }
    }

    /** Soft radial halo ring: gentle inner lip, bright crest at ~35%, zero-alpha outer feather. */
    public static void softHaloRing(PoseStack.Pose pose, VertexConsumer consumer, double y,
                                    double innerRadius, double outerRadius, int segments,
                                    float red, float green, float blue, float alpha) {
        double inner = Math.max(0.0, innerRadius);
        if (outerRadius <= inner || segments < 3) return;
        double peak = inner + (outerRadius - inner) * 0.35;
        float innerAlpha = alpha * 0.12f;

        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            double c0 = Math.cos(a0);
            double s0 = Math.sin(a0);
            double c1 = Math.cos(a1);
            double s1 = Math.sin(a1);

            quadSingleAlpha(pose, consumer,
                    c0 * inner, y, s0 * inner, innerAlpha,
                    c0 * peak, y, s0 * peak, alpha,
                    c1 * peak, y, s1 * peak, alpha,
                    c1 * inner, y, s1 * inner, innerAlpha,
                    red, green, blue);
            quadSingleAlpha(pose, consumer,
                    c0 * peak, y, s0 * peak, alpha,
                    c0 * outerRadius, y, s0 * outerRadius, 0.0f,
                    c1 * outerRadius, y, s1 * outerRadius, 0.0f,
                    c1 * peak, y, s1 * peak, alpha,
                    red, green, blue);
        }
    }

    /** Soft feathered disc: bright core fading smoothly to zero alpha at {@code radius}. */
    public static void softHaloDisc(PoseStack.Pose pose, VertexConsumer consumer, double y,
                                    double radius, int segments,
                                    float red, float green, float blue, float alpha) {
        if (radius <= 0.0 || segments < 3) return;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2 * i / segments;
            double a1 = Math.PI * 2 * (i + 1) / segments;
            quadSingleAlpha(pose, consumer,
                    0.0, y, 0.0, alpha,
                    Math.cos(a0) * radius, y, Math.sin(a0) * radius, 0.0f,
                    Math.cos(a1) * radius, y, Math.sin(a1) * radius, 0.0f,
                    0.0, y, 0.0, alpha,
                    red, green, blue);
        }
    }

    /**
     * Tapered curved crescent ribbon, tilted around local X by {@code tiltRad}. Both width and
     * alpha taper smoothly to zero at either tip via {@code sin(pi * u)}.
     */
    public static void curvedRibbon(PoseStack.Pose pose, VertexConsumer consumer, double cy,
                                    double radius, double maxWidth, double startAngle, double sweep,
                                    double tiltRad, int segments,
                                    float red, float green, float blue, float alpha) {
        if (segments < 2 || radius <= 0.0 || maxWidth <= 0.0) return;
        double cosT = Math.cos(tiltRad);
        double sinT = Math.sin(tiltRad);

        for (int i = 0; i < segments; i++) {
            double u0 = (double) i / segments;
            double u1 = (double) (i + 1) / segments;
            double t0 = Math.sin(Math.PI * u0);
            double t1 = Math.sin(Math.PI * u1);
            double w0 = maxWidth * 0.5 * t0;
            double w1 = maxWidth * 0.5 * t1;
            float a0 = alpha * (float) t0;
            float a1 = alpha * (float) t1;

            double ang0 = startAngle + sweep * u0;
            double ang1 = startAngle + sweep * u1;
            double c0 = Math.cos(ang0);
            double s0 = Math.sin(ang0);
            double c1 = Math.cos(ang1);
            double s1 = Math.sin(ang1);

            double x0i = c0 * (radius - w0);
            double z0i = s0 * (radius - w0);
            double x0o = c0 * (radius + w0);
            double z0o = s0 * (radius + w0);

            double x1i = c1 * (radius - w1);
            double z1i = s1 * (radius - w1);
            double x1o = c1 * (radius + w1);
            double z1o = s1 * (radius + w1);

            quadSingleAlpha(pose, consumer,
                    x0i, cy + z0i * sinT, z0i * cosT, a0,
                    x0o, cy + z0o * sinT, z0o * cosT, a0,
                    x1o, cy + z1o * sinT, z1o * cosT, a1,
                    x1i, cy + z1i * sinT, z1i * cosT, a1,
                    red, green, blue);
        }
    }

    /** Convenience crescent slash arc for blade/wind/water shears. */
    public static void crescentSlash(PoseStack.Pose pose, VertexConsumer consumer, double cy,
                                     double radius, double width, double angle, double tiltRad,
                                     int segments, float red, float green, float blue, float alpha) {
        curvedRibbon(pose, consumer, cy, radius, width, angle, Math.PI * 0.78, tiltRad,
                segments, red, green, blue, alpha);
    }

    /**
     * Segmented crackling bolt between two local-space points, rendered as crossed perpendicular
     * strips so it reads cleanly from every viewing angle. Deterministic via {@code seed}.
     */
    public static void jaggedArc(PoseStack.Pose pose, VertexConsumer consumer,
                                 double x0, double y0, double z0,
                                 double x1, double y1, double z1,
                                 double width, int segments, double jitter, int seed,
                                 float red, float green, float blue, float alpha) {
        if (segments < 1 || width <= 0.0) return;
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-5) return;

        double nx = dx / len;
        double ny = dy / len;
        double nz = dz / len;

        // Orthonormal basis perpendicular to the bolt axis.
        double refX = Math.abs(ny) > 0.9 ? 1.0 : 0.0;
        double refY = Math.abs(ny) > 0.9 ? 0.0 : 1.0;
        double refZ = 0.0;
        double rx = ny * refZ - nz * refY;
        double ry = nz * refX - nx * refZ;
        double rz = nx * refY - ny * refX;
        double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx /= rLen; ry /= rLen; rz /= rLen;

        double ux = ny * rz - nz * ry;
        double uy = nz * rx - nx * rz;
        double uz = nx * ry - ny * rx;

        double half = width * 0.5;
        double px = x0;
        double py = y0;
        double pz = z0;

        for (int i = 1; i <= segments; i++) {
            double t = (double) i / segments;
            double taper = i == segments ? 0.0 : Math.sin(Math.PI * t);
            double jR = hashSigned(seed, i * 2) * jitter * taper;
            double jU = hashSigned(seed, i * 2 + 1) * jitter * taper;

            double qx = x0 + dx * t + rx * jR + ux * jU;
            double qy = y0 + dy * t + ry * jR + uy * jU;
            double qz = z0 + dz * t + rz * jR + uz * jU;

            float segAlpha = alpha * (float) (0.65 + 0.35 * Math.sin(Math.PI * t));
            // Plane 1 (spread along right)
            quadSingle(pose, consumer,
                    px - rx * half, py - ry * half, pz - rz * half,
                    px + rx * half, py + ry * half, pz + rz * half,
                    qx + rx * half, qy + ry * half, qz + rz * half,
                    qx - rx * half, qy - ry * half, qz - rz * half,
                    red, green, blue, segAlpha);
            // Plane 2 (spread along up)
            quadSingle(pose, consumer,
                    px - ux * half, py - uy * half, pz - uz * half,
                    px + ux * half, py + uy * half, pz + uz * half,
                    qx + ux * half, qy + uy * half, qz + uz * half,
                    qx - ux * half, qy - uy * half, qz - uz * half,
                    red, green, blue, segAlpha * 0.85f);

            px = qx; py = qy; pz = qz;
        }
    }

    /** Crisp lightning bolt with a subtle whitened inner core wrapped in the primary arc. */
    public static void lightningBolt(PoseStack.Pose pose, VertexConsumer consumer,
                                     double x0, double y0, double z0,
                                     double x1, double y1, double z1,
                                     double width, int segments, double jitter, int seed,
                                     float red, float green, float blue, float alpha) {
        jaggedArc(pose, consumer, x0, y0, z0, x1, y1, z1, width, segments, jitter, seed,
                red, green, blue, alpha);
        jaggedArc(pose, consumer, x0, y0, z0, x1, y1, z1, width * 0.45, segments, jitter, seed,
                (red + 1.0f) * 0.5f, (green + 1.0f) * 0.5f, (blue + 1.0f) * 0.5f, alpha * 0.8f);
    }

    /** Faceted 3D crystal / diamond bipyramid with subtle per-face shading. */
    public static void bipyramid(PoseStack.Pose pose, VertexConsumer consumer,
                                 double cx, double cy, double cz,
                                 double radiusXZ, double halfHeight, int sides, double yawOffset,
                                 float red, float green, float blue, float alpha) {
        if (sides < 3 || radiusXZ <= 0.0 || halfHeight <= 0.0) return;
        for (int i = 0; i < sides; i++) {
            double a0 = yawOffset + Math.PI * 2 * i / sides;
            double a1 = yawOffset + Math.PI * 2 * (i + 1) / sides;
            double x0 = cx + Math.cos(a0) * radiusXZ;
            double z0 = cz + Math.sin(a0) * radiusXZ;
            double x1 = cx + Math.cos(a1) * radiusXZ;
            double z1 = cz + Math.sin(a1) * radiusXZ;

            float shade = 0.80f + 0.22f * (float) (0.5 + 0.5 * Math.cos(a0 + 0.8));
            quadSingle(pose, consumer,
                    cx, cy + halfHeight, cz,
                    x0, cy, z0,
                    x1, cy, z1,
                    cx, cy + halfHeight, cz,
                    red * shade, green * shade, blue * shade, alpha);

            float shadeLow = shade * 0.82f;
            quadSingle(pose, consumer,
                    cx, cy - halfHeight, cz,
                    x1, cy, z1,
                    x0, cy, z0,
                    cx, cy - halfHeight, cz,
                    red * shadeLow, green * shadeLow, blue * shadeLow, alpha * 0.92f);
        }
    }

    /** Oriented faceted crystal spike pointing along {@code (dirX, dirY, dirZ)}. */
    public static void crystalSpike(PoseStack.Pose pose, VertexConsumer consumer,
                                    double baseX, double baseY, double baseZ,
                                    double dirX, double dirY, double dirZ,
                                    double length, double radius, int sides,
                                    float red, float green, float blue, float alpha) {
        double dLen = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        if (dLen < 1.0e-5 || length <= 0.0 || radius <= 0.0 || sides < 3) return;
        double nx = dirX / dLen;
        double ny = dirY / dLen;
        double nz = dirZ / dLen;

        double refX = Math.abs(ny) > 0.9 ? 1.0 : 0.0;
        double refY = Math.abs(ny) > 0.9 ? 0.0 : 1.0;
        double refZ = 0.0;
        double rx = ny * refZ - nz * refY;
        double ry = nz * refX - nx * refZ;
        double rz = nx * refY - ny * refX;
        double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx /= rLen; ry /= rLen; rz /= rLen;

        double ux = ny * rz - nz * ry;
        double uy = nz * rx - nx * rz;
        double uz = nx * ry - ny * rx;

        double tipX = baseX + nx * length;
        double tipY = baseY + ny * length;
        double tipZ = baseZ + nz * length;

        double midX = baseX + nx * (length * 0.18);
        double midY = baseY + ny * (length * 0.18);
        double midZ = baseZ + nz * (length * 0.18);

        for (int i = 0; i < sides; i++) {
            double a0 = Math.PI * 2 * i / sides;
            double a1 = Math.PI * 2 * (i + 1) / sides;
            double c0 = Math.cos(a0) * radius;
            double s0 = Math.sin(a0) * radius;
            double c1 = Math.cos(a1) * radius;
            double s1 = Math.sin(a1) * radius;

            double vx0 = midX + rx * c0 + ux * s0;
            double vy0 = midY + ry * c0 + uy * s0;
            double vz0 = midZ + rz * c0 + uz * s0;
            double vx1 = midX + rx * c1 + ux * s1;
            double vy1 = midY + ry * c1 + uy * s1;
            double vz1 = midZ + rz * c1 + uz * s1;

            float shade = 0.78f + 0.24f * (float) (0.5 + 0.5 * Math.cos(a0 + 0.6));
            // Forward tapered blade
            quadSingle(pose, consumer,
                    tipX, tipY, tipZ,
                    vx0, vy0, vz0,
                    vx1, vy1, vz1,
                    tipX, tipY, tipZ,
                    red * shade, green * shade, blue * shade, alpha);
            // Short tapered base heel
            quadSingle(pose, consumer,
                    baseX, baseY, baseZ,
                    vx1, vy1, vz1,
                    vx0, vy0, vz0,
                    baseX, baseY, baseZ,
                    red * shade * 0.8f, green * shade * 0.8f, blue * shade * 0.8f, alpha * 0.85f);
        }
    }

    /** Delicate rising spiral ribbon tapering cleanly at both ends. */
    public static void helixRibbon(PoseStack.Pose pose, VertexConsumer consumer,
                                   double y0, double y1, double r0, double r1,
                                   double turns, double width, double startAngle, int segments,
                                   float red, float green, float blue, float alpha) {
        if (segments < 2 || width <= 0.0) return;
        double half = width * 0.5;
        for (int i = 0; i < segments; i++) {
            double u0 = (double) i / segments;
            double u1 = (double) (i + 1) / segments;
            double ang0 = startAngle + Math.PI * 2 * turns * u0;
            double ang1 = startAngle + Math.PI * 2 * turns * u1;
            double rad0 = r0 + (r1 - r0) * u0;
            double rad1 = r0 + (r1 - r0) * u1;
            double h0 = y0 + (y1 - y0) * u0;
            double h1 = y0 + (y1 - y0) * u1;

            float a0 = alpha * (float) Math.sin(Math.PI * u0);
            float a1 = alpha * (float) Math.sin(Math.PI * u1);

            double x0 = Math.cos(ang0) * rad0;
            double z0 = Math.sin(ang0) * rad0;
            double x1 = Math.cos(ang1) * rad1;
            double z1 = Math.sin(ang1) * rad1;

            quadSingleAlpha(pose, consumer,
                    x0, h0 - half, z0, a0,
                    x0, h0 + half, z0, a0,
                    x1, h1 + half, z1, a1,
                    x1, h1 - half, z1, a1,
                    red, green, blue);
        }
    }

    /** Radial burst of small sharp faceted spikes flying outward deterministically. */
    public static void shardBurst(PoseStack.Pose pose, VertexConsumer consumer,
                                  double cy, double reach, double shardLen, double shardWidth,
                                  int count, int seed,
                                  float red, float green, float blue, float alpha) {
        if (count < 1 || shardLen <= 0.0) return;
        for (int i = 0; i < count; i++) {
            double az = (Math.PI * 2 * i / count) + hashSigned(seed, i * 3) * 0.35;
            double el = hashSigned(seed, i * 3 + 1) * 0.65;
            double dx = Math.cos(az) * Math.cos(el);
            double dy = Math.sin(el);
            double dz = Math.sin(az) * Math.cos(el);
            double dist = reach * (0.72 + 0.28 * (hashSigned(seed, i * 3 + 2) * 0.5 + 0.5));
            crystalSpike(pose, consumer,
                    dx * dist, cy + dy * dist, dz * dist,
                    dx, dy, dz,
                    shardLen, shardWidth, 3,
                    red, green, blue, alpha);
        }
    }
}
