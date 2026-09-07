package com.ember.duality.wardendragon.client;

import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Renderer for the Warden Dragon. Everything it needs comes from {@link WardenDragonModel}.
 *
 * <p>NO SCALE IS SET, on purpose. {@code withScale} multiplies whatever size the {@code .geo.json}
 * declares, and that file does not exist yet, so any factor chosen now would be a guess about a number
 * that has not been authored. The source creature is roughly 37.9 m tall and 75 m long at 1 Blender
 * unit = 1 m, which is about 607 Bedrock model units - far past anything a model is normally authored
 * at - so the visual scale and the collision box are two independent decisions that both wait on the
 * model. See EXPORT_MAPPING.md §6.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §6 - scale, origin and root
 */
public class WardenDragonRenderer extends GeoEntityRenderer<WardenDragonEntity> {

    public WardenDragonRenderer(EntityRendererProvider.Context context) {
        super(context, new WardenDragonModel());
    }
}
