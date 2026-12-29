package com.ember.duality.element.resistance.loader;

import com.ember.duality.Duality;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Subscribes to {@link AddReloadListenerEvent} to register {@link ResistanceLoader} with Forge's server resource manager.
 * Runs at {@link EventPriority#LOW} so {@code ReactionLoader} populates {@code ReactionRegistry} before
 * {@code ResistanceValidator} validates {@code blockedReactions} cross-references.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ResistanceReloadListener {

    private ResistanceReloadListener() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new ResistanceLoader());
    }
}
