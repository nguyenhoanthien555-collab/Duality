package com.ember.duality.wardendragon.client;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.WardenDragonEntity;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** Deliberate benchmark binding to the pinned 4,998-cube rollback assets. */
public final class WardenDragonRollbackModel
        extends GeoModel<WardenDragonEntity> {
    private static final ResourceLocation GEO = location(
            "geo/entity/warden_dragon.geo.json");
    private static final ResourceLocation TEXTURE = location(
            "textures/entity/warden_dragon.png");
    private static final ResourceLocation ANIMATION = location(
            "animations/entity/warden_dragon.animation.json");

    @Override
    public ResourceLocation getModelResource(WardenDragonEntity animatable) {
        return GEO;
    }

    @Override
    public ResourceLocation getTextureResource(WardenDragonEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(WardenDragonEntity animatable) {
        return ANIMATION;
    }

    private static ResourceLocation location(String path) {
        return ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID, path);
    }
}
