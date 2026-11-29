package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * The W1 render-path cache: the bone binding is a pure function of the mesh and the baked model,
 * so it is held in a single identity-keyed slot instead of being rebuilt (recursion, maps, a
 * defensive name-array clone, 111 string-keyed removals) every dragon every frame. The contracts
 * that make that safe: reuse is instance-exact, a reload of either side rebuilds with full
 * validation, the cached binding never freezes a pose, and a failed rebuild stays loud.
 */
class TrackedBoneBindingCacheTest {
    @Test
    void reusesTheBindingForTheSameMeshAndModelInstances() {
        TrackedBoneBindingCache cache = new TrackedBoneBindingCache();
        GeoBone root = trackedTree();
        WeightedMeshData mesh = mesh("root", "jaw");
        BakedGeoModel model = model(root);

        TrackedBoneBinding first = cache.bindingFor(mesh, model);
        assertSame(first, cache.bindingFor(mesh, model),
                "the same mesh and model instances must reuse the binding");
        assertSame(first, cache.bindingFor(mesh, model),
                "and keep reusing it - the slot is not single-use");
    }

    @Test
    void rebindsWhenTheMeshOrModelInstanceChanges() {
        TrackedBoneBindingCache cache = new TrackedBoneBindingCache();
        GeoBone firstTree = trackedTree();
        GeoBone secondTree = trackedTree();
        WeightedMeshData firstMesh = mesh("root", "jaw");
        WeightedMeshData secondMesh = mesh("root", "jaw");
        BakedGeoModel firstModel = model(firstTree);
        BakedGeoModel secondModel = model(secondTree);

        TrackedBoneBinding first = cache.bindingFor(firstMesh, firstModel);
        // A reload installs a NEW WeightedMeshData even with identical content.
        assertNotSame(first, cache.bindingFor(secondMesh, firstModel),
                "a new mesh instance must rebind");
        // A GeckoLib rebake hands back a NEW BakedGeoModel even for the same skeleton.
        assertNotSame(first, cache.bindingFor(firstMesh, secondModel),
                "a new model instance must rebind");
        // And the slot tracks the LAST pair - the same instances reuse it.
        TrackedBoneBinding rebound = cache.bindingFor(secondMesh, firstModel);
        assertSame(rebound, cache.bindingFor(secondMesh, firstModel),
                "the same instances must reuse the binding after a rebind");
    }

    @Test
    void theCachedBindingReadsLivePoseData() {
        TrackedBoneBindingCache cache = new TrackedBoneBindingCache();
        GeoBone root = trackedTree();
        GeoBone jaw = root.getChildBones().get(0);
        root.setModelSpaceMatrix(new Matrix4f().translation(1, 0, 0));
        jaw.setModelSpaceMatrix(new Matrix4f().translation(0, 2, 0));
        WeightedMeshData mesh = mesh("root", "jaw");
        BakedGeoModel model = model(root);
        TrackedBoneBinding binding = cache.bindingFor(mesh, model);

        // The binding caches the bone ORDER, never the pose: a matrix set AFTER the cache hit is
        // what copyModelSpaceMatrices must read.
        root.setModelSpaceMatrix(new Matrix4f().translation(3, 0, 0));
        TrackedBoneBinding cached = cache.bindingFor(mesh, model);
        assertSame(binding, cached, "same instances - this is the cache-hit path");
        assertEquals(3.0f, cached.copyModelSpaceMatrices().get(0).m30(),
                "a cached binding must read the bone's live model-space matrix");
    }

    @Test
    void aFailedRebindStaysLoudAndTheSlotIsNotPoisoned() {
        TrackedBoneBindingCache cache = new TrackedBoneBindingCache();
        GeoBone goodTree = trackedTree();
        WeightedMeshData goodMesh = mesh("root", "jaw");
        BakedGeoModel goodModel = model(goodTree);
        TrackedBoneBinding good = cache.bindingFor(goodMesh, goodModel);

        // A broken pair (the mesh expects a bone the model lacks) must throw, not cache a dud.
        assertThrows(IllegalArgumentException.class,
                () -> cache.bindingFor(mesh("root", "missing"), goodModel));
        // The slot still holds the last GOOD pair, and the broken pair is retried loudly.
        assertSame(good, cache.bindingFor(goodMesh, goodModel));
        assertThrows(IllegalArgumentException.class,
                () -> cache.bindingFor(mesh("root", "missing"), goodModel));
    }

    private static GeoBone trackedTree() {
        GeoBone root = bone(null, "root");
        GeoBone jaw = bone(root, "jaw");
        root.getChildBones().add(jaw);
        return root;
    }

    private static GeoBone bone(GeoBone parent, String name) {
        GeoBone bone = new GeoBone(parent, name, null, null, null, null);
        bone.setTrackingMatrices(true);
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
