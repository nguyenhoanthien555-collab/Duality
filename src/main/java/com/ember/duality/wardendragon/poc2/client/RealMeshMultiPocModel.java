package com.ember.duality.wardendragon.poc2.client;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.poc2.RealMeshMultiPocEntity;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * Asset bindings for the complexity POC. Geometry and texture live in the
 * POC's own namespace ({@code duality_poc2}, so
 * {@link RealMeshMultiPocModelFactory} owns their bake without touching the
 * production {@code duality} namespace or POC1's {@code duality_poc});
 * animations come verbatim from the production dragon file - referenced
 * read-only, because the POC must prove existing GeckoLib animations drive
 * multiple meshes, and creating animations is out of scope by directive.
 *
 * <p>PATH RULE (the rule POC1 learned from a live crash and regression-
 * tested): {@link DefaultedEntityGeoModel} formats every path as
 * {@code "animations/" + subtype() + path + ".animation.json"} where
 * {@code subtype()} is {@code "entity/"} for entity models - the subtype
 * prefix is ALWAYS prepended, so the alt RL carries only the file stem.
 * {@code withAltAnimations(duality:warden_dragon)} resolves to
 * {@code assets/duality/animations/entity/warden_dragon.animation.json};
 * {@code new ResourceLocation("duality_poc2", "complex_poc")} resolves to
 * {@code assets/duality_poc2/geo/entity/complex_poc.geo.json} and
 * {@code assets/duality_poc2/textures/entity/complex_poc.png}.
 */
public class RealMeshMultiPocModel extends DefaultedEntityGeoModel<RealMeshMultiPocEntity> {

    public RealMeshMultiPocModel() {
        super(new ResourceLocation(RealMeshMultiPocModelFactory.NAMESPACE, "complex_poc"), false);
        withAltAnimations(new ResourceLocation(Duality.MOD_ID, "warden_dragon"));
    }
}
