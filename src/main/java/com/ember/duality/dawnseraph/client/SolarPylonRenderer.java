package com.ember.duality.dawnseraph.client;

import com.ember.duality.dawnseraph.SolarPylonEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class SolarPylonRenderer extends GeoEntityRenderer<SolarPylonEntity> {
    public SolarPylonRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SolarPylonGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.5F;
    }
}
