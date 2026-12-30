package com.ember.duality.eclipse.client;

import com.ember.duality.Duality;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.loading.object.BakedModelFactory;

/**
 * Self-contained MOD-bus client registration for the Eclipse Blade's isolated
 * {@code duality_eclipse} sculpted {@code poly_mesh} factory.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EclipseBladeClientEvents {

    private EclipseBladeClientEvents() {}

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        BakedModelFactory.register(EclipseBladeGeoModelFactory.NAMESPACE,
                new EclipseBladeGeoModelFactory());
        Duality.LOGGER.info("Registered Eclipse Blade poly_mesh factory for namespace={}",
                EclipseBladeGeoModelFactory.NAMESPACE);
    }
}
