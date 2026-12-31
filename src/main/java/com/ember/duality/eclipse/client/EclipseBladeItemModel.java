package com.ember.duality.eclipse.client;

import com.ember.duality.item.EclipseBladeItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Eclipse Blade v3.0 sculpted {@code poly_mesh} asset registry under {@code duality_eclipse}.
 *
 * <p>Provides four distinct articulated 3D greatsword forms:
 * <ul>
 *   <li><b>BASE (Stage I):</b> Damascus obsidian + burnished gold filigree + tilted dual halo crown.</li>
 *   <li><b>SOLAR (Stage II Holy):</b> Solar Ascendant ivory-gold greatsword + triple astrolabe rings.</li>
 *   <li><b>LUNAR (Stage II Unholy):</b> Lunar Eclipse hollow-split fuller + twin crescent guard.</li>
 *   <li><b>ABSOLUTE (Stage III):</b> Sovereign Absolute dual-forged split blade + floating ricasso wing-fins
 *       + triple-axis celestial armillary crown.</li>
 * </ul>
 */
public final class EclipseBladeItemModel extends GeoModel<EclipseBladeItem> {

    public enum Form {
        BASE, SOLAR, LUNAR, ABSOLUTE
    }

    static final ResourceLocation GEO_BASE = geo("eclipse_blade.geo.json");
    static final ResourceLocation GEO_SOLAR = geo("eclipse_blade_solar.geo.json");
    static final ResourceLocation GEO_LUNAR = geo("eclipse_blade_lunar.geo.json");
    static final ResourceLocation GEO_ABSOLUTE = geo("eclipse_blade_absolute.geo.json");

    static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            EclipseBladeGeoModelFactory.NAMESPACE, "animations/entity/eclipse_blade.animation.json");

    static final ResourceLocation TEX_BASE = tex("eclipse_v3_base.png");
    static final ResourceLocation TEX_SOLAR = tex("eclipse_v3_solar.png");
    static final ResourceLocation TEX_LUNAR = tex("eclipse_v3_lunar.png");
    static final ResourceLocation TEX_ABSOLUTE = tex("eclipse_v3_absolute.png");

    static final ResourceLocation EMIS_BASE = tex("eclipse_v3_base_emissive.png");
    static final ResourceLocation EMIS_SOLAR = tex("eclipse_v3_solar_emissive.png");
    static final ResourceLocation EMIS_LUNAR = tex("eclipse_v3_lunar_emissive.png");
    static final ResourceLocation EMIS_ABSOLUTE = tex("eclipse_v3_absolute_emissive.png");

    static ResourceLocation geoFor(Form form) {
        return switch (form) {
            case SOLAR -> GEO_SOLAR;
            case LUNAR -> GEO_LUNAR;
            case ABSOLUTE -> GEO_ABSOLUTE;
            case BASE -> GEO_BASE;
        };
    }

    static ResourceLocation diffuseFor(Form form) {
        return switch (form) {
            case SOLAR -> TEX_SOLAR;
            case LUNAR -> TEX_LUNAR;
            case ABSOLUTE -> TEX_ABSOLUTE;
            case BASE -> TEX_BASE;
        };
    }

    static ResourceLocation emissiveFor(Form form) {
        return switch (form) {
            case SOLAR -> EMIS_SOLAR;
            case LUNAR -> EMIS_LUNAR;
            case ABSOLUTE -> EMIS_ABSOLUTE;
            case BASE -> EMIS_BASE;
        };
    }

    private static ResourceLocation geo(String file) {
        return ResourceLocation.fromNamespaceAndPath(
                EclipseBladeGeoModelFactory.NAMESPACE, "geo/entity/" + file);
    }

    private static ResourceLocation tex(String file) {
        return ResourceLocation.fromNamespaceAndPath(
                EclipseBladeGeoModelFactory.NAMESPACE, "textures/entity/" + file);
    }

    @Override
    public ResourceLocation getModelResource(EclipseBladeItem animatable) {
        return GEO_BASE;
    }

    @Override
    public ResourceLocation getAnimationResource(EclipseBladeItem animatable) {
        return ANIMATION;
    }

    @Override
    public ResourceLocation getTextureResource(EclipseBladeItem animatable) {
        return TEX_BASE;
    }
}
