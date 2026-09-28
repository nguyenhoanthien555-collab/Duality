package com.ember.duality.wardendragon.client;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.WardenDragonEntity;
import com.ember.duality.wardendragon.client.mesh.WardenDragonG1ModelFactory;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** Production G1 model binding with the unchanged 43-clip animation resource. */
public final class WardenDragonModel
        extends DefaultedEntityGeoModel<WardenDragonEntity> {
    public WardenDragonModel() {
        super(ResourceLocation.fromNamespaceAndPath(
                WardenDragonG1ModelFactory.NAMESPACE, "warden_dragon"), false);
        withAltAnimations(ResourceLocation.fromNamespaceAndPath(
                Duality.MOD_ID, "warden_dragon"));
    }
}
