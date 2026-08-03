package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.balance.BalanceZone;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class BalanceGaugeHudOverlay {

    private static float smoothBalance = 0f;
    private static float displayAlpha = 0f;
    // HUD Positioning Constants:
    // HUD_OFFSET_X (14): Margin in scaled pixels from the left screen edge.
    // HUD_OFFSET_Y (34): Margin in scaled pixels from the bottom screen edge.
    // Places the Balance Gauge safely in the bottom-left corner, avoiding vanilla hotbar (screenW/2 +/- 91),
    // health/armor/XP bars, and screen center crosshair across all GUI scales.
    private static final int HUD_OFFSET_X = 14;
    private static final int HUD_OFFSET_Y = 34;
    private static final int BAR_WIDTH = 120;
    private static final int BAR_HEIGHT = 5;
    private static final float LERP_SPEED_IDLE = 0.12f;
    private static final float LERP_SPEED_COMBAT = 0.35f;
    private static final float FADE_SPEED = 0.06f;

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;

        BalanceClientData.tickBreakEffect();

        var data = mc.player.getCapability(
                com.ember.duality.capability.DualityCapability.PLAYER_DUALITY_DATA).orElse(null);
        if (data == null || !data.hasRelicEquipped()) {
            displayAlpha = Math.max(0, displayAlpha - FADE_SPEED);
            smoothBalance += (0 - smoothBalance) * LERP_SPEED_IDLE;
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        // Calculate bottom-left anchor coordinates
        int barX = HUD_OFFSET_X + 24; // Provide 24px left margin for "Dark" text label
        int barY = screenH - HUD_OFFSET_Y;
        int midX = barX + BAR_WIDTH / 2;

        boolean show = BalanceClientData.isInCombat() || BalanceClientData.getBalance() != 0
                || BalanceClientData.isBalanceBreakActive();
        float targetAlpha = show ? (BalanceClientData.isInCombat() ? 1.0f : 0.5f) : 0f;
        displayAlpha += (targetAlpha - displayAlpha) * FADE_SPEED;
        if (displayAlpha < 0.01f) return;

        float targetBal = BalanceClientData.getBalance();
        float lerpSpeed = BalanceClientData.isInCombat() ? LERP_SPEED_COMBAT : LERP_SPEED_IDLE;
        smoothBalance += (targetBal - smoothBalance) * lerpSpeed;

        int alpha = (int) (displayAlpha * 255);
        BalanceZone zone = BalanceZone.fromValue(Math.round(smoothBalance));
        long tick = mc.level != null ? mc.level.getGameTime() : 0;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        // Background track
        g.fill(barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1, (alpha << 24) | 0x00101010);
        g.fill(barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, (alpha << 24) | 0x001A1A1A);

        // Perfect Balance: center line pulses gold
        int centerAlpha = alpha;
        int centerColor = 0x00FFFFFF;
        if (zone == BalanceZone.PERFECT_BALANCE) {
            int pulse = (int) (0.7 + 0.3 * Math.sin(tick / 8.0));
            centerAlpha = (int) (alpha * pulse);
            centerColor = 0x00FFD700;
        }
        g.fill(midX, barY - 1, midX + 1, barY + BAR_HEIGHT + 1, (centerAlpha << 24) | centerColor);
        if (smoothBalance < -0.5f) {
            float darkRatio = Math.min(1f, Math.abs(smoothBalance) / 100f);
            int fillW = (int) (darkRatio * (BAR_WIDTH / 2));
            int darkColor = getDarkColor(smoothBalance, alpha);
            g.fill(midX - fillW, barY + 1, midX, barY + BAR_HEIGHT - 1, darkColor);
        }

        // Light side fill (right of center, positive balance)
        if (smoothBalance > 0.5f) {
            float lightRatio = Math.min(1f, smoothBalance / 100f);
            int fillW = (int) (lightRatio * (BAR_WIDTH / 2));
            int lightColor = getLightColor(smoothBalance, alpha);
            g.fill(midX, barY + 1, midX + fillW, barY + BAR_HEIGHT - 1, lightColor);
        }

        // Overload edge glow
        if (zone == BalanceZone.LIGHT_OVERLOAD) {
            int opAlpha = (int) (alpha * (0.6 + 0.4 * Math.sin(tick / 5.0)));
            g.fill(barX, barY - 1, barX + BAR_WIDTH, barY, (opAlpha << 24) | 0x00FFD700);
            g.fill(barX, barY + BAR_HEIGHT, barX + BAR_WIDTH, barY + BAR_HEIGHT + 1, (opAlpha << 24) | 0x00FFD700);
        } else if (zone == BalanceZone.DARK_OVERLOAD) {
            int opAlpha = (int) (alpha * (0.6 + 0.4 * Math.sin(tick / 5.0)));
            g.fill(barX, barY - 1, barX + BAR_WIDTH, barY, (opAlpha << 24) | 0x00AA00CC);
            g.fill(barX, barY + BAR_HEIGHT, barX + BAR_WIDTH, barY + BAR_HEIGHT + 1, (opAlpha << 24) | 0x00AA00CC);
        }

        // Balance Break: both sides fill + flash
        if (BalanceClientData.isBalanceBreakActive()) {
            int flAlpha = (int) (alpha * (0.5 + 0.5 * Math.sin(tick / 4.0)));
            g.fill(midX - BAR_WIDTH / 2, barY, midX, barY + BAR_HEIGHT, (flAlpha << 24) | 0x008800AA);
            g.fill(midX, barY, midX + BAR_WIDTH / 2, barY + BAR_HEIGHT, (flAlpha << 24) | 0x00FFD700);
            g.fill(barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1,
                    ((int)(flAlpha * 0.3f) << 24) | 0x00FFFFFF);
        }

        // Labels
        int lblAlpha = (int) (alpha * 0.6);
        String darkLabel = "Dark";
        String lightLabel = "Light";
        g.drawString(mc.font, darkLabel, barX - mc.font.width(darkLabel) - 4, barY, 0x00888888 | (lblAlpha << 24), false);
        g.drawString(mc.font, lightLabel, barX + BAR_WIDTH + 4, barY, 0x00FFCC88 | (lblAlpha << 24), false);

        // Balance number below bar
        String balText = String.valueOf(Math.round(smoothBalance));
        int numColor = 0x00AAAAAA | (lblAlpha << 24);
        int numW = mc.font.width(balText);
        g.drawString(mc.font, balText, midX - numW / 2, barY + BAR_HEIGHT + 2, numColor, false);

        // Break screen flash
        float effAlpha = BalanceClientData.getBreakEffectAlpha();
        if (effAlpha > 0) {
            int flash = ((int) (effAlpha * 80) << 24) | 0x00FFFFF0;
            g.fill(0, 0, screenW, screenH, flash);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static int getDarkColor(float balance, int alpha) {
        float t = Math.abs(Math.min(balance, 0)) / 100f;
        int r = (int) (60 + 40 * t);
        int g = (int) (15 + 10 * t);
        int b = (int) (80 + 100 * t);
        return (alpha << 24) | (r << 16) | (g << 8) | b;
    }

    private static int getLightColor(float balance, int alpha) {
        float t = Math.max(balance, 0) / 100f;
        int r = (int) (180 + 75 * t);
        int g = (int) (150 + 85 * t);
        int b = (int) (40 + 40 * t);
        return (alpha << 24) | (r << 16) | (g << 8) | b;
    }
}
