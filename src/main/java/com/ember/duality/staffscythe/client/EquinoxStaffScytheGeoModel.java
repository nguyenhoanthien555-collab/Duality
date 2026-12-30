package com.ember.duality.staffscythe.client;

import com.ember.duality.Duality;
import com.ember.duality.staffscythe.EquinoxStaffScytheItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class EquinoxStaffScytheGeoModel extends GeoModel<EquinoxStaffScytheItem> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(Duality.MOD_ID, "geo/item/equinox_staff_scythe.geo.json");
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(Duality.MOD_ID, "textures/entity/equinox_staff_scythe.png");
    private static final ResourceLocation ANIM =
            new ResourceLocation(Duality.MOD_ID, "animations/item/equinox_staff_scythe.animation.json");

    @Override
    public ResourceLocation getModelResource(EquinoxStaffScytheItem animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(EquinoxStaffScytheItem animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(EquinoxStaffScytheItem animatable) {
        return ANIM;
    }
}
