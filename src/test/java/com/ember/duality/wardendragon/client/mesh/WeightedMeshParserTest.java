package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class WeightedMeshParserTest {
    private static final Path ROOT = Path.of("src/main/resources/assets/duality_warden_dragon");
    private static final Path MESH = ROOT.resolve(
            "weighted_mesh/entity/warden_dragon.weighted_mesh.json");
    private static final Path GEO = ROOT.resolve("geo/entity/warden_dragon.geo.json");
    private static final Path ATLAS = ROOT.resolve("textures/entity/warden_dragon.png");

    @Test
    void parsesBundledStageCompanion() throws IOException {
        WeightedMeshSnapshot snapshot = parse(Files.readString(MESH), 7);

        assertEquals(7, snapshot.generation());
        assertEquals(111, snapshot.mesh().boneCount());
        assertTrue(snapshot.productionActivated());
        assertFalse(snapshot.componentDigests().isEmpty());
        switch (snapshot.stage()) {
            // The bundled production companion is always "full"; the other two
            // stages only pin that the exact-vertex deduplication pass never
            // increases a count and leaves the triangle count untouched.
            case "representative" -> {
                assertTrue(snapshot.mesh().vertexCount() <= 32_208);
                assertEquals(46_854, snapshot.mesh().indexCount());
            }
            case "half" -> {
                assertTrue(snapshot.mesh().vertexCount() <= 162_190);
                assertEquals(236_520, snapshot.mesh().indexCount());
            }
            case "full" -> {
                // 259,086 raw packed vertices collapse to 172,019 unique ones;
                // the triangle indices are relabeled, never removed.
                assertEquals(172_019, snapshot.mesh().vertexCount());
                assertEquals(376_308, snapshot.mesh().indexCount());
                assertEquals(12_118_654L,
                        snapshot.mesh().packedPayloadBytes());
            }
            default -> throw new AssertionError(
                    "Unexpected bundled G1 stage " + snapshot.stage());
        }
    }

    @Test
    void objectRangesStayContiguousAndCoverTheDeduplicatedMesh()
            throws IOException {
        WeightedMeshSnapshot snapshot = parse(Files.readString(MESH), 7);

        // The deduplication collapses 87,067 raw vertices onto earlier vertices
        // of the same object, so each object's rebuilt vertex range must stay a
        // contiguous partition of the deduplicated vertex space - exactly the
        // property the frame diagnostic's per-object bounds depend on.
        int nextVertex = 0;
        int nextTriangle = 0;
        for (WeightedMeshSnapshot.ObjectRange range : snapshot.objectRanges()
                .values()) {
            assertEquals(nextVertex, range.vertexStart(),
                    "object vertex range must continue where the previous ended");
            assertTrue(range.vertexEnd() <= snapshot.mesh().vertexCount(),
                    "object vertex range must fit the deduplicated mesh");
            assertEquals(nextTriangle, range.triangleStart());
            assertTrue(range.triangleEnd() <= snapshot.mesh().indexCount() / 3);
            nextVertex = range.vertexEnd();
            nextTriangle = range.triangleEnd();
        }
        assertEquals(snapshot.mesh().vertexCount(), nextVertex,
                "object vertex ranges must cover every deduplicated vertex");
        assertEquals(snapshot.mesh().indexCount() / 3, nextTriangle,
                "object triangle ranges must cover every triangle");
    }

    @Test
    void rejectsTamperedPackedDataEvenWhenStructurallyValid() throws IOException {
        String json = Files.readString(MESH);
        String marker = "\"packed_vertices\":[";
        int valueStart = json.indexOf(marker);
        if (valueStart < 0) {
            throw new AssertionError("Bundled mesh has no packed vertex array");
        }
        valueStart += marker.length();
        int valueEnd = json.indexOf(',', valueStart);
        String tampered = json.substring(0, valueStart) + "-5.0"
                + json.substring(valueEnd);

        assertThrows(IllegalArgumentException.class,
                () -> parse(tampered, 1));
    }

    @Test
    void rejectsMismatchedGeoAtlasAndGeneration() throws IOException {
        String json = Files.readString(MESH);
        byte[] geo = Files.readAllBytes(GEO);
        byte[] atlas = Files.readAllBytes(ATLAS);
        geo[0] ^= 1;
        assertThrows(IllegalArgumentException.class,
                () -> WeightedMeshParser.parse(json, geo, atlas, 1));

        assertThrows(IllegalArgumentException.class,
                () -> parse(json, 0));
    }

    @Test
    void bundledSkeletonContractMatchesBundledGeo() {
        assertEquals(111,
                WardenDragonG1Skeleton.contract().parentByBone().size());
    }

    private static WeightedMeshSnapshot parse(String json, long generation)
            throws IOException {
        return WeightedMeshParser.parse(json, Files.readAllBytes(GEO),
                Files.readAllBytes(ATLAS), generation);
    }
}
