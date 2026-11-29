package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.state.DualityState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DualityHudOverlay {

    private static final ResourceLocation HOLY_ICON = new ResourceLocation(Duality.MOD_ID, "textures/gui/holy_icon.png");
    private static final ResourceLocation UNHOLY_ICON = new ResourceLocation(Duality.MOD_ID, "textures/gui/unholy_icon.png");

    private static final int ICON_SIZE = 24;
    private static float displayAlpha = 0f;
    private static final float FADE_SPEED = 0.06f;

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;

        var cap = mc.player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).orElse(null);
        if (cap == null || !cap.hasRelicEquipped()) {
            displayAlpha = Math.max(0, displayAlpha - FADE_SPEED);
            return;
        }

        DualityState state = cap.getActiveState();
        if (state == null) {
            displayAlpha = Math.max(0, displayAlpha - FADE_SPEED);
            return;
        }

        boolean inCombat = BalanceClientData.isInCombat();
        boolean hasCorruption = cap.getSoulCorruption() > 0;
        boolean hasHits = cap.getHolyHitCount() > 0;
        boolean show = inCombat || hasCorruption || hasHits || BalanceClientData.getBalance() != 0 || BalanceClientData.isBalanceBreakActive();

        float targetAlpha = show ? (inCombat ? 1.0f : 0.7f) : 0f;
        displayAlpha += (targetAlpha - displayAlpha) * FADE_SPEED;
        if (displayAlpha < 0.01f) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int x = Math.max(10, sw / 2 - 142);
        int y = sh - 46;

        int alpha = (int) (displayAlpha * 255);

        // Icon with alpha tinting
        g.setColor(1.0f, 1.0f, 1.0f, displayAlpha);
        ResourceLocation icon = state == DualityState.UNHOLY ? UNHOLY_ICON : HOLY_ICON;
        g.blit(icon, x, y, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f); // Reset color tint

        // Corruption % below icon
        int corr = cap.getSoulCorruption();
        String corrText = corr + "%";
        int baseColor = state == DualityState.UNHOLY ? 0x00B030FF : 0x00FF4444;
        int textColor = (alpha << 24) | baseColor;
        int textW = mc.font.width(corrText);
        g.drawString(mc.font, corrText, x + (ICON_SIZE - textW) / 2, y + ICON_SIZE + 1, textColor, false);

        // Holy: 3 divine smite dots
        if (state == DualityState.HOLY) {
            int hits = cap.getHolyHitCount();
            int dotY = y + ICON_SIZE + 11;
            for (int i = 0; i < 3; i++) {
                int dotX = x + 3 + i * 8;
                int dotAlpha = i < hits ? alpha : (int) (alpha * 0.27f);
                int baseDotColor = i < hits ? 0x00FFD700 : 0x00FFFFFF;
                int color = (dotAlpha << 24) | baseDotColor;
                g.fill(dotX, dotY, dotX + 5, dotY + 5, color);
            }
        }

        // Corruption vignette — intensifies with corruption level
        int corrLevel = cap.getSoulCorruption();
        if (corrLevel >= 25) {
            int edgeAlpha = corrLevel >= 75 ? (int)(60 + 40 * Math.sin(mc.level.getGameTime() / 10.0))
                    : corrLevel >= 50 ? 40 : 20;
            edgeAlpha = (int) (edgeAlpha * displayAlpha);
            int vColor = (edgeAlpha << 24) | 0x440088;
            int scrW = mc.getWindow().getGuiScaledWidth();
            int scrH = mc.getWindow().getGuiScaledHeight();
            int edge = corrLevel >= 75 ? 12 : corrLevel >= 50 ? 8 : 5;
            for (int ey = 0; ey < edge; ey++) g.fill(0, ey, scrW, ey + 1, vColor);
            for (int ey = scrH - edge; ey < scrH; ey++) g.fill(0, ey, scrW, ey + 1, vColor);
            for (int ex = 0; ex < edge; ex++) g.fill(ex, 0, ex + 1, scrH, vColor);
            for (int ex = scrW - edge; ex < scrW; ex++) g.fill(ex, 0, ex + 1, scrH, vColor);
        }

        // Render discovery notification toast if active
        com.ember.duality.client.gui.DiscoveryNotificationOverlay.HUD.render(null, g, event.getPartialTick(), sw, sh);
    }
}

