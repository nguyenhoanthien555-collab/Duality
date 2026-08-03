package com.ember.duality.client.sound;

import com.ember.duality.Duality;
import com.ember.duality.sound.SoundContext;
import com.ember.duality.sound.SoundProfile;

/**
 * Manages background music playback through a single active track.
 *
 * Only one music track plays at a time. New tracks crossfade
 * over the current one. Supports loop, pause, resume, and
 * smooth fades via CrossfadeController.
 */
public class MusicChannel {

    private ManagedSoundInstance currentTrack;
    private final CrossfadeController crossfade;
    private boolean paused;

    public MusicChannel() {
        this.crossfade = new CrossfadeController();
    }

    // ===== PLAY =====

    /** Play a music track. Crossfades over the current track if one is playing. */
    public void play(SoundProfile profile, SoundContext context) {
        ManagedSoundInstance newTrack = new ManagedSoundInstance(
                profile, context,
                ManagedSoundInstance.createMinecraftInstance(profile, context));

        int fadeOut = currentTrack != null
                ? currentTrack.getProfile().getFadeOutTicks() : 10;
        int fadeIn = profile.getFadeInTicks();

        crossfade.start(currentTrack, newTrack, fadeOut, fadeIn, () -> {
            currentTrack = newTrack;
            Duality.LOGGER.debug("MusicChannel: transition complete → {}", profile.getId());
        });

        if (currentTrack == null) {
            currentTrack = newTrack;
        }
    }

    /** Crossfade to a new track using an external profile. */
    public void crossfade(SoundProfile toTrack, SoundContext context) {
        play(toTrack, context);
    }

    // ===== STOP / PAUSE / RESUME =====

    /** Stop current music immediately. */
    public void stop() {
        crossfade.cancel();
        if (currentTrack != null && currentTrack.isActive()) {
            currentTrack.stop();
        }
        currentTrack = null;
    }

    /** Pause current music. */
    public void pause() {
        if (currentTrack != null && currentTrack.isActive()) {
            currentTrack.pause();
            paused = true;
        }
    }

    /** Resume paused music. */
    public void resume() {
        if (currentTrack != null && paused) {
            currentTrack.resume();
            paused = false;
        }
    }

    // ===== TICK =====

    /** Update crossfade progress and track state. */
    public void tick() {
        crossfade.update();
        if (currentTrack != null) {
            currentTrack.tick();
        }
    }

    // ===== QUERIES =====

    public ManagedSoundInstance getCurrentTrack() { return currentTrack; }
    public boolean isPlaying() { return currentTrack != null && currentTrack.isActive(); }
    public boolean isCrossfading() { return crossfade.isInProgress(); }
    public boolean isPaused() { return paused; }
}
