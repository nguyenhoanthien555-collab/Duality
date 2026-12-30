package com.ember.duality.entity.mob.client;

import com.ember.duality.entity.mob.UmbralStalkerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class UmbralStalkerRenderer extends GeoEntityRenderer<UmbralStalkerEntity> {
    public UmbralStalkerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new UmbralStalkerGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.45F;
    }
}
