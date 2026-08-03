package com.ember.duality.combatfeel;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Combat Feel Framework.
 *
 * Other systems subscribe to these events to react to combat feel
 * lifecycle changes without polling. Fired on the Forge EVENT_BUS.
 *
 * The framework orchestrates combat feel through events.
 * Client-side renderers consume these events and produce the
 * actual sensory output — camera movement, hit-stop, sparks,
 * screen effects, and weapon trails.
 *
 * === DESIGN PHILOSOPHY ===
 * Gameplay publishes. Framework orchestrates. Renderers produce.
 */
public final class CombatFeelEvents {

    private CombatFeelEvents() {}

    /** Fired when a combat feel effect is requested. Cancellable. */
    public static class CombatFeelRequested extends Event {
        private final CombatFeelProfile profile;
        private final CombatFeelContext context;
        public CombatFeelRequested(CombatFeelProfile profile, CombatFeelContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public CombatFeelProfile getProfile() { return profile; }
        public CombatFeelContext getContext() { return context; }
    }

    /** Fired when a combat feel effect begins. */
    public static class CombatFeelStarted extends Event {
        private final CombatFeelProfile profile;
        private final CombatFeelContext context;
        public CombatFeelStarted(CombatFeelProfile profile, CombatFeelContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public CombatFeelProfile getProfile() { return profile; }
        public CombatFeelContext getContext() { return context; }
    }

    /** Fired when a combat feel effect ends (duration expired or manual). */
    public static class CombatFeelStopped extends Event {
        private final CombatFeelProfile profile;
        private final CombatFeelContext context;
        private final String reason;
        public CombatFeelStopped(CombatFeelProfile profile, CombatFeelContext ctx, String reason) {
            this.profile = profile;
            this.context = ctx;
            this.reason = reason;
        }
        public CombatFeelProfile getProfile() { return profile; }
        public CombatFeelContext getContext() { return context; }
        public String getReason() { return reason; }
    }

    /** Fired when a combat feel effect is interrupted by a higher-priority effect. */
    public static class CombatFeelInterrupted extends Event {
        private final CombatFeelProfile interrupted;
        private final CombatFeelProfile by;
        private final CombatFeelContext context;
        public CombatFeelInterrupted(CombatFeelProfile interrupted, CombatFeelProfile by,
                                      CombatFeelContext ctx) {
            this.interrupted = interrupted;
            this.by = by;
            this.context = ctx;
        }
        public CombatFeelProfile getInterrupted() { return interrupted; }
        public CombatFeelProfile getBy() { return by; }
        public CombatFeelContext getContext() { return context; }
    }

    /** Fired when a perfect dodge is detected. Cancellable. */
    public static class PerfectDodgeTriggered extends Event {
        private final CombatFeelContext context;
        public PerfectDodgeTriggered(CombatFeelContext ctx) { this.context = ctx; }
        public CombatFeelContext getContext() { return context; }
    }

    /** Fired when a perfect parry is detected. Cancellable. */
    public static class PerfectParryTriggered extends Event {
        private final CombatFeelContext context;
        public PerfectParryTriggered(CombatFeelContext ctx) { this.context = ctx; }
        public CombatFeelContext getContext() { return context; }
    }

    /** Fired when an execution sequence begins. */
    public static class ExecutionStarted extends Event {
        private final CombatFeelContext context;
        public ExecutionStarted(CombatFeelContext ctx) { this.context = ctx; }
        public CombatFeelContext getContext() { return context; }
    }

    /** Fired when an execution sequence finishes. */
    public static class ExecutionFinished extends Event {
        private final CombatFeelContext context;
        public ExecutionFinished(CombatFeelContext ctx) { this.context = ctx; }
        public CombatFeelContext getContext() { return context; }
    }
}
