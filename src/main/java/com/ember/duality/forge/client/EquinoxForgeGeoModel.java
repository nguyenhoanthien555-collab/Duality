package com.ember.duality.forge.client;

import com.ember.duality.Duality;
import com.ember.duality.forge.EquinoxForgeBlockEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** Points the sculpted 3D Equinox Forge pedestal to its isolated {@code duality_v4} poly_mesh rig. */
public class EquinoxForgeGeoModel extends GeoModel<EquinoxForgeBlockEntity> {

    public static final ResourceLocation MODEL =
            new ResourceLocation("duality_v4", "geo/block/equinox_forge.geo.json");
    public static final ResourceLocation TEXTURE =
            new ResourceLocation(Duality.MOD_ID, "textures/block/equinox_forge_altar.png");
    public static final ResourceLocation ANIM =
            new ResourceLocation(Duality.MOD_ID, "animations/block/equinox_forge.animation.json");

    @Override
    public ResourceLocation getModelResource(EquinoxForgeBlockEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(EquinoxForgeBlockEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(EquinoxForgeBlockEntity animatable) {
        return ANIM;
    }
}
