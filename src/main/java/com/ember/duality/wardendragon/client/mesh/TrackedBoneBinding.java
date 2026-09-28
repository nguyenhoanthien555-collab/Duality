package com.ember.duality.wardendragon.client.mesh;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/** Name-validated bridge from a baked GeckoLib rig to packed mesh bone order. */
public final class TrackedBoneBinding {
    private final String[] boneNames;
    private final GeoBone[] bones;

    private TrackedBoneBinding(String[] boneNames, GeoBone[] bones) {
        this.boneNames = boneNames;
        this.bones = bones;
    }

    public static TrackedBoneBinding bind(WeightedMeshData mesh, BakedGeoModel model) {
        Objects.requireNonNull(mesh, "mesh");
        Objects.requireNonNull(model, "model");
        Map<String, GeoBone> actual = new LinkedHashMap<>();
        Set<GeoBone> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (GeoBone root : model.topLevelBones()) {
            collect(root, actual, visited);
        }
        if (actual.size() != mesh.boneCount()) {
            throw new IllegalArgumentException("Expected " + mesh.boneCount()
                    + " tracked bones, found " + actual.size());
        }
        String[] names = mesh.boneNames();
        GeoBone[] ordered = new GeoBone[names.length];
        for (int index = 0; index < names.length; index++) {
            GeoBone bone = actual.remove(names[index]);
            if (bone == null) {
                throw new IllegalArgumentException("Missing tracked bone '"
                        + names[index] + "'");
            }
            if (!bone.isTrackingMatrices()) {
                throw new IllegalArgumentException("Bone '" + names[index]
                        + "' does not track matrices");
            }
            ordered[index] = bone;
        }
        if (!actual.isEmpty()) {
            throw new IllegalArgumentException("Unexpected tracked bones " + actual.keySet());
        }
        return new TrackedBoneBinding(names, ordered);
    }

    public List<Matrix4fc> copyModelSpaceMatrices() {
        List<Matrix4fc> result = new ArrayList<>(bones.length);
        for (int index = 0; index < bones.length; index++) {
            Matrix4f matrix = requireFiniteMatrix(index);
            result.add(new Matrix4f(matrix));
        }
        return List.copyOf(result);
    }

    void copyModelSpaceMatrices(Matrix4f[] destination) {
        if (destination.length != bones.length) {
            throw new IllegalArgumentException("Expected " + bones.length
                    + " destination matrices, got " + destination.length);
        }
        for (int index = 0; index < bones.length; index++) {
            Matrix4f matrix = requireFiniteMatrix(index);
            if (destination[index] == null) {
                destination[index] = new Matrix4f(matrix);
            } else {
                destination[index].set(matrix);
            }
        }
    }

    private Matrix4f requireFiniteMatrix(int index) {
        Matrix4f matrix = Objects.requireNonNull(bones[index].getModelSpaceMatrix(),
                "model-space matrix for " + boneNames[index]);
        if (!matrix.isFinite()) {
            throw new IllegalStateException("Model-space matrix for bone '"
                    + boneNames[index] + "' contains non-finite data");
        }
        return matrix;
    }

    public int size() {
        return bones.length;
    }

    private static void collect(GeoBone bone, Map<String, GeoBone> result,
            Set<GeoBone> visited) {
        if (!visited.add(bone)) {
            throw new IllegalArgumentException("Baked skeleton contains a cycle or "
                    + "reuses bone '" + bone.getName() + "'");
        }
        if (result.putIfAbsent(bone.getName(), bone) != null) {
            throw new IllegalArgumentException("Duplicate baked bone '"
                    + bone.getName() + "'");
        }
        for (GeoBone child : bone.getChildBones()) {
            collect(child, result, visited);
        }
    }
}
