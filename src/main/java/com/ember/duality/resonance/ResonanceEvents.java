package com.ember.duality.resonance;

import net.minecraftforge.eventbus.api.Event;
import net.minecraft.resources.ResourceLocation;

/**
 * Events for resonance activation/deactivation.
 */
public final class ResonanceEvents {

    private ResonanceEvents() {}

    public static class ResonanceActivated extends Event {
        private final java.util.UUID playerId;
        private final ResonanceProfile profile;
        public ResonanceActivated(java.util.UUID pid, ResonanceProfile p) { playerId = pid; profile = p; }
        public java.util.UUID getPlayerId() { return playerId; }
        public ResonanceProfile getProfile() { return profile; }
    }

    public static class ResonanceDeactivated extends Event {
        private final java.util.UUID playerId;
        private final ResonanceProfile profile;
        public ResonanceDeactivated(java.util.UUID pid, ResonanceProfile p) { playerId = pid; profile = p; }
        public java.util.UUID getPlayerId() { return playerId; }
        public ResonanceProfile getProfile() { return profile; }
    }
}
