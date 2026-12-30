package com.ember.duality.entity.mob.client;

import com.ember.duality.entity.mob.AstralAcolyteEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class AstralAcolyteRenderer extends GeoEntityRenderer<AstralAcolyteEntity> {
    public AstralAcolyteRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new AstralAcolyteGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.4F;
    }
}
