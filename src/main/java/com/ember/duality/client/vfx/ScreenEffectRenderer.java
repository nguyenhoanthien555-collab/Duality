package com.ember.duality.client.vfx;

import com.ember.duality.Duality;
import com.ember.duality.vfx.VFXContext;
import com.ember.duality.vfx.VFXProfile;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Renders full-screen overlay effects — flash, fade, vignette,
 * color tint, and bloom.
 *
 * Handles SCREEN and UI categories. Uses RenderGuiOverlayEvent.Post
 * to draw fullscreen quads with blending. Each effect has a duration
 * with smooth fade-in/fade-out.
 *
 * Preset strings like "flash_white", "vignette_dark", "bloom_golden"
 * map to (color, intensity, type) tuples.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ScreenEffectRenderer {

    /** Active screen effects: profile ID → effect state. */
    private static final Map<String, ScreenState> effects = new LinkedHashMap<>();

    private ScreenEffectRenderer() {}

    // ===== APPLY =====

    /** Queue a screen effect. */
    public static void apply(VFXProfile profile, VFXContext context) {
        ScreenParams params = resolveParams(profile.getScreenPreset());
        effects.put(profile.getId().toString(),
                new ScreenState(profile, context, params, System.currentTimeMillis()));
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        // RenderGuiOverlayEvent.Post fires once per registered overlay — roughly 25 times a frame.
        // Without this filter every screen effect was drawn 25 times per frame with its alpha
        // compounding, which both overdrew the blend and cost 25x the geometry it needed.
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        int tint = WorldEffectRenderer.activeEventTint();
        if (effects.isEmpty() && tint == 0) return;

        long now = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        // Living World event screen tint — held for as long as the server reports the event
        // active. This is the "no screen tint" symptom from the Blood Moon report.
        if (tint != 0) {
            float ta = ((tint >> 24) & 0xFF) / 255f;
            float tr = ((tint >> 16) & 0xFF) / 255f;
            float tg = ((tint >> 8) & 0xFF) / 255f;
            float tb = (tint & 0xFF) / 255f;
            drawQuad(0, 0, w, h, tr, tg, tb, ta);
        }

        for (ScreenState ss : effects.values()) {
            int durationMs = ss.profile.getDurationTicks() * 50;
            long elapsed = now - ss.startedAt;
            if (elapsed > durationMs) continue;

            float progress = (float) elapsed / durationMs;
            float alpha = ss.params.intensity * fadeCurve(progress);

            float r = ss.params.r;
            float g = ss.params.g;
            float b = ss.params.b;

            switch (ss.params.type) {
                case FLASH -> {
                    // Fullscreen flash — brightest at start, fades quickly
                    float flashAlpha = alpha * (1f - easeIn(progress));
                    drawQuad(0, 0, w, h, r, g, b, flashAlpha);
                }
                case VIGNETTE -> {
                    // Dark edges, clear center
                    drawVignette(w, h, r, g, b, alpha);
                }
                case TINT -> {
                    // Uniform color overlay
                    drawQuad(0, 0, w, h, r, g, b, alpha * 0.3f);
                }
                case BLOOM -> {
                    // Soft glow at screen edges
                    drawBloom(w, h, r, g, b, alpha);
                }
            }
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    // ===== TICK (cleanup) =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        long now = System.currentTimeMillis();
        effects.values().removeIf(ss -> {
            int durationMs = ss.profile.getDurationTicks() * 50;
            return now - ss.startedAt > durationMs;
        });
    }

    // ===== DRAWING HELPERS =====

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
        // Simple vignette: draw four gradient quads from edges inward
        int edge = (int) (Math.min(w, h) * 0.25f);
        float peakAlpha = alpha;

        // Top edge
        for (int i = 0; i < edge; i++) {
            float a = peakAlpha * (1f - (float) i / edge);
            drawQuad(0, i, w, 1, r, g, b, a);
        }
        // Bottom edge
        for (int i = 0; i < edge; i++) {
            float a = peakAlpha * (1f - (float) i / edge);
            drawQuad(0, h - i - 1, w, 1, r, g, b, a);
        }
        // Left edge
        for (int i = 0; i < edge; i++) {
            float a = peakAlpha * (1f - (float) i / edge);
            drawQuad(i, 0, 1, h, r, g, b, a);
        }
        // Right edge
        for (int i = 0; i < edge; i++) {
            float a = peakAlpha * (1f - (float) i / edge);
            drawQuad(w - i - 1, 0, 1, h, r, g, b, a);
        }
    }

    private static void drawBloom(int w, int h, float r, float g, float b, float alpha) {
        // Simple bloom: soft glow at top and bottom edges
        int band = (int) (h * 0.15f);
        for (int i = 0; i < band; i++) {
            float a = alpha * (1f - (float) i / band) * 0.5f;
            drawQuad(0, i, w, 1, r, g, b, a);
            drawQuad(0, h - i - 1, w, 1, r, g, b, a);
        }
    }

    // ===== RESOLUTION =====

    private static ScreenParams resolveParams(String preset) {
        if (preset == null) return new ScreenParams(1, 1, 1, 0.5f, EffectType.FLASH);
        return switch (preset) {
            case "flash_white" -> new ScreenParams(1, 1, 1, 0.9f, EffectType.FLASH);
            case "flash_golden" -> new ScreenParams(1, 0.8f, 0.2f, 0.7f, EffectType.FLASH);
            case "flash_purple" -> new ScreenParams(0.6f, 0.1f, 0.8f, 0.7f, EffectType.FLASH);
            case "vignette_dark" -> new ScreenParams(0, 0, 0, 0.8f, EffectType.VIGNETTE);
            case "vignette_red" -> new ScreenParams(0.8f, 0, 0, 0.5f, EffectType.VIGNETTE);
            case "tint_golden" -> new ScreenParams(1, 0.9f, 0.5f, 0.3f, EffectType.TINT);
            case "tint_purple" -> new ScreenParams(0.5f, 0.1f, 0.7f, 0.3f, EffectType.TINT);
            case "bloom_golden" -> new ScreenParams(1, 0.9f, 0.4f, 0.6f, EffectType.BLOOM);
            case "bloom_white" -> new ScreenParams(1, 1, 1, 0.5f, EffectType.BLOOM);
            case "balance_break" -> new ScreenParams(1, 1, 1, 1.0f, EffectType.FLASH);
            case "enraged_red" -> new ScreenParams(0.9f, 0.1f, 0.1f, 0.6f, EffectType.VIGNETTE);
            case "godlike_presence" -> new ScreenParams(0.1f, 0, 0.3f, 0.7f, EffectType.VIGNETTE);
            default -> new ScreenParams(1, 1, 1, 0.5f, EffectType.FLASH);
        };
    }

    // ===== EASING =====

    private static float fadeCurve(float t) {
        if (t < 0.15f) return t / 0.15f;
        if (t > 0.7f) return 1f - (t - 0.7f) / 0.3f;
        return 1f;
    }

    private static float easeIn(float t) { return t * t; }

    // ===== INNER TYPES =====

    private enum EffectType { FLASH, VIGNETTE, TINT, BLOOM }

    private record ScreenParams(float r, float g, float b, float intensity, EffectType type) {}

    private static class ScreenState {
        final VFXProfile profile;
        final VFXContext context;
        final ScreenParams params;
        final long startedAt;
        ScreenState(VFXProfile p, VFXContext c, ScreenParams params, long st) {
            this.profile = p; this.context = c; this.params = params; this.startedAt = st;
        }
    }
}
