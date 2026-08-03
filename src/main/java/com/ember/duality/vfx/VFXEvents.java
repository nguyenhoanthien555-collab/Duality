package com.ember.duality.vfx;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the VFX Framework.
 *
 * Other systems subscribe to these events to react to visual effect
 * lifecycle changes without polling. Fired on the Forge EVENT_BUS.
 *
 * The framework orchestrates VFX profiles through events.
 * Client-side renderers consume these events and do the actual
 * Minecraft particle/rendering calls. This decouples VFX DESIGN
 * from VFX RENDERING.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 12_VFX_GUIDELINES.md §1-5 — Visual Philosophy, Readability
 */
public final class VFXEvents {

    private VFXEvents() {}

    /** Fired when a visual effect is requested. Cancellable. */
    public static class VFXRequested extends Event {
        private final VFXProfile profile;
        private final VFXContext context;
        public VFXRequested(VFXProfile profile, VFXContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public VFXProfile getProfile() { return profile; }
        public VFXContext getContext() { return context; }
    }

    /** Fired when a visual effect begins playing. */
    public static class VFXStarted extends Event {
        private final VFXProfile profile;
        private final VFXContext context;
        public VFXStarted(VFXProfile profile, VFXContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public VFXProfile getProfile() { return profile; }
        public VFXContext getContext() { return context; }
    }

    /** Fired when a visual effect stops (natural duration end or manual). */
    public static class VFXStopped extends Event {
        private final VFXProfile profile;
        private final VFXContext context;
        private final String reason;
        public VFXStopped(VFXProfile profile, VFXContext ctx, String reason) {
            this.profile = profile;
            this.context = ctx;
            this.reason = reason;
        }
        public VFXProfile getProfile() { return profile; }
        public VFXContext getContext() { return context; }
        public String getReason() { return reason; }
    }

    /** Fired when a visual effect is interrupted by a higher-priority effect. */
    public static class VFXInterrupted extends Event {
        private final VFXProfile interrupted;
        private final VFXProfile by;
        private final VFXContext context;
        public VFXInterrupted(VFXProfile interrupted, VFXProfile by, VFXContext ctx) {
            this.interrupted = interrupted;
            this.by = by;
            this.context = ctx;
        }
        public VFXProfile getInterrupted() { return interrupted; }
        public VFXProfile getBy() { return by; }
        public VFXContext getContext() { return context; }
    }

    /** Fired when a screen effect is requested (bloom, vignette, flash). */
    public static class ScreenEffectRequested extends Event {
        private final VFXProfile profile;
        private final VFXContext context;
        public ScreenEffectRequested(VFXProfile profile, VFXContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public VFXProfile getProfile() { return profile; }
        public VFXContext getContext() { return context; }
    }

    /** Fired when a camera shake is requested. */
    public static class CameraShakeRequested extends Event {
        private final VFXProfile profile;
        private final VFXContext context;
        public CameraShakeRequested(VFXProfile profile, VFXContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public VFXProfile getProfile() { return profile; }
        public VFXContext getContext() { return context; }
    }
}
