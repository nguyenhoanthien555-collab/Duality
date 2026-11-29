package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.loading.json.raw.Bone;
import software.bernie.geckolib.loading.json.raw.Cube;
import software.bernie.geckolib.loading.json.raw.ModelProperties;
import software.bernie.geckolib.loading.json.raw.PolyMesh;
import software.bernie.geckolib.loading.json.raw.TextureMesh;
import software.bernie.geckolib.loading.object.BoneStructure;
import software.bernie.geckolib.loading.object.GeometryTree;

class WardenDragonG1ModelFactoryTest {
    @Test
    void namespaceIsIsolated() {
        assertEquals("duality_warden_dragon", WardenDragonG1ModelFactory.NAMESPACE);
    }

    @Test
    void recursivelyBuildsExactCubeFreeBonesAndTracksMatrices() {
        BoneStructure jaw = structure(bone("jaw", null, null, null), Map.of());
        BoneStructure head = structure(bone("head", null, null, null),
                Map.of("jaw", jaw));
        BoneStructure root = structure(bone("root", null, null, null),
                Map.of("head", head));
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("root", null);
        expected.put("head", "root");
        expected.put("jaw", "head");
        WardenDragonG1ModelFactory factory = new WardenDragonG1ModelFactory(
                new WardenDragonG1ModelFactory.SkeletonContract(expected));

        BakedGeoModel model = factory.constructGeoModel(tree(Map.of("root", root)));

        assertEquals(1, model.topLevelBones().size());
        GeoBone bakedRoot = model.getBone("root").orElseThrow();
        GeoBone bakedHead = model.getBone("head").orElseThrow();
        GeoBone bakedJaw = model.getBone("jaw").orElseThrow();
        assertEquals(bakedRoot, bakedHead.getParent());
        assertEquals(bakedHead, bakedJaw.getParent());
        for (GeoBone bone : new GeoBone[] {bakedRoot, bakedHead, bakedJaw}) {
            assertTrue(bone.isTrackingMatrices());
            assertTrue(bone.getCubes().isEmpty());
        }
    }

    @Test
    void appliesVerifiedGeckoLibBoneSpaceConversion() {
        Bone raw = bone("root", null, null, null,
                new double[] {16, 32, 48}, new double[] {10, 20, 30});
        GeoBone baked = factoryFor("root")
                .constructGeoModel(tree(Map.of("root", structure(raw, Map.of()))))
                .topLevelBones().get(0);

        assertEquals(-16, baked.getPivotX());
        assertEquals(32, baked.getPivotY());
        assertEquals(48, baked.getPivotZ());
        assertEquals(Math.toRadians(-10), baked.getRotX(), 1.0e-6);
        assertEquals(Math.toRadians(-20), baked.getRotY(), 1.0e-6);
        assertEquals(Math.toRadians(30), baked.getRotZ(), 1.0e-6);
    }

    @Test
    void rejectsCubesPolyMeshAndTextureMeshesAtAnyHierarchyDepth() {
        Cube cube = new Cube(null, null, new double[] {0, 0, 0}, null, null,
                new double[] {1, 1, 1}, null);
        BoneStructure cubeChild = structure(bone("child", new Cube[] {cube}, null, null),
                Map.of());
        BoneStructure rootWithCubeChild = structure(bone("root", null, null, null),
                Map.of("child", cubeChild));
        assertThrows(IllegalStateException.class, () -> factoryFor("root", "child")
                .constructGeoModel(tree(Map.of("root", rootWithCubeChild))));

        PolyMesh polyMesh = new PolyMesh(false, new double[0], null,
                new double[0], new double[0]);
        BoneStructure meshChild = structure(bone("child", null, polyMesh, null),
                Map.of());
        BoneStructure rootWithMeshChild = structure(bone("root", null, null, null),
                Map.of("child", meshChild));
        assertThrows(IllegalStateException.class, () -> factoryFor("root", "child")
                .constructGeoModel(tree(Map.of("root", rootWithMeshChild))));

        TextureMesh textureMesh = new TextureMesh(null, null, null, null, "test");
        Bone raw = new Bone(null, null, null, null, null, null, "root", null,
                null, null, null, null, null, null, new TextureMesh[] {textureMesh});
        assertThrows(IllegalStateException.class, () -> factoryFor("root")
                .constructGeoModel(tree(Map.of("root", structure(raw, Map.of())))));
    }

    @Test
    void rejectsMalformedAndNonFiniteBoneVectors() {
        assertThrows(IllegalStateException.class, () -> factoryFor("root")
                .constructGeoModel(tree(Map.of("root", structure(
                        bone("root", null, null, null,
                                new double[] {1, 2}, null), Map.of())))));
        assertThrows(IllegalStateException.class, () -> factoryFor("root")
                .constructGeoModel(tree(Map.of("root", structure(
                        bone("root", null, null, null, null,
                                new double[] {0, Double.NaN, 0}), Map.of())))));
    }

    @Test
    void expectedSkeletonRejectsMissingUnexpectedAndWrongParentBones() {
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("root", null);
        expected.put("head", "root");
        expected.put("jaw", "head");
        WardenDragonG1ModelFactory factory = new WardenDragonG1ModelFactory(
                new WardenDragonG1ModelFactory.SkeletonContract(expected));

        BoneStructure root = structure(bone("root", null, null, null), Map.of(
                "head", structure(bone("head", null, null, null), Map.of()),
                "jaw", structure(bone("jaw", null, null, null), Map.of())));

        assertThrows(IllegalStateException.class,
                () -> factory.constructGeoModel(tree(Map.of("root", root))));
    }

    @Test
    void contractCopiesInputAndRejectsUnknownParents() {
        Map<String, String> source = new LinkedHashMap<>();
        source.put("root", null);
        WardenDragonG1ModelFactory.SkeletonContract contract =
                new WardenDragonG1ModelFactory.SkeletonContract(source);
        source.put("late", "root");

        assertFalse(contract.parentByBone().containsKey("late"));
        assertThrows(IllegalArgumentException.class,
                () -> new WardenDragonG1ModelFactory.SkeletonContract(
                        Map.of("child", "missing")));
        assertThrows(IllegalArgumentException.class,
                () -> new WardenDragonG1ModelFactory.SkeletonContract(
                        Map.of("a", "b", "b", "a")));
    }

    private static WardenDragonG1ModelFactory factoryFor(String... names) {
        Map<String, String> hierarchy = new LinkedHashMap<>();
        String parent = null;
        for (String name : names) {
            hierarchy.put(name, parent);
            parent = name;
        }
        return new WardenDragonG1ModelFactory(
                new WardenDragonG1ModelFactory.SkeletonContract(hierarchy));
    }

    private static GeometryTree tree(Map<String, BoneStructure> roots) {
        return new GeometryTree(roots, properties());
    }

    private static BoneStructure structure(Bone bone,
            Map<String, BoneStructure> children) {
        return new BoneStructure(bone, children);
    }

    private static Bone bone(String name, Cube[] cubes, PolyMesh polyMesh,
            String parent) {
        return bone(name, cubes, polyMesh, parent, null, null);
    }

    private static Bone bone(String name, Cube[] cubes, PolyMesh polyMesh,
            String parent, double[] pivot, double[] rotation) {
        return new Bone(null, cubes, null, null, null, null, name, null, parent,
                pivot, polyMesh, null, null, rotation, null);
    }

    private static ModelProperties properties() {
        return new ModelProperties(null, null, null, null, null, null, null,
                null, null, null, "geometry.test", null, 16, 16, null, null, null);
    }
}

