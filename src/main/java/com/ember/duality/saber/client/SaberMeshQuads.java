package com.ember.duality.saber.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.loading.json.raw.ModelProperties;
import software.bernie.geckolib.loading.json.raw.PolyMesh;

/**
 * Pure poly_mesh-to-degenerate-GeoCube converter for the Zero Sabers (Z Saber &amp; ZX Saber),
 * mirroring the proven {@code TridentMeshQuads} path against GeckoLib 4.8.4.
 *
 * <p>Format contract with {@code tools/saber/generate_saber_assets.py}:
 * <ul>
 *   <li>{@code positions}, {@code normals}, and {@code uvs} are flat arrays.</li>
 *   <li>Each {@code polys} entry is a triangle of three {@code [posIdx, normIdx, uvIdx]} triples.</li>
 *   <li>Positions are Bedrock 16ths in model space; UVs are texel coordinates against the texture size.</li>
 *   <li>X is mirrored ({@code internal = (-x/16, y/16, z/16)}) to match GeckoLib's cube space;
 *       the generator pre-reverses triangle winding once so geometric normals point outward.</li>
 * </ul>
 */
final class SaberMeshQuads {

    private SaberMeshQuads() {}

    static List<GeoCube> toDegenerateCubes(PolyMesh mesh, ModelProperties props) {
        if (mesh == null) {
            throw new IllegalStateException("SecretSaber: poly_mesh is absent — refusing cube fallback");
        }
        double[] positions = mesh.positions();
        double[] normals = mesh.normals();
        double[] uvs = mesh.uvs();
        double[][][] polys = mesh.polysUnion() == null ? null : mesh.polysUnion().union();
        if (positions == null || positions.length < 9) {
            throw new IllegalStateException("SecretSaber: poly_mesh carries fewer than three vertices ("
                    + length(positions) + " position floats)");
        }
        if (normals == null || normals.length < 3) {
            throw new IllegalStateException("SecretSaber: poly_mesh normals are absent");
        }
        if (uvs == null || uvs.length < 2) {
            throw new IllegalStateException("SecretSaber: poly_mesh uvs are absent");
        }
        if (polys == null || polys.length == 0) {
            throw new IllegalStateException("SecretSaber: poly_mesh has zero triangles");
        }
        float textureWidth = (float) props.textureWidth();
        float textureHeight = (float) props.textureHeight();
        int vertexCount = positions.length / 3;

        List<GeoCube> cubes = new ArrayList<>(polys.length);
        for (int t = 0; t < polys.length; t++) {
            double[][] triangle = polys[t];
            if (triangle.length != 3) {
                throw new IllegalStateException("SecretSaber: poly " + t + " has "
                        + triangle.length + " vertex entries, expected 3");
            }
            GeoVertex[] vertices = new GeoVertex[4];
            for (int j = 0; j < 3; j++) {
                double[] entry = triangle[j];
                if (entry.length != 3) {
                    throw new IllegalStateException("SecretSaber: poly " + t + " vertex " + j
                            + " has " + entry.length + " indices, expected [position, normal, uv]");
                }
                int positionIndex = (int) entry[0];
                int normalIndex = (int) entry[1];
                int uvIndex = (int) entry[2];
                if (positionIndex < 0 || positionIndex >= vertexCount) {
                    throw new IllegalStateException("SecretSaber: poly " + t + " vertex " + j
                            + " position index " + positionIndex + " outside 0.." + (vertexCount - 1));
                }
                if (normalIndex < 0 || 3 * normalIndex + 2 >= normals.length) {
                    throw new IllegalStateException("SecretSaber: poly " + t + " vertex " + j
                            + " normal index " + normalIndex + " outside normals array");
                }
                if (uvIndex < 0 || 2 * uvIndex + 1 >= uvs.length) {
                    throw new IllegalStateException("SecretSaber: poly " + t + " vertex " + j
                            + " uv index " + uvIndex + " outside uvs array");
                }
                float x = (float) (-positions[3 * positionIndex] / 16.0);
                float y = (float) (positions[3 * positionIndex + 1] / 16.0);
                float z = (float) (positions[3 * positionIndex + 2] / 16.0);
                float u = (float) (uvs[2 * uvIndex] / textureWidth);
                float v = (float) (uvs[2 * uvIndex + 1] / textureHeight);
                vertices[j] = new GeoVertex(new Vector3f(x, y, z), u, v);
            }
            vertices[3] = vertices[0];

            Vector3f a = vertices[0].position();
            Vector3f b = vertices[1].position();
            Vector3f c = vertices[2].position();
            Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
            if (normal.lengthSquared() < 1.0e-12f) {
                normal.set(0.0f, 1.0f, 0.0f);
            } else {
                normal.normalize();
            }

            Direction direction = Direction.getNearest(normal.x, normal.y, normal.z);
            GeoQuad quad = new GeoQuad(vertices, normal, direction);
            cubes.add(new GeoCube(new GeoQuad[] {quad}, Vec3.ZERO, Vec3.ZERO,
                    new Vec3(1.0, 1.0, 1.0), 0.0, false));
        }
        return cubes;
    }

    private static int length(double[] array) {
        return array == null ? 0 : array.length;
    }
}
