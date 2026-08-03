package com.ember.duality.presence;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Presence Framework.
 *
 * Other systems subscribe to these events to react to presence changes
 * without polling. Fired on the Forge EVENT_BUS.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 */
public final class PresenceEvents {

    private PresenceEvents() {}

    /** Fired when a new presence is created. */
    public static class Created extends Event {
        private final PresenceContext context;
        public Created(PresenceContext ctx) { this.context = ctx; }
        public PresenceContext getContext() { return context; }
    }

    /** Fired when an existing presence changes intensity or radius. */
    public static class Changed extends Event {
        private final PresenceContext oldContext;
        private final PresenceContext newContext;
        public Changed(PresenceContext oldCtx, PresenceContext newCtx) {
            this.oldContext = oldCtx;
            this.newContext = newCtx;
        }
        public PresenceContext getOldContext() { return oldContext; }
        public PresenceContext getNewContext() { return newContext; }
    }

    /** Fired when a presence ends (entity dies, encounter ends, entity despawns). */
    public static class Ended extends Event {
        private final PresenceContext context;
        public Ended(PresenceContext ctx) { this.context = ctx; }
        public PresenceContext getContext() { return context; }
    }
}
