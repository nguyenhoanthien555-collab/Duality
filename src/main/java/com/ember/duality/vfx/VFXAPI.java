package com.ember.duality.vfx;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Public API for the VFX Framework.
 *
 * All other systems interact with visual effects through this interface.
 * Never access VFXManager directly.
 *
 * === USAGE ===
 * // Play a registered effect
 * VFXProfile profile = VFXRegistry.find(id);
 * VFXContext ctx = VFXContext.builder().player(player).position(pos).build();
 * VFXAPI.play(profile, ctx);
 *
 * // Request an aura effect
 * VFXAPI.requestAura(player, "boss_spawn", bossPos);
 *
 * // Request a screen effect
 * VFXAPI.requestScreenEffect(player, "balance_break");
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 12_VFX_GUIDELINES.md §1-5 — Visual Systems
 */
public final class VFXAPI {

    private VFXAPI() {}

    // ===== PLAY / STOP =====

    /**
     * Request a visual effect to play.
     * Returns true if accepted (not on cooldown, not cancelled).
     */
    public static boolean play(VFXProfile profile, VFXContext context) {
        return VFXManager.play(profile, context);
    }

    /** Play a registered effect by ID. */
    public static boolean play(ResourceLocation vfxId, VFXContext context) {
        VFXProfile profile = VFXRegistry.find(vfxId);
        if (profile == null) return false;
        return VFXManager.play(profile, context);
    }

    /** Stop a specific effect. */
    public static void stop(ResourceLocation vfxId, String reason) {
        VFXManager.stop(vfxId, reason);
    }

    /** Stop all effects in a category. */
    public static void stopCategory(VFXCategory category, String reason) {
        VFXManager.stopCategory(category, reason);
    }

    /** Interrupt a specific effect by a higher-priority one. */
    public static void interrupt(ResourceLocation vfxId, VFXProfile by, VFXContext context) {
        VFXManager.interrupt(vfxId, by, context);
    }

    // ===== QUERIES =====

    /** Returns true if the given VFX ID is currently playing. */
    public static boolean isPlaying(ResourceLocation vfxId) {
        return VFXManager.isPlaying(vfxId);
    }

    /** Returns true if any effect in the category is active. */
    public static boolean isCategoryActive(VFXCategory category) {
        return VFXManager.isCategoryActive(category);
    }

    // ===== CONVENIENCE METHODS =====

    /** Request an aura effect by tag. */
    public static boolean requestAura(Player player, String auraTag) {
        VFXProfile profile = VFXRegistry.findByCategoryAndTag(VFXCategory.AURA, auraTag);
        if (profile == null) return false;

        VFXContext ctx = VFXContext.builder().player(player).build();
        return play(profile, ctx);
    }

    /** Request a world effect by tag. */
    public static boolean requestWorldEffect(Player player, String worldTag) {
        VFXProfile profile = VFXRegistry.findByCategoryAndTag(VFXCategory.WORLD, worldTag);
        if (profile == null) return false;

        VFXContext ctx = VFXContext.builder().player(player).build();
        return play(profile, ctx);
    }

    /** Request a camera shake by preset tag. */
    public static boolean requestCameraShake(Player player, String shakeTag) {
        VFXProfile profile = VFXRegistry.findByCategoryAndTag(VFXCategory.CAMERA, shakeTag);
        if (profile == null) return false;

        VFXContext ctx = VFXContext.builder().player(player).build();
        return play(profile, ctx);
    }

    /** Request a screen effect by preset tag. */
    public static boolean requestScreenEffect(Player player, String screenTag) {
        VFXProfile profile = VFXRegistry.findByCategoryAndTag(VFXCategory.SCREEN, screenTag);
        if (profile == null) return false;

        VFXContext ctx = VFXContext.builder().player(player).build();
        return play(profile, ctx);
    }
}
