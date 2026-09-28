package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

class TrackedBoneBindingTest {
    @Test
    void bindsByNameAndCopiesMatricesInMeshOrder() {
        GeoBone root = bone(null, "root", true);
        GeoBone jaw = bone(root, "jaw", true);
        root.getChildBones().add(jaw);
        root.setModelSpaceMatrix(new Matrix4f().translation(1, 0, 0));
        jaw.setModelSpaceMatrix(new Matrix4f().translation(0, 2, 0));
        TrackedBoneBinding binding = TrackedBoneBinding.bind(
                mesh("jaw", "root"), model(root));

        List<?> first = binding.copyModelSpaceMatrices();
        assertEquals(2, binding.size());
        assertEquals(2, ((Matrix4f) first.get(0)).m31());
        assertEquals(1, ((Matrix4f) first.get(1)).m30());

        root.setModelSpaceMatrix(new Matrix4f().translation(3, 0, 0));
        assertEquals(1, ((Matrix4f) first.get(1)).m30());
        assertEquals(3, binding.copyModelSpaceMatrices().get(1).m30());
    }

    @Test
    void rejectsMissingDuplicateUntrackedAndCyclicBones() {
        GeoBone root = bone(null, "root", true);
        assertThrows(IllegalArgumentException.class,
                () -> TrackedBoneBinding.bind(mesh("missing"), model(root)));

        GeoBone duplicate = bone(root, "root", true);
        root.getChildBones().add(duplicate);
        assertThrows(IllegalArgumentException.class,
                () -> TrackedBoneBinding.bind(mesh("root", "other"), model(root)));
        root.getChildBones().clear();

        GeoBone untracked = bone(null, "root", false);
        assertThrows(IllegalArgumentException.class,
                () -> TrackedBoneBinding.bind(mesh("root"), model(untracked)));

        GeoBone child = bone(root, "child", true);
        root.getChildBones().add(child);
        child.getChildBones().add(root);
        assertThrows(IllegalArgumentException.class,
                () -> TrackedBoneBinding.bind(mesh("root", "child"), model(root)));
    }

    @Test
    void rejectsNonFiniteTrackedMatrix() {
        GeoBone root = bone(null, "root", true);
        root.setModelSpaceMatrix(new Matrix4f().m00(Float.NaN));
        TrackedBoneBinding binding = TrackedBoneBinding.bind(mesh("root"), model(root));

        assertThrows(IllegalStateException.class, binding::copyModelSpaceMatrices);
    }

    private static GeoBone bone(GeoBone parent, String name, boolean tracked) {
        GeoBone bone = new GeoBone(parent, name, null, null, null, null);
        bone.setTrackingMatrices(tracked);
        return bone;
    }

    private static BakedGeoModel model(GeoBone... roots) {
        return new BakedGeoModel(List.of(roots), null);
    }

    private static WeightedMeshData mesh(String... names) {
        float[] inverseBind = new float[names.length * 16];
        for (int bone = 0; bone < names.length; bone++) {
            new Matrix4f().get(inverseBind, bone * 16);
        }
        return new WeightedMeshData(
                new float[] {0, 0, 0, 1, 0, 0, 0, 1, 0},
                new float[] {0, 0, 1, 0, 0, 1, 0, 0, 1},
                new float[] {0, 0, 0, 0, 0, 0}, new int[] {0, 1, 2},
                new int[] {0, 1, 2, 3}, new int[] {0, 0, 0},
                new float[] {1, 1, 1}, inverseBind, names);
    }
}
