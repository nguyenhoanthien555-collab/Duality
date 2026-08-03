package com.ember.duality.client.sound;

import com.ember.duality.client.ClientScheduler;

/**
 * Handles smooth crossfade transitions between music tracks.
 *
 * When a new track is requested, the controller:
 * 1. Begins fading out the current track
 * 2. Waits for fade-out to complete
 * 3. Begins playing the new track with fade-in
 * 4. Fires completion callback
 *
 * Uses ClientScheduler for fade timing. Supports multiple
 * easing curves for different musical moods.
 */
public class CrossfadeController {

    private ManagedSoundInstance fromTrack;
    private ManagedSoundInstance toTrack;
    private CrossfadeState state;
    private float progress; // 0.0 = old track, 1.0 = new track
    private int fadeOutTicks;
    private int fadeInTicks;
    private int elapsedTicks;
    private String animationId;
    private Runnable onComplete;

    public CrossfadeController() {
        this.state = CrossfadeState.IDLE;
    }

    // ===== START =====

    /**
     * Begin a crossfade from one track to another.
     *
     * @param fromTrack    Currently playing track (may be null for cold start)
     * @param toTrack      New track to transition to
     * @param fadeOutTicks Duration of the fade-out phase
     * @param fadeInTicks  Duration of the fade-in phase
     * @param onComplete   Callback when transition finishes
     */
    public void start(ManagedSoundInstance fromTrack, ManagedSoundInstance toTrack,
                      int fadeOutTicks, int fadeInTicks, Runnable onComplete) {
        cancel();
        this.fromTrack = fromTrack;
        this.toTrack = toTrack;
        this.fadeOutTicks = fadeOutTicks;
        this.fadeInTicks = fadeInTicks;
        this.elapsedTicks = 0;
        this.progress = 0f;
        this.onComplete = onComplete;

        if (fromTrack != null) {
            this.state = CrossfadeState.FADING_OUT;
        } else {
            // Cold start — skip to fade-in
            this.state = CrossfadeState.FADING_IN;
            toTrack.setVolume(0f);
            toTrack.start();
        }

        this.animationId = ClientScheduler.animate(fadeOutTicks + fadeInTicks);
    }

    // ===== UPDATE =====

    /** Call every tick while a crossfade is in progress. */
    public void update() {
        if (state == CrossfadeState.IDLE) return;

        elapsedTicks++;
        float totalTicks = fadeOutTicks + fadeInTicks;
        progress = Math.min(1f, elapsedTicks / totalTicks);

        switch (state) {
            case FADING_OUT -> {
                if (fromTrack != null && fromTrack.isActive()) {
                    float vol = 1f - easeOut(Math.min(1f, (float) elapsedTicks / fadeOutTicks));
                    fromTrack.fadeVolume(vol, 0);
                }
                if (elapsedTicks >= fadeOutTicks) {
                    if (fromTrack != null) fromTrack.stop();
                    state = CrossfadeState.FADING_IN;
                    toTrack.setVolume(0f);
                    toTrack.start();
                }
            }
            case FADING_IN -> {
                float vol = easeIn(Math.min(1f, (float) (elapsedTicks - fadeOutTicks) / fadeInTicks));
                toTrack.fadeVolume(vol, 0);
                if (elapsedTicks >= fadeOutTicks + fadeInTicks) {
                    toTrack.fadeVolume(1f, 0);
                    state = CrossfadeState.COMPLETE;
                    if (onComplete != null) onComplete.run();
                    state = CrossfadeState.IDLE;
                }
            }
        }
    }

    // ===== CANCEL =====

    /** Abort an in-progress crossfade. */
    public void cancel() {
        if (animationId != null) {
            ClientScheduler.cancel(animationId);
            animationId = null;
        }
        state = CrossfadeState.IDLE;
        fromTrack = null;
        toTrack = null;
    }

    // ===== QUERIES =====

    public boolean isFinished() { return state == CrossfadeState.IDLE; }
    public boolean isInProgress() { return state != CrossfadeState.IDLE && state != CrossfadeState.COMPLETE; }
    public float getProgress() { return progress; }
    public CrossfadeState getState() { return state; }

    // ===== EASING =====

    private float easeIn(float t) { return t * t; }
    private float easeOut(float t) { return 1f - (1f - t) * (1f - t); }

    // ===== INNER TYPE =====

    public enum CrossfadeState {
        IDLE, FADING_OUT, FADING_IN, COMPLETE
    }
}
