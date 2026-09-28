package com.ember.duality.wardendragon.g1.client;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.client.mesh.WardenDragonG1ModelFactory;
import com.ember.duality.wardendragon.g1.WardenDragonG1PreviewEntity;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** Isolated G1 resources with the unchanged production animation file. */
public final class WardenDragonG1PreviewModel
        extends DefaultedEntityGeoModel<WardenDragonG1PreviewEntity> {
    public WardenDragonG1PreviewModel() {
        super(ResourceLocation.fromNamespaceAndPath(
                WardenDragonG1ModelFactory.NAMESPACE, "warden_dragon"), false);
        withAltAnimations(ResourceLocation.fromNamespaceAndPath(
                Duality.MOD_ID, "warden_dragon"));
    }
}
