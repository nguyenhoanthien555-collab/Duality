package com.ember.duality.eclipse.client;

import com.ember.duality.item.EclipseBladeItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Shared sculpted {@code poly_mesh} model for the Eclipse Blade across all three forge stages and
 * three visual states (Solar / Lunar / Balanced), isolated under {@code duality_eclipse}.
 */
public final class EclipseBladeItemModel extends GeoModel<EclipseBladeItem> {

    static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(
            EclipseBladeGeoModelFactory.NAMESPACE, "geo/entity/eclipse_blade.geo.json");
    static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            EclipseBladeGeoModelFactory.NAMESPACE, "animations/entity/eclipse_blade.animation.json");

    static final ResourceLocation HILT_SOLAR = tex("eclipse_hilt_solar.png");
    static final ResourceLocation HILT_LUNAR = tex("eclipse_hilt_lunar.png");
    static final ResourceLocation HILT_BALANCED = tex("eclipse_hilt_balanced.png");

    static final ResourceLocation BLADE_SOLAR = tex("eclipse_blade_solar.png");
    static final ResourceLocation BLADE_LUNAR = tex("eclipse_blade_lunar.png");
    static final ResourceLocation BLADE_BALANCED = tex("eclipse_blade_balanced.png");

    static final ResourceLocation AURA_SOLAR = tex("eclipse_aura_solar.png");
    static final ResourceLocation AURA_LUNAR = tex("eclipse_aura_lunar.png");
    static final ResourceLocation AURA_BALANCED = tex("eclipse_aura_balanced.png");

    static final ResourceLocation CROWN_SOLAR = tex("eclipse_crown_solar.png");
    static final ResourceLocation CROWN_LUNAR = tex("eclipse_crown_lunar.png");
    static final ResourceLocation CROWN_BALANCED = tex("eclipse_crown.png");

    private static ResourceLocation tex(String file) {
        return ResourceLocation.fromNamespaceAndPath(
                EclipseBladeGeoModelFactory.NAMESPACE, "textures/entity/" + file);
    }

    @Override
    public ResourceLocation getModelResource(EclipseBladeItem animatable) {
        return GEO;
    }

    @Override
    public ResourceLocation getAnimationResource(EclipseBladeItem animatable) {
        return ANIMATION;
    }

    @Override
    public ResourceLocation getTextureResource(EclipseBladeItem animatable) {
        return HILT_BALANCED;
    }
}
