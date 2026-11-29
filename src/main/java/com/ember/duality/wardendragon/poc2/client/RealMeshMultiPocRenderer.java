package com.ember.duality.wardendragon.poc2.client;

import com.ember.duality.wardendragon.poc2.RealMeshMultiPocEntity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * The complexity POC renderer, deliberately stock - the multi-mesh model
 * renders through the unmodified {@link GeoEntityRenderer} path, which is
 * the "existing renderer infrastructure remains usable" proof point.
 *
 * <p>NO SCALE IS SET: geometry renders at 1 Blender unit = 1 block in the
 * production model coordinate system, so the screenshot evidence is
 * directly comparable to the production cube model and POC1.
 */
public class RealMeshMultiPocRenderer extends GeoEntityRenderer<RealMeshMultiPocEntity> {

    public RealMeshMultiPocRenderer(EntityRendererProvider.Context context) {
        super(context, new RealMeshMultiPocModel());
    }
}
