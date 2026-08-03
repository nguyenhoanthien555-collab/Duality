package com.ember.duality.client.sound;

import com.ember.duality.Duality;
import com.ember.duality.sound.SoundContext;
import com.ember.duality.sound.SoundProfile;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages all non-music, non-voice sound effects.
 *
 * Supports unlimited concurrent playback of combat sounds,
 * UI feedback, loot stingers, ambient layers, and world effects.
 * Each sound is tracked independently and cleaned up when
 * it finishes or is stopped.
 */
public class SFXChannel {

    /** Active SFX instances: profile ID → instance. */
    private final Map<String, ManagedSoundInstance> active = new ConcurrentHashMap<>();

    // ===== PLAY =====

    /** Play a sound effect. Overwrites any existing sound with the same ID. */
    public void play(SoundProfile profile, SoundContext context) {
        String key = profile.getId().toString();

        // Stop existing instance with same key if present
        ManagedSoundInstance existing = active.get(key);
        if (existing != null && existing.isActive()) {
            existing.stop();
        }

        ManagedSoundInstance instance = new ManagedSoundInstance(
                profile, context,
                ManagedSoundInstance.createMinecraftInstance(profile, context));
        instance.start();
        active.put(key, instance);
        Duality.LOGGER.debug("SFXChannel: played {} cat={}", profile.getId(), profile.getCategory());
    }

    // ===== STOP =====

    /** Stop a specific sound by profile ID. */
    public void stop(String profileId) {
        ManagedSoundInstance instance = active.remove(profileId);
        if (instance != null && instance.isActive()) {
            instance.stop();
        }
    }

    /** Stop all sounds in a category. */
    public void stopCategory(com.ember.duality.sound.SoundCategory category) {
        List<String> toRemove = new ArrayList<>();
        for (Map.Entry<String, ManagedSoundInstance> entry : active.entrySet()) {
            if (entry.getValue().getProfile().getCategory() == category) {
                toRemove.add(entry.getKey());
            }
        }
        for (String key : toRemove) {
            stop(key);
        }
    }

    /** Stop all SFX. */
    public void stopAll() {
        for (String key : new ArrayList<>(active.keySet())) {
            stop(key);
        }
    }

    // ===== PAUSE / RESUME =====

    /** Pause all SFX. */
    public void pauseAll() {
        for (ManagedSoundInstance instance : active.values()) {
            if (instance.isActive()) {
                instance.pause();
            }
        }
    }

    /** Resume all paused SFX. */
    public void resumeAll() {
        for (ManagedSoundInstance instance : active.values()) {
            if (instance.getState() == ManagedSoundInstance.SoundState.PAUSED) {
                instance.resume();
            }
        }
    }

    // ===== TICK =====

    /** Update all active instances, remove finished ones. */
    public void tick() {
        List<String> finished = new ArrayList<>();
        for (Map.Entry<String, ManagedSoundInstance> entry : active.entrySet()) {
            entry.getValue().tick();
            if (!entry.getValue().isActive()) {
                finished.add(entry.getKey());
            }
        }
        for (String key : finished) {
            active.remove(key);
        }
    }

    /** Remove all finished instances without firing stop events. */
    public void cleanup() {
        active.values().removeIf(instance -> !instance.isActive());
    }

    // ===== QUERIES =====

    public boolean isPlaying(String profileId) {
        ManagedSoundInstance instance = active.get(profileId);
        return instance != null && instance.isActive();
    }

    public int getActiveCount() { return active.size(); }
}
