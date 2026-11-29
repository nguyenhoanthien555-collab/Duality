package com.ember.duality.wardendragon.g1.client;

import com.ember.duality.wardendragon.client.mesh.WeightedMeshEntityRenderer;
import com.ember.duality.wardendragon.g1.WardenDragonG1PreviewEntity;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** Pre-activation entity retained for isolated weighted-render diagnostics. */
public final class WardenDragonG1PreviewRenderer
        extends WeightedMeshEntityRenderer<WardenDragonG1PreviewEntity> {
    public WardenDragonG1PreviewRenderer(EntityRendererProvider.Context context) {
        super(context, new WardenDragonG1PreviewModel(), false);
    }
}
