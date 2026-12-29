package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.balance.BalanceZone;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class BalanceGaugeHudOverlay {

    private static float smoothBalance = 0f;
    private static float displayAlpha = 0f;
    // Balance Gauge Top-Center HUD
    // Anchored to the top of the screen below any active boss bars.
    // Uses fixed Y offset because Minecraft GUI coordinates already respect GUI scale.
    private static final int TOP_OFFSET_Y = 18;
    private static final int BOSS_BAR_STEP_Y = 19;
    private static int activeBossBars = 0;
    private static final int BAR_WIDTH = 128;
    private static final int BAR_HEIGHT = 6;
    private static final int GRADIENT_SEGMENTS = 16;
    private static final float LERP_SPEED_IDLE = 0.12f;
    private static final float LERP_SPEED_COMBAT = 0.35f;
    private static final float FADE_SPEED = 0.06f;
    /** Resting opacity while the relic is equipped but nothing is happening. */
    private static final float IDLE_ALPHA = 0.58f;

    @SubscribeEvent
    public static void onBossOverlayPre(RenderGuiOverlayEvent.Pre event) {
        if (event.getOverlay().id().equals(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id())) {
            activeBossBars = 0;
        }
    }

    @SubscribeEvent
    public static void onBossEventProgress(CustomizeGuiOverlayEvent.BossEventProgress event) {
        activeBossBars++;
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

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

        // Calculate absolute top-center anchor coordinates (barY uses fixed TOP_OFFSET_Y, not screenH)
        int barX = screenW / 2 - BAR_WIDTH / 2;
        int barY = TOP_OFFSET_Y + activeBossBars * BOSS_BAR_STEP_Y;
        int midX = screenW / 2;

        // Visibility is driven by the relic, not by the gauge value. Gating on
        // "balance != 0" hid the bar in the resting state — balance 0 is Perfect
        // Balance, the single most important reading on the gauge.
        boolean active = BalanceClientData.isInCombat() || BalanceClientData.isBalanceBreakActive();
        float targetAlpha = active ? 1.0f : (BalanceClientData.getBalance() != 0 ? 0.85f : IDLE_ALPHA);
        displayAlpha += (targetAlpha - displayAlpha) * FADE_SPEED;
        if (displayAlpha < 0.01f) return;

        float targetBal = BalanceClientData.getBalance();
        float lerpSpeed = BalanceClientData.isInCombat() ? LERP_SPEED_COMBAT : LERP_SPEED_IDLE;
        smoothBalance += (targetBal - smoothBalance) * lerpSpeed;

        int alpha = Mth.clamp((int) (displayAlpha * 255), 0, 255);
        BalanceZone zone = BalanceZone.fromValue(Math.round(smoothBalance));
        long tick = mc.level != null ? mc.level.getGameTime() : 0;

        String darkLabel = "Dark";
        String lightLabel = "Light";
        int darkW = mc.font.width(darkLabel);
        int lightW = mc.font.width(lightLabel);
        String balText = formatBalance(Math.round(smoothBalance));
        int numW = mc.font.width(balText);

        // Translucent dark-slate backdrop pill encompassing labels, track, and numeric readout
        int pillLeft = barX - darkW - 12;
        int pillRight = barX + BAR_WIDTH + lightW + 12;
        int pillTop = barY - 5;
        int pillBottom = barY + BAR_HEIGHT + 12;
        int pillBgAlpha = Mth.clamp((int) (displayAlpha * 195), 0, 255);
        int pillBorderAlpha = Mth.clamp((int) (displayAlpha * 215), 0, 255);
        int bevelAlpha = Mth.clamp((int) (displayAlpha * 90), 0, 255);

        int borderRgb = switch (zone) {
            case LIGHT_OVERLOAD -> 0xFFD700;
            case DARK_OVERLOAD -> 0xB44CFF;
            case PERFECT_BALANCE -> 0x8A7842;
            default -> 0x2E3A4D;
        };

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        drawRoundedPill(g, pillLeft, pillTop, pillRight - pillLeft, pillBottom - pillTop,
                (pillBgAlpha << 24) | 0x0B1018);
        drawPillBorder(g, pillLeft, pillTop, pillRight - pillLeft, pillBottom - pillTop,
                (pillBorderAlpha << 24) | borderRgb);
        // Subtle inner top bevel sheen for crisp depth in bright daylight
        g.fill(pillLeft + 2, pillTop + 1, pillRight - 2, pillTop + 2, (bevelAlpha << 24) | 0xA8C0DC);

        // Recessed bar track with crisp hairline outline
        g.fill(barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1, (alpha << 24) | 0x1D2634);
        g.fill(barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, (alpha << 24) | 0x06080D);

        // Subtle quadrant ticks at -50 and +50
        int tickAlpha = Mth.clamp((int) (alpha * 0.45f), 0, 255);
        g.fill(midX - BAR_WIDTH / 4, barY, midX - BAR_WIDTH / 4 + 1, barY + BAR_HEIGHT, (tickAlpha << 24) | 0x4A586E);
        g.fill(midX + BAR_WIDTH / 4, barY, midX + BAR_WIDTH / 4 + 1, barY + BAR_HEIGHT, (tickAlpha << 24) | 0x4A586E);

        // Dark side smooth gradient fill (left of center, negative balance)
        if (smoothBalance < -0.5f) {
            float darkRatio = Math.min(1f, Math.abs(smoothBalance) / 100f);
            int fillW = Math.max(1, (int) (darkRatio * (BAR_WIDTH / 2f)));
            drawHorizontalGradient(g, midX - fillW, midX, barY + 1, barY + BAR_HEIGHT - 1,
                    darkRatio, true, alpha);
            // Glowing leading edge pip
            g.fill(midX - fillW, barY, midX - fillW + 1, barY + BAR_HEIGHT, (alpha << 24) | 0xE2A8FF);
        }

        // Light side smooth gradient fill (right of center, positive balance)
        if (smoothBalance > 0.5f) {
            float lightRatio = Math.min(1f, smoothBalance / 100f);
            int fillW = Math.max(1, (int) (lightRatio * (BAR_WIDTH / 2f)));
            drawHorizontalGradient(g, midX, midX + fillW, barY + 1, barY + BAR_HEIGHT - 1,
                    lightRatio, false, alpha);
            // Glowing leading edge pip
            g.fill(midX + fillW - 1, barY, midX + fillW, barY + BAR_HEIGHT, (alpha << 24) | 0xFFF5C2);
        }

        // Perfect Balance: center marker pulses radiant gold
        int centerAlpha = alpha;
        int centerColor = 0xE6ECF5;
        if (zone == BalanceZone.PERFECT_BALANCE) {
            centerAlpha = Mth.clamp((int) (alpha * (0.72 + 0.28 * Math.sin(tick / 8.0))), 0, 255);
            centerColor = 0xFFD700;
            g.fill(midX - 1, barY, midX + 2, barY + BAR_HEIGHT, ((centerAlpha / 3) << 24) | 0xFFD700);
        }
        g.fill(midX, barY - 2, midX + 1, barY + BAR_HEIGHT + 2, (centerAlpha << 24) | centerColor);

        // Overload edge glow
        if (zone == BalanceZone.LIGHT_OVERLOAD) {
            int opAlpha = Mth.clamp((int) (alpha * (0.55 + 0.45 * Math.sin(tick / 5.0))), 0, 255);
            g.fill(barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY, (opAlpha << 24) | 0xFFD700);
            g.fill(barX - 1, barY + BAR_HEIGHT, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1, (opAlpha << 24) | 0xFFD700);
        } else if (zone == BalanceZone.DARK_OVERLOAD) {
            int opAlpha = Mth.clamp((int) (alpha * (0.55 + 0.45 * Math.sin(tick / 5.0))), 0, 255);
            g.fill(barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY, (opAlpha << 24) | 0xC055FF);
            g.fill(barX - 1, barY + BAR_HEIGHT, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1, (opAlpha << 24) | 0xC055FF);
        }

        // Balance Break: both sides flash
        if (BalanceClientData.isBalanceBreakActive()) {
            int flAlpha = Mth.clamp((int) (alpha * (0.5 + 0.5 * Math.sin(tick / 4.0))), 0, 255);
            g.fill(midX - BAR_WIDTH / 2, barY, midX, barY + BAR_HEIGHT, (flAlpha << 24) | 0x8800CC);
            g.fill(midX, barY, midX + BAR_WIDTH / 2, barY + BAR_HEIGHT, (flAlpha << 24) | 0xFFD700);
            g.fill(barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1,
                    (Mth.clamp((int) (flAlpha * 0.35f), 0, 255) << 24) | 0xFFFFFF);
        }

        // Crisp labels with drop shadow for high daylight legibility
        int lblAlpha = Mth.clamp((int) (displayAlpha * 245), 0, 255);
        int darkTextRgb = smoothBalance < -0.5f ? 0xD79BFF : 0xB6A8C8;
        int lightTextRgb = smoothBalance > 0.5f ? 0xFFE68A : 0xDECBA0;
        int textY = barY - 1;
        g.drawString(mc.font, darkLabel, barX - darkW - 6, textY, (lblAlpha << 24) | darkTextRgb, true);
        g.drawString(mc.font, lightLabel, barX + BAR_WIDTH + 6, textY, (lblAlpha << 24) | lightTextRgb, true);

        // Numeric balance readout centered below bar with drop shadow
        int numRgb = switch (zone) {
            case PERFECT_BALANCE -> 0xFFE37A;
            case LIGHT_OVERLOAD -> 0xFFD04A;
            case DARK_OVERLOAD -> 0xD472FF;
            default -> smoothBalance < -0.5f ? 0xCFA0F2 : (smoothBalance > 0.5f ? 0xF0D890 : 0xDCE3EE);
        };
        g.drawString(mc.font, balText, midX - numW / 2, barY + BAR_HEIGHT + 2, (lblAlpha << 24) | numRgb, true);

        // Break screen flash
        float effAlpha = BalanceClientData.getBreakEffectAlpha();
        if (effAlpha > 0) {
            int flash = ((int) (effAlpha * 80) << 24) | 0xFFFFF0;
            g.fill(0, 0, screenW, screenH, flash);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static String formatBalance(int value) {
        return value > 0 ? "+" + value : String.valueOf(value);
    }

    private static void drawRoundedPill(GuiGraphics g, int x, int y, int w, int h, int color) {
        if (w <= 2 || h <= 2) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static void drawPillBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + 1, color);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static void drawHorizontalGradient(GuiGraphics g, int x0, int x1, int y0, int y1,
                                               float maxRatio, boolean isDark, int alpha) {
        int totalW = x1 - x0;
        if (totalW <= 0) return;
        int segs = Math.min(GRADIENT_SEGMENTS, totalW);
        for (int i = 0; i < segs; i++) {
            int sx0 = x0 + (totalW * i) / segs;
            int sx1 = x0 + (totalW * (i + 1)) / segs;
            if (sx1 <= sx0) continue;
            // Normalized distance from center (0 at center -> maxRatio at outer tip)
            float u = (i + 0.5f) / segs;
            float t = (isDark ? (1f - u) : u) * maxRatio;
            int baseRgb = isDark ? sampleDarkRgb(t) : sampleLightRgb(t);
            int highlightRgb = brighten(baseRgb, 1.24f);
            g.fill(sx0, y0, sx1, y1, (alpha << 24) | baseRgb);
            if (y1 - y0 >= 2) {
                g.fill(sx0, y0, sx1, y0 + 1, (alpha << 24) | highlightRgb);
            }
        }
    }

    private static int sampleDarkRgb(float t) {
        int r = (int) Mth.lerp(t, 68f, 184f);
        int gr = (int) Mth.lerp(t, 28f, 76f);
        int b = (int) Mth.lerp(t, 110f, 255f);
        return (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(gr, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private static int sampleLightRgb(float t) {
        int r = (int) Mth.lerp(t, 192f, 255f);
        int gr = (int) Mth.lerp(t, 138f, 232f);
        int b = (int) Mth.lerp(t, 44f, 122f);
        return (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(gr, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private static int brighten(int rgb, float factor) {
        int r = Mth.clamp((int) (((rgb >> 16) & 0xFF) * factor), 0, 255);
        int gr = Mth.clamp((int) (((rgb >> 8) & 0xFF) * factor), 0, 255);
        int b = Mth.clamp((int) ((rgb & 0xFF) * factor), 0, 255);
        return (r << 16) | (gr << 8) | b;
    }
}
