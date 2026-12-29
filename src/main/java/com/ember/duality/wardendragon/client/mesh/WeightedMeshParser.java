package com.ember.duality.wardendragon.client.mesh;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Strict parser for the generated Warden Dragon weighted-mesh companion. */
public final class WeightedMeshParser {
    private static final String FORMAT =
            "duality_warden_dragon.weighted_mesh.v1";
    private static final Set<String> STAGES = Set.of("representative", "half", "full");
    private static final List<String> FAMILIES = List.of("Stone", "Sculk", "Gold",
            "Crystal", "Horn", "Claw", "Spike", "Body", "Core");

    public static final String VERIFY_DIGESTS_PROPERTY =
            "duality.wardenDragon.verifyMeshDigests";

    private WeightedMeshParser() {}

    public static WeightedMeshSnapshot parse(String json, byte[] geoBytes,
            byte[] atlasBytes, long generation) {
        return parse(json, geoBytes, atlasBytes, generation, true);
    }

    public static WeightedMeshSnapshot parse(String json, byte[] geoBytes,
            byte[] atlasBytes, long generation, boolean verifyComponentDigests) {
        if (json == null || json.isBlank()) {
            throw invalid("companion JSON is empty");
        }
        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException exception) {
            throw invalid("companion is not a JSON object", exception);
        }
        requireExactKeys(root, Set.of("atlas", "bones", "contract_notes",
                "coordinate_contract", "counts", "digests", "format_version",
                "influence_spans", "materials", "metadata", "object_census",
                "objects", "packed_influences", "packed_layout",
                "packed_triangles", "packed_vertices", "rest_bind_validation",
                "source_normal_alignment_audit", "sources"), "root");
        requireText(root, "format_version", FORMAT);
        JsonObject metadata = object(root, "metadata");
        String stage = string(metadata, "stage");
        if (!STAGES.contains(stage)) {
            throw invalid("unsupported stage '" + stage + "'");
        }
        boolean productionActivated = bool(metadata, "production_activated");
        if (productionActivated && !"full".equals(stage)) {
            throw invalid("only a full companion may claim production activation");
        }
        if (!bool(metadata, "deterministic")) {
            throw invalid("companion is not marked deterministic");
        }
        validateLayout(object(root, "packed_layout"));
        JsonObject digests = object(root, "digests");
        validateDigest(digests, "geo_sha256", geoBytes);
        validateDigest(digests, "texture_sha256", atlasBytes);

        JsonArray census = array(root, "object_census");
        validateCensus(census, stage);
        JsonArray bones = array(root, "bones");
        BoneData boneData = validateBones(bones);
        JsonArray materials = array(root, "materials");
        validateMaterials(materials);
        JsonArray objects = array(root, "objects");

