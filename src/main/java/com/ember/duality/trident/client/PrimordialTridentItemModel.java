package com.ember.duality.trident.client;

import com.ember.duality.Duality;
import com.ember.duality.trident.PrimordialTridentItem;
import com.ember.duality.trident.TridentAspect;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * The held weapon's model — the same production rig and animation set the strike entity
 * renders (the Phase 2.13 verified rig promoted to production in Phase 2.16), reached
 * through the same "entity" asset paths. GeckoLib's item-side
 * default would look under {@code geo/item/}, which is not where the weapon lives; extending the
 * entity-side default keeps one source of truth for both renderers.
 *
 * <p>Since Phase 3.2 an Aspect's visual identity is BOTH its texture and its silhouette:
 * {@link #getModelResource} resolves {@code primordial_trident_<aspect>} — one of the nine
 * per-Aspect motif geos exported by the designer tool (shared rig, shared animation set,
 * aspect-specific head/prong shapes) — falling back to the neutral master geo for an
 * unimplemented Aspect. The texture path is likewise derived per item. All ten geos key
 * the same eleven bones, so the shared animation set applies to every one of them.
 */
public final class PrimordialTridentItemModel
        extends DefaultedEntityGeoModel<PrimordialTridentItem> {

    public PrimordialTridentItemModel() {
        // Phase 2.16: the verified Phase 2.13 candidate was promoted to the production geo, and the
        // Phase 2.14 preview seam was removed — the model resolves the production asset directly.
        super(ResourceLocation.fromNamespaceAndPath(
                TridentGeoModelFactory.NAMESPACE, "primordial_trident"), false);
        withAltAnimations(ResourceLocation.fromNamespaceAndPath(
                Duality.MOD_ID, "primordial_trident"));
    }

    @Override
    public ResourceLocation getModelResource(PrimordialTridentItem animatable) {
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

    @Override
    public ResourceLocation getTextureResource(PrimordialTridentItem animatable) {
        TridentAspect aspect = animatable.getAspect();
        if (aspect != null && aspect.implemented()) {
            return ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID,
                    "textures/entity/primordial_trident_" + aspect.id().getPath() + ".png");
        }
        return ResourceLocation.fromNamespaceAndPath(
                Duality.MOD_ID, "textures/entity/primordial_trident.png");
    }
}
