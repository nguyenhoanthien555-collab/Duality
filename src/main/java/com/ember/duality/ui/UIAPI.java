package com.ember.duality.ui;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Public API for the UI Framework.
 *
 * All other systems interact with UI through this interface.
 * Never access UIManager directly.
 *
 * === USAGE ===
 * // Show a registered UI element
 * UIProfile profile = UIRegistry.get(uiId);
 * UIContext ctx = UIContext.builder().player(player).build();
 * UIAPI.show(profile, ctx);
 *
 * // Request a toast notification
 * UIAPI.requestToast(player, "loot", "Greater Essence acquired");
 *
 * // Request a boss health bar
 * UIAPI.requestBossBar(player, bossContext);
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 13_UI_UX.md — UI API and Integration
 */
public final class UIAPI {

    private UIAPI() {}

    // ===== SHOW / HIDE =====

    /**
     * Request a UI element to display.
     * Returns true if accepted (not cancelled).
     */
    public static boolean show(UIProfile profile, UIContext context) {
        return UIManager.show(profile, context);
    }

    /** Show a registered UI element by ID. */
    public static boolean show(ResourceLocation uiId, UIContext context) {
        UIProfile profile = UIRegistry.get(uiId);
        if (profile == null) return false;
        return UIManager.show(profile, context);
    }

    /** Hide a specific UI element. */
    public static void hide(ResourceLocation uiId, String reason) {
        UIManager.hide(uiId, reason);
    }

    /** Hide all elements in a category. */
    public static void hideCategory(UICategory category, String reason) {
        UIManager.hideCategory(category, reason);
    }

    // ===== QUERIES =====

    /** Returns true if the given UI element is currently visible. */
    public static boolean isVisible(ResourceLocation uiId) {
        return UIManager.isVisible(uiId);
    }

    /** Returns true if any element in the category is visible. */
    public static boolean isCategoryVisible(UICategory category) {
        return UIManager.isCategoryVisible(category);
    }

    // ===== CONVENIENCE METHODS =====

    /** Request a toast notification with custom message. */
    public static boolean requestToast(Player player, String toastTag, String message) {
        UIProfile profile = UIRegistry.findByCategoryAndTag(UICategory.TOAST, toastTag);
        if (profile == null) return false;

        UIContext ctx = UIContext.builder().player(player).build();
        UIManager.showToast(profile, ctx, message);
        return true;
    }

    /** Request a boss health bar display. */
    public static boolean requestBossBar(Player player, com.ember.duality.boss.BossContext boss) {
        UIProfile profile = UIRegistry.findByCategoryAndTag(UICategory.BOSS, "health_bar");
        if (profile == null) return false;

        UIContext ctx = UIContext.builder().player(player).boss(boss).build();
        return show(profile, ctx);
    }

    /** Request a fullscreen overlay by tag. */
    public static boolean requestOverlay(Player player, String overlayTag) {
        UIProfile profile = UIRegistry.findByCategoryAndTag(UICategory.OVERLAY, overlayTag);
        if (profile == null) return false;

        UIContext ctx = UIContext.builder().player(player).build();
        return show(profile, ctx);
    }

    /** Request a HUD element by tag. */
    public static boolean requestHUD(Player player, String hudTag) {
        UIProfile profile = UIRegistry.findByCategoryAndTag(UICategory.HUD, hudTag);
        if (profile == null) return false;

        UIContext ctx = UIContext.builder().player(player).build();
        return show(profile, ctx);
    }

    /** Request a popup by tag. */
    public static boolean requestPopup(Player player, String popupTag) {
        UIProfile profile = UIRegistry.findByCategoryAndTag(UICategory.POPUP, popupTag);
        if (profile == null) return false;

        UIContext ctx = UIContext.builder().player(player).build();
        return show(profile, ctx);
    }
}
