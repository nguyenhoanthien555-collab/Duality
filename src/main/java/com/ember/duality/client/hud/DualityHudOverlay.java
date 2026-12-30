package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.state.DualityState;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Relic state &amp; Soul Corruption HUD widget featuring a sleek procedural Solar/Lunar Eclipse dial:
 * a radiant golden sun disc at 0% corruption smoothly eclipsed by an encroaching obsidian-violet
 * crescent with a subtle glowing crack vein as corruption rises toward 100%.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class DualityHudOverlay {

    private static final int DIAL_SIZE = 28;
    private static final int DIAL_RADIUS = 10;
    private static final int RIM_RADIUS = 13;
    private static float displayAlpha = 0f;
    private static float smoothCorruption = 0f;
    private static final float FADE_SPEED = 0.06f;

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // Always render discovery notification toast even before The Call of God is equipped
        com.ember.duality.client.gui.DiscoveryNotificationOverlay.HUD.render(null, g, event.getPartialTick(), sw, sh);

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

        int corr = Mth.clamp(cap.getSoulCorruption(), 0, 100);
        boolean inCombat = BalanceClientData.isInCombat();
        boolean hasCorruption = corr > 0;
        boolean hasHits = cap.getHolyHitCount() > 0;
        boolean show = inCombat || hasCorruption || hasHits
                || BalanceClientData.getBalance() != 0 || BalanceClientData.isBalanceBreakActive();

        float targetAlpha = show ? (inCombat ? 1.0f : 0.85f) : 0f;
        displayAlpha += (targetAlpha - displayAlpha) * FADE_SPEED;
        if (displayAlpha < 0.01f) return;

        smoothCorruption += (corr - smoothCorruption) * 0.14f;

        int x = Math.max(10, sw / 2 - 144);
        int y = sh - 50;
        int cx = x + DIAL_SIZE / 2;
        int cy = y + DIAL_SIZE / 2;
        long gameTime = mc.level != null ? mc.level.getGameTime() : 0L;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        drawEclipseDial(g, cx, cy, smoothCorruption / 100f, state == DualityState.UNHOLY, gameTime, displayAlpha);

        // Crisp pill + shadowed % readout below the dial
        String corrText = corr + "%";
        int textW = mc.font.width(corrText);
        int pillW = Math.max(24, textW + 6);
        int pillX = cx - pillW / 2;
        int pillY = y + DIAL_SIZE + 1;
        int alpha = Mth.clamp((int) (displayAlpha * 255), 0, 255);
        int pillBgAlpha = Mth.clamp((int) (displayAlpha * 195), 0, 255);
        int pillBorderRgb = state == DualityState.UNHOLY ? 0x6E38A6 : (corr >= 50 ? 0x9B4B6E : 0x5A4E34);

        g.fill(pillX + 1, pillY, pillX + pillW - 1, pillY + 10, (pillBgAlpha << 24) | 0x0B1018);
        g.fill(pillX, pillY + 1, pillX + pillW, pillY + 9, (pillBgAlpha << 24) | 0x0B1018);
        g.fill(pillX + 1, pillY, pillX + pillW - 1, pillY + 1, (alpha << 24) | pillBorderRgb);
        g.fill(pillX + 1, pillY + 9, pillX + pillW - 1, pillY + 10, (alpha << 24) | pillBorderRgb);

        int textRgb = corr >= 75 ? 0xFF5A8A : (state == DualityState.UNHOLY ? 0xCF88FF : (corr >= 35 ? 0xF5B971 : 0xF7E49E));
        g.drawString(mc.font, corrText, cx - textW / 2, pillY + 1, (alpha << 24) | textRgb, true);

        // Holy: 3 sleek divine smite pips below the percentage pill
        if (state == DualityState.HOLY) {
            int hits = cap.getHolyHitCount();
            int dotY = pillY + 12;
            for (int i = 0; i < 3; i++) {
                int dotX = cx - 9 + i * 7;
                boolean lit = i < hits;
                g.fill(dotX, dotY, dotX + 5, dotY + 4, (alpha << 24) | (lit ? 0x4A380E : 0x161D28));
                g.fill(dotX + 1, dotY + 1, dotX + 4, dotY + 3, (alpha << 24) | (lit ? 0xFFD95A : 0x2B3442));
                if (lit) {
                    g.fill(dotX + 1, dotY + 1, dotX + 3, dotY + 2, (alpha << 24) | 0xFFF7CC);
                }
            }
        }

        // Corruption vignette — intensifies softly with corruption level
        if (corr >= 25) {
            int edgeAlpha = corr >= 75 ? (int) (52 + 32 * Math.sin(gameTime / 10.0))
                    : corr >= 50 ? 34 : 18;
            edgeAlpha = Mth.clamp((int) (edgeAlpha * displayAlpha), 0, 255);
            int vColor = (edgeAlpha << 24) | 0x3D007A;
            int edge = corr >= 75 ? 11 : corr >= 50 ? 7 : 4;
            g.fill(0, 0, sw, edge, vColor);
            g.fill(0, sh - edge, sw, sh, vColor);
            g.fill(0, edge, edge, sh - edge, vColor);
            g.fill(sw - edge, edge, sw, sh - edge, vColor);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /**
     * Renders the Solar/Lunar Eclipse dial scanline-by-scanline (zero heap allocation, razor-crisp edges).
     */
    private static void drawEclipseDial(GuiGraphics g, int cx, int cy, float t,
                                        boolean unholy, long gameTime, float alphaF) {
        float tc = Mth.clamp(t, 0f, 1f);
        float pulse = 0.5f + 0.5f * Mth.sin(gameTime * 0.10f);

        // Encroaching lunar shadow center slides diagonally from upper-right to dead-center as tc -> 1
        float slide = (1f - tc) * (DIAL_RADIUS * 1.98f);
        float moonCx = cx + slide * 0.72f;
        float moonCy = cy - slide * 0.55f;
        float moonR = DIAL_RADIUS * (0.94f + 0.08f * tc);

        // Soft pulsing outer pedestal + rim colors
        int rimRgb = unholy
                ? lerpRgb(0x6D3CA8, 0xC66AFF, 0.35f + 0.35f * pulse)
                : lerpRgb(0xB89340, 0xA855C8, tc);
        int coronaRgb = unholy
                ? lerpRgb(0x6E27C4, 0xFF4F9D, tc * 0.6f + 0.25f * pulse)
                : lerpRgb(0xFFD166, 0x9C3DFF, tc);

        for (int dy = -RIM_RADIUS; dy <= RIM_RADIUS; dy++) {
            for (int dx = -RIM_RADIUS; dx <= RIM_RADIUS; dx++) {
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist > RIM_RADIUS + 0.35f) continue;

                int px = cx + dx;
                int py = cy + dy;

                if (dist > DIAL_RADIUS + 1.15f) {
                    // Dark slate bezel & crisp outer metallic rim
                    boolean outerEdge = dist >= RIM_RADIUS - 0.85f;
                    float a = outerEdge ? 0.92f : 0.78f;
                    int rgb = outerEdge ? rimRgb : 0x0C111A;
                    if (!outerEdge && dist <= DIAL_RADIUS + 2.15f) {
                        // Subtle pulsing corona ring tightly hugging the eclipse disc
                        rgb = lerpRgb(0x0C111A, coronaRgb, 0.38f + 0.24f * pulse + 0.20f * tc);
                    }
                    int pixA = Mth.clamp((int) (alphaF * a * 255f), 0, 255);
                    g.fill(px, py, px + 1, py + 1, (pixA << 24) | rgb);
                    continue;
                }

                // Inside the Solar/Lunar Eclipse face
                float mDx = px - moonCx;
                float mDy = py - moonCy;
                float moonDist = (float) Math.sqrt(mDx * mDx + mDy * mDy);

                float sunGrad = Mth.clamp(dist / DIAL_RADIUS, 0f, 1f);
                // Solar disc shifts from warm radiant gold (0%) toward twilight amber-violet as corruption rises
                int coreColor = unholy ? 0xE6B8FF : lerpRgb(0xFFF3B0, 0xD99AA8, tc * 0.75f);
                int midColor = unholy ? 0x9448E6 : lerpRgb(0xF2B138, 0x8F4C9E, tc * 0.75f);
                int rimColor = unholy ? 0x4A1D7A : lerpRgb(0xB36B15, 0x4D1E6E, tc * 0.85f);
                int sunRgb = sunGrad < 0.55f
                        ? lerpRgb(coreColor, midColor, sunGrad / 0.55f)
                        : lerpRgb(midColor, rimColor, (sunGrad - 0.55f) / 0.45f);

                // Subtle upper-left specular warmth
                if (dx + dy < -2 && sunGrad < 0.75f && !unholy) {
                    sunRgb = lerpRgb(sunRgb, 0xFFFBE0, 0.28f * (1f - tc));
                }

                int rgb;
                if (tc > 0.01f && moonDist <= moonR) {
                    // Encroaching obsidian-violet lunar shadow body
                    float mRim = Mth.clamp((moonDist - (moonR - 1.35f)) / 1.35f, 0f, 1f);
                    rgb = lerpRgb(0x090612, lerpRgb(0x4B227A, coronaRgb, 0.55f), mRim * 0.85f);

                    // Subtle jagged crack glow inside the shadow once corruption reaches 35%
                    if (tc >= 0.35f && isCrackPixel(dx, dy, tc)) {
                        float crackStrength = Mth.clamp((tc - 0.35f) / 0.65f, 0f, 1f) * (0.65f + 0.35f * pulse);
                        rgb = lerpRgb(rgb, lerpRgb(0xC84DFF, 0xFFD9FF, crackStrength * 0.6f), crackStrength);
                    }
                } else {
                    rgb = sunRgb;
                    // Soft ring-of-fire inner edge where moon meets sun
                    if (tc > 0.01f && moonDist < moonR + 1.4f) {
                        float rimKiss = 1f - (moonDist - moonR) / 1.4f;
                        rgb = lerpRgb(rgb, unholy ? 0xF3B8FF : 0xFFF7CE, rimKiss * 0.75f);
                    }
                }

                // Crisp circular rim blend against bezel
                if (dist > DIAL_RADIUS + 0.25f) {
                    float f = Mth.clamp((dist - (DIAL_RADIUS + 0.25f)) / 0.9f, 0f, 1f);
                    rgb = lerpRgb(rgb, coronaRgb, f * (0.45f + 0.25f * pulse));
                }

                int pixA = Mth.clamp((int) (alphaF * 255f), 0, 255);
                g.fill(px, py, px + 1, py + 1, (pixA << 24) | rgb);
            }
        }
    }

    /** Delicate diagonal jagged fissure inside the lunar shadow disc at higher corruption. */
    private static boolean isCrackPixel(int dx, int dy, float tc) {
        if (Math.abs(dx) > 7 || Math.abs(dy) > 7) return false;
        // Main diagonal vein
        int mainTarget = (dy == -2 || dy == 2) ? dx + 1 : dx;
        if (Math.abs(mainTarget - dy) == 0 && dy >= -5 && dy <= (int) (-5 + 10 * tc)) {
            return true;
        }
        // Short secondary fork at >= 65% corruption
        return tc >= 0.65f && dy >= 0 && dy <= 4 && dx == -(dy - 1);
    }

    private static int lerpRgb(int a, int b, float t) {
        float k = Mth.clamp(t, 0f, 1f);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * k);
        int gr = (int) (ag + (bg - ag) * k);
        int bl = (int) (ab + (bb - ab) * k);
        return (r << 16) | (gr << 8) | bl;
    }
}
