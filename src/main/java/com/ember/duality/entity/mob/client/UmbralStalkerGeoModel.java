package com.ember.duality.entity.mob.client;

import com.ember.duality.Duality;
import com.ember.duality.entity.mob.UmbralStalkerEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class UmbralStalkerGeoModel extends GeoModel<UmbralStalkerEntity> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(Duality.MOD_ID, "geo/entity/umbral_stalker.geo.json");
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(Duality.MOD_ID, "textures/entity/umbral_stalker.png");
    private static final ResourceLocation ANIM =
            new ResourceLocation(Duality.MOD_ID, "animations/entity/umbral_stalker.animation.json");

    @Override public ResourceLocation getModelResource(UmbralStalkerEntity e) { return MODEL; }
    @Override public ResourceLocation getTextureResource(UmbralStalkerEntity e) { return TEXTURE; }
    @Override public ResourceLocation getAnimationResource(UmbralStalkerEntity e) { return ANIM; }
}
