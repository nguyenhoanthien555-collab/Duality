package com.ember.duality.saber.client;

import com.ember.duality.saber.SecretSaberItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * Shared sculpted {@code poly_mesh} model for both Zero Saber variants (Z Saber &amp; ZX Saber)
 * under the isolated {@code duality_saber} namespace.
 *
 * <p>No slash or bob animations exist: the weapon renders statically and swings cleanly with
 * vanilla arm motion only. The six 256x256 textures split hilt, fullbright core blade, and
 * additive plasma aura cleanly per tier.
 */
public final class SecretSaberItemModel extends GeoModel<SecretSaberItem> {

    static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(
            SaberGeoModelFactory.NAMESPACE, "geo/entity/secret_saber.geo.json");
    static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            SaberGeoModelFactory.NAMESPACE, "animations/entity/secret_saber.animation.json");

    static final ResourceLocation HILT_GREEN = ResourceLocation.fromNamespaceAndPath(
            SaberGeoModelFactory.NAMESPACE, "textures/entity/z_saber_hilt.png");
    static final ResourceLocation HILT_BLACK = ResourceLocation.fromNamespaceAndPath(
            SaberGeoModelFactory.NAMESPACE, "textures/entity/zx_saber_hilt.png");

    static final ResourceLocation BLADE_GREEN = ResourceLocation.fromNamespaceAndPath(
            SaberGeoModelFactory.NAMESPACE, "textures/entity/z_saber_blade.png");
    static final ResourceLocation BLADE_BLACK = ResourceLocation.fromNamespaceAndPath(
            SaberGeoModelFactory.NAMESPACE, "textures/entity/zx_saber_blade.png");

    static final ResourceLocation AURA_GREEN = ResourceLocation.fromNamespaceAndPath(
            SaberGeoModelFactory.NAMESPACE, "textures/entity/z_saber_aura.png");
    static final ResourceLocation AURA_BLACK = ResourceLocation.fromNamespaceAndPath(
            SaberGeoModelFactory.NAMESPACE, "textures/entity/zx_saber_aura.png");

    @Override
    public ResourceLocation getModelResource(SecretSaberItem animatable) {
        return GEO;
    }

    @Override
    public ResourceLocation getAnimationResource(SecretSaberItem animatable) {
        return ANIMATION;
    }

    @Override
    public ResourceLocation getTextureResource(SecretSaberItem animatable) {
        return HILT_GREEN;
    }
}
