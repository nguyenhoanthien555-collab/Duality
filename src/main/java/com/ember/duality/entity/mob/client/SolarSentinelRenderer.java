package com.ember.duality.entity.mob.client;

import com.ember.duality.entity.mob.SolarSentinelEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class SolarSentinelRenderer extends GeoEntityRenderer<SolarSentinelEntity> {
    public SolarSentinelRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SolarSentinelGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.6F;
    }
}
