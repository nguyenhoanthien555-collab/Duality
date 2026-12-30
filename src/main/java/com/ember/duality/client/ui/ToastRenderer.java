package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.ui.UIContext;
import com.ember.duality.ui.UIProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders stacked toast notifications with priority, deduplication,
 * duration, fade, slide animation, and automatic cleanup.
 *
 * Toasts queue at the top-right. Higher priority toasts appear first.
 * Identical messages are deduplicated. Maximum visible count is 5.
 * Each toast fades in, holds, then fades out and slides up.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ToastRenderer {

    private static final Deque<ToastEntry> queue = new ArrayDeque<>();
    private static final List<ToastEntry> visible = new ArrayList<>();
    private static final int MAX_VISIBLE = 5;
    private static final int MAX_QUEUE = 16;
    private static final int TOAST_HEIGHT = 24;
    private static final int FADE_TICKS = 8;

    private ToastRenderer() {}

    /** Enqueue a toast. Deduplicates by message text. */
    public static void show(UIProfile profile, UIContext context, String message) {
        // Deduplicate
        for (ToastEntry t : queue) {
            if (t.message.equals(message)) return;
        }
        for (ToastEntry t : visible) {
            if (t.message.equals(message)) {
                t.remainingTicks = Math.max(t.remainingTicks, profile.getDurationTicks());
                return;
            }
        }

        if (queue.size() >= MAX_QUEUE) queue.pollFirst();
        queue.addLast(new ToastEntry(profile, context, message, profile.getDurationTicks(),
                profile.getPriority().getLevel(), System.currentTimeMillis()));
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;

        // Dequeue to visible slots (respects config max_visible_toasts)
        int maxVis = (DualityConfig.maxVisibleToasts != null && DualityConfig.COMMON_SPEC.isLoaded())
                ? Math.max(1, Math.min(16, DualityConfig.maxVisibleToasts.get()))
                : MAX_VISIBLE;
        while (visible.size() < maxVis && !queue.isEmpty()) {
            ToastEntry next = queue.pollFirst();
            if (next != null) visible.add(next);
        }

        // Tick visible toasts
        List<ToastEntry> expired = new ArrayList<>();
        for (ToastEntry t : visible) {
            t.remainingTicks--;
            if (t.remainingTicks <= 0) expired.add(t);
            // Progress fade
            if (t.remainingTicks < FADE_TICKS) {
                t.fadeAlpha = (float) t.remainingTicks / FADE_TICKS;
            } else if (t.elapsed < FADE_TICKS) {
                t.fadeAlpha = (float) t.elapsed / FADE_TICKS;
            } else {
                t.fadeAlpha = 1f;
            }
            t.elapsed++;
        }
        visible.removeAll(expired);
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        if (visible.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int startY = 40;
        int x = w - 200;

        // Sort by priority (highest first)
        List<ToastEntry> sorted = new ArrayList<>(visible);
        sorted.sort((a, b) -> Integer.compare(b.priority, a.priority));

        for (int i = 0; i < sorted.size(); i++) {
            ToastEntry t = sorted.get(i);
            int y = startY + i * (TOAST_HEIGHT + 4);

            int bgColor = resolveBgColor(t.priority);
            int alpha = (int)(t.fadeAlpha * 0.85f * 255);
            g.fill(x, y, x + 190, y + TOAST_HEIGHT, (alpha << 24) | bgColor);

            int textAlpha = (int)(t.fadeAlpha * 255);
            String clipped = mc.font.plainSubstrByWidth(t.message, 178);
            g.drawString(mc.font, clipped, x + 6, y + 8, (textAlpha << 24) | 0xFFFFFF);
        }
    }

    private static int resolveBgColor(int priority) {
        return switch (priority) {
            case 3 -> 0x442222;
            case 2 -> 0x443322;
            case 1 -> 0x334433;
            default -> 0x333344;
        };
    }

    // ===== INNER TYPE =====

    private static class ToastEntry {
        final UIProfile profile;
        final UIContext context;
        final String message;
        final int priority;
        final long createdAt;
        int remainingTicks;
        int elapsed;
        float fadeAlpha = 0f;

        ToastEntry(UIProfile p, UIContext c, String m, int d, int pr, long ct) {
            profile = p; context = c; message = m; remainingTicks = d; priority = pr; createdAt = ct;
        }
    }
}
