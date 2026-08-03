package com.ember.duality.exploration;

import com.ember.duality.world.WorldContentProfile;
import net.minecraftforge.eventbus.api.Event;

/**
 * Events for world exploration discoveries.
 */
public final class DiscoveryEvents {

    private DiscoveryEvents() {}

    /** Fired when a player discovers world content for the first time. */
    public static class DiscoveryUnlocked extends Event {
        private final java.util.UUID playerId;
        private final WorldContentProfile profile;
        public DiscoveryUnlocked(java.util.UUID pid, WorldContentProfile p) { playerId = pid; profile = p; }
        public java.util.UUID getPlayerId() { return playerId; }
        public WorldContentProfile getProfile() { return profile; }
    }

    /** Fired the first time a player enters a dimension. */
    public static class FirstDimensionEntered extends Event {
        private final java.util.UUID playerId;
        private final String dimensionId;
        public FirstDimensionEntered(java.util.UUID pid, String dimId) { playerId = pid; dimensionId = dimId; }
        public java.util.UUID getPlayerId() { return playerId; }
        public String getDimensionId() { return dimensionId; }
    }
}
