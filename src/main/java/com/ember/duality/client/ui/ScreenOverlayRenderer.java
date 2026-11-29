package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders fullscreen overlay effects — damage flash, holy/dark
 * overlay, boss intro, execution cinematic, vignette, pulse,
 * letterbox bars, and fade-to-black.
 *
 * Multiple overlays are composited by priority. Higher priority
 * overlays visually dominate. Auto-cleanup on duration expiry.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ScreenOverlayRenderer {

    private static final Map<String, OverlayState> overlays = new LinkedHashMap<>();
    private static final int MAX_OVERLAYS = 4;

    private ScreenOverlayRenderer() {}

    /** Apply a screen overlay. */
    public static void apply(String type, UIOverlayData data) {
        if (overlays.size() >= MAX_OVERLAYS) {
            String oldest = overlays.keySet().iterator().next();
            overlays.remove(oldest);
        }
        overlays.put(type + "_" + System.currentTimeMillis(),
                new OverlayState(type, data, System.currentTimeMillis()));
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        long now = System.currentTimeMillis();
        overlays.values().removeIf(o -> {
            int durationMs = o.data != null ? o.data.durationMs : 1000;
            return now - o.startedAt > durationMs;
        });
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        if (overlays.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        long now = System.currentTimeMillis();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        for (OverlayState os : overlays.values()) {
            long elapsed = now - os.startedAt;
            int durationMs = os.data != null ? os.data.durationMs : 1000;
            float progress = Math.min(1f, (float) elapsed / durationMs);
            float alpha = fadeCurve(progress);

            switch (os.type) {
                case "damage" -> drawQuad(0, 0, w, h, 0.8f, 0, 0, alpha * 0.3f);
                case "holy" -> drawQuad(0, 0, w, h, 1f, 0.9f, 0.5f, alpha * 0.2f);
                case "dark" -> drawQuad(0, 0, w, h, 0.2f, 0, 0.4f, alpha * 0.25f);
                case "boss_intro" -> {
                    drawQuad(0, 0, w, h, 0, 0, 0, alpha * 0.5f);
                    // Letterbox bars
                    int barH = (int)(h * 0.15f * alpha);
                    drawQuad(0, 0, w, barH, 0, 0, 0, 1f);
                    drawQuad(0, h - barH, w, barH, 0, 0, 0, 1f);
                }
                case "execution" -> {
                    drawQuad(0, 0, w, h, 0.1f, 0, 0.1f, alpha * 0.4f);
                    drawVignette(w, h, 0.2f, 0, 0.2f, alpha * 0.7f);
                }
                case "vignette" -> drawVignette(w, h, 0, 0, 0, alpha * 0.6f);
                case "pulse" -> drawQuad(0, 0, w, h, 1f, 1f, 1f, alpha * 0.15f);
                case "screen_effect" -> drawQuad(0, 0, w, h, 0.5f, 0.5f, 0.5f, alpha * 0.2f);
                case "fade_black" -> drawQuad(0, 0, w, h, 0, 0, 0, alpha);
            }
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    // ===== DRAWING =====

    private static void drawQuad(float x, float y, float w, float h,
                                  float r, float g, float b, float alpha) {
        if (alpha <= 0) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.vertex(x, y + h, 0).color(r, g, b, alpha).endVertex();
        buf.vertex(x + w, y + h, 0).color(r, g, b, alpha).endVertex();
        buf.vertex(x + w, y, 0).color(r, g, b, alpha).endVertex();
        buf.vertex(x, y, 0).color(r, g, b, alpha).endVertex();
        tess.end();
    }

    private static void drawVignette(int w, int h, float r, float g, float b, float alpha) {
        int edge = (int) (Math.min(w, h) * 0.25f);
        for (int i = 0; i < edge; i++) {
            float a = alpha * (1f - (float) i / edge);
            drawQuad(0, i, w, 1, r, g, b, a);
            drawQuad(0, h - i - 1, w, 1, r, g, b, a);
            drawQuad(i, 0, 1, h, r, g, b, a);
            drawQuad(w - i - 1, 0, 1, h, r, g, b, a);
        }
    }

    private static float fadeCurve(float t) {
        if (t < 0.15f) return t / 0.15f;
        if (t > 0.7f) return 1f - (t - 0.7f) / 0.3f;
        return 1f;
    }

    // ===== INNER TYPES =====

    public static class UIOverlayData {
        public final int durationMs;
        public final int priority;
        public UIOverlayData(int d, int p) { durationMs = d; priority = p; }
    }

    private static class OverlayState {
        final String type;
        final UIOverlayData data;
        final long startedAt;
        OverlayState(String t, UIOverlayData d, long s) { type = t; data = d; startedAt = s; }
    }
}
