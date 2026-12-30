package com.ember.duality.client.gui;

import com.ember.duality.registry.DualityConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Polished Duality discovery notification toast HUD overlay with sequential queueing,
 * rate-limiting, and smooth fade transitions.
 */
public class DiscoveryNotificationOverlay implements IGuiOverlay {

    public static final DiscoveryNotificationOverlay HUD = new DiscoveryNotificationOverlay();

    public record ToastMessage(String title, String subtitle, int color) {}

    private static final Queue<ToastMessage> TOAST_QUEUE = new ConcurrentLinkedQueue<>();
    private static ToastMessage currentToast = null;
    private static long displayStartTime = 0;

    private static final long DISPLAY_DURATION_MS = 2800;
    private static final long FADE_DURATION_MS = 400;

    public static void showNotification(String title, String subtitle, int color) {
        // Prevent duplicate spam in queue
        for (ToastMessage t : TOAST_QUEUE) {
            if (t.title().equals(title) && t.subtitle().equals(subtitle)) return;
        }
        if (currentToast != null && currentToast.title().equals(title) && currentToast.subtitle().equals(subtitle)) {
            return;
        }

        // Cap queue size to 2 to prevent stale notification backlog
        while (TOAST_QUEUE.size() >= 2) {
            TOAST_QUEUE.poll();
        }

        TOAST_QUEUE.add(new ToastMessage(title, subtitle, color));
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        long now = System.currentTimeMillis();
        long displayMs = (DualityConfig.toastDurationTicks != null && DualityConfig.COMMON_SPEC.isLoaded())
                ? Math.max(1000L, DualityConfig.toastDurationTicks.get() * 50L)
                : DISPLAY_DURATION_MS;

        if (currentToast == null) {
            currentToast = TOAST_QUEUE.poll();
            if (currentToast == null) return;
            displayStartTime = now;
        }

        long elapsed = now - displayStartTime;
        if (elapsed >= displayMs) {
            currentToast = TOAST_QUEUE.poll();
            if (currentToast == null) {
                displayStartTime = 0;
                return;
            }
            displayStartTime = now;
            elapsed = 0;
        }

        float alpha = 1.0f;
        if (elapsed < FADE_DURATION_MS) {
            alpha = (float) elapsed / FADE_DURATION_MS;
        } else if (elapsed > displayMs - FADE_DURATION_MS) {
            alpha = (float) (displayMs - elapsed) / FADE_DURATION_MS;
        }
        alpha = Math.max(0.0f, Math.min(1.0f, alpha));
        int alphaInt = (int) (alpha * 255);
        if (alphaInt <= 0) return;

        Font font = mc.font;

        String title = currentToast.title();
        String subtitle = currentToast.subtitle();
        int activeColor = currentToast.color();

        int titleWidth = font.width(title);
        int subWidth = font.width(subtitle);
        int boxWidth = Math.max(titleWidth, subWidth) + 28;
        int boxHeight = 28;
        int x = (screenWidth - boxWidth) / 2;
        int y = 48; // Below Balance Gauge & Boss Bars

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Sleek Glassmorphism container & accent border
        int bgColor = (Math.min(210, alphaInt) << 24) | 0x0E0E14;
        int borderColor = (alphaInt << 24) | (activeColor & 0xFFFFFF);

        guiGraphics.fill(x, y, x + boxWidth, y + boxHeight, bgColor);
        guiGraphics.fill(x, y, x + boxWidth, y + 1, borderColor);
        guiGraphics.fill(x, y + boxHeight - 1, x + boxWidth, y + boxHeight, borderColor);

        // Render Title
        int titleColor = (alphaInt << 24) | (activeColor & 0xFFFFFF);
        guiGraphics.drawString(font, title, x + (boxWidth - titleWidth) / 2, y + 4, titleColor, false);

        // Render Subtitle
        int subColor = (alphaInt << 24) | 0xDDDDDD;
        guiGraphics.drawString(font, subtitle, x + (boxWidth - subWidth) / 2, y + 15, subColor, false);

        RenderSystem.disableBlend();
    }
}
