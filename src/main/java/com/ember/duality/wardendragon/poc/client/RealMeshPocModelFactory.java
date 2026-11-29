package com.ember.duality.wardendragon.poc.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
 * The custom {@link BakedModelFactory} of the real-mesh POC - the "smallest
 * possible custom factory path" the audit's option C identified as the
 * lowest-risk way to render production geometry.
 *
 * <p>HOW THIS IS SUPPORTED, NOT HACKED. GeckoLib resolves the bake factory
 * by the model file's <em>namespace</em>
 * ({@code GeckoLibCache.loadModels -> BakedModelFactory.getForNamespace}),
 * and {@code register(String, BakedModelFactory)} is a public static method
 * on the factory interface. Registering this factory for the POC's own
 * {@link #NAMESPACE} takes over model construction for that namespace and
 * that namespace only - the production {@code duality} namespace keeps the
 * default factory, the default cube path, and its 4,998-cube model, with
 * zero code shared at bake time. No mixin, no reflection.
 *
 * <p>WHY THIS FACTORY OWNS THE RECURSION INSTEAD OF DELEGATING. The default
 * factory's {@code constructBone} recurses into child bones by calling
 * <em>itself</em>, so a subclass override only ever sees the top-level
 * bones - delegating and appending afterwards would silently skip every
 * child bone's poly_mesh (this is not theoretical: the first bake crashed
 * the client through the zero-quads guard below with exactly that bug).
 * This factory therefore rebuilds the bone walk itself, following the
 * default's own recipe - same GeoBone construction, same
 * {@code updateRotation}/{@code updatePivot} space conversion, same child
 * attachment - but with the recursion routed through {@code this}, so the
 * poly_mesh attach applies at every level of the chain.
 *
 * <p>FAIL-LOUD, BY REQUIREMENT. Every silent-degradation path a POC could
 * take is a thrown exception instead:
 * <ul>
 *   <li>a bone with Bedrock cubes in the POC namespace - the voxelized
 *       fallback - throws; "a successful fallback to cubes is NOT success"</li>
 *   <li>a model that bakes with zero real-mesh quads throws (mesh missing
 *       or empty - this is the guard that caught the recursion bug)</li>
 *   <li>a poly_mesh on any bone other than the three left horn bones
 *       throws (wrong bone or wrong side)</li>
 * </ul>
 * A successful bake logs the triangle and vertex counts, which is the
 * deterministic in-game evidence the POC report cites.
 */
public class RealMeshPocModelFactory implements BakedModelFactory {

    /** The POC asset namespace this factory is registered for. */
    public static final String NAMESPACE = "duality_poc";

    /**
     * The only bones that may carry a poly_mesh. The horn assembly is the
     * LEFT side (measured: its meshes weight only to the _L horn bones), so
     * a poly_mesh reaching any other bone - a _R twin, the head, the spine -
     * is the wrong bone or the wrong side and fails the bake.
     */
    public static final Set<String> EXPECTED_MESH_BONES =
            Set.of("DEF_Horn1_L", "DEF_Horn2_L", "DEF_Horn3_L");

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
            throw new IllegalStateException("RealMeshPOC: model baked with zero real-mesh quads - "
                    + "the real mesh is missing and a cube fallback is not success");
        }
        Duality.LOGGER.info("[RealMeshPOC] baked the real horn mesh: {} degenerate quads ({} rendered "
                + "vertices) through the stock render path", quads, 4 * quads);
        return model;
    }

    @Override
    public GeoBone constructBone(BoneStructure bone, ModelProperties properties, GeoBone parent) {
        Bone self = bone.self();
        Cube[] cubes = self.cubes();
        if (cubes != null && cubes.length > 0) {
            throw new IllegalStateException("RealMeshPOC: bone '" + self.name() + "' carries "
                    + cubes.length + " Bedrock cubes - the POC renders the real poly_mesh, and a "
                    + "fallback to cubes is not success");
        }

        GeoBone geoBone = new GeoBone(parent, self.name(), self.mirror(), self.inflate(),
                self.neverRender(), self.reset());

        // The default factory's space conversion, copied from its bytecode:
        // rotation negated in x and y and expressed in radians, pivot
        // negated in x. (Rotation defaults to zero; the pivot is always
        // emitted by wd_poc_mesh.py, but a null here degrades to the origin
        // rather than crashing the bake.)
        double[] rotation = self.rotation();
        double[] pivot = self.pivot();
        geoBone.updateRotation(
                (float) Math.toRadians(-component(rotation, 0)),
                (float) Math.toRadians(-component(rotation, 1)),
                (float) Math.toRadians(component(rotation, 2)));
        geoBone.updatePivot(
                (float) -component(pivot, 0),
                (float) component(pivot, 1),
                (float) component(pivot, 2));

        PolyMesh polyMesh = self.polyMesh();
        if (polyMesh != null) {
            String name = self.name();
            if (!EXPECTED_MESH_BONES.contains(name)) {
                throw new IllegalStateException("RealMeshPOC: poly_mesh on unexpected bone '" + name
                        + "' (expected only " + EXPECTED_MESH_BONES + ") - wrong bone or wrong side");
            }
            List<GeoCube> meshCubes = PolyMeshQuads.toDegenerateCubes(polyMesh, properties);
            geoBone.getCubes().addAll(meshCubes);
        }

        // Children recurse through THIS factory - the whole reason this
        // method exists instead of delegating to the default.
        for (BoneStructure child : bone.children().values()) {
            geoBone.getChildBones().add(constructBone(child, properties, geoBone));
        }
        return geoBone;
    }

    @Override
    public GeoCube constructCube(Cube cube, ModelProperties properties, GeoBone parent) {
        // Unreachable for this namespace: constructBone refuses every bone
        // that carries cubes. Delegating rather than throwing keeps the
        // factory a drop-in citizen if that ever changes.
        return BakedModelFactory.DEFAULT_FACTORY.constructCube(cube, properties, parent);
    }

    private static int countCubes(GeoBone bone) {
        int count = bone.getCubes().size();
        for (GeoBone child : bone.getChildBones()) {
            count += countCubes(child);
        }
        return count;
    }

    private static double component(double[] array, int index) {
        return array == null || index >= array.length ? 0.0 : array[index];
    }
}
