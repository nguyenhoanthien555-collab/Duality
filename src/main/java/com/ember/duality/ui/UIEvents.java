package com.ember.duality.ui;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the UI Framework.
 *
 * Other systems subscribe to these events to react to UI element
 * lifecycle changes without polling. Fired on the Forge EVENT_BUS.
 *
 * The framework orchestrates UI profiles through events.
 * Client-side HUD renderers consume these events and do the actual
 * Minecraft GUI calls. This decouples UI DESIGN from UI RENDERING.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 13_UI_UX.md — UI Events and Rendering
 */
public final class UIEvents {

    private UIEvents() {}

    /** Fired when a UI element is requested. Cancellable. */
    public static class UIRequested extends Event {
        private final UIProfile profile;
        private final UIContext context;
        public UIRequested(UIProfile profile, UIContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public UIProfile getProfile() { return profile; }
        public UIContext getContext() { return context; }
    }

    /** Fired when a UI element is shown to the player. */
    public static class UIShown extends Event {
        private final UIProfile profile;
        private final UIContext context;
        public UIShown(UIProfile profile, UIContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public UIProfile getProfile() { return profile; }
        public UIContext getContext() { return context; }
    }

    /** Fired when a UI element is hidden (duration end or manual). */
    public static class UIHidden extends Event {
        private final UIProfile profile;
        private final UIContext context;
        private final String reason;
        public UIHidden(UIProfile profile, UIContext ctx, String reason) {
            this.profile = profile;
            this.context = ctx;
            this.reason = reason;
        }
        public UIProfile getProfile() { return profile; }
        public UIContext getContext() { return context; }
        public String getReason() { return reason; }
    }

    /** Fired when a UI element is interrupted by a higher-priority element. */
    public static class UIInterrupted extends Event {
        private final UIProfile interrupted;
        private final UIProfile by;
        private final UIContext context;
        public UIInterrupted(UIProfile interrupted, UIProfile by, UIContext ctx) {
            this.interrupted = interrupted;
            this.by = by;
            this.context = ctx;
        }
        public UIProfile getInterrupted() { return interrupted; }
        public UIProfile getBy() { return by; }
        public UIContext getContext() { return context; }
    }

    /** Fired when a toast notification is requested. */
    public static class ToastRequested extends Event {
        private final UIProfile profile;
        private final UIContext context;
        private final String message;
        public ToastRequested(UIProfile profile, UIContext ctx, String message) {
            this.profile = profile;
            this.context = ctx;
            this.message = message;
        }
        public UIProfile getProfile() { return profile; }
        public UIContext getContext() { return context; }
        public String getMessage() { return message; }
    }

    /** Fired when a fullscreen overlay is requested. */
    public static class OverlayRequested extends Event {
        private final UIProfile profile;
        private final UIContext context;
        public OverlayRequested(UIProfile profile, UIContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public UIProfile getProfile() { return profile; }
        public UIContext getContext() { return context; }
    }

    /** Fired when a boss health bar is requested. */
    public static class BossBarRequested extends Event {
        private final UIProfile profile;
        private final UIContext context;
        public BossBarRequested(UIProfile profile, UIContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public UIProfile getProfile() { return profile; }
        public UIContext getContext() { return context; }
    }
}
