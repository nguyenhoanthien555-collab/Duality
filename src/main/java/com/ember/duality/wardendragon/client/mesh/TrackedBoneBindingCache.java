package com.ember.duality.wardendragon.client.mesh;

import java.util.Objects;

import software.bernie.geckolib.cache.object.BakedGeoModel;

/**
 * Single-slot identity cache for the {@link TrackedBoneBinding} a renderer needs every frame.
 *
 * <p>BEFORE: {@code WeightedMeshEntityRenderer.actuallyRender} called
 * {@link TrackedBoneBinding#bind} per dragon per frame — a LinkedHashMap, an identity set, a full
 * 111-bone recursion with cycle/duplicate validation, a defensive {@code String[111]} clone and
 * 111 string-keyed removals, every frame, even though the binding is a pure function of the mesh
 * and the baked model.
 *
 * <p>CHANGE: hold the last binding and rebind only when the mesh or model INSTANCE changes.
 *
 * <p>WHY SAFE: a binding holds only the bone ORDER —
 * {@link TrackedBoneBinding#copyModelSpaceMatrices} reads each bone's model-space matrix live at
 * call time, so a cached binding can never freeze a pose. Identity keying IS the invalidation
 * contract: {@code WeightedMeshReloadListener} installs a NEW {@link WeightedMeshData} on every
 * reload and GeckoLib rebakes into a new {@link BakedGeoModel}, so any structural change misses
 * the slot and takes the full fail-loud validation path again. A failed bind leaves the slot
 * untouched, so the failure is retried (and stays loud) on the next frame. The render thread is
 * the only caller, like every other renderer field.
 */
public final class TrackedBoneBindingCache {
    private WeightedMeshData mesh;
    private BakedGeoModel model;
    private TrackedBoneBinding binding;

    /** The binding for this mesh/model pair, rebuilt with full validation when either changes. */
    public TrackedBoneBinding bindingFor(WeightedMeshData mesh, BakedGeoModel model) {
        Objects.requireNonNull(mesh, "mesh");
        Objects.requireNonNull(model, "model");
        if (binding == null || mesh != this.mesh || model != this.model) {
            binding = TrackedBoneBinding.bind(mesh, model);
            this.mesh = mesh;
            this.model = model;
        }
        return binding;
    }
}
