package com.ember.duality.weapon3d.client;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.model.GeoModel;

/**
 * Shared GeckoLib 4 {@link GeoModel} for the four 3D Faction Weapons
 * ({@code godslayers_pride}, {@code voidforged_aegis}, {@code thunderheart}, {@code bloodfire_reaver}).
 */
public final class FactionWeaponGeoModel<T extends Item & GeoItem> extends GeoModel<T> {

    private final ResourceLocation model;
    private final ResourceLocation animation;
    private final ResourceLocation texture;

    public FactionWeaponGeoModel(String weaponId) {
        this.model = new ResourceLocation(Duality.MOD_ID, "geo/item/" + weaponId + ".geo.json");
        this.animation = new ResourceLocation(Duality.MOD_ID, "animations/item/" + weaponId + ".animation.json");
        this.texture = new ResourceLocation(Duality.MOD_ID, "textures/weapon3d/" + weaponId + ".png");
    }

    @Override
    public ResourceLocation getModelResource(T animatable) {
        return this.model;
    }

    @Override
    public ResourceLocation getTextureResource(T animatable) {
        return this.texture;
    }

    @Override
    public ResourceLocation getAnimationResource(T animatable) {
        return this.animation;
    }
}
