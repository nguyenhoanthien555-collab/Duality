package com.ember.duality.sound;

import net.minecraftforge.eventbus.api.Event;

/**
 * Custom Forge events for the Sound Framework.
 *
 * Other systems subscribe to these events to react to sound
 * lifecycle changes without polling. Fired on the Forge EVENT_BUS.
 *
 * The framework orchestrates sound profiles through events.
 * Client-side handlers do the actual Minecraft sound engine calls.
 * This decouples sound DESIGN from sound PLAYBACK.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 11_SOUND_DESIGN.md §2 — Dynamic Mixing
 */
public final class SoundEvents {

    private SoundEvents() {}

    /** Fired when a sound is requested to play. Cancellable. */
    public static class SoundRequested extends Event {
        private final SoundProfile profile;
        private final SoundContext context;
        public SoundRequested(SoundProfile profile, SoundContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public SoundProfile getProfile() { return profile; }
        public SoundContext getContext() { return context; }
    }

    /** Fired when a sound begins playing. */
    public static class SoundStarted extends Event {
        private final SoundProfile profile;
        private final SoundContext context;
        public SoundStarted(SoundProfile profile, SoundContext ctx) {
            this.profile = profile;
            this.context = ctx;
        }
        public SoundProfile getProfile() { return profile; }
        public SoundContext getContext() { return context; }
    }

    /** Fired when a sound is stopped (natural end or manual). */
    public static class SoundStopped extends Event {
        private final SoundProfile profile;
        private final SoundContext context;
        private final String reason;
        public SoundStopped(SoundProfile profile, SoundContext ctx, String reason) {
            this.profile = profile;
            this.context = ctx;
            this.reason = reason;
        }
        public SoundProfile getProfile() { return profile; }
        public SoundContext getContext() { return context; }
        public String getReason() { return reason; }
    }

    /** Fired when a sound is interrupted by a higher-priority sound. */
    public static class SoundInterrupted extends Event {
        private final SoundProfile interrupted;
        private final SoundProfile by;
        private final SoundContext context;
        public SoundInterrupted(SoundProfile interrupted, SoundProfile by, SoundContext ctx) {
            this.interrupted = interrupted;
            this.by = by;
            this.context = ctx;
        }
        public SoundProfile getInterrupted() { return interrupted; }
        public SoundProfile getBy() { return by; }
        public SoundContext getContext() { return context; }
    }

    /** Fired when music transitions to a new track. */
    public static class MusicTransition extends Event {
        private final SoundProfile fromTrack;
        private final SoundProfile toTrack;
        private final SoundContext context;
        public MusicTransition(SoundProfile from, SoundProfile to, SoundContext ctx) {
            this.fromTrack = from;
            this.toTrack = to;
            this.context = ctx;
        }
        public SoundProfile getFromTrack() { return fromTrack; }
        public SoundProfile getToTrack() { return toTrack; }
        public SoundContext getContext() { return context; }
    }

    /** Fired when a voice line is requested. Cancellable. */
    public static class VoiceRequested extends Event {
        private final SoundProfile profile;
        private final SoundContext context;
        private final String dialogueLine;
        public VoiceRequested(SoundProfile profile, SoundContext ctx, String line) {
            this.profile = profile;
            this.context = ctx;
            this.dialogueLine = line;
        }
        public SoundProfile getProfile() { return profile; }
        public SoundContext getContext() { return context; }
        public String getDialogueLine() { return dialogueLine; }
    }
}
