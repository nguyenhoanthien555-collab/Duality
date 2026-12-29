package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import com.ember.duality.wardendragon.client.mesh.WeightedMeshParser;
import com.ember.duality.wardendragon.client.mesh.WeightedMeshSnapshot;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class WardenDragonG1ManifestTest {
    private static final Path MANIFEST = Path.of(
            "docs/WardenDragon/phase_g1_conversion_manifest.json");

    @Test
    void manifestPinsSourcesResourcesAndFullRuntimeContract()
            throws IOException {
        JsonObject manifest = JsonParser.parseString(Files.readString(MANIFEST,
                StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("duality.warden_dragon.phase_g1_conversion_manifest",
                manifest.get("schema").getAsString());
        assertEquals(1, manifest.get("version").getAsInt());
        assertEquals("SHA-256", manifest.get("hash_algorithm").getAsString());

        JsonArray sources = manifest.getAsJsonArray("source_provenance");
        assertEquals(2, sources.size());
        for (JsonElement source : sources) {
            JsonObject row = source.getAsJsonObject();
            assertTrue(row.get("bytes").getAsLong() > 0);
            assertEquals(64, row.get("sha256").getAsString().length());
        }

        JsonArray files = manifest.getAsJsonArray("repository_files");
        assertEquals(6, files.size());
        List<String> paths = new ArrayList<>();
        for (JsonElement element : files) {
            JsonObject row = element.getAsJsonObject();
            Path path = Path.of(row.get("path").getAsString());
            paths.add(path.toString().replace('\\', '/'));
            verify(row, path);
        }
        List<String> sorted = paths.stream().sorted().toList();
        assertEquals(sorted, paths, "manifest paths must remain sorted");

        JsonObject contract = manifest.getAsJsonObject("contracts");
        assertEquals("full", contract.get("stage").getAsString());
        assertTrue(contract.get("production_activated").getAsBoolean());
        assertEquals(76, contract.get("source_objects").getAsInt());
        assertEquals(53, contract.get("included_objects").getAsInt());
        assertEquals(80, contract.get("export_object_records").getAsInt());
        assertEquals(23, contract.get("excluded_helpers").getAsInt());
        assertEquals(9, contract.get("materials").getAsInt());
        assertEquals(111, contract.get("bones").getAsInt());
        assertEquals(WardenDragonTimings.all().size(),
                contract.get("animations").getAsInt());
        assertEquals(43, contract.get("animations").getAsInt());
        assertEquals(259_086, contract.get("vertices").getAsInt());
        assertEquals(172_019, contract.get("unique_vertices").getAsInt());
        assertEquals(125_436, contract.get("triangles").getAsInt());
        assertEquals(376_308,
                contract.get("submitted_vertices").getAsInt());
        assertEquals(8, contract.get("batches").getAsInt());

        Path meshPath = Path.of(files.get(5).getAsJsonObject()
                .get("path").getAsString());
        Path geoPath = Path.of(files.get(3).getAsJsonObject()
                .get("path").getAsString());
        Path atlasPath = Path.of(files.get(4).getAsJsonObject()
                .get("path").getAsString());
        WeightedMeshSnapshot snapshot = WeightedMeshParser.parse(
                Files.readString(meshPath, StandardCharsets.UTF_8),
                Files.readAllBytes(geoPath), Files.readAllBytes(atlasPath), 1);
        assertEquals("full", snapshot.stage());
        assertTrue(snapshot.productionActivated());
        assertEquals(80, snapshot.objectRanges().size());
        assertEquals(53, contract.get("included_objects").getAsInt());
        // The runtime mesh is the exact-vertex-deduplicated form of the file's
        // 259,086 packed vertices; triangles are relabeled, never removed.
        assertEquals(172_019, snapshot.mesh().vertexCount());
        assertEquals(125_436, snapshot.mesh().indexCount() / 3);
        assertEquals(contract.get("packed_payload_bytes").getAsLong(),
                snapshot.mesh().packedPayloadBytes());
        assertFalse(snapshot.objectRanges().keySet().stream()
                .anyMatch(name -> name.startsWith("SRC_")
                        || name.startsWith("REF_")));
    }

    private static void verify(JsonObject row, Path path) throws IOException {
        assertTrue(Files.isRegularFile(path), "missing manifest input " + path);
        byte[] bytes = readNormalized(path);
        assertEquals(row.get("bytes").getAsLong(), bytes.length,
                "byte count drift for " + path);
        assertEquals(row.get("sha256").getAsString(), sha256(bytes),
                "SHA-256 drift for " + path);
    }

    /** Normalizes CRLF -> LF for JSON text files so Windows git checkouts match LF manifest hashes. */
    private static byte[] readNormalized(Path path) throws IOException {
        byte[] raw = Files.readAllBytes(path);
        if (!path.toString().endsWith(".json")) {
            return raw;
        }
        String text = new String(raw, StandardCharsets.UTF_8).replace("\r\n", "\n");
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError("SHA-256 is required by Java", exception);
        }
    }
}
