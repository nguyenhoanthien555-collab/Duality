package com.ember.duality.wardendragon.poc2.client;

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
 * The conversion heart of the complexity POC: a parsed {@link PolyMesh}
 * becomes renderable {@link GeoCube}s with SMOOTH normals, for multiple
 * meshes across multiple bones.
 *
 * <p>Same degenerate-quad trick as POC1's {@code PolyMeshQuads} (one GeoCube
 * per triangle, 4th vertex repeats the 1st, stock render path, no
 * voxelization anywhere), with the one upgrade this POC exists to prove:
 * <em>the quad normal is the NORMALIZED AVERAGE of the triangle's three
 * per-vertex normals</em>, not the flat geometric cross product. Two
 * neighbouring triangles sharing a smooth surface therefore emit
 * near-identical normals, and the entity shades smoothly across the seam
 * instead of faceting - which is exactly what "the real model must not
 * become visibly faceted merely because it entered Minecraft" demands.
 * (The stock emitter submits one normal per quad, so averaging the vertex
 * normals is the closest a quad-level emitter can get to smooth shading;
 * true per-vertex normals need the audit's render-side layer E.)
 *
 * <p>FORMAT CONTRACT with the exporter
 * ({@code WardenDragon/blender/wd_poc2_mesh.py}), identical to POC1 except
 * where noted: flat double arrays; polys as [tri] of [entry] of
 * [positionIndex, normalIndex, uvIndex] where normal and uv indices EQUAL
 * the position index (per-bone vertex duplication); positions in Bedrock
 * 16ths with the y-up axis map; UVs in texels against the declared texture
 * size, constrained to the mesh's material region of the shared atlas.
 *
 * <p>THE COORDINATE MIRROR: {@code internal = (-x/16, y/16, z/16)} - the
 * same negation {@code BakedModelFactory.Builtin.constructCube} applies to
 * cube corners, so POC2 geometry lands exactly where the production cube
 * model's cubes land. The exporter's mirrored right-side copy arrives with
 * x already negated in armature space; after this mirror it renders at the
 * x-flipped position with x-flipped normals - the correct right side.
 *
 * <p>Pure class: no registry, no resource manager, no render thread - the
 * POC test suite exercises the whole conversion without booting Minecraft.
 */
final class SmoothMeshQuads {

    private SmoothMeshQuads() {}

    /**
     * Converts one bone's poly mesh into one degenerate GeoCube per
     * triangle, smooth-shaded.
     *
     * @param boneName the bone being converted, for fail-loud messages
     * @param meshMustExist whether a missing poly_mesh on this bone is an
     *        error (a bone {@link RealMeshMultiPocModelFactory} expects to
     *        carry geometry) or fine (an ancestor chain bone)
     * @throws IllegalStateException on anything that would silently render
     *         nothing or degrade: missing mesh, zero triangles, malformed
     *         entries, out-of-range indices, degenerate normals
     */
    static List<GeoCube> toSmoothCubes(PolyMesh mesh, ModelProperties props,
            String boneName, boolean meshMustExist) {
        if (mesh == null) {
            if (meshMustExist) {
                throw new IllegalStateException("RealMeshMultiPOC: bone '" + boneName
                        + "' has no poly_mesh - the real mesh is missing and a cube "
                        + "fallback is not success");
            }
            return List.of();
        }
        double[] positions = mesh.positions();
        double[] normals = mesh.normals();
        double[] uvs = mesh.uvs();
        double[][][] polys = mesh.polysUnion() == null ? null : mesh.polysUnion().union();
        if (positions == null || positions.length < 9) {
            throw new IllegalStateException("RealMeshMultiPOC: bone '" + boneName
                    + "' poly_mesh carries fewer than three vertices ("
                    + length(positions) + " position floats)");
        }
        if (normals == null || normals.length < positions.length) {
            throw new IllegalStateException("RealMeshMultiPOC: bone '" + boneName
                    + "' poly_mesh has no per-vertex normals - smooth shading cannot "
                    + "be proven without them");
        }
        if (polys == null || polys.length == 0) {
            throw new IllegalStateException("RealMeshMultiPOC: bone '" + boneName
                    + "' poly_mesh has zero triangles - the mesh exported empty");
        }
        float textureWidth = (float) props.textureWidth();
        float textureHeight = (float) props.textureHeight();
        int vertexCount = positions.length / 3;

        List<GeoCube> cubes = new ArrayList<>(polys.length);
        for (int t = 0; t < polys.length; t++) {
            double[][] triangle = polys[t];
            if (triangle.length != 3) {
                throw new IllegalStateException("RealMeshMultiPOC: bone '" + boneName
                        + "' poly " + t + " has " + triangle.length + " vertex entries, "
                        + "expected 3 (this exporter emits triangles)");
            }
            GeoVertex[] vertices = new GeoVertex[4];
            Vector3f smoothNormal = new Vector3f();
            for (int j = 0; j < 3; j++) {
                double[] entry = triangle[j];
                if (entry.length != 3) {
                    throw new IllegalStateException("RealMeshMultiPOC: bone '" + boneName
                            + "' poly " + t + " vertex " + j + " has " + entry.length
                            + " indices, expected [position, normal, uv]");
                }
                int positionIndex = (int) entry[0];
                int uvIndex = (int) entry[2];
                if (positionIndex < 0 || positionIndex >= vertexCount) {
                    throw new IllegalStateException("RealMeshMultiPOC: bone '" + boneName
                            + "' poly " + t + " vertex " + j + " position index "
                            + positionIndex + " outside 0.." + (vertexCount - 1));
                }
                if (uvIndex < 0 || 2 * uvIndex + 1 >= uvs.length) {
                    throw new IllegalStateException("RealMeshMultiPOC: bone '" + boneName
                            + "' poly " + t + " vertex " + j + " uv index " + uvIndex
                            + " outside the uv array");
                }
                // Bedrock 16ths -> internal render units, with the x mirror
                // BakedModelFactory.Builtin applies to cube corners.
                float x = (float) (-positions[3 * positionIndex] / 16.0);
                float y = (float) (positions[3 * positionIndex + 1] / 16.0);
                float z = (float) (positions[3 * positionIndex + 2] / 16.0);
                float u = (float) (uvs[2 * uvIndex] / textureWidth);
                float v = (float) (uvs[2 * uvIndex + 1] / textureHeight);
                vertices[j] = new GeoVertex(new Vector3f(x, y, z), u, v);

                // The exporter emits per-vertex normals in the SAME
                // armature-space axis map as positions; apply the same
                // internal-space mirror (x negated) and accumulate.
                smoothNormal.add(
                        (float) -normals[3 * positionIndex],
                        (float) normals[3 * positionIndex + 1],
                        (float) normals[3 * positionIndex + 2]);
            }
            // The stock quad emitter takes four vertices, so the triangle's
            // first vertex repeats - a degenerate quad that renders as the
            // triangle itself.
            vertices[3] = vertices[0];

            // SMOOTH normal: the normalized average of the three vertex
            // normals. (Fall back to the geometric normal only for a
            // zero-length average, which the exporter never emits.)
            Vector3f normal = new Vector3f(smoothNormal);
            if (normal.lengthSquared() < 1.0e-12f) {
                Vector3f a = vertices[0].position();
                Vector3f b = vertices[1].position();
                Vector3f c = vertices[2].position();
                normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
                if (normal.lengthSquared() < 1.0e-12f) {
                    normal.set(0.0f, 1.0f, 0.0f);
                } else {
                    normal.normalize();
                }
            } else {
                normal.normalize();
            }

            // Direction is unused at emission (no culling) but must not be
            // null; pick the closest axis for honesty.
            Direction direction = Direction.getNearest(normal.x, normal.y, normal.z);
            GeoQuad quad = new GeoQuad(vertices, normal, direction);
            // size (1,1,1) keeps RenderUtils.fixInvertedFlatCube - which
            // flips normals when a size component is zero - out of the way;
            // size is never consulted for emission.
            cubes.add(new GeoCube(new GeoQuad[] {quad}, Vec3.ZERO, Vec3.ZERO,
                    new Vec3(1.0, 1.0, 1.0), 0.0, false));
        }
        return cubes;
    }

    private static int length(double[] array) {
        return array == null ? 0 : array.length;
    }
}
