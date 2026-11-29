package com.ember.duality.wardendragon.poc.client;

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
 * The conversion heart of the real-mesh POC: a parsed {@link PolyMesh}
 * becomes renderable {@link GeoCube}s, with no voxelization anywhere.
 *
 * <p>THE TRICK THIS CLASS EXPLOITS (verified against the pinned GeckoLib
 * 4.8.4 jar, see the audit): {@code GeoRenderer.renderCube} translates to
 * the cube's pivot, rotates, translates away, then emits each quad's four
 * {@link GeoVertex} positions verbatim - it never scales by, or even reads,
 * {@code GeoCube.size()} for emission, and it never culls by
 * {@code GeoQuad.direction()}. A "cube" whose four vertices are three real
 * triangle corners plus a repeat of the first is therefore rendered as that
 * triangle through the completely stock path. This class produces exactly
 * those degenerate quads, one per source triangle.
 *
 * <p>THE FORMAT CONTRACT with the exporter
 * ({@code WardenDragon/blender/wd_poc_mesh.py}, which invented it because
 * GeckoLib parses {@code poly_mesh} but defines no semantics for it):
 * <ul>
 *   <li>{@code positions}, {@code normals}, {@code uvs} are FLAT arrays -
 *       GeckoLib's {@code JsonUtil.jsonArrayToDoubleArray} calls
 *       {@code getAsDouble()} per element and a nested {@code [x,y,z]}
 *       array throws in Gson, so Bedrock-spec nesting cannot even load</li>
 *   <li>each {@code polys} entry is one triangle of three vertex entries,
 *       each entry being {@code [positionIndex, normalIndex, uvIndex]}</li>
 *   <li>positions are Bedrock 16ths in model space; UVs are texel
 *       coordinates against the declared texture size</li>
 * </ul>
 *
 * <p>THE COORDINATE MIRROR. {@code BakedModelFactory.Builtin.constructCube}
 * builds its corner base as {@code (-(origin.x + size.x)/16, origin.y/16,
 * origin.z/16)} - the internal render space is x-negated relative to the
 * .geo.json. This class applies the identical negation to every vertex
 * ({@code internal = (-x/16, y/16, z/16)}) so the POC horn lands exactly
 * where the production cube model's horn cubes land: same exporter axis
 * map, same mirror, same side.
 *
 * <p>KNOWN LIMITATION, deliberate for the POC: {@code createVerticesOfQuad}
 * submits ONE normal per quad, so every triangle is flat-shaded with its
 * geometric normal; the source mesh's smooth per-vertex normals are
 * faithfully parsed but cannot be emitted through this path. Per-vertex
 * normals need a render-side override (audit option E), not a data change.
 *
 * <p>Pure class: nothing here touches a registry, a resource manager or the
 * render thread, so the POC test suite exercises the whole conversion
 * without booting Minecraft.
 */
final class PolyMeshQuads {

    private PolyMeshQuads() {}

    /**
     * Converts one bone's poly mesh into one degenerate GeoCube per triangle.
     *
     * @throws IllegalStateException on anything that would silently render
     *         nothing: missing mesh, zero triangles, malformed poly entries,
     *         out-of-range indices. The POC's contract is fail-loud.
     */
    static List<GeoCube> toDegenerateCubes(PolyMesh mesh, ModelProperties props) {
        if (mesh == null) {
            throw new IllegalStateException("RealMeshPOC: poly_mesh is absent - the real mesh is missing and a cube fallback is not success");
        }
        double[] positions = mesh.positions();
        double[] uvs = mesh.uvs();
        double[][][] polys = mesh.polysUnion() == null ? null : mesh.polysUnion().union();
        if (positions == null || positions.length < 9) {
            throw new IllegalStateException("RealMeshPOC: poly_mesh carries fewer than three vertices (" + length(positions) + " position floats)");
        }
        if (polys == null || polys.length == 0) {
            throw new IllegalStateException("RealMeshPOC: poly_mesh has zero triangles - the horn exported empty");
        }
        float textureWidth = (float) props.textureWidth();
        float textureHeight = (float) props.textureHeight();
        int vertexCount = positions.length / 3;

        List<GeoCube> cubes = new ArrayList<>(polys.length);
        for (int t = 0; t < polys.length; t++) {
            double[][] triangle = polys[t];
            if (triangle.length != 3) {
                throw new IllegalStateException("RealMeshPOC: poly " + t + " has " + triangle.length + " vertex entries, expected 3 (this exporter emits triangles)");
            }
            GeoVertex[] vertices = new GeoVertex[4];
            for (int j = 0; j < 3; j++) {
                double[] entry = triangle[j];
                if (entry.length != 3) {
                    throw new IllegalStateException("RealMeshPOC: poly " + t + " vertex " + j + " has " + entry.length + " indices, expected [position, normal, uv]");
                }
                int positionIndex = (int) entry[0];
                int uvIndex = (int) entry[2];
                if (positionIndex < 0 || positionIndex >= vertexCount) {
                    throw new IllegalStateException("RealMeshPOC: poly " + t + " vertex " + j + " position index " + positionIndex + " outside 0.." + (vertexCount - 1));
                }
                if (uvIndex < 0 || 2 * uvIndex + 1 >= uvs.length) {
                    throw new IllegalStateException("RealMeshPOC: poly " + t + " vertex " + j + " uv index " + uvIndex + " outside the uv array");
                }
                // Bedrock 16ths -> internal render units, with the x mirror
                // BakedModelFactory.Builtin applies to cube corners.
                float x = (float) (-positions[3 * positionIndex] / 16.0);
                float y = (float) (positions[3 * positionIndex + 1] / 16.0);
                float z = (float) (positions[3 * positionIndex + 2] / 16.0);
                float u = (float) (uvs[2 * uvIndex] / textureWidth);
                float v = (float) (uvs[2 * uvIndex + 1] / textureHeight);
                vertices[j] = new GeoVertex(new Vector3f(x, y, z), u, v);
            }
            // The stock quad emitter takes four vertices, so the triangle's
            // first vertex repeats - a degenerate quad that renders as the
            // triangle itself.
            vertices[3] = vertices[0];

            // Flat-shade with the geometric normal, computed in the internal
            // space so it matches the mirrored positions.
            Vector3f a = vertices[0].position();
            Vector3f b = vertices[1].position();
            Vector3f c = vertices[2].position();
            Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
            if (normal.lengthSquared() < 1.0e-12f) {
                normal.set(0.0f, 1.0f, 0.0f);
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
