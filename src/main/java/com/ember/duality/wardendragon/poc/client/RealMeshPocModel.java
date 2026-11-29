package com.ember.duality.wardendragon.poc.client;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.poc.RealMeshPocEntity;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * Asset bindings for the real-mesh POC. The geometry and texture live in the
 * POC's own namespace (so {@link RealMeshPocModelFactory} owns their bake);
 * the animations come verbatim from the PRODUCTION dragon file, because the
 * POC must prove an existing GeckoLib animation drives the real mesh, and
 * creating a new animation is out of scope by directive.
 *
 * <p>Path derivation, for the record (learned the hard way: the first client
 * launch crashed on the entity's first rendered frame with
 * {@code duality:animations/entity/entity/warden_dragon.animation.json:
 * Unable to find animation file}): {@link DefaultedEntityGeoModel} formats
 * every path as {@code "animations/" + subtype() + path + ".animation.json"}
 * where {@code subtype()} is {@code "entity/"} for entity models - the
 * subtype prefix is ALWAYS prepended, so the alt RL carries only the file
 * stem. {@code withAltAnimations(duality:warden_dragon)} therefore resolves
 * to {@code assets/duality/animations/entity/warden_dragon.animation.json}
 * - the 43-clip production file, referenced read-only - while
 * {@code new ResourceLocation("duality_poc", "horn_poc")} formats into
 * {@code assets/duality_poc/geo/entity/horn_poc.geo.json} and
 * {@code assets/duality_poc/textures/entity/horn_poc.png}.
 */
public class RealMeshPocModel extends DefaultedEntityGeoModel<RealMeshPocEntity> {

    public RealMeshPocModel() {
        super(new ResourceLocation(RealMeshPocModelFactory.NAMESPACE, "horn_poc"), false);
        withAltAnimations(new ResourceLocation(Duality.MOD_ID, "warden_dragon"));
    }
}
