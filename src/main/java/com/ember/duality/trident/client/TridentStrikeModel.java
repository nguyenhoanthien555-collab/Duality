package com.ember.duality.trident.client;

import com.ember.duality.Duality;
import com.ember.duality.trident.TridentAspect;
import com.ember.duality.trident.TridentStrikeEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * The model behind the thrown weapon: the full production mesh —
 * {@code assets/duality_trident/geo/entity/primordial_trident.geo.json} (the Phase 2.13 verified
 * rig promoted to production in Phase 2.16), the complete shared rig
 * (ROOT + CORE hub + central HEAD, the three prongs and their tips, and the player-side SHAFT and
 * POMMEL). On release the whole trident leaves the hand and flies as one body, so the strike entity
 * renders the entire weapon, not a subset.
 *
 * <p>{@link TridentGeoModelFactory#NAMESPACE} owns the geo file's namespace, so its custom
 * poly_mesh factory bakes the real mesh; {@code withAltAnimations} keeps the animation file in the
 * mod's own namespace alongside every other animation. The shared animation set keys all eleven rig
 * bones, so DETACH / SPIN / IMPACT / RETURN drive the whole body exactly as authored.
 * {@code turnsHead = false} - the entity's facing is the flight state machine's business, never the
 * body controller's.
 *
 * <p>Since Phase 3.2 an Aspect's visual identity is BOTH its texture and its silhouette:
 * {@link #getModelResource} resolves {@code primordial_trident_<aspect>} — one of the nine
 * per-Aspect motif geos exported by the designer tool (shared rig, shared animation set,
 * aspect-specific head/prong shapes) — falling back to the neutral master geo for an
 * unimplemented Aspect. The texture path is likewise derived per entity from the synched aspect
 * id. All ten geos key the same eleven bones, so the shared animation set applies unchanged.
 */
public final class TridentStrikeModel
        extends DefaultedEntityGeoModel<TridentStrikeEntity> {

    public TridentStrikeModel() {
        // Phase 2.16: the verified Phase 2.13 candidate was promoted to the production geo, and the
        // Phase 2.14 preview seam was removed — the model resolves the production asset directly.
        super(ResourceLocation.fromNamespaceAndPath(
                TridentGeoModelFactory.NAMESPACE, "primordial_trident"), false);
        withAltAnimations(ResourceLocation.fromNamespaceAndPath(
                Duality.MOD_ID, "primordial_trident"));
    }

    @Override
    public ResourceLocation getModelResource(TridentStrikeEntity animatable) {
        TridentAspect aspect = animatable.getAspect();
        if (aspect != null && aspect.implemented()) {
            // The baked-model map is keyed by the full resource path (geo/entity/<name>.geo.json
            // - what GeckoLibCache stores from ResourceManager.listResources and what the
            // parent's buildFormattedModelPath produces for the neutral geo). A bare
            // <name> id misses the map and throws "Unable to find model" at the first render
            // (the 2026-09-13 creative-tab crash), so the Aspect id goes through the same
            // formatting as the base.
            return buildFormattedModelPath(ResourceLocation.fromNamespaceAndPath(
                    TridentGeoModelFactory.NAMESPACE, "primordial_trident_" + aspect.id().getPath()));
        }
        return super.getModelResource(animatable);
    }
}
