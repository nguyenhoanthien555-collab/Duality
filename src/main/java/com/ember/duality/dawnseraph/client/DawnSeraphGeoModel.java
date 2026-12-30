package com.ember.duality.dawnseraph.client;

import com.ember.duality.Duality;
import com.ember.duality.dawnseraph.DawnSeraphEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class DawnSeraphGeoModel extends GeoModel<DawnSeraphEntity> {
    private static final ResourceLocation MODEL = new ResourceLocation(Duality.MOD_ID, "geo/entity/dawn_seraph.geo.json");
    private static final ResourceLocation TEXTURE = new ResourceLocation(Duality.MOD_ID, "textures/entity/dawn_seraph.png");
    private static final ResourceLocation ANIM = new ResourceLocation(Duality.MOD_ID, "animations/entity/dawn_seraph.animation.json");

    @Override public ResourceLocation getModelResource(DawnSeraphEntity e) { return MODEL; }
    @Override public ResourceLocation getTextureResource(DawnSeraphEntity e) { return TEXTURE; }
    @Override public ResourceLocation getAnimationResource(DawnSeraphEntity e) { return ANIM; }
}
