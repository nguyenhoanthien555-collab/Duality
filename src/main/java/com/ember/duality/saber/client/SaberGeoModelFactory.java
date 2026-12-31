package com.ember.duality.saber.client;

import java.util.ArrayList;
import java.util.List;

import com.ember.duality.Duality;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.loading.json.raw.Bone;
import software.bernie.geckolib.loading.json.raw.Cube;
import software.bernie.geckolib.loading.json.raw.ModelProperties;
import software.bernie.geckolib.loading.json.raw.PolyMesh;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.BoneStructure;
import software.bernie.geckolib.loading.object.GeometryTree;

/**
 * Custom GeckoLib {@link BakedModelFactory} registered for the isolated {@link #NAMESPACE}
 * ({@code duality_saber}), mirroring {@code TridentGeoModelFactory}. Rejects Bedrock cubes and
 * non-zero rest rotations so the sculpted {@code poly_mesh} cyber-katana geometry never silently
 * falls back to boxes or gets deformed.
 */
public class SaberGeoModelFactory implements BakedModelFactory {

    public static final String NAMESPACE = "duality_saber";

    @Override
    public BakedGeoModel constructGeoModel(GeometryTree tree) {
        List<GeoBone> topLevelBones = new ArrayList<>();
        for (BoneStructure bone : tree.topLevelBones().values()) {
            topLevelBones.add(constructBone(bone, tree.properties(), null));
        }
        BakedGeoModel model = new BakedGeoModel(topLevelBones, tree.properties());

        int quads = 0;
        for (GeoBone top : model.topLevelBones()) {
            quads += countCubes(top);
        }
        if (quads == 0) {
            throw new IllegalStateException("SecretSaber: model baked with zero poly_mesh quads");
        }
        Duality.LOGGER.info("[SecretSaber] baked sculpted poly_mesh: {} triangles across {} bones",
                quads, topLevelBones.size());
        return model;
    }

    @Override
    public GeoBone constructBone(BoneStructure bone, ModelProperties properties, GeoBone parent) {
        Bone self = bone.self();
        Cube[] cubes = self.cubes();
        if (cubes != null && cubes.length > 0) {
            throw new IllegalStateException("SecretSaber: bone '" + self.name() + "' carries "
                    + cubes.length + " Bedrock cubes — sculpted poly_mesh only");
        }

        GeoBone geoBone = new GeoBone(parent, self.name(), self.mirror(), self.inflate(),
                self.neverRender(), self.reset());

        double[] rotation = self.rotation();
        double[] pivot = self.pivot();
        if (rotation != null && (component(rotation, 0) != 0.0 || component(rotation, 1) != 0.0
                || component(rotation, 2) != 0.0)) {
            throw new IllegalStateException("SecretSaber: bone '" + self.name()
                    + "' declares a non-zero rest rotation — static zero-rotation rig required");
        }
        geoBone.updateRotation(0.0F, 0.0F, 0.0F);
        geoBone.updatePivot(
                (float) -component(pivot, 0),
                (float) component(pivot, 1),
                (float) component(pivot, 2));

        PolyMesh polyMesh = self.polyMesh();
        if (polyMesh != null) {
            geoBone.getCubes().addAll(SaberMeshQuads.toDegenerateCubes(polyMesh, properties));
        }

        for (BoneStructure child : bone.children().values()) {
            geoBone.getChildBones().add(constructBone(child, properties, geoBone));
        }
        return geoBone;
    }

    @Override
    public GeoCube constructCube(Cube cube, ModelProperties properties, GeoBone parent) {
        return BakedModelFactory.DEFAULT_FACTORY.constructCube(cube, properties, parent);
    }

    private static int countCubes(GeoBone bone) {
        int count = 0;
        for (GeoCube cube : bone.getCubes()) {
            count += cube.quads() == null ? 0 : cube.quads().length;
        }
        for (GeoBone child : bone.getChildBones()) {
            count += countCubes(child);
        }
        return count;
    }

    private static double component(double[] array, int index) {
        return array == null || index >= array.length ? 0.0 : array[index];
    }
}
