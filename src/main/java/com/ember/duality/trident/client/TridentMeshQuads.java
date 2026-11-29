package com.ember.duality.trident.client;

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
 * The production poly_mesh-to-renderable conversion for the Primordial Trident - the same verified
 * degenerate-quad path the real-mesh POC proved against the pinned GeckoLib 4.8.4 jar, owned by the
 * trident package so production carries no dependency on the Warden Dragon POC.
 *
 * <p>THE TRICK (bytecode-verified for GeckoLib 4.8.4): {@code GeoRenderer.renderCube} translates to
 * the cube's pivot, rotates, translates away, then emits each quad's four {@link GeoVertex}
 * positions verbatim - it never reads {@code GeoCube.size()} for emission and never culls by
 * {@code GeoQuad.direction()}. A "cube" whose four vertices are three real triangle corners plus a
 * repeat of the first renders as that triangle through the completely stock path.
 *
 * <p>FORMAT CONTRACT with {@code PrimordialTrident/blender/pt_export_geckolib.py} (which inherits it
 * from the POC exporter that defined it, since GeckoLib parses {@code poly_mesh} but defines no
 * semantics for it):
 * <ul>
 *   <li>{@code positions}, {@code normals}, {@code uvs} are FLAT arrays - GeckoLib's
 *       {@code JsonUtil.jsonArrayToDoubleArray} reads {@code getAsDouble()} per element and nested
 *       {@code [x,y,z]} arrays throw in Gson</li>
 *   <li>each {@code polys} entry is one triangle of three vertex entries
 *       {@code [positionIndex, normalIndex, uvIndex]}</li>
 *   <li>positions are Bedrock 16ths in full model space (world-emitted geometry, not bone-local);
 *       UVs are texel coordinates against the declared texture size</li>
 * </ul>
 *
 * <p>THE COORDINATE MIRROR. The default factory's cube construction negates X of every position
 * ({@code internal = (-x/16, y/16, z/16)}); this class applies the identical negation, so the
 * exported model-space vertices land exactly where the Phase 1 Blender mesh authored them. The
 * exporter compensates by reversing triangle winding once, so the flat-shaded geometric normal
 * computed here still points outward.
 *
 * <p>Flat shading is the contract: {@code createVerticesOfQuad} submits one normal per quad, so the
 * Phase 1 mesh's silhouette reads through crisp facets - appropriate for an ancient forged weapon.
 * The source per-vertex normals are parsed and validated but not emitted, exactly as in the POC.
 *
 * <p>Pure class: no registry, resource manager or render-thread access, so the test suite exercises
 * the whole conversion without booting Minecraft.
 */
final class TridentMeshQuads {

    private TridentMeshQuads() {}

    /**
     * Converts one bone's poly mesh into one degenerate GeoCube per triangle.
     *
     * @throws IllegalStateException on anything that would silently render nothing: missing mesh,
     *         zero triangles, malformed poly entries, out-of-range indices. Fail-loud is the trident
     *         asset contract - a degraded model must never load quietly.
     */
    static List<GeoCube> toDegenerateCubes(PolyMesh mesh, ModelProperties props) {
        if (mesh == null) {
            throw new IllegalStateException("PrimordialTrident: poly_mesh is absent - the locked "
                    + "Phase 1 mesh is missing and no fallback may take its place");
        }
        double[] positions = mesh.positions();
        double[] normals = mesh.normals();
        double[] uvs = mesh.uvs();
        double[][][] polys = mesh.polysUnion() == null ? null : mesh.polysUnion().union();
        if (positions == null || positions.length < 9) {
            throw new IllegalStateException("PrimordialTrident: poly_mesh carries fewer than three "
                    + "vertices (" + length(positions) + " position floats)");
        }
        if (normals == null || normals.length < 3) {
            throw new IllegalStateException("PrimordialTrident: poly_mesh normals are absent");
        }
        if (polys == null || polys.length == 0) {
            throw new IllegalStateException("PrimordialTrident: poly_mesh has zero triangles - "
                    + "the mesh exported empty");
        }
        float textureWidth = (float) props.textureWidth();
        float textureHeight = (float) props.textureHeight();
        int vertexCount = positions.length / 3;

        List<GeoCube> cubes = new ArrayList<>(polys.length);
        for (int t = 0; t < polys.length; t++) {
            double[][] triangle = polys[t];
            if (triangle.length != 3) {
                throw new IllegalStateException("PrimordialTrident: poly " + t + " has "
                        + triangle.length + " vertex entries, expected 3 (the exporter emits triangles)");
            }
            GeoVertex[] vertices = new GeoVertex[4];
            for (int j = 0; j < 3; j++) {
                double[] entry = triangle[j];
                if (entry.length != 3) {
                    throw new IllegalStateException("PrimordialTrident: poly " + t + " vertex " + j
                            + " has " + entry.length + " indices, expected [position, normal, uv]");
                }
                int positionIndex = (int) entry[0];
                int normalIndex = (int) entry[1];
                int uvIndex = (int) entry[2];
                if (positionIndex < 0 || positionIndex >= vertexCount) {
                    throw new IllegalStateException("PrimordialTrident: poly " + t + " vertex " + j
                            + " position index " + positionIndex + " outside 0.." + (vertexCount - 1));
                }
                if (normalIndex < 0 || 3 * normalIndex + 2 >= normals.length) {
                    throw new IllegalStateException("PrimordialTrident: poly " + t + " vertex " + j
                            + " normal index " + normalIndex + " outside the normal array");
                }
                if (uvIndex < 0 || 2 * uvIndex + 1 >= uvs.length) {
                    throw new IllegalStateException("PrimordialTrident: poly " + t + " vertex " + j
                            + " uv index " + uvIndex + " outside the uv array");
                }
                // Bedrock 16ths -> internal render units, with the x mirror the default factory
                // applies to cube corners.
                float x = (float) (-positions[3 * positionIndex] / 16.0);
                float y = (float) (positions[3 * positionIndex + 1] / 16.0);
                float z = (float) (positions[3 * positionIndex + 2] / 16.0);
                float u = (float) (uvs[2 * uvIndex] / textureWidth);
                float v = (float) (uvs[2 * uvIndex + 1] / textureHeight);
                vertices[j] = new GeoVertex(new Vector3f(x, y, z), u, v);
            }
            // The stock quad emitter takes four vertices, so the triangle's first vertex repeats -
            // a degenerate quad that renders as the triangle itself.
            vertices[3] = vertices[0];

            // Flat-shade with the geometric normal, computed in the internal space so it matches the
            // mirrored positions; the exporter's reversed winding makes this the outward normal.
            Vector3f a = vertices[0].position();
            Vector3f b = vertices[1].position();
            Vector3f c = vertices[2].position();
            Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
            if (normal.lengthSquared() < 1.0e-12f) {
                normal.set(0.0f, 1.0f, 0.0f);
            } else {
                normal.normalize();
            }

            // Direction is unused at emission (no culling) but must not be null; pick the closest
            // axis for honesty.
            Direction direction = Direction.getNearest(normal.x, normal.y, normal.z);
            GeoQuad quad = new GeoQuad(vertices, normal, direction);
            // size (1,1,1) keeps RenderUtils.fixInvertedFlatCube - which flips normals when a size
            // component is zero - out of the way; size is never consulted for emission.
            cubes.add(new GeoCube(new GeoQuad[] {quad}, Vec3.ZERO, Vec3.ZERO,
                    new Vec3(1.0, 1.0, 1.0), 0.0, false));
        }
        return cubes;
    }

    private static int length(double[] array) {
        return array == null ? 0 : array.length;
    }
}
