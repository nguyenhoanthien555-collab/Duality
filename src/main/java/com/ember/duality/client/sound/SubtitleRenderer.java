package com.ember.duality.client.sound;

import com.ember.duality.sound.SoundContext;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Renders subtitle text for voice lines, boss speech, and narration.
 *
 * Uses Minecraft's action bar (the text area above the hotbar) for
 * subtitle display. Subtitles auto-hide after their duration expires.
 * Higher priority subtitles override lower ones.
 */
public class SubtitleRenderer {

    private Component currentSubtitle;
    private int remainingTicks;
    private int priority;

    // ===== SHOW =====

    /**
     * Display a subtitle.
     *
     * @param context    Sound context (speaker info, player reference)
     * @param text       The subtitle text to display
     * @param durationTicks How long the subtitle stays visible
     */
    public void show(SoundContext context, String text, int durationTicks) {
        show(text, durationTicks, 0);
    }

    /**
     * Display a subtitle with speaker attribution.
     */
    public void show(String text, int durationTicks, int priority) {
        // Higher priority overrides current subtitle
        if (currentSubtitle != null && priority < this.priority) return;

        this.currentSubtitle = Component.literal(text);
        this.remainingTicks = Math.max(durationTicks, 40);
        this.priority = priority;

        // Display via Minecraft action bar
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(currentSubtitle, true);
        }
    }

    // ===== HIDE =====

    /** Immediately hide the current subtitle. */
    public void hide() {
        currentSubtitle = null;
        remainingTicks = 0;
        priority = 0;
    }

    // ===== TICK =====

    /** Update subtitle duration. Called each client tick. */
    public void tick() {
        if (currentSubtitle != null && remainingTicks > 0) {
            remainingTicks--;
            if (remainingTicks <= 0) {
                hide();
            }
        }
    }

    // ===== QUERIES =====

    public Component getCurrentSubtitle() { return currentSubtitle; }
    public boolean isShowing() { return currentSubtitle != null && remainingTicks > 0; }
    public int getRemainingTicks() { return remainingTicks; }
}
