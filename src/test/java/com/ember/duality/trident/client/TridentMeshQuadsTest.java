package com.ember.duality.trident.client;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.loading.json.raw.ModelProperties;
import software.bernie.geckolib.loading.json.raw.PolysUnion;
import software.bernie.geckolib.loading.json.raw.PolyMesh;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The production poly_mesh-to-renderable conversion, exercised without booting Minecraft. The
 * contract under test is the one the exporter writes and GeckoLib's bytecode consumes: flat arrays,
 * triangles of {@code [position, normal, uv]} entries, Bedrock 16ths mirrored on x, texel UVs
 * against the declared texture size, one degenerate GeoCube per triangle.
 *
 * <p>The {@link ModelProperties} record's canonical constructor is spelled out here once; its
 * parameter order is the record's field order, and only the texture size and bounds slots carry
 * meaning for this conversion.
 */
@DisplayName("Trident poly_mesh conversion")
class TridentMeshQuadsTest {

    private static ModelProperties props() {
        return new ModelProperties(null, null, null, null, null, null, null, null, null, null,
                "geo.primordial_trident", null, 512.0, 512.0, 4.0, new double[] {0, 1.5, 0}, 4.0);
    }

    /** A one-triangle mesh: unit triangle in Bedrock 16ths, known UVs, identity normals. */
    private static PolyMesh mesh(double[] positions, double[] uvs, double[][][] polys) {
        double[] normals = {0, 1, 0, 0, 1, 0, 0, 1, 0};
        return new PolyMesh(Boolean.FALSE, normals, new PolysUnion(polys, PolysUnion.Type.TRI),
                positions, uvs);
    }

    private static final double[] POSITIONS = {
            // a triangle near the model origin, values chosen to expose the /16 and x mirror
            16.0, 32.0, 48.0,      // index 0 -> internal (-1, 2, 3)
            16.0, 32.0, 64.0,      // index 1 -> internal (-1, 2, 4)
            32.0, 32.0, 48.0,      // index 2 -> internal (-2, 2, 3)
    };
    private static final double[] UVS = {
            0.0, 0.0,              // index 0 -> (0, 0)
            512.0, 0.0,            // index 1 -> (1, 0)
            0.0, 512.0,            // index 2 -> (0, 1)
    };
    private static final double[][][] ONE_TRIANGLE = {
            {{0, 0, 0}, {1, 1, 1}, {2, 2, 2}},
    };

