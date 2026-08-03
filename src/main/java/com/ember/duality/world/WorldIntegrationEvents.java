package com.ember.duality.world;

import net.minecraftforge.eventbus.api.Event;
import net.minecraft.resources.ResourceLocation;

/**
 * Events for world content discovery and completion.
 */
public final class WorldIntegrationEvents {

    private WorldIntegrationEvents() {}

    public static class WorldContentDiscovered extends Event {
        private final java.util.UUID playerId;
        private final WorldContentProfile profile;
        public WorldContentDiscovered(java.util.UUID pid, WorldContentProfile p) { playerId = pid; profile = p; }
        public java.util.UUID getPlayerId() { return playerId; }
        public WorldContentProfile getProfile() { return profile; }
    }

    public static class WorldContentCompleted extends Event {
        private final java.util.UUID playerId;
        private final WorldContentProfile profile;
        public WorldContentCompleted(java.util.UUID pid, WorldContentProfile p) { playerId = pid; profile = p; }
        public java.util.UUID getPlayerId() { return playerId; }
        public WorldContentProfile getProfile() { return profile; }
    }
}
