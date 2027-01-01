package com.ember.duality.client.v4;

import java.util.Arrays;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

/** Angle-weighted corner lighting. Adjacency is temporary and local to a single rigid bone. */
final class SculptedNormals {
    private static final float CREASE = 0.45f; // Keep folds sharper than ~63 degrees.
    private SculptedNormals() {}

    // GeoQuad carries a single face vector. Retain it for vanilla consumers and keep
    // corner vectors alongside it, including when the glow layer filters the quads.
    static final class Face extends Vector3f {
        final Vector3f a, b, c;

        Face(Vector3f normal, Vector3f a, Vector3f b, Vector3f c) {
            super(normal);
            this.a = a;
            this.b = b;
            this.c = c;
        }
    }

    static void bake(GeoQuad[] faces, double[][][] polys, int vertexCount) {
        int[] head = new int[vertexCount];
        Arrays.fill(head, -1);
        int[] next = new int[3 * faces.length];
        float[] weights = new float[next.length];
        for (int f = 0; f < faces.length; f++) {
            GeoVertex[] vertices = faces[f].vertices();
            for (int i = 0; i < 3; i++) {
                int index = (int) polys[f][i][0];
                int corner = f * 3 + i;
                next[corner] = head[index];
                head[index] = corner;
                Vector3f p = vertices[i].position();
                Vector3f u = new Vector3f(vertices[(i + 1) % 3].position()).sub(p);
                Vector3f v = new Vector3f(vertices[(i + 2) % 3].position()).sub(p);
                float dot = u.dot(v);
                weights[corner] = (float) Math.atan2(u.cross(v).length(), dot);
            }
        }
        for (int f = 0; f < faces.length; f++) {
            GeoQuad face = faces[f];
            Vector3f n = face.normal();
            Vector3f[] result = new Vector3f[3];
            boolean curved = false;
            for (int i = 0; i < 3; i++) {
                Vector3f sum = new Vector3f();
                for (int k = head[(int) polys[f][i][0]]; k >= 0; k = next[k]) {
                    Vector3f neighbor = faces[k / 3].normal();
                    if (n.dot(neighbor) >= CREASE) sum.fma(weights[k], neighbor);
                }
                result[i] = sum.lengthSquared() > 1e-10f ? sum.normalize() : n;
                curved |= n.dot(result[i]) < 0.9999f;
            }
            if (curved) {
                faces[f] = new GeoQuad(face.vertices(), new Face(n, result[0], result[1], result[2]), face.direction());
            }
        }
    }
}
