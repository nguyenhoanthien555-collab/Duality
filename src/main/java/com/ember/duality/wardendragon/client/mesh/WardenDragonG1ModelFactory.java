package com.ember.duality.wardendragon.client.mesh;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.loading.json.raw.Bone;
import software.bernie.geckolib.loading.json.raw.Cube;
import software.bernie.geckolib.loading.json.raw.ModelProperties;
import software.bernie.geckolib.loading.json.raw.TextureMesh;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.BoneStructure;
import software.bernie.geckolib.loading.object.GeometryTree;

/**
 * Cube-free rig factory for approved Warden Dragon G1 weighted rendering.
 *
 * <p>The namespace is intentionally isolated from production and both POCs.
 * It bakes only the recursive GeckoLib bone hierarchy, enables the public
 * matrix-tracking API on every bone, and rejects all geometry fields. The
 * weighted mesh remains an independent packed sidecar loaded by a future
 * resource layer; no generated schema exists yet, so this factory does not
 * guess one.
 */
public final class WardenDragonG1ModelFactory implements BakedModelFactory {
    public static final String NAMESPACE = "duality_warden_dragon";

    private final SkeletonContract expectedSkeleton;

    public WardenDragonG1ModelFactory(SkeletonContract expectedSkeleton) {
        this.expectedSkeleton = Objects.requireNonNull(expectedSkeleton,
                "expectedSkeleton");
    }

    @Override
    public BakedGeoModel constructGeoModel(GeometryTree tree) {
        Objects.requireNonNull(tree, "tree");
        List<GeoBone> topLevelBones = new ArrayList<>();
        for (BoneStructure bone : tree.topLevelBones().values()) {
            topLevelBones.add(constructBone(bone, tree.properties(), null));
        }
        BakedGeoModel model = new BakedGeoModel(topLevelBones, tree.properties());
        expectedSkeleton.validate(model);
        return model;
    }

    @Override
    public GeoBone constructBone(BoneStructure bone, ModelProperties properties,
            GeoBone parent) {
        Objects.requireNonNull(bone, "bone");
        Bone self = Objects.requireNonNull(bone.self(), "bone.self");
        rejectGeometry(self);

        GeoBone geoBone = new GeoBone(parent, self.name(), self.mirror(), self.inflate(),
                self.neverRender(), self.reset());
        double[] rotation = vector(self.rotation(), "rotation", self.name());
        double[] pivot = vector(self.pivot(), "pivot", self.name());
        geoBone.updateRotation(
                (float) Math.toRadians(-rotation[0]),
                (float) Math.toRadians(-rotation[1]),
                (float) Math.toRadians(rotation[2]));
        geoBone.updatePivot((float) -pivot[0], (float) pivot[1], (float) pivot[2]);
        geoBone.setTrackingMatrices(true);

        for (BoneStructure child : bone.children().values()) {
            geoBone.getChildBones().add(constructBone(child, properties, geoBone));
        }
        return geoBone;
    }

    @Override
    public GeoCube constructCube(Cube cube, ModelProperties properties, GeoBone parent) {
        throw new IllegalStateException("Warden Dragon G1 rejects Bedrock cubes; "
                + "weighted geometry must come from the packed mesh sidecar");
    }

    private static void rejectGeometry(Bone bone) {
        Cube[] cubes = bone.cubes();
        if (cubes != null && cubes.length > 0) {
            throw new IllegalStateException("Warden Dragon G1 bone '" + bone.name()
                    + "' carries " + cubes.length + " Bedrock cube(s)");
        }
        if (bone.polyMesh() != null) {
            throw new IllegalStateException("Warden Dragon G1 bone '" + bone.name()
                    + "' carries poly_mesh; weighted geometry must use the packed sidecar");
        }
        TextureMesh[] textureMeshes = bone.textureMeshes();
        if (textureMeshes != null && textureMeshes.length > 0) {
            throw new IllegalStateException("Warden Dragon G1 bone '" + bone.name()
                    + "' carries " + textureMeshes.length
                    + " texture mesh(es); weighted geometry must use the packed sidecar");
        }
    }

    private static double[] vector(double[] values, String role, String bone) {
        if (values == null) {
            return new double[] {0.0, 0.0, 0.0};
        }
        if (values.length != 3) {
            throw new IllegalStateException("Warden Dragon G1 bone '" + bone + "' "
                    + role + " must contain exactly three values");
        }
        for (double value : values) {
            if (!Double.isFinite(value)) {
                throw new IllegalStateException("Warden Dragon G1 bone '" + bone + "' "
                        + role + " contains non-finite data");
            }
        }
        return values;
    }

    /** Immutable exact name/parent/pivot contract for validation. */
    public static final class SkeletonContract {
        private static final float PIVOT_EPSILON = 1.0e-5f;

        private final Map<String, String> parentByBone;
        private final Map<String, float[]> bakedPivotByBone;

        public SkeletonContract(Map<String, String> parentByBone) {
            this(parentByBone, Map.of());
        }

