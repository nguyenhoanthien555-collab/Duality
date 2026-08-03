package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.PlayerAlignmentData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Compact alignment + dominance indicator above the hotbar.
 * Hides during GUI screens.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AlignmentMeterRenderer {

    private static boolean visible = true;

    private AlignmentMeterRenderer() {}
    public static void setVisible(boolean v) { visible = v; }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!visible) return;
        if (event.getOverlay().id() != VanillaGuiOverlay.HOTBAR.id()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        PlayerAlignmentData data = AlignmentManager.get(mc.player.getUUID());
        int light = data.getLightScore();
        int dark = data.getDarkScore();
        int balance = data.getBalanceScore();
        int total = light + dark + balance;
        if (total == 0) return;

        AlignmentManager.Dominance dom = AlignmentManager.getDominance(mc.player.getUUID());

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // Compact bar: well above hotbar
        int barW = 90;
        int barH = 3;
        int x = sw / 2 - barW / 2;
        int y = sh - 55;

        // Background
        g.fill(x - 1, y - 1, x + barW + 1, y + barH + 1, 0xAA000000);

        // Bar segments
        float t = Math.max(total, 1);
        int lw = (int)(barW * light / t);
        int dw = (int)(barW * dark / t);
        int bw = barW - lw - dw;

        if (lw > 0) g.fill(x, y, x + lw, y + barH, 0xFFFFDD55);
        if (bw > 0) g.fill(x + lw, y, x + lw + bw, y + barH, 0xFFFFFFFF);
        if (dw > 0) g.fill(x + lw + bw, y, x + lw + bw + dw, y + barH, 0xFF9944CC);

        // Dominance label above bar
        String domLabel;
        int domColor;
        switch (dom) {
            case LIGHT -> { domLabel = "LIGHT DOMINANT"; domColor = 0xFFFFDD55; }
            case DARK -> { domLabel = "DARK DOMINANT"; domColor = 0xFFCC88FF; }
            default -> { domLabel = "BALANCED"; domColor = 0xFFFFFFFF; }
        }
        int labelW = mc.font.width(domLabel);
        g.drawString(mc.font, domLabel, sw / 2 - labelW / 2, y - 11, domColor, false);

        // Scores below bar
        String scores = light + "L  " + balance + "B  " + dark + "D";
        int scoresW = mc.font.width(scores);
        g.drawString(mc.font, scores, sw / 2 - scoresW / 2, y + barH + 2, 0x88666666, false);
    }
}
