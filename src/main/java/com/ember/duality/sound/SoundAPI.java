package com.ember.duality.sound;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/**
 * Public API for the Sound Framework.
 *
 * All other systems interact with sound through this interface.
 * Never access SoundManager directly.
 *
 * === USAGE ===
 * // Play a sound
 * SoundProfile profile = SoundRegistry.get(soundId);
 * SoundContext ctx = SoundContext.builder().player(player).build();
 * SoundAPI.play(profile, ctx);
 *
 * // Request boss music
 * SoundAPI.requestBossMusic(player, "arbiter");
 *
 * // Request a voice line
 * SoundAPI.requestVoice(player, "arbiter_defeated", "It is done.");
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 11_SOUND_DESIGN.md §2-6 — Audio Systems
 */
public final class SoundAPI {

    private SoundAPI() {}

    // ===== PLAY / STOP =====

    /**
     * Request a sound to play.
     * Returns true if the sound was accepted (not on cooldown, not cancelled).
     */
    public static boolean play(SoundProfile profile, SoundContext context) {
        return SoundManager.play(profile, context);
    }

    /** Play a registered sound by ID with a simple context. */
    public static boolean play(ResourceLocation soundId, SoundContext context) {
        SoundProfile profile = SoundRegistry.get(soundId);
        if (profile == null) return false;
        return SoundManager.play(profile, context);
    }

    /** Stop a specific sound. */
    public static void stop(ResourceLocation soundId, String reason) {
        SoundManager.stop(soundId, reason);
    }

    /** Stop all sounds in a category. */
    public static void stopCategory(SoundCategory category, String reason) {
        SoundManager.stopCategory(category, reason);
    }

    /** Crossfade to a new music track. */
    public static void crossfade(SoundProfile toTrack, SoundContext context) {
        SoundManager.crossfade(toTrack, context);
    }

    // ===== QUERIES =====

    /** Returns true if the given sound ID is currently playing. */
    public static boolean isPlaying(ResourceLocation soundId) {
        return SoundManager.isPlaying(soundId);
    }

    /** Returns the current music profile, or null. */
    public static SoundProfile getCurrentMusic() {
        return SoundManager.getCurrentMusic();
    }

    /** Returns true if any sound in the category is playing. */
    public static boolean isCategoryPlaying(SoundCategory category) {
        return SoundManager.isCategoryPlaying(category);
    }

    // ===== CONVENIENCE METHODS =====

    /** Request a voice line. Fires VoiceRequested event. */
    public static boolean requestVoice(Player player, String voiceTag, String dialogueLine) {
        SoundProfile profile = SoundRegistry.findByCategoryAndTag(SoundCategory.VOICE, voiceTag);
        if (profile == null) return false;

        SoundContext ctx = SoundContext.builder().player(player).build();
        SoundEvents.VoiceRequested req = new SoundEvents.VoiceRequested(profile, ctx, dialogueLine);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(req);
        if (req.isCanceled()) return false;

        return play(profile, ctx);
    }

    /** Request boss music by boss tag. */
    public static boolean requestBossMusic(Player player, String bossTag) {
        SoundProfile profile = SoundRegistry.findByCategoryAndTag(SoundCategory.MUSIC, bossTag);
        if (profile == null) return false;

        SoundContext ctx = SoundContext.builder().player(player).build();
        SoundManager.crossfade(profile, ctx);
        return true;
    }

    /** Request ambient sound by tag. */
    public static boolean requestAmbient(Player player, String ambientTag) {
        SoundProfile profile = SoundRegistry.findByCategoryAndTag(SoundCategory.AMBIENT, ambientTag);
        if (profile == null) return false;

        SoundContext ctx = SoundContext.builder().player(player).build();
        return play(profile, ctx);
    }

    /** Request a combat sound by tag. */
    public static boolean requestCombat(Player player, String combatTag) {
        SoundProfile profile = SoundRegistry.findByCategoryAndTag(SoundCategory.COMBAT, combatTag);
        if (profile == null) return false;

        SoundContext ctx = SoundContext.builder().player(player).build();
        return play(profile, ctx);
    }
}
