package com.ember.duality.trident.client;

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
 * The custom {@link BakedModelFactory} for the Primordial Trident's asset namespace - the same
 * supported (not hacked) custom-factory path the real-mesh POC proved: GeckoLib resolves the bake
 * factory by the model file's <em>namespace</em> ({@code GeckoLibCache.loadModels ->
 * BakedModelFactory.getForNamespace}), and {@code register(String, BakedModelFactory)} is public on
 * the factory interface. Registering this factory for {@link #NAMESPACE} takes over model
 * construction for that namespace and that namespace only - the production {@code duality}
 * namespace keeps the default factory. No mixin, no reflection.
 *
 * <p>WHY THIS FACTORY OWNS THE RECURSION INSTEAD OF DELEGATING. The default factory's
 * {@code constructBone} recurses into child bones by calling <em>itself</em>, so a subclass override
 * only ever sees the top-level bones - delegating and appending afterwards would silently skip
 * every child bone's poly_mesh (the POC's first bake crashed through exactly that bug). This factory
 * rebuilds the bone walk, following the default's own recipe - same GeoBone construction, same
 * {@code updateRotation}/{@code updatePivot} space conversion, same child attachment - but with the
 * recursion routed through {@code this}, so the poly_mesh attach applies at every level of the
 * eleven-bone rig.
 *
 * <p>FAIL-LOUD, like the POC: a bone carrying Bedrock cubes throws (a voxelized fallback is not the
 * locked Phase 1 mesh), and a bake with zero real-mesh quads throws (the mesh is missing). Bones
 * without a poly_mesh are legal - control bones carry no geometry - but every render bone must have
 * one, so a zero-quad bake can never load quietly.
 */
public class TridentGeoModelFactory implements BakedModelFactory {

    /** The trident asset namespace this factory is registered for. */
    public static final String NAMESPACE = "duality_trident";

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
            throw new IllegalStateException("PrimordialTrident: model baked with zero real-mesh "
                    + "quads - the locked Phase 1 mesh is missing and a cube fallback is not success");
        }
        Duality.LOGGER.info("[PrimordialTrident] baked the real mesh: {} triangles ({} rendered "
                + "vertices) through the stock render path", quads, 4 * quads);
        return model;
    }

    @Override
    public GeoBone constructBone(BoneStructure bone, ModelProperties properties, GeoBone parent) {
        Bone self = bone.self();
        Cube[] cubes = self.cubes();
        if (cubes != null && cubes.length > 0) {
            throw new IllegalStateException("PrimordialTrident: bone '" + self.name() + "' carries "
                    + cubes.length + " Bedrock cubes - the trident renders the real Phase 1 poly_mesh, "
                    + "and a fallback to cubes is not success");
        }

        GeoBone geoBone = new GeoBone(parent, self.name(), self.mirror(), self.inflate(),
                self.neverRender(), self.reset());

        // The default factory's space conversion, copied from its bytecode: rotation negated in x
        // and y and expressed in radians, pivot negated in x. The trident geo carries pivots but no
        // rest rotations (world-emitted geometry carries the shape), so rotation is always zero
        // here; the guard keeps a stray rotation degrading silently instead of failing loudly.
        double[] rotation = self.rotation();
        double[] pivot = self.pivot();
        if (rotation != null && (component(rotation, 0) != 0.0 || component(rotation, 1) != 0.0
                || component(rotation, 2) != 0.0)) {
            throw new IllegalStateException("PrimordialTrident: bone '" + self.name() + "' declares "
                    + "a rest rotation - the locked geo carries pivots only, and a rest rotation "
                    + "here would silently deform the mesh");
        }
        geoBone.updateRotation(0.0F, 0.0F, 0.0F);
        geoBone.updatePivot(
                (float) -component(pivot, 0),
                (float) component(pivot, 1),
                (float) component(pivot, 2));

        PolyMesh polyMesh = self.polyMesh();
        if (polyMesh != null) {
            geoBone.getCubes().addAll(TridentMeshQuads.toDegenerateCubes(polyMesh, properties));
        }

        // Children recurse through THIS factory - the whole reason this method exists instead of
        // delegating to the default.
        for (BoneStructure child : bone.children().values()) {
            geoBone.getChildBones().add(constructBone(child, properties, geoBone));
        }
        return geoBone;
    }

    @Override
    public GeoCube constructCube(Cube cube, ModelProperties properties, GeoBone parent) {
        // Unreachable for this namespace: constructBone refuses every bone that carries cubes.
        // Delegating rather than throwing keeps the factory a drop-in citizen if that ever changes.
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
