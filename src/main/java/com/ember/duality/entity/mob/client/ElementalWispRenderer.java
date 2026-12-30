package com.ember.duality.entity.mob.client;

import com.ember.duality.entity.mob.ElementalWispEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class ElementalWispRenderer extends GeoEntityRenderer<ElementalWispEntity> {
    public ElementalWispRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ElementalWispGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.25F;
    }
}
