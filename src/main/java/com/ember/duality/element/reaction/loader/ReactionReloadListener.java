package com.ember.duality.element.reaction.loader;

import com.ember.duality.Duality;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Subscribes to {@link AddReloadListenerEvent} to register {@link ReactionLoader} with Forge's server resource manager.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ReactionReloadListener {

    private ReactionReloadListener() {}

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new ReactionLoader());
    }
}
