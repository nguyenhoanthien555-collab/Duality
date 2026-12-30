package com.ember.duality.dawnseraph.client;

import com.ember.duality.Duality;
import com.ember.duality.dawnseraph.SolarPylonEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class SolarPylonGeoModel extends GeoModel<SolarPylonEntity> {
    private static final ResourceLocation MODEL = new ResourceLocation(Duality.MOD_ID, "geo/entity/solar_pylon.geo.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(Duality.MOD_ID, "textures/entity/solar_pylon.png");
    private static final ResourceLocation ANIM = new ResourceLocation(Duality.MOD_ID, "animations/entity/solar_pylon.animation.json");

    @Override public ResourceLocation getModelResource(SolarPylonEntity e) { return MODEL; }
    @Override public ResourceLocation getTextureResource(SolarPylonEntity e) { return TEXTURE; }
    @Override public ResourceLocation getAnimationResource(SolarPylonEntity e) { return ANIM; }
}
