package com.ember.duality.integration.api;

import net.minecraftforge.eventbus.api.Event;

/**
 * Lifecycle events for integration providers.
 */
public final class IntegrationEvents {

    private IntegrationEvents() {}

    /** Fired when a provider successfully registers. */
    public static class IntegrationLoaded extends Event {
        private final String modId;
        public IntegrationLoaded(String modId) { this.modId = modId; }
        public String getModId() { return modId; }
    }

    /** Fired when a provider is unregistered. */
    public static class IntegrationUnloaded extends Event {
        private final String modId;
        public IntegrationUnloaded(String modId) { this.modId = modId; }
        public String getModId() { return modId; }
    }

    /** Fired when a provider fails to register. */
    public static class IntegrationFailed extends Event {
        private final String modId;
        private final String reason;
        public IntegrationFailed(String modId, String reason) { this.modId = modId; this.reason = reason; }
        public String getModId() { return modId; }
        public String getReason() { return reason; }
    }
}
