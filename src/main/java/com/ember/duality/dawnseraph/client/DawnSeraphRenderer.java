package com.ember.duality.dawnseraph.client;

import com.ember.duality.dawnseraph.DawnSeraphEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class DawnSeraphRenderer extends GeoEntityRenderer<DawnSeraphEntity> {
    public DawnSeraphRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DawnSeraphGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 1.2F;
    }
}
