package com.ember.duality.saber.client;

import com.ember.duality.Duality;
import com.ember.duality.saber.SecretSaberItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * The held saber's model — one rig, one animation set, resolved by explicit paths in the
 * {@code duality} namespace the way {@code WardenDragonRollbackModel} resolves the dragon.
 *
 * <p>The two tiers are a material difference, not a rig difference: GREEN and BLACK share this geo
 * and this animation set (the brief demands identical movesets), so the model answers with the one
 * geometry and the base texture; the tier's texture choice happens in
 * {@link SecretSaberItemRenderer}, which is the only place in the render path that can see the
 * ItemStack being rendered.
 *
 * <p>Explicit {@link ResourceLocation}s instead of {@code DefaultedEntityGeoModel} so the asset
 * test can pin the exact paths the code resolves, and so nothing about the render depends on
 * GeckoLib's default-path conventions.
 */
public final class SecretSaberItemModel extends GeoModel<SecretSaberItem> {

    static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID,
            "geo/entity/secret_saber.geo.json");
    static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID,
            "animations/entity/secret_saber.animation.json");
    static final ResourceLocation TEXTURE_GREEN = ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID,
            "textures/entity/secret_saber.png");
    static final ResourceLocation TEXTURE_BLACK = ResourceLocation.fromNamespaceAndPath(Duality.MOD_ID,
            "textures/entity/secret_saber_black.png");

    @Override
    public ResourceLocation getModelResource(SecretSaberItem animatable) {
        return GEO;
    }

    @Override
    public ResourceLocation getAnimationResource(SecretSaberItem animatable) {
        return ANIMATION;
    }

    /**
     * The base GREEN texture. The tier-aware override lives in the renderer; this default is what
     * a stack-less render (if any code path ever produces one) falls back to.
     */
    @Override
    public ResourceLocation getTextureResource(SecretSaberItem animatable) {
        return TEXTURE_GREEN;
    }
}
