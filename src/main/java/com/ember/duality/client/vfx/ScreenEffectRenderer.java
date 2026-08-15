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

        // Living World event screen vignette (edge tint only with clear center)
        if (tint != 0) {
            float ta = ((tint >> 24) & 0xFF) / 255f;
            float tr = ((tint >> 16) & 0xFF) / 255f;
            float tg = ((tint >> 8) & 0xFF) / 255f;
            float tb = (tint & 0xFF) / 255f;
            drawVignette(w, h, tr, tg, tb, ta);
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
                    float flashAlpha = alpha * (1f - easeIn(progress));
                    drawQuad(0, 0, w, h, r, g, b, flashAlpha);
                }
                case VIGNETTE -> {
                    drawVignette(w, h, r, g, b, alpha);
                }
                case TINT -> {
                    drawQuad(0, 0, w, h, r, g, b, alpha * 0.2f);
                }
                case BLOOM -> {
                    drawBloom(w, h, r, g, b, alpha);
                }
            }
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    // ===== RENDERING HELPERS =====

    private static void drawQuad(int x, int y, int w, int h, float r, float g, float b, float a) {
        if (a <= 0f) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        Matrix4f mat = new Matrix4f();

        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.vertex(mat, x, y + h, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x + w, y + h, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x + w, y, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x, y, 0).color(r, g, b, a).endVertex();
        tess.end();
    }

    private static void drawVignette(int w, int h, float r, float g, float b, float a) {
        if (a <= 0f) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        Matrix4f mat = new Matrix4f();

        int borderX = (int) (w * 0.15);
        int borderY = (int) (h * 0.15);

        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // Top edge
        buf.vertex(mat, 0, borderY, 0).color(r, g, b, 0f).endVertex();
        buf.vertex(mat, w, borderY, 0).color(r, g, b, 0f).endVertex();
        buf.vertex(mat, w, 0, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, 0, 0, 0).color(r, g, b, a).endVertex();

        // Bottom edge
        buf.vertex(mat, 0, h, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, w, h, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, w, h - borderY, 0).color(r, g, b, 0f).endVertex();
        buf.vertex(mat, 0, h - borderY, 0).color(r, g, b, 0f).endVertex();

        // Left edge
        buf.vertex(mat, 0, h, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, borderX, h, 0).color(r, g, b, 0f).endVertex();
        buf.vertex(mat, borderX, 0, 0).color(r, g, b, 0f).endVertex();
        buf.vertex(mat, 0, 0, 0).color(r, g, b, a).endVertex();

        // Right edge
        buf.vertex(mat, w - borderX, h, 0).color(r, g, b, 0f).endVertex();
        buf.vertex(mat, w, h, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, w, 0, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, w - borderX, 0, 0).color(r, g, b, 0f).endVertex();

        tess.end();
    }

    private static void drawBloom(int w, int h, float r, float g, float b, float a) {
        drawVignette(w, h, r, g, b, a * 0.6f);
    }

    private static float fadeCurve(float t) {
        if (t < 0.15f) return t / 0.15f;
        if (t > 0.7f) return (1.0f - t) / 0.3f;
        return 1.0f;
    }

    private static float easeIn(float t) {
        return t * t;
    }

    private static ScreenParams resolveParams(String preset) {
        if (preset == null) return new ScreenParams(1f, 1f, 1f, 0.5f, ScreenType.FLASH);
        return switch (preset) {
            case "flash_white" -> new ScreenParams(1f, 1f, 1f, 0.8f, ScreenType.FLASH);
            case "flash_red" -> new ScreenParams(1f, 0.2f, 0.2f, 0.7f, ScreenType.FLASH);
            case "flash_golden" -> new ScreenParams(1f, 0.85f, 0.3f, 0.8f, ScreenType.FLASH);
            case "vignette_dark" -> new ScreenParams(0f, 0f, 0f, 0.6f, ScreenType.VIGNETTE);
            case "vignette_crimson" -> new ScreenParams(0.8f, 0.1f, 0.1f, 0.5f, ScreenType.VIGNETTE);
            case "tint_abyssal" -> new ScreenParams(0.3f, 0f, 0.5f, 0.4f, ScreenType.TINT);
            case "bloom_golden" -> new ScreenParams(1f, 0.9f, 0.5f, 0.5f, ScreenType.BLOOM);
            default -> new ScreenParams(1f, 1f, 1f, 0.5f, ScreenType.FLASH);
        };
    }

    public enum ScreenType { FLASH, VIGNETTE, TINT, BLOOM }

    private record ScreenParams(float r, float g, float b, float intensity, ScreenType type) {}

    private static final class ScreenState {
        final VFXProfile profile;
        final VFXContext context;
        final ScreenParams params;
        final long startedAt;

        ScreenState(VFXProfile p, VFXContext c, ScreenParams params, long startedAt) {
            this.profile = p;
            this.context = c;
            this.params = params;
            this.startedAt = startedAt;
        }
    }
}
