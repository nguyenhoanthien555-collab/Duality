package com.ember.duality.client.sound;

import com.ember.duality.sound.SoundContext;
import com.ember.duality.sound.SoundProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;

/**
 * Wrapper around a Minecraft SoundInstance that carries Duality
 * SoundProfile metadata, supports pause/resume, and tracks
 * remaining duration for non-looping sounds.
 *
 * This is the bridge between the framework's abstract SoundProfile
 * and Minecraft's concrete SoundInstance API.
 */
public class ManagedSoundInstance {

    private final SoundProfile profile;
    private final SoundContext context;
    private final SoundInstance instance;
    private SoundState state;
    private int remainingTicks;
    private float currentVolume;
    private float targetVolume;

    public ManagedSoundInstance(SoundProfile profile, SoundContext context, SoundInstance instance) {
        this.profile = profile;
        this.context = context;
        this.instance = instance;
        this.state = SoundState.PLAYING;
        this.remainingTicks = -1; // Duration determined by audio file; looping sounds run until stopped
        this.currentVolume = profile.getVolume();
        this.targetVolume = profile.getVolume();
    }

    // ===== LIFECYCLE =====

    public void start() {
        Minecraft.getInstance().getSoundManager().play(instance);
        state = SoundState.PLAYING;
    }

    public void stop() {
        Minecraft.getInstance().getSoundManager().stop(instance);
        state = SoundState.STOPPED;
    }

    public void pause() {
        if (state == SoundState.PLAYING) {
            Minecraft.getInstance().getSoundManager().stop(instance);
            state = SoundState.PAUSED;
        }
    }

    public void resume() {
        if (state == SoundState.PAUSED) {
            Minecraft.getInstance().getSoundManager().play(instance);
            state = SoundState.PLAYING;
        }
    }

    public void setVolume(float volume) {
        this.targetVolume = volume;
    }

    public void fadeVolume(float target, int ticksRemaining) {
        if (ticksRemaining <= 0) {
            this.currentVolume = target;
            this.targetVolume = target;
        } else {
            this.targetVolume = target;
        }
    }

    // ===== TICK =====

    /**
     * Called each client tick. Updates remaining duration, applies
     * fade-in/fade-out volume interpolation, and auto-stops when done.
     */
    public void tick() {
        if (state != SoundState.PLAYING) return;

        // Volume interpolation
        if (Math.abs(currentVolume - targetVolume) > 0.01f) {
            currentVolume += (targetVolume - currentVolume) * 0.15f;
            if (Math.abs(currentVolume - targetVolume) < 0.01f) {
                currentVolume = targetVolume;
            }
        }

        // Duration tracking (non-looping only)
        if (!profile.isLoop() && remainingTicks > 0) {
            remainingTicks--;
            if (remainingTicks <= 0) {
                stop();
            }
        }
    }

    // ===== GETTERS =====

    public SoundProfile getProfile() { return profile; }
    public SoundContext getContext() { return context; }
    public SoundState getState() { return state; }
    public SoundInstance getMinecraftInstance() { return instance; }
    public float getCurrentVolume() { return currentVolume; }
    public float getTargetVolume() { return targetVolume; }
    public boolean isActive() { return state == SoundState.PLAYING || state == SoundState.PAUSED; }

    // ===== FACTORY =====

    /**
     * Create a Minecraft SoundInstance from a Duality SoundProfile.
     */
    public static SoundInstance createMinecraftInstance(SoundProfile profile, SoundContext context) {
        BlockPos pos = context.getPosition() != null ? context.getPosition() : BlockPos.ZERO;
        SoundSource source = mapCategory(profile.getCategory());

        net.minecraft.util.RandomSource random = (Minecraft.getInstance().level != null)
                ? Minecraft.getInstance().level.getRandom()
                : net.minecraft.util.RandomSource.create();

        return new SimpleSoundInstance(
                profile.getId(),
                source,
                profile.getVolume(),
                profile.getPitch(),
                random,
                profile.isLoop(),
                0,
                SimpleSoundInstance.Attenuation.LINEAR,
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5,
                false
        );
    }

    private static SoundSource mapCategory(com.ember.duality.sound.SoundCategory cat) {
        return switch (cat) {
            case MUSIC -> SoundSource.MUSIC;
            case VOICE -> SoundSource.VOICE;
            case COMBAT -> SoundSource.HOSTILE;
            case AMBIENT, WORLD -> SoundSource.AMBIENT;
            case UI -> SoundSource.MASTER;
            case RELIC -> SoundSource.PLAYERS;
            case BOSS -> SoundSource.HOSTILE;
        };
    }

    // ===== INNER TYPE =====

    public enum SoundState {
        PLAYING, PAUSED, STOPPED
    }
}
