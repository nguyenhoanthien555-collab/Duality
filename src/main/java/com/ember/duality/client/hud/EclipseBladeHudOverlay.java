package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.eclipse.EclipseMartialClientState;
import com.ember.duality.eclipse.EclipseMartialState;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.item.LegendaryStage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Minimalist v3.1.0 Eclipse Blade crosshair HUD:
 * <ul>
 *   <li>3 sleek stack pips directly beneath the crosshair ({@code 0..300 Qi}).</li>
 *   <li>1 thin {@code 2px} bar below the pips showing live Hold-RMB charge progress OR remaining
 *       cooldown after firing Sword Qi. Completely hidden when idle.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EclipseBladeHudOverlay {

    private static final int PLATINUM_FILL = 0xFFEDE4FF;
    private static final int PLATINUM_TRACK = 0x44EDE4FF;
    private static final int SOLAR_FILL = 0xFFFFCF54;
    private static final int SOLAR_TRACK = 0x44FFCF54;
    private static final int LUNAR_FILL = 0xFFC266FF;
    private static final int LUNAR_TRACK = 0x44C266FF;
    private static final int FULL_GLOW = 0xFFFFFAF0;
    private static final int COOLDOWN_FILL = 0xAA9DA6B8;
    private static final int DRAGON_SLAYER_DOT = 0xFF3EF0E0;

    private EclipseBladeHudOverlay() {}

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;

        ItemStack held = mc.player.getMainHandItem();
        if (!(held.getItem() instanceof EclipseBladeItem)) return;

        renderMartialHud(mc, event.getGuiGraphics(), held);
    }

    private static void renderMartialHud(Minecraft mc, GuiGraphics g, ItemStack held) {
        int qi = EclipseMartialClientState.qi();
        int cdRem = EclipseMartialClientState.cooldownRemainingTicks();
        int cdTot = EclipseMartialClientState.cooldownTotalTicks();
        boolean dragonSlayer = EclipseMartialClientState.dragonSlayerActive();
        boolean charging = mc.player != null && mc.player.isUsingItem()
                && mc.player.getUseItem().getItem() instanceof EclipseBladeItem;

        if (qi <= 0 && !charging && cdRem <= 0 && !dragonSlayer) return;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int cx = sw / 2;
        int baseY = sh / 2 + 24;

        int stage = LegendaryStage.of(held);
        boolean isSolar = stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(held);
        boolean isLunar = stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(held);
        boolean isAbsolute = stage >= LegendaryStage.STAGE_ABSOLUTE;
        int chargeTier = EclipseMartialClientState.activeChargeTier();

        int pipW = 10;
        int pipH = 2;
        int gap = 3;
        int totalW = pipW * 3 + gap * 2;
        int startX = cx - totalW / 2;

        for (int i = 0; i < EclipseMartialState.MAX_QI_TIERS; i++) {
            int px = startX + i * (pipW + gap);
            int tierFill = Mth.clamp(qi - i * EclipseMartialState.QI_PER_TIER, 0, EclipseMartialState.QI_PER_TIER);
            boolean reached = charging && chargeTier >= (i + 1);

            int fillColor;
            int trackColor;
            if (isAbsolute) {
                fillColor = (i == 0) ? SOLAR_FILL : (i == 2 ? LUNAR_FILL : FULL_GLOW);
                trackColor = (i == 0) ? SOLAR_TRACK : LUNAR_TRACK;
            } else if (isSolar) {
                fillColor = SOLAR_FILL;
                trackColor = SOLAR_TRACK;
            } else if (isLunar) {
                fillColor = LUNAR_FILL;
                trackColor = LUNAR_TRACK;
            } else {
                fillColor = PLATINUM_FILL;
                trackColor = PLATINUM_TRACK;
            }
            if (reached && chargeTier >= EclipseMartialState.TIER_3) {
                fillColor = FULL_GLOW;
            }

            g.fill(px - 1, baseY - 1, px + pipW + 1, baseY + pipH + 1, 0x55000000);
            g.fill(px, baseY, px + pipW, baseY + pipH, trackColor);
            if (tierFill > 0) {
                int filledW = Math.max(1, Math.round(pipW * (tierFill / (float) EclipseMartialState.QI_PER_TIER)));
                g.fill(px, baseY, px + filledW, baseY + pipH, fillColor);
            }
        }

        if (dragonSlayer) {
            int dx = startX + totalW + 4;
            g.fill(dx, baseY, dx + 2, baseY + 2, DRAGON_SLAYER_DOT);
        }

        // Single thin 2px bar below pips: Hold-RMB charge progress OR cooldown remaining
        int barY = baseY + 5;
        if (charging) {
            int pct = EclipseMartialClientState.chargeProgress();
            int barColor = chargeTier >= EclipseMartialState.TIER_3 ? FULL_GLOW
                    : (isSolar ? SOLAR_FILL : (isLunar ? LUNAR_FILL : PLATINUM_FILL));
            float frac = chargeTier >= EclipseMartialState.TIER_3 ? 1.0f : (pct / 100.0f);
            g.fill(startX - 1, barY - 1, startX + totalW + 1, barY + 2, 0x66000000);
            g.fill(startX, barY, startX + totalW, barY + 1, 0x33FFFFFF);
            int fw = Math.round(totalW * Mth.clamp(frac, 0.0f, 1.0f));
            if (fw > 0) {
                g.fill(startX, barY, startX + fw, barY + 1, barColor);
            }
        } else if (cdRem > 0 && cdTot > 0) {
            float frac = Mth.clamp(cdRem / (float) cdTot, 0.0f, 1.0f);
            g.fill(startX - 1, barY - 1, startX + totalW + 1, barY + 2, 0x55000000);
            int fw = Math.round(totalW * frac);
            if (fw > 0) {
                g.fill(startX, barY, startX + fw, barY + 1, COOLDOWN_FILL);
            }
        }
    }
}
