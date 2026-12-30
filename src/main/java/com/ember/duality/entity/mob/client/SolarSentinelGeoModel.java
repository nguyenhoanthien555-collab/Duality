package com.ember.duality.entity.mob.client;

import com.ember.duality.Duality;
import com.ember.duality.entity.mob.SolarSentinelEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class SolarSentinelGeoModel extends GeoModel<SolarSentinelEntity> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(Duality.MOD_ID, "geo/entity/solar_sentinel.geo.json");
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(Duality.MOD_ID, "textures/entity/solar_sentinel.png");
    private static final ResourceLocation ANIM =
            new ResourceLocation(Duality.MOD_ID, "animations/entity/solar_sentinel.animation.json");

    @Override public ResourceLocation getModelResource(SolarSentinelEntity e) { return MODEL; }
    @Override public ResourceLocation getTextureResource(SolarSentinelEntity e) { return TEXTURE; }
    @Override public ResourceLocation getAnimationResource(SolarSentinelEntity e) { return ANIM; }
}
