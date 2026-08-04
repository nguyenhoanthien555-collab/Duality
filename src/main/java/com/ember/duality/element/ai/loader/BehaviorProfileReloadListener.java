package com.ember.duality.element.ai.loader;

import com.ember.duality.Duality;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Event subscriber registering {@link BehaviorProfileLoader} during server resource reloading.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class BehaviorProfileReloadListener {

    private BehaviorProfileReloadListener() {}

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new BehaviorProfileLoader());
    }
}
