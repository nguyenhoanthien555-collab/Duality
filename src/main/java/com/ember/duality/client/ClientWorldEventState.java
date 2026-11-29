package com.ember.duality.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

/**
 * Client-side cache of the currently active Living World event.
 *
 * <p>Updated via {@link com.ember.duality.network.S2CWorldEventStatePacket}.
 * Read by {@link com.ember.duality.client.vfx.WorldEffectRenderer} to determine
 * which environmental preset to apply.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientWorldEventState {

    @Nullable
    private static String activeEventId;

    private ClientWorldEventState() {}

    public static void setActiveEvent(@Nullable String eventId) {
        activeEventId = eventId;
    }

    @Nullable
    public static String getActiveEvent() {
        return activeEventId;
    }

    public static boolean isEventActive(String eventId) {
        return eventId != null && eventId.equals(activeEventId);
    }

    public static void clear() {
        activeEventId = null;
    }
}
