package com.ember.duality.client.v4;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

/**
 * Zero-allocation fast-path renderer for sculpted Duality v4 degenerate-triangle {@link GeoCube}s.
 *
 * <p>Standard GeckoLib {@code createVerticesOfQuad} allocates {@code Vector4f} instances per vertex
 * and transforms all 4 corners even when {@code v3 == v0}. This helper performs scalar matrix
 * transforms directly (0 heap allocations) and reuses the transformed {@code v0} for {@code v3},
 * cutting ~25% of vertex math and 100% of per-triangle GC churn across all v4 mobs, Dawn Seraph,
 * and Equinox Staff–Scythe.
 */
public final class V4FastCubeRenderer {

    private V4FastCubeRenderer() {}

    public static void renderCube(PoseStack poseStack, GeoCube cube, VertexConsumer buffer,
                                  int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        GeoQuad[] quads = cube.quads();
        if (quads == null || quads.length == 0) {
            return;
        }
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();

        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02();
        float m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22();
        float m30 = m.m30(), m31 = m.m31(), m32 = m.m32();

        float n00 = nm.m00(), n01 = nm.m01(), n02 = nm.m02();
        float n10 = nm.m10(), n11 = nm.m11(), n12 = nm.m12();
        float n20 = nm.m20(), n21 = nm.m21(), n22 = nm.m22();

        for (int q = 0; q < quads.length; q++) {
            GeoQuad quad = quads[q];
            if (quad == null) continue;
            GeoVertex[] verts = quad.vertices();
            if (verts == null || verts.length < 4) continue;

            Vector3f fn = quad.normal();
            SculptedNormals.Face smooth = fn instanceof SculptedNormals.Face face ? face : null;
            Vector3f first = smooth == null ? fn : smooth.a;
            float fx = first.x(), fy = first.y(), fz = first.z();
            float nx = n00 * fx + n10 * fy + n20 * fz;
            float ny = n01 * fx + n11 * fy + n21 * fz;
            float nz = n02 * fx + n12 * fy + n22 * fz;

            GeoVertex v0 = verts[0];
            Vector3f p0 = v0.position();
            float x0 = m00 * p0.x() + m10 * p0.y() + m20 * p0.z() + m30;
            float y0 = m01 * p0.x() + m11 * p0.y() + m21 * p0.z() + m31;
            float z0 = m02 * p0.x() + m12 * p0.y() + m22 * p0.z() + m32;
            buffer.vertex(x0, y0, z0, red, green, blue, alpha, v0.texU(), v0.texV(),
                    packedOverlay, packedLight, nx, ny, nz);

            GeoVertex v1 = verts[1];
            Vector3f p1 = v1.position();
            float x1 = m00 * p1.x() + m10 * p1.y() + m20 * p1.z() + m30;
            float y1 = m01 * p1.x() + m11 * p1.y() + m21 * p1.z() + m31;
            float z1 = m02 * p1.x() + m12 * p1.y() + m22 * p1.z() + m32;
            Vector3f n1 = smooth == null ? fn : smooth.b;
            buffer.vertex(x1, y1, z1, red, green, blue, alpha, v1.texU(), v1.texV(),
                    packedOverlay, packedLight,
                    smooth == null ? nx : n00 * n1.x + n10 * n1.y + n20 * n1.z,
                    smooth == null ? ny : n01 * n1.x + n11 * n1.y + n21 * n1.z,
                    smooth == null ? nz : n02 * n1.x + n12 * n1.y + n22 * n1.z);

            GeoVertex v2 = verts[2];
            Vector3f p2 = v2.position();
            float x2 = m00 * p2.x() + m10 * p2.y() + m20 * p2.z() + m30;
            float y2 = m01 * p2.x() + m11 * p2.y() + m21 * p2.z() + m31;
            float z2 = m02 * p2.x() + m12 * p2.y() + m22 * p2.z() + m32;
            Vector3f n2 = smooth == null ? fn : smooth.c;
            buffer.vertex(x2, y2, z2, red, green, blue, alpha, v2.texU(), v2.texV(),
                    packedOverlay, packedLight,
                    smooth == null ? nx : n00 * n2.x + n10 * n2.y + n20 * n2.z,
                    smooth == null ? ny : n01 * n2.x + n11 * n2.y + n21 * n2.z,
                    smooth == null ? nz : n02 * n2.x + n12 * n2.y + n22 * n2.z);

            // Reuse transformed v0 for degenerate triangle 4th vertex (v3 == v0 in V4MeshQuads)
            GeoVertex v3 = verts[3];
            if (v3 == v0) {
                buffer.vertex(x0, y0, z0, red, green, blue, alpha, v0.texU(), v0.texV(),
                        packedOverlay, packedLight, nx, ny, nz);
            } else {
                Vector3f p3 = v3.position();
                float x3 = m00 * p3.x() + m10 * p3.y() + m20 * p3.z() + m30;
                float y3 = m01 * p3.x() + m11 * p3.y() + m21 * p3.z() + m31;
                float z3 = m02 * p3.x() + m12 * p3.y() + m22 * p3.z() + m32;
                buffer.vertex(x3, y3, z3, red, green, blue, alpha, v3.texU(), v3.texV(),
                        packedOverlay, packedLight, nx, ny, nz);
            }
        }
    }
}
