package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Renders invasion/world event banner and event timer display.
 *
 * Lightweight, same tier as EliteIndicatorRenderer — rides existing
 * HUD infrastructure. Does NOT modify UIManager's existing TOAST behavior.
 *
 * Single-player only (see gap #6 — dedicated server sync limitation
 * inherited from Boss/Elite event bus propagation).
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class InvasionBannerRenderer {

    private static String bannerText;
    private static String indicatorColor = "#FFFFFF";
    private static int remainingTicks;
    private static long startedAtMs;

    private InvasionBannerRenderer() {}

    /** Show an invasion banner. Called from ClientEventRouter. */
    public static void show(String text, String color, int durationTicks) {
        bannerText = text;
        indicatorColor = color != null ? color : "#FFFFFF";
        remainingTicks = durationTicks;
        startedAtMs = System.currentTimeMillis();
    }

    /** Clear the banner. */
    public static void hide() {
        bannerText = null;
        remainingTicks = 0;
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        if (bannerText == null) return;
        if (remainingTicks > 0) {
            remainingTicks--;
        }
        if (remainingTicks <= 0) {
            bannerText = null;
        }
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        if (bannerText == null) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();

        // Banner background bar
        int bannerW = Math.min(400, w - 40);
        int x = (w - bannerW) / 2;
        int y = 100;
        int alpha = remainingTicks < 40 ? (remainingTicks * 255 / 40) : 200;
        g.fill(x, y, x + bannerW, y + 28, (alpha << 24) | 0x000000);
        g.fill(x, y, x + bannerW, y + 3, (alpha << 24) | parseColor(indicatorColor));

        // Banner text
        int textW = mc.font.width(bannerText);
        g.drawString(mc.font, bannerText, (w - textW) / 2, y + 8, 0xFFFFFF);

        // Timer bar
        if (remainingTicks > 0) {
            int totalTicks = remainingTicks + (int)((System.currentTimeMillis() - startedAtMs) / 50);
            if (totalTicks > 0) {
                float progress = (float) remainingTicks / totalTicks;
                int timerW = (int)(bannerW * progress);
                g.fill(x, y + 25, x + timerW, y + 28, 0x88FFFFFF);
            }
        }
    }

    private static int parseColor(String hex) {
        try {
            return Integer.parseInt(hex.replace("#", ""), 16);
        } catch (NumberFormatException e) {
            return 0xFFFFFF;
        }
    }
}
