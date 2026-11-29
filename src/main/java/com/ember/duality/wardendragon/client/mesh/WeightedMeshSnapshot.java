package com.ember.duality.wardendragon.client.mesh;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Immutable validated resource-manager generation used by one full render. */
public final class WeightedMeshSnapshot {
    private final long generation;
    private final String stage;
    private final boolean productionActivated;
    private final WeightedMeshData mesh;
    private final WardenDragonG1ModelFactory.SkeletonContract skeleton;
    private final Map<String, ObjectRange> objectRanges;
    private final Map<String, String> componentDigests;
    private final byte[] atlasSha256;

    public WeightedMeshSnapshot(long generation, String stage,
            boolean productionActivated, WeightedMeshData mesh,
            WardenDragonG1ModelFactory.SkeletonContract skeleton,
            Map<String, ObjectRange> objectRanges,
            Map<String, String> componentDigests, byte[] atlasSha256) {
        if (generation <= 0) {
            throw new IllegalArgumentException("Generation must be positive");
        }
        this.generation = generation;
        this.stage = requireText(stage, "stage");
        this.productionActivated = productionActivated;
        this.mesh = Objects.requireNonNull(mesh, "mesh");
        this.skeleton = Objects.requireNonNull(skeleton, "skeleton");
        Objects.requireNonNull(objectRanges, "objectRanges");
        LinkedHashMap<String, ObjectRange> ranges = new LinkedHashMap<>();
        objectRanges.forEach((name, range) -> ranges.put(
                requireText(name, "object name"),
                Objects.requireNonNull(range, "object range")));
        this.objectRanges = java.util.Collections.unmodifiableMap(ranges);
        Objects.requireNonNull(componentDigests, "componentDigests");
        LinkedHashMap<String, String> digests = new LinkedHashMap<>();
        componentDigests.forEach((name, digest) -> digests.put(
                requireText(name, "digest name"), requireSha256(digest, name)));
        this.componentDigests = java.util.Collections.unmodifiableMap(digests);
        this.atlasSha256 = Objects.requireNonNull(atlasSha256, "atlasSha256").clone();
        if (this.atlasSha256.length != 32) {
            throw new IllegalArgumentException("Atlas SHA-256 must contain 32 bytes");
        }
    }

    public long generation() {
        return generation;
    }

    public String stage() {
        return stage;
    }

    public boolean productionActivated() {
        return productionActivated;
    }

    public WeightedMeshData mesh() {
        return mesh;
    }

    public WardenDragonG1ModelFactory.SkeletonContract skeleton() {
        return skeleton;
    }

    public Map<String, ObjectRange> objectRanges() {
        return objectRanges;
    }

    public ObjectRange requireObject(String name) {
        ObjectRange range = objectRanges.get(name);
        if (range == null) {
            throw new IllegalArgumentException(
                    "Weighted mesh has no object range for '" + name + "'");
        }
        return range;
    }

    public Map<String, String> componentDigests() {
        return componentDigests;
    }

    public boolean matchesAtlas(byte[] digest) {
        return Arrays.equals(atlasSha256, digest);
    }

    public record ObjectRange(int vertexStart, int vertexCount,
            int triangleStart, int triangleCount) {
        public ObjectRange {
            if (vertexStart < 0 || vertexCount <= 0 || triangleStart < 0
                    || triangleCount <= 0) {
                throw new IllegalArgumentException(
                        "Object ranges must contain positive counts and nonnegative starts");
            }
        }

        public int vertexEnd() {
            return vertexStart + vertexCount;
        }

        public int triangleEnd() {
            return triangleStart + triangleCount;
        }
    }

    private static String requireText(String value, String role) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(role + " must not be blank");
        }
        return value;
    }

    private static String requireSha256(String value, String role) {
        String digest = requireText(value, role);
        if (!digest.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException(role + " must be lowercase SHA-256");
        }
        return digest;
    }
}
