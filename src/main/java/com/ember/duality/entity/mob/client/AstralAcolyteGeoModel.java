package com.ember.duality.entity.mob.client;

import com.ember.duality.Duality;
import com.ember.duality.entity.mob.AstralAcolyteEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class AstralAcolyteGeoModel extends GeoModel<AstralAcolyteEntity> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(Duality.MOD_ID, "geo/entity/astral_acolyte.geo.json");
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(Duality.MOD_ID, "textures/entity/astral_acolyte.png");
    private static final ResourceLocation ANIM =
            new ResourceLocation(Duality.MOD_ID, "animations/entity/astral_acolyte.animation.json");

    @Override public ResourceLocation getModelResource(AstralAcolyteEntity e) { return MODEL; }
    @Override public ResourceLocation getTextureResource(AstralAcolyteEntity e) { return TEXTURE; }
    @Override public ResourceLocation getAnimationResource(AstralAcolyteEntity e) { return ANIM; }
}
