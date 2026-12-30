package com.ember.duality.entity.mob.client;

import com.ember.duality.Duality;
import com.ember.duality.entity.mob.ElementalWispEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class ElementalWispGeoModel extends GeoModel<ElementalWispEntity> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(Duality.MOD_ID, "geo/entity/elemental_wisp.geo.json");
    private static final ResourceLocation ANIM =
            new ResourceLocation(Duality.MOD_ID, "animations/entity/elemental_wisp.animation.json");
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[]{
            new ResourceLocation(Duality.MOD_ID, "textures/entity/elemental_wisp_fire.png"),
            new ResourceLocation(Duality.MOD_ID, "textures/entity/elemental_wisp_water.png"),
            new ResourceLocation(Duality.MOD_ID, "textures/entity/elemental_wisp_ice.png"),
            new ResourceLocation(Duality.MOD_ID, "textures/entity/elemental_wisp_lightning.png"),
            new ResourceLocation(Duality.MOD_ID, "textures/entity/elemental_wisp_earth.png"),
            new ResourceLocation(Duality.MOD_ID, "textures/entity/elemental_wisp_nature.png"),
            new ResourceLocation(Duality.MOD_ID, "textures/entity/elemental_wisp_wind.png")
    };

    @Override
    public ResourceLocation getModelResource(ElementalWispEntity entity) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(ElementalWispEntity entity) {
        return TEXTURES[entity.getVariant()];
    }

    @Override
    public ResourceLocation getAnimationResource(ElementalWispEntity entity) {
        return ANIM;
    }
}
