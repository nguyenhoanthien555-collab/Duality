package com.ember.duality.wardendragon.poc.client;

import com.ember.duality.wardendragon.poc.RealMeshPocEntity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * The POC renderer, deliberately stock. This class existing in the tree is
 * half the POC's point: the real mesh renders through the unmodified
 * {@link GeoEntityRenderer} path - no render override, no custom vertex
 * emission, no RenderType - which is what "existing renderer infrastructure
 * remains usable" means in the POC's acceptance list.
 *
 * <p>NO SCALE IS SET: the horn renders at the same 1 Blender unit = 1 m the
 * production sculpt uses, in the same model coordinates, so the screenshot
 * evidence can be compared against the production cube model side by side.
 */
public class RealMeshPocRenderer extends GeoEntityRenderer<RealMeshPocEntity> {

    public RealMeshPocRenderer(EntityRendererProvider.Context context) {
        super(context, new RealMeshPocModel());
    }
}
