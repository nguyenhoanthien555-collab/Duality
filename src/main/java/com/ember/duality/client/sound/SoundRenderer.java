package com.ember.duality.client.sound;

import com.ember.duality.Duality;
import com.ember.duality.client.ClientRenderContext;
import com.ember.duality.sound.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Central renderer for all Duality sound playback.
 *
 * Receives dispatch requests from ClientRenderAPI and routes them
 * to the appropriate channel: MusicChannel, VoiceChannel, or SFXChannel.
 *
 * This is the ONLY class in the codebase that directly interfaces
 * with Minecraft's SoundManager (via ManagedSoundInstance).
 *
 * === CHANNEL ROUTING ===
 * MUSIC, BOSS categories     → MusicChannel
 * VOICE, RELIC categories     → VoiceChannel
 * COMBAT, AMBIENT, WORLD, UI  → SFXChannel
 *
 * === DESIGN BIBLE REFERENCE ===
 * 11_SOUND_DESIGN.md §2 — Dynamic Mixing
 * 01_CORE_FRAMEWORK.md §8 — Rendering Separation
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class SoundRenderer {

    private static final MusicChannel music = new MusicChannel();
    private static final SubtitleRenderer subtitles = new SubtitleRenderer();
    private static final VoiceChannel voice = new VoiceChannel(subtitles);
    private static final SFXChannel sfx = new SFXChannel();

    private static boolean initialized;

    private SoundRenderer() {}

    // ===== PUBLIC API =====

    /**
     * Play a sound through the appropriate channel.
     * Called by ClientRenderAPI.dispatchSound().
     */
    public static void play(SoundProfile profile, SoundContext context) {
        if (!Minecraft.getInstance().isSameThread()) {
            Minecraft.getInstance().execute(() -> play(profile, context));
            return;
        }
        ensureInit();
        // Skip abstract profile IDs that have no registered SoundEvent / sounds.json entry
        // (avoids SoundEngine "Unable to play unknown soundEvent: duality:music.boss" log spam).
        if (Minecraft.getInstance().getSoundManager().getSoundEvent(profile.getId()) == null) {
            Duality.LOGGER.debug("Skipping unmapped sound profile: {}", profile.getId());
            return;
        }

        switch (profile.getCategory()) {
            case MUSIC, BOSS -> {
                music.play(profile, context);
                SoundCache.cacheProfile(profile);
            }
            case VOICE, RELIC -> {
                String line = context.getMetadata("dialogue_line", String.class);
                voice.playVoice(profile, context, line != null ? line : "");
            }
            default -> sfx.play(profile, context);
        }
    }

    /**
     * Request a voice line with explicit dialogue text.
     */
    public static void playVoice(SoundProfile profile, SoundContext context, String dialogueLine) {
        if (!Minecraft.getInstance().isSameThread()) {
            Minecraft.getInstance().execute(() -> playVoice(profile, context, dialogueLine));
            return;
        }
        ensureInit();
        voice.playVoice(profile, context, dialogueLine);
    }

    /**
     * Stop a specific sound by profile ID.
     */
    public static void stop(ResourceLocation profileId) {
        if (!Minecraft.getInstance().isSameThread()) {
            Minecraft.getInstance().execute(() -> stop(profileId));
            return;
        }
        String key = profileId.toString();
        sfx.stop(key);
    }

    /**
     * Stop all sounds in a category.
     */
    public static void stopCategory(SoundCategory category) {
        if (!Minecraft.getInstance().isSameThread()) {
            Minecraft.getInstance().execute(() -> stopCategory(category));
            return;
        }
        switch (category) {
            case MUSIC, BOSS -> music.stop();
            case VOICE, RELIC -> voice.interrupt();
            default -> sfx.stopCategory(category);
        }
    }

    /**
     * Crossfade to a new music track.
     */
    public static void crossfade(SoundProfile toTrack, SoundContext context) {
        if (!Minecraft.getInstance().isSameThread()) {
            Minecraft.getInstance().execute(() -> crossfade(toTrack, context));
            return;
        }
        ensureInit();
        if (Minecraft.getInstance().getSoundManager().getSoundEvent(toTrack.getId()) == null) {
            Duality.LOGGER.debug("Skipping unmapped crossfade track: {}", toTrack.getId());
            return;
        }
        music.crossfade(toTrack, context);
        SoundCache.cacheProfile(toTrack);
    }

    // ===== LIFECYCLE =====

    /** Pause all channels. Called when game is paused or screen opens. */
    public static void pauseAll() {
        music.pause();
        sfx.pauseAll();
    }

    /** Resume all channels. Called when game resumes or screen closes. */
    public static void resumeAll() {
        music.resume();
        sfx.resumeAll();
    }

    /** Stop everything and clear state. */
    public static void shutdown() {
        music.stop();
        voice.interrupt();
        sfx.stopAll();
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        music.tick();
        voice.tick();
        sfx.tick();
        subtitles.tick();
    }

    /** Initialize and cache well-known profiles from registry. */
    private static void ensureInit() {
        if (initialized) return;
        initialized = true;

        // Pre-cache all registered sound profiles
        for (SoundProfile profile : SoundRegistry.getAll()) {
            SoundCache.cacheProfile(profile);
        }

        Duality.LOGGER.debug("SoundRenderer initialized: {} profiles cached", SoundCache.size());
    }

    // ===== QUERIES =====

    /** Returns true if music is currently playing. */
    public static boolean isMusicPlaying() {
        return music.isPlaying();
    }

    /** Returns true if a crossfade is in progress. */
    public static boolean isCrossfading() {
        return music.isCrossfading();
    }

    /** Returns true if a voice line is currently playing. */
    public static boolean isVoicePlaying() {
        return voice.isPlaying();
    }

    /** Returns the number of active SFX instances. */
    public static int getSFXCount() {
        return sfx.getActiveCount();
    }

    /** Returns the current music profile, or null. */
    public static SoundProfile getCurrentMusic() {
        ManagedSoundInstance track = music.getCurrentTrack();
        return track != null ? track.getProfile() : null;
    }
}