    // ----------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("one triangle becomes one degenerate GeoCube whose 4th vertex repeats the 1st")
    void triangleBecomesDegenerateCube() {
        List<GeoCube> cubes = TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, ONE_TRIANGLE), props());
        assertEquals(1, cubes.size(), "one triangle must become exactly one cube");
        GeoVertex[] vertices = cubes.get(0).quads()[0].vertices();
        assertEquals(4, vertices.length);
        assertEquals(vertices[0].position(), vertices[3].position(),
                "the 4th vertex must repeat the 1st - that is the whole degenerate-quad trick");
    }

    @Test
    @DisplayName("Bedrock 16ths convert to internal render units with the x mirror")
    void positionsConvertSixteenthsAndMirrorX() {
        GeoVertex[] vertices = TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, ONE_TRIANGLE), props()).get(0).quads()[0].vertices();
        // internal = (-x/16, y/16, z/16)
        assertEquals(-1.0f, vertices[0].position().x, 1.0e-5f);
        assertEquals(2.0f, vertices[0].position().y, 1.0e-5f);
        assertEquals(3.0f, vertices[0].position().z, 1.0e-5f);
        assertEquals(-2.0f, vertices[2].position().x, 1.0e-5f,
                "x negation is the mirror the default factory applies to cube corners");
    }

    @Test
    @DisplayName("texel UVs scale by the declared texture size")
    void uvsScaleByTextureSize() {
        GeoVertex[] vertices = TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, ONE_TRIANGLE), props()).get(0).quads()[0].vertices();
        assertEquals(0.0f, vertices[0].texU(), 1.0e-6f);
        assertEquals(0.0f, vertices[0].texV(), 1.0e-6f);
        assertEquals(1.0f, vertices[1].texU(), 1.0e-6f);
        assertEquals(1.0f, vertices[2].texV(), 1.0e-6f);
    }

    @Test
    @DisplayName("the flat-shaded normal is the internal-space cross product, normalized")
    void normalIsInternalCrossProduct() {
        // vertices[0]=(-1,2,3), [1]=(-1,2,4), [2]=(-2,2,3):
        // (b-a)=(0,0,1), (c-a)=(-1,0,0), cross = (0*0-1*0, 1*(-1)-0*0, 0-0) = (0,-1,0)
        var quad = TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, ONE_TRIANGLE), props()).get(0).quads()[0];
        assertEquals(0.0f, quad.normal().x, 1.0e-5f);
        assertEquals(-1.0f, quad.normal().y, 1.0e-5f);
        assertEquals(0.0f, quad.normal().z, 1.0e-5f);
    }

    @Test
    @DisplayName("an axis-aligned direction is derived from the normal, never null")
    void directionIsDerived() {
        var quad = TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, ONE_TRIANGLE), props()).get(0).quads()[0];
        assertNotNull(quad.direction(), "direction is unused at emission but must not be null");
    }

    // ---- fail-loud: everything that would silently render nothing throws ----

    @Test
    @DisplayName("a missing poly_mesh throws")
    void missingMeshThrows() {
        assertThrows(IllegalStateException.class,
                () -> TridentMeshQuads.toDegenerateCubes(null, props()));
    }

    @Test
    @DisplayName("fewer than three vertices throws")
    void tooFewPositionsThrows() {
        assertThrows(IllegalStateException.class, () -> TridentMeshQuads.toDegenerateCubes(
                mesh(new double[] {1, 2, 3, 4, 5}, UVS, ONE_TRIANGLE), props()));
    }

    @Test
    @DisplayName("zero triangles throws")
    void zeroPolysThrows() {
        assertThrows(IllegalStateException.class, () -> TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, new double[0][0][0]), props()));
    }

    @Test
    @DisplayName("a quad poly entry throws - the exporter emits triangles")
    void quadPolyThrows() {
        double[][][] polys = {{{0, 0, 0}, {1, 1, 1}, {2, 2, 2}, {0, 0, 0}}};
        assertThrows(IllegalStateException.class, () -> TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, polys), props()));
    }

    @Test
    @DisplayName("a malformed vertex entry throws")
    void malformedEntryThrows() {
        double[][][] polys = {{{0, 0}, {1, 1, 1}, {2, 2, 2}}};
        assertThrows(IllegalStateException.class, () -> TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, polys), props()));
    }

    @Test
    @DisplayName("out-of-range position, normal and uv indices each throw")
    void outOfRangeIndicesThrow() {
        double[][][] badPos = {{{3, 0, 0}, {1, 1, 1}, {2, 2, 2}}};
        assertThrows(IllegalStateException.class, () -> TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, badPos), props()));
        double[][][] badNormal = {{{0, 3, 0}, {1, 1, 1}, {2, 2, 2}}};
        assertThrows(IllegalStateException.class, () -> TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, badNormal), props()));
        double[][][] badUv = {{{0, 0, 3}, {1, 1, 1}, {2, 2, 2}}};
        assertThrows(IllegalStateException.class, () -> TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, badUv), props()));
    }

    @Test
    @DisplayName("absent normals throw - the exporter always emits them")
    void absentNormalsThrow() {
        PolyMesh noNormals = new PolyMesh(Boolean.FALSE, new double[0],
                new PolysUnion(ONE_TRIANGLE, PolysUnion.Type.TRI), POSITIONS, UVS);
        assertThrows(IllegalStateException.class,
                () -> TridentMeshQuads.toDegenerateCubes(noNormals, props()));
    }

    @Test
    @DisplayName("many triangles convert in order")
    void manyTrianglesConvert() {
        double[][][] polys = new double[64][][];
        for (int i = 0; i < 64; i++) {
            polys[i] = new double[][] {{0, 0, 0}, {1, 1, 1}, {2, 2, 2}};
        }
        List<GeoCube> cubes = TridentMeshQuads.toDegenerateCubes(
                mesh(POSITIONS, UVS, polys), props());
        assertEquals(64, cubes.size());
        assertTrue(cubes.stream().allMatch(c -> c.quads().length == 1));
    }
}