        static SkeletonContract withBakedPivots(Map<String, String> parentByBone,
                Map<String, float[]> bakedPivotByBone) {
            return new SkeletonContract(parentByBone, bakedPivotByBone);
        }

        private SkeletonContract(Map<String, String> parentByBone,
                Map<String, float[]> bakedPivotByBone) {
            Objects.requireNonNull(parentByBone, "parentByBone");
            Objects.requireNonNull(bakedPivotByBone, "bakedPivotByBone");
            LinkedHashMap<String, String> copy = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : parentByBone.entrySet()) {
                String name = requireName(entry.getKey(), "bone");
                String parent = entry.getValue();
                if (parent != null) {
                    parent = requireName(parent, "parent of " + name);
                }
                copy.put(name, parent);
            }
            if (copy.isEmpty()) {
                throw new IllegalArgumentException("Skeleton contract must not be empty");
            }
            for (Map.Entry<String, String> entry : copy.entrySet()) {
                if (entry.getValue() != null && !copy.containsKey(entry.getValue())) {
                    throw new IllegalArgumentException("Unknown parent '" + entry.getValue()
                            + "' for bone '" + entry.getKey() + "'");
                }
                if (entry.getKey().equals(entry.getValue())) {
                    throw new IllegalArgumentException("Bone '" + entry.getKey()
                            + "' cannot parent itself");
                }
            }
            validateAcyclic(copy);
            this.parentByBone = java.util.Collections.unmodifiableMap(copy);
            if (!bakedPivotByBone.isEmpty()
                    && !bakedPivotByBone.keySet().equals(copy.keySet())) {
                throw new IllegalArgumentException(
                        "Skeleton pivot table must cover every bone exactly");
            }
            LinkedHashMap<String, float[]> pivots = new LinkedHashMap<>();
            for (Map.Entry<String, float[]> entry : bakedPivotByBone.entrySet()) {
                float[] pivot = Objects.requireNonNull(entry.getValue(),
                        "pivot for " + entry.getKey()).clone();
                if (pivot.length != 3 || !Float.isFinite(pivot[0])
                        || !Float.isFinite(pivot[1]) || !Float.isFinite(pivot[2])) {
                    throw new IllegalArgumentException("Invalid pivot for bone '"
                            + entry.getKey() + "'");
                }
                pivots.put(entry.getKey(), pivot);
            }
            this.bakedPivotByBone = java.util.Collections.unmodifiableMap(pivots);
        }

        public Map<String, String> parentByBone() {
            return parentByBone;
        }

        public void validate(BakedGeoModel model) {
            Objects.requireNonNull(model, "model");
            LinkedHashMap<String, String> actual = new LinkedHashMap<>();
            Set<GeoBone> visited = java.util.Collections.newSetFromMap(
                    new java.util.IdentityHashMap<>());
            for (GeoBone top : model.topLevelBones()) {
                collect(top, null, actual, visited);
            }
            if (!actual.equals(parentByBone)) {
                Set<String> missing = new HashSet<>(parentByBone.keySet());
                missing.removeAll(actual.keySet());
                Set<String> unexpected = new HashSet<>(actual.keySet());
                unexpected.removeAll(parentByBone.keySet());
                throw new IllegalStateException("Warden Dragon G1 skeleton mismatch: missing="
                        + missing + ", unexpected=" + unexpected
                        + ", expected parents=" + parentByBone
                        + ", actual parents=" + actual);
            }
            if (!bakedPivotByBone.isEmpty()) {
                for (GeoBone bone : visited) {
                    float[] expected = bakedPivotByBone.get(bone.getName());
                    if (expected == null
                            || Math.abs(bone.getPivotX() - expected[0]) > PIVOT_EPSILON
                            || Math.abs(bone.getPivotY() - expected[1]) > PIVOT_EPSILON
                            || Math.abs(bone.getPivotZ() - expected[2]) > PIVOT_EPSILON) {
                        throw new IllegalStateException(
                                "Warden Dragon G1 pivot mismatch for bone '"
                                        + bone.getName() + "'");
                    }
                }
            }
        }

        private static void collect(GeoBone bone, String parent,
                Map<String, String> result, Set<GeoBone> visited) {
            if (!visited.add(bone)) {
                throw new IllegalStateException("Warden Dragon G1 skeleton contains a cycle");
            }
            if (result.containsKey(bone.getName())) {
                throw new IllegalStateException("Duplicate Warden Dragon G1 bone '"
                        + bone.getName() + "'");
            }
            result.put(bone.getName(), parent);
            for (GeoBone child : bone.getChildBones()) {
                collect(child, bone.getName(), result, visited);
            }
        }

        private static void validateAcyclic(Map<String, String> parents) {
            for (String bone : parents.keySet()) {
                Set<String> chain = new HashSet<>();
                String current = bone;
                while (current != null) {
                    if (!chain.add(current)) {
                        throw new IllegalArgumentException(
                                "Skeleton contract contains a parent cycle at bone '"
                                        + current + "'");
                    }
                    current = parents.get(current);
                }
            }
        }

        private static String requireName(String value, String role) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(role + " name must not be blank");
            }
            return value;
        }
    }
}

