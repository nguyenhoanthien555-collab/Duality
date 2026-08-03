package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossContext;
import com.ember.duality.client.combatfeel.CombatFeelRenderer;
import com.ember.duality.client.sound.SoundRenderer;
import com.ember.duality.client.ui.*;
import com.ember.duality.client.vfx.VFXRenderer;
import com.ember.duality.combat.CombatProfile;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import com.ember.duality.loot.LootResult;
import com.ember.duality.sound.SoundContext;
import com.ember.duality.sound.SoundProfile;
import com.ember.duality.ui.UIContext;
import com.ember.duality.ui.UIProfile;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;

/**
 * Single entry point for all client-side rendering dispatch.
 *
 * Every dispatch method is now fully wired to its corresponding
 * renderer. Gameplay code never accesses renderers directly.
 * This is the ONLY rendering gateway in the project.
 *
 * Per-channel toggles allow disabling specific render systems
 * for debugging or performance reasons without touching
 * individual renderer internals.
 */
public final class ClientRenderAPI {

    private ClientRenderAPI() {}

    // ===== SOUND DISPATCH =====

    public static void dispatchSound(String action, SoundProfile profile, SoundContext context) {
        if (!soundEnabled) return;
        if (isLowPerformance() && profile.getCategory() != com.ember.duality.sound.SoundCategory.VOICE) return;

        switch (action) {
            case "started", "requested" -> SoundRenderer.play(profile, context);
            case "stopped" -> SoundRenderer.stop(profile.getId());
            case "music_transition" -> SoundRenderer.crossfade(profile, context);
            case "voice" -> {
                String line = context.getMetadata("dialogue_line", String.class);
                SoundRenderer.playVoice(profile, context, line != null ? line : "");
            }
        }
    }

    // ===== VFX DISPATCH =====

    public static void dispatchVFX(String action, VFXProfile profile, VFXContext context) {
        if (!vfxEnabled) return;

        switch (action) {
            case "started" -> VFXRenderer.play(profile, context);
            case "stopped" -> VFXRenderer.stop(profile.getId());
        }
    }

    // ===== UI DISPATCH =====

    public static void dispatchUI(UIProfile profile, UIContext context) {
        if (!uiEnabled) return;
        HUDOverlayRenderer.show(profile, context);
    }

    public static void dispatchToast(UIProfile profile, UIContext context, String message) {
        if (!uiEnabled) return;
        ToastRenderer.show(profile, context, message);
    }

    // ===== BOSS DISPATCH =====

    public static void dispatchBoss(String action, BossContext context) {
        BossBarRenderer.update(context, action);
    }

    // ===== COMBAT DISPATCH =====

    public static void dispatchCombat(String decisionType, CombatProfile profile) {
        UIProfile p = UIProfile.builder()
                .id(new net.minecraft.resources.ResourceLocation("duality", "combat_" + decisionType))
                .category(com.ember.duality.ui.UICategory.COMBAT).build();
        UIContext c = UIContext.builder().putMetadata("decision_type", decisionType).build();
        HUDOverlayRenderer.show(p, c);
    }

    // ===== COMBAT FEEL DISPATCH =====

    public static void dispatchCombatFeel(String action, CombatFeelProfile profile, CombatFeelContext context) {
        if (!vfxEnabled) return;

        switch (action) {
            case "started" -> CombatFeelRenderer.play(profile, context);
            case "stopped" -> CombatFeelRenderer.stop(profile.getId());
        }
    }

    // ===== LOOT DISPATCH =====

    public static void dispatchLoot(LootResult result) {
        LootFeedRenderer.show(result);
    }

    // ===== CODEX DISPATCH =====

    public static void dispatchCodex(String action, String entryId) {
        CodexDiscoveryRenderer.show(action, entryId);
    }

    // ===== OVERLAY DISPATCH =====

    public static void dispatchOverlay(String type, Object data) {
        ScreenOverlayRenderer.UIOverlayData overlayData = data instanceof ScreenOverlayRenderer.UIOverlayData d
                ? d : new ScreenOverlayRenderer.UIOverlayData(1000, 0);
        ScreenOverlayRenderer.apply(type, overlayData);
    }

    // ===== PERFORMANCE =====

    private static boolean soundEnabled = true;
    private static boolean vfxEnabled = true;
    private static boolean uiEnabled = true;
    private static int minFps = 20;

    public static void setSoundEnabled(boolean e) { soundEnabled = e; }
    public static void setVFXEnabled(boolean e) { vfxEnabled = e; }
    public static void setUIEnabled(boolean e) { uiEnabled = e; }
    public static void setMinFps(int fps) { minFps = fps; }

    public static boolean isSoundEnabled() { return soundEnabled; }
    public static boolean isVFXEnabled() { return vfxEnabled; }
    public static boolean isUIEnabled() { return uiEnabled; }
    public static int getMinFps() { return minFps; }

    private static boolean isLowPerformance() {
        try {
            return net.minecraft.client.Minecraft.getInstance().getFps() < minFps;
        } catch (Exception ignored) {
            return false;
        }
    }
}
