package com.ember.duality.element.resistance.loader;

import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Subscribes to {@link AddReloadListenerEvent} to register {@link ResistanceLoader} with Forge's server resource manager.
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ResistanceReloadListener {

    private ResistanceReloadListener() {}

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new ResistanceLoader());
    }
}