        float[] vertices = floats(array(root, "packed_vertices"), "packed_vertices");
        int[] spans = integers(array(root, "influence_spans"), "influence_spans");
        NumberArrays influences = influences(array(root, "packed_influences"));
        int[] triangles = integers(array(root, "packed_triangles"), "packed_triangles");
        if (verifyComponentDigests) {
            validateComponentDigest(digests, "census", census);
            validateComponentDigest(digests, "bones", bones);
            validateComponentDigest(digests, "materials", materials);
            validateComponentDigest(digests, "objects", objects);
            validateComponentDigest(digests, "vertices", array(root, "packed_vertices"));
            validateComponentDigest(digests, "influence_spans", array(root, "influence_spans"));
            validateComponentDigest(digests, "influences", array(root, "packed_influences"));
            validateComponentDigest(digests, "triangles", array(root, "packed_triangles"));
        }
        return assemble(root, stage, productionActivated, census, objects,
                boneData, vertices, spans, influences, triangles, digests,
                geoBytes, atlasBytes, generation);
    }

    private static WeightedMeshSnapshot assemble(JsonObject root, String stage,
            boolean productionActivated, JsonArray census, JsonArray objects,
            BoneData bones, float[] vertices,
            int[] spans, NumberArrays influences, int[] triangles,
            JsonObject digests, byte[] geoBytes, byte[] atlasBytes, long generation) {
        if (vertices.length % 11 != 0 || spans.length % 2 != 0
                || triangles.length % 7 != 0) {
            throw invalid("packed array length does not match declared stride");
        }
        int vertexCount = vertices.length / 11;
        int triangleCount = triangles.length / 7;
        if (spans.length / 2 != vertexCount) {
            throw invalid("one influence span is required per packed vertex");
        }
        float[] positions = new float[vertexCount * 3];
        float[] normals = new float[vertexCount * 3];
        float[] uvs = new float[vertexCount * 2];
        int[] offsets = new int[vertexCount + 1];
        Set<Integer> includedObjects = includedProductionObjectIndices(census);
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            int packed = vertex * 11;
            System.arraycopy(vertices, packed, positions, vertex * 3, 3);
            System.arraycopy(vertices, packed + 3, normals, vertex * 3, 3);
            uvs[vertex * 2] = vertices[packed + 6];
            uvs[vertex * 2 + 1] = vertices[packed + 7];
            requireIntegerFloat(vertices[packed + 8], "source vertex", vertex);
            requireIntegerFloat(vertices[packed + 9], "source loop", vertex);
            int object = requireIntegerFloat(vertices[packed + 10],
                    "source object", vertex);
            if (!includedObjects.contains(object)) {
                throw invalid("vertex " + vertex + " references excluded object " + object);
            }
            int span = vertex * 2;
            int start = spans[span];
            int count = spans[span + 1];
            if (start < 0 || count < 1 || count > 8
                    || start + count > influences.weights.length) {
                throw invalid("invalid influence span for vertex " + vertex);
            }
            offsets[vertex] = start;
            if (vertex > 0 && offsets[vertex] != offsets[vertex - 1]
                    + spans[span - 1]) {
                throw invalid("influence spans are not contiguous at vertex " + vertex);
            }
        }
        offsets[vertexCount] = influences.weights.length;
        int[] indices = new int[triangleCount * 3];
        for (int triangle = 0; triangle < triangleCount; triangle++) {
            int packed = triangle * 7;
            System.arraycopy(triangles, packed, indices, triangle * 3, 3);
            int object = triangles[packed + 3];
            int material = triangles[packed + 4];
            int mirror = triangles[packed + 6];
            if (!includedObjects.contains(object) || material < 0 || material >= 9
                    || triangles[packed + 5] < 0 || (mirror != 0 && mirror != 1)) {
                throw invalid("invalid provenance for triangle " + triangle);
            }
        }
        validateObjectRanges(objects, vertexCount, influences.weights.length,
                triangleCount, includedObjects);
        validateCounts(object(root, "counts"), stage, census.size(), objects.size(),
                bones.names.length, vertexCount, influences.weights.length, triangleCount);
        validateRestContract(object(root, "rest_bind_validation"), bones);
        Deduplication deduplicated = deduplicate(positions, normals, uvs, indices,
                offsets, influences.bones, influences.weights, objects);
        WeightedMeshData mesh = new WeightedMeshData(deduplicated.positions,
                deduplicated.normals, deduplicated.uvs, deduplicated.indices,
                deduplicated.offsets, deduplicated.bones, deduplicated.weights,
                bones.inverseBindMatrices, bones.names);
        Map<String, String> digestMap = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : digests.entrySet()) {
            digestMap.put(entry.getKey(), entry.getValue().getAsString());
        }
        Map<String, WeightedMeshSnapshot.ObjectRange> objectRanges =
                objectRanges(objects, deduplicated.objectVertexStarts,
                        deduplicated.objectVertexCounts);
        return new WeightedMeshSnapshot(generation, stage, productionActivated,
                mesh, bones.skeleton, objectRanges, digestMap,
                sha256(atlasBytes));
    }

    /**
     * Collapses raw packed vertices that are bit-identical in shape (position,
     * normal, UV) and influence run (bone indices and weights) onto their first
     * occurrence. The companion exports one vertex per fan corner per object, so
     * seam-adjacent triangles repeat vertices; a repeated vertex skins to the
     * same bits as its first occurrence, so the collapse is a pure relabel of
     * the triangle indices. Vertices are scanned in file order, so each
     * object's surviving vertices stay contiguous and its diagnostic vertex
     * range is rebuilt from the collapse. A vertex may only collapse onto an
     * earlier vertex of the SAME object - a cross-object collapse would move a
     * vertex out of its object's vertex range, so it is rejected instead.
     */
    private static Deduplication deduplicate(float[] positions, float[] normals,
            float[] uvs, int[] indices, int[] offsets, int[] bones,
            float[] weights, JsonArray objects) {
        int vertexCount = positions.length / 3;
        Map<VertexKey, Integer> firstOccurrence = new HashMap<>();
        int[] canonicalOf = new int[vertexCount];
        float[] uniquePositions = new float[positions.length];
        float[] uniqueNormals = new float[normals.length];
        float[] uniqueUvs = new float[uvs.length];
        int[] uniqueBones = new int[bones.length];
        float[] uniqueWeights = new float[weights.length];
        int[] uniqueOffsets = new int[vertexCount + 1];
        int[] objectStarts = new int[objects.size()];
        int[] objectCounts = new int[objects.size()];
        int[] objectRawEnds = new int[objects.size()];
        for (int index = 0; index < objects.size(); index++) {
            int[] range = pair(objects.get(index).getAsJsonObject(),
                    "vertex_range");
            objectRawEnds[index] = range[0] + range[1];
        }
        int object = 0;
        int unique = 0;
        int uniqueInfluences = 0;
        for (int vertex = 0; vertex < vertexCount; vertex++) {
            while (object + 1 < objects.size() && vertex >= objectRawEnds[object]) {
                object++;
            }
            VertexKey key = new VertexKey(positions, normals, uvs, offsets,
                    bones, weights, vertex);
            Integer first = firstOccurrence.get(key);
            if (first == null) {
                firstOccurrence.put(key, unique);
                canonicalOf[vertex] = unique;
                if (objectCounts[object] == 0) {
                    objectStarts[object] = unique;
                }
                objectCounts[object]++;
                System.arraycopy(positions, vertex * 3, uniquePositions, unique * 3, 3);
                System.arraycopy(normals, vertex * 3, uniqueNormals, unique * 3, 3);
                uniqueUvs[unique * 2] = uvs[vertex * 2];
                uniqueUvs[unique * 2 + 1] = uvs[vertex * 2 + 1];
                uniqueOffsets[unique] = uniqueInfluences;
                int start = offsets[vertex];
                int count = offsets[vertex + 1] - start;
                System.arraycopy(bones, start, uniqueBones, uniqueInfluences, count);
                System.arraycopy(weights, start, uniqueWeights, uniqueInfluences,
                        count);
                uniqueInfluences += count;
                unique++;
            } else {
                canonicalOf[vertex] = first;
                if (objectCounts[object] == 0 || first < objectStarts[object]) {
                    throw invalid("vertex " + vertex + " of '" + string(
                            objects.get(object).getAsJsonObject(), "name")
                            + "' duplicates a vertex of another exported object");
                }
            }
        }
        uniqueOffsets[unique] = uniqueInfluences;
        int[] uniqueIndices = new int[indices.length];
        for (int index = 0; index < indices.length; index++) {
            uniqueIndices[index] = canonicalOf[indices[index]];
        }
        return new Deduplication(
                Arrays.copyOf(uniquePositions, unique * 3),
                Arrays.copyOf(uniqueNormals, unique * 3),
                Arrays.copyOf(uniqueUvs, unique * 2),
                uniqueIndices,
                Arrays.copyOf(uniqueOffsets, unique + 1),
                Arrays.copyOf(uniqueBones, uniqueInfluences),
                Arrays.copyOf(uniqueWeights, uniqueInfluences),
                objectStarts, objectCounts);
    }

    /** Bit-exact identity of one packed vertex: shape, influence bones, weights. */
    private static final class VertexKey {
        private final int[] fields;

        private VertexKey(float[] positions, float[] normals, float[] uvs,
                int[] offsets, int[] bones, float[] weights, int vertex) {
            int start = offsets[vertex];
            int count = offsets[vertex + 1] - start;
            fields = new int[8 + count * 2];
            fields[0] = Float.floatToIntBits(positions[vertex * 3]);
            fields[1] = Float.floatToIntBits(positions[vertex * 3 + 1]);
            fields[2] = Float.floatToIntBits(positions[vertex * 3 + 2]);
            fields[3] = Float.floatToIntBits(normals[vertex * 3]);
            fields[4] = Float.floatToIntBits(normals[vertex * 3 + 1]);
            fields[5] = Float.floatToIntBits(normals[vertex * 3 + 2]);
            fields[6] = Float.floatToIntBits(uvs[vertex * 2]);
            fields[7] = Float.floatToIntBits(uvs[vertex * 2 + 1]);
            for (int influence = 0; influence < count; influence++) {
                fields[8 + influence * 2] = bones[start + influence];
                fields[8 + influence * 2 + 1] =
                        Float.floatToIntBits(weights[start + influence]);
            }
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(fields);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof VertexKey key
                    && Arrays.equals(fields, key.fields);
        }
    }

    private static Map<String, WeightedMeshSnapshot.ObjectRange> objectRanges(
            JsonArray objects, int[] vertexStarts, int[] vertexCounts) {
        Map<String, WeightedMeshSnapshot.ObjectRange> result = new LinkedHashMap<>();
        for (int index = 0; index < objects.size(); index++) {
            JsonObject object = objects.get(index).getAsJsonObject();
            String name = string(object, "name");
            int[] triangles = pair(object, "triangle_range");
            WeightedMeshSnapshot.ObjectRange previous = result.put(name,
                    new WeightedMeshSnapshot.ObjectRange(vertexStarts[index],
                            vertexCounts[index], triangles[0], triangles[1]));
            if (previous != null) {
                throw invalid("duplicate exported object name '" + name + "'");
            }
        }
        return result;
    }

    private static void validateLayout(JsonObject layout) {
        requireInt(layout, "vertex_stride", 11);
        requireStrings(layout, "vertex_fields", "px", "py", "pz", "nx", "ny",
                "nz", "u", "v", "source_vertex", "source_loop", "source_object");
        requireInt(layout, "influence_span_stride", 2);
        requireStrings(layout, "influence_span_fields", "influence_offset",
                "influence_count");
        requireInt(layout, "influence_stride", 2);
        requireStrings(layout, "influence_fields", "bone_index", "weight");
        requireInt(layout, "triangle_stride", 7);
        requireStrings(layout, "triangle_fields", "v0", "v1", "v2",
                "source_object", "material_index", "source_polygon",
                "generated_mirror");
    }

    private static void validateCensus(JsonArray census, String stage) {
        if (census.size() != 76) {
            throw invalid("object census must contain 76 rows");
        }
        int production = 0;
        int source = 0;
        int reference = 0;
        int included = 0;
        Set<String> names = new HashSet<>();
        for (JsonElement element : census) {
            JsonObject row = element.getAsJsonObject();
            String name = string(row, "name");
            if (!names.add(name)) {
                throw invalid("duplicate census object '" + name + "'");
            }
            String classification = string(row, "classification");
            boolean selected = bool(row, "included_in_stage");
            switch (classification) {
                case "production" -> production++;
                case "source_helper" -> source++;
                case "reference_helper" -> reference++;
                default -> throw invalid("unknown census classification '"
                        + classification + "'");
            }
            if (selected) {
                included++;
                if (!"production".equals(classification) || !name.startsWith("WD_")) {
                    throw invalid("helper/reference object included in render stage");
                }
            } else if (!"production".equals(classification)
                    && !"helper_reference_excluded".equals(string(row,
                            "exclusion_reason"))) {
                throw invalid("helper/reference exclusion is not explicit");
            }
        }
        int expected = switch (stage) {
            case "representative" -> 11;
            case "half" -> 27;
            case "full" -> 53;
            default -> throw invalid("unsupported stage");
        };
        if (production != 53 || source != 21 || reference != 2 || included != expected) {
            throw invalid("object census counts do not match " + stage + " contract");
        }
    }

    private static BoneData validateBones(JsonArray bones) {
        if (bones.size() != 111) {
            throw invalid("bone table must contain 111 entries");
        }
        String[] names = new String[bones.size()];
        float[] inverseBind = new float[bones.size() * 16];
        Map<String, String> parents = new LinkedHashMap<>();
        Map<String, float[]> pivots = new LinkedHashMap<>();
        for (int index = 0; index < bones.size(); index++) {
            JsonObject bone = bones.get(index).getAsJsonObject();
            requireInt(bone, "index", index);
            names[index] = string(bone, "name");
            String parent = bone.get("parent").isJsonNull()
                    ? null : bone.get("parent").getAsString();
            int parentIndex = integer(bone, "parent_index");
            if (parentIndex >= index || (parent == null) != (parentIndex == -1)
                    || (parent != null && !parent.equals(names[parentIndex]))) {
                throw invalid("invalid parent linkage for bone '" + names[index] + "'");
            }
            parents.put(names[index], parent);
            float[] inverse = floats(array(bone, "inverse_bind_matrix"),
                    "inverse bind for " + names[index]);
            float[] bind = floats(array(bone, "bind_matrix"),
                    "bind for " + names[index]);
            if (inverse.length != 16 || bind.length != 16) {
                throw invalid("bone matrices must contain 16 floats");
            }
            System.arraycopy(inverse, 0, inverseBind, index * 16, 16);
            float[] tracked = floats(array(bone, "tracked_rest_pivot_internal"),
                    "tracked pivot for " + names[index]);
            if (tracked.length != 3 || !translationMatches(bind, tracked, false)
                    || !translationMatches(inverse, tracked, true)) {
                throw invalid("pivot-only bind contract mismatch for bone '"
                        + names[index] + "'");
            }
            pivots.put(names[index], new float[] {tracked[0] * 16.0f,
                    tracked[1] * 16.0f, tracked[2] * 16.0f});
        }
        if (!"ROOT".equals(names[0])) {
            throw invalid("root-first skeleton must begin with ROOT");
        }
        return new BoneData(names, inverseBind,
                WardenDragonG1ModelFactory.SkeletonContract
                        .withBakedPivots(parents, pivots));
    }

    private static void validateMaterials(JsonArray materials) {
        if (materials.size() != 9) {
            throw invalid("material table must contain nine families");
        }
        List<String> actual = new ArrayList<>();
        for (int index = 0; index < materials.size(); index++) {
            JsonObject material = materials.get(index).getAsJsonObject();
            requireInt(material, "index", index);
            if ("WD_M_Reference".equals(string(material, "name"))) {
                throw invalid("reference material leaked into production table");
            }
            actual.add(string(material, "family"));
        }
        if (!actual.equals(FAMILIES)) {
            throw invalid("material family order mismatch: " + actual);
        }
    }

    private static void validateObjectRanges(JsonArray objects, int vertices,
            int influences, int triangles, Set<Integer> includedObjects) {
        int nextVertex = 0;
        int nextInfluence = 0;
        int nextTriangle = 0;
        for (JsonElement element : objects) {
            JsonObject object = element.getAsJsonObject();
            int source = integer(object, "source_object_index");
            if (!includedObjects.contains(source)) {
                throw invalid("object record references excluded census row");
            }
            int[] vertexRange = pair(object, "vertex_range");
            int[] spanRange = pair(object, "influence_span_range");
            int[] influenceRange = pair(object, "influence_range");
            int[] triangleRange = pair(object, "triangle_range");
            if (vertexRange[0] != nextVertex || spanRange[0] != nextVertex
                    || vertexRange[1] != spanRange[1]
                    || influenceRange[0] != nextInfluence
                    || triangleRange[0] != nextTriangle) {
                throw invalid("object ranges are not contiguous for '"
                        + string(object, "name") + "'");
            }
            if (bool(object, "generated_mirror")
                    && (object.get("mirror_rule").isJsonNull()
                            || string(object, "mirror_rule").isBlank())) {
                throw invalid("generated mirror lacks explicit mirror rule");
            }
            nextVertex += vertexRange[1];
            nextInfluence += influenceRange[1];
            nextTriangle += triangleRange[1];
        }
        if (nextVertex != vertices || nextInfluence != influences
                || nextTriangle != triangles) {
            throw invalid("object ranges do not cover packed arrays exactly");
        }
    }

    private static void validateCounts(JsonObject counts, String stage, int census,
            int objectRecords, int bones, int vertices, int influences,
            int triangles) {
        requireInt(counts, "stage_source_objects", switch (stage) {
            case "representative" -> 11;
            case "half" -> 27;
            case "full" -> 53;
            default -> -1;
        });
        requireInt(counts, "census", object(counts, "census"), "total", census);
        requireInt(counts, "export_object_records", objectRecords);
        requireInt(counts, "bones", bones);
        requireInt(counts, "materials", 9);
        requireInt(counts, "packed_vertices", vertices);
        requireInt(counts, "influence_spans", vertices);
        requireInt(counts, "packed_influences", influences);
        requireInt(counts, "packed_triangles", triangles);
        int source = integer(counts, "source_fan_triangles");
        int mirrors = integer(counts, "generated_mirror_triangles");
        if (source + mirrors != triangles) {
            throw invalid("triangle count accounting mismatch");
        }
    }

    private static void validateRestContract(JsonObject rest, BoneData bones) {
        requireInt(rest, "bone_count", bones.names.length);
        if (rest.get("max_tracked_rest_current_times_inverse_bind_error")
                        .getAsDouble() > rest.get("threshold").getAsDouble()
                || rest.get("threshold").getAsDouble() != 1.0e-5
                || bool(rest, "blender_matrix_local_compatible")) {
            throw invalid("tracked-rest bind validation contract failed");
        }
    }

    private static Set<Integer> includedProductionObjectIndices(JsonArray census) {
        Set<Integer> result = new HashSet<>();
        for (int index = 0; index < census.size(); index++) {
            JsonObject row = census.get(index).getAsJsonObject();
            if (bool(row, "included_in_stage")) {
                result.add(index);
            }
        }
        return result;
    }

    private static NumberArrays influences(JsonArray array) {
        if (array.size() % 2 != 0) {
            throw invalid("packed influence array has odd length");
        }
        int count = array.size() / 2;
        int[] bones = new int[count];
        float[] weights = new float[count];
        for (int influence = 0; influence < count; influence++) {
            bones[influence] = exactInt(array.get(influence * 2),
                    "bone index at influence " + influence);
            weights[influence] = finiteFloat(array.get(influence * 2 + 1),
                    "weight at influence " + influence);
        }
        return new NumberArrays(bones, weights);
    }

    private static boolean translationMatches(float[] matrix, float[] pivot,
            boolean inverse) {
        float sign = inverse ? -1.0f : 1.0f;
        for (int index = 0; index < 16; index++) {
            float expected = switch (index) {
                case 0, 5, 10, 15 -> 1.0f;
                case 12 -> sign * pivot[0];
                case 13 -> sign * pivot[1];
                case 14 -> sign * pivot[2];
                default -> 0.0f;
            };
            if (Math.abs(matrix[index] - expected) > 1.0e-5f) {
                return false;
            }
        }
        return true;
    }

    private static void validateDigest(JsonObject digests, String name, byte[] data) {
        String expected = string(digests, name);
        String actual = hex(sha256(data));
        if (!expected.equals(actual)) {
            throw invalid(name + " mismatch: expected " + expected + ", got " + actual);
        }
    }

    private static void validateComponentDigest(JsonObject digests, String name,
            JsonElement value) {
        String expected = string(digests, name);
        String actual = hex(sha256(canonicalJson(value)
                .getBytes(StandardCharsets.US_ASCII)));
        if (!expected.equals(actual)) {
            throw invalid(name + " component digest mismatch");
        }
    }

    private static String canonicalJson(JsonElement value) {
        if (value.isJsonNull()) {
            return "null";
        }
        if (value.isJsonArray()) {
            StringBuilder result = new StringBuilder("[");
            JsonArray array = value.getAsJsonArray();
            for (int index = 0; index < array.size(); index++) {
                if (index > 0) {
                    result.append(',');
                }
                result.append(canonicalJson(array.get(index)));
            }
            return result.append(']').toString();
        }
        if (value.isJsonObject()) {
            StringBuilder result = new StringBuilder("{");
            boolean first = true;
            for (String key : new TreeSet<>(value.getAsJsonObject().keySet())) {
                if (!first) {
                    result.append(',');
                }
                first = false;
                result.append(quoteAscii(key)).append(':')
                        .append(canonicalJson(value.getAsJsonObject().get(key)));
            }
            return result.append('}').toString();
        }
        if (value.getAsJsonPrimitive().isString()) {
            return quoteAscii(value.getAsString());
        }
        return value.toString();
    }

    private static String quoteAscii(String value) {
        StringBuilder result = new StringBuilder("\"");
        for (int offset = 0; offset < value.length(); offset++) {
            char character = value.charAt(offset);
            switch (character) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\b' -> result.append("\\b");
                case '\f' -> result.append("\\f");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> {
                    if (character < 0x20 || character > 0x7e) {
                        result.append(String.format("\\u%04x", (int) character));
                    } else {
                        result.append(character);
                    }
                }
            }
        }
        return result.append('"').toString();
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static String hex(byte[] data) {
        StringBuilder result = new StringBuilder(data.length * 2);
        for (byte value : data) {
            result.append(String.format("%02x", value & 0xff));
        }
        return result.toString();
    }

    private static JsonObject object(JsonObject parent, String name) {
        JsonElement value = parent.get(name);
        if (value == null || !value.isJsonObject()) {
            throw invalid(name + " must be an object");
        }
        return value.getAsJsonObject();
    }

    private static JsonArray array(JsonObject parent, String name) {
        JsonElement value = parent.get(name);
        if (value == null || !value.isJsonArray()) {
            throw invalid(name + " must be an array");
        }
        return value.getAsJsonArray();
    }

    private static String string(JsonObject parent, String name) {
        JsonElement value = parent.get(name);
        if (value == null || !value.isJsonPrimitive()
                || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank()) {
            throw invalid(name + " must be a nonblank string");
        }
        return value.getAsString();
    }

    private static boolean bool(JsonObject parent, String name) {
        JsonElement value = parent.get(name);
        if (value == null || !value.isJsonPrimitive()
                || !value.getAsJsonPrimitive().isBoolean()) {
            throw invalid(name + " must be boolean");
        }
        return value.getAsBoolean();
    }

    private static int integer(JsonObject parent, String name) {
        JsonElement value = parent.get(name);
        if (value == null) {
            throw invalid(name + " is missing");
        }
        return exactInt(value, name);
    }

    private static int exactInt(JsonElement value, String role) {
        try {
            long exact = value.getAsBigDecimal().longValueExact();
            if (exact < Integer.MIN_VALUE || exact > Integer.MAX_VALUE) {
                throw invalid(role + " is outside integer range");
            }
            return (int) exact;
        } catch (ArithmeticException | UnsupportedOperationException
                | NumberFormatException exception) {
            throw invalid(role + " must be an exact integer", exception);
        }
    }

    private static float finiteFloat(JsonElement value, String role) {
        try {
            float result = value.getAsFloat();
            if (!Float.isFinite(result)) {
                throw invalid(role + " must be finite");
            }
            return result;
        } catch (RuntimeException exception) {
            throw invalid(role + " must be numeric", exception);
        }
    }

    private static float[] floats(JsonArray array, String role) {
        float[] result = new float[array.size()];
        for (int index = 0; index < result.length; index++) {
            result[index] = finiteFloat(array.get(index), role + "[" + index + "]");
        }
        return result;
    }

    private static int[] integers(JsonArray array, String role) {
        int[] result = new int[array.size()];
        for (int index = 0; index < result.length; index++) {
            result[index] = exactInt(array.get(index), role + "[" + index + "]");
        }
        return result;
    }

    private static int requireIntegerFloat(float value, String role, int index) {
        if (!Float.isFinite(value) || value < Integer.MIN_VALUE
                || value > Integer.MAX_VALUE || value != Math.rint(value)) {
            throw invalid(role + " for vertex " + index + " must be an integer");
        }
        return (int) value;
    }

    private static int[] pair(JsonObject object, String name) {
        int[] values = integers(array(object, name), name);
        if (values.length != 2 || values[0] < 0 || values[1] < 0) {
            throw invalid(name + " must be a nonnegative pair");
        }
        return values;
    }

    private static void requireInt(JsonObject object, String name, int expected) {
        int actual = integer(object, name);
        if (actual != expected) {
            throw invalid(name + " must be " + expected + " (was " + actual + ")");
        }
    }

    private static void requireInt(JsonObject ignored, String ignoredName,
            JsonObject nested, String name, int expected) {
        requireInt(nested, name, expected);
    }

    private static void requireText(JsonObject object, String name,
            String expected) {
        String actual = string(object, name);
        if (!expected.equals(actual)) {
            throw invalid(name + " must be '" + expected + "'");
        }
    }

    private static void requireStrings(JsonObject object, String name,
            String... expected) {
        JsonArray values = array(object, name);
        if (values.size() != expected.length) {
            throw invalid(name + " field count mismatch");
        }
        for (int index = 0; index < expected.length; index++) {
            if (!expected[index].equals(values.get(index).getAsString())) {
                throw invalid(name + " field order mismatch");
            }
        }
    }

    private static void requireExactKeys(JsonObject object, Set<String> expected,
            String role) {
        if (!object.keySet().equals(expected)) {
            Set<String> missing = new HashSet<>(expected);
            missing.removeAll(object.keySet());
            Set<String> unexpected = new HashSet<>(object.keySet());
            unexpected.removeAll(expected);
            throw invalid(role + " keys mismatch: missing=" + missing
                    + ", unexpected=" + unexpected);
        }
    }

    private static IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException("Invalid Warden Dragon weighted mesh: "
                + message);
    }

    private static IllegalArgumentException invalid(String message,
            Throwable cause) {
        return new IllegalArgumentException("Invalid Warden Dragon weighted mesh: "
                + message, cause);
    }

    private record BoneData(String[] names, float[] inverseBindMatrices,
            WardenDragonG1ModelFactory.SkeletonContract skeleton) {}

    private record NumberArrays(int[] bones, float[] weights) {}

    /** The deduplicated arrays plus each object's rebuilt vertex range. */
    private record Deduplication(float[] positions, float[] normals, float[] uvs,
            int[] indices, int[] offsets, int[] bones, float[] weights,
            int[] objectVertexStarts, int[] objectVertexCounts) {}
}
