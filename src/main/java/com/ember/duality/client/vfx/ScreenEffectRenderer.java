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

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Renders subtle, non-blinding full-screen overlay effects — flash, vignette, tint, and edge bloom.
 * Prunes expired entries during render and uses the active GUI pose matrix.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ScreenEffectRenderer {

    private static final Map<String, ScreenState> effects = new LinkedHashMap<>();

    private ScreenEffectRenderer() {}

    public static void apply(VFXProfile profile, VFXContext context) {
        ScreenParams params = resolveParams(profile.getScreenPreset());
        effects.put(profile.getId().toString(),
                new ScreenState(profile, context, params, System.currentTimeMillis()));
    }

    /** Clears all active screen effects. */
    public static void clearAll() {
        effects.clear();
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        int tint = WorldEffectRenderer.activeEventTint();
        if (effects.isEmpty() && tint == 0) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        long now = System.currentTimeMillis();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        Matrix4f mat = event.getGuiGraphics().pose().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        if (tint != 0) {
            float ta = ((tint >> 24) & 0xFF) / 255f;
            float tr = ((tint >> 16) & 0xFF) / 255f;
            float tg = ((tint >> 8) & 0xFF) / 255f;
            float tb = (tint & 0xFF) / 255f;
            drawVignette(mat, w, h, tr, tg, tb, ta);
        }

        Iterator<ScreenState> it = effects.values().iterator();
        while (it.hasNext()) {
            ScreenState ss = it.next();
            int durationMs = Math.max(50, ss.profile.getDurationTicks() * 50);
            long elapsed = now - ss.startedAt;
            if (elapsed > durationMs) {
                it.remove();
                continue;
            }

            float progress = (float) elapsed / durationMs;
            float alpha = ss.params.intensity * fadeCurve(progress);
            float r = ss.params.r;
            float g = ss.params.g;
            float b = ss.params.b;

            switch (ss.params.type) {
                case FLASH -> drawQuad(mat, 0, 0, w, h, r, g, b, alpha * (1f - easeIn(progress)));
                case VIGNETTE -> drawVignette(mat, w, h, r, g, b, alpha);
                case TINT -> drawQuad(mat, 0, 0, w, h, r, g, b, alpha * 0.16f);
                case BLOOM -> drawBloom(mat, w, h, r, g, b, alpha);
            }
        }

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void drawQuad(Matrix4f mat, int x, int y, int w, int h,
                                 float r, float g, float b, float a) {
        if (a <= 0f) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.vertex(mat, x, y + h, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x + w, y + h, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x + w, y, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x, y, 0).color(r, g, b, a).endVertex();
        tess.end();
    }

    private static void drawVignette(Matrix4f mat, int w, int h,
                                     float r, float g, float b, float a) {
        if (a <= 0f) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();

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

    private static void drawBloom(Matrix4f mat, int w, int h,
                                  float r, float g, float b, float a) {
        drawVignette(mat, w, h, r, g, b, a * 0.55f);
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
        if (preset == null) return new ScreenParams(1f, 1f, 1f, 0.22f, ScreenType.FLASH);
        // Gentle restrained caps so screen overlays never blind the player.
        return switch (preset) {
            case "flash_white" -> new ScreenParams(1f, 1f, 1f, 0.26f, ScreenType.FLASH);
            case "flash_red" -> new ScreenParams(1f, 0.22f, 0.22f, 0.26f, ScreenType.FLASH);
            case "flash_golden" -> new ScreenParams(1f, 0.86f, 0.35f, 0.24f, ScreenType.FLASH);
            case "vignette_dark" -> new ScreenParams(0f, 0f, 0f, 0.42f, ScreenType.VIGNETTE);
            case "vignette_crimson" -> new ScreenParams(0.8f, 0.1f, 0.1f, 0.34f, ScreenType.VIGNETTE);
            case "tint_abyssal" -> new ScreenParams(0.3f, 0f, 0.5f, 0.28f, ScreenType.TINT);
            case "bloom_golden" -> new ScreenParams(1f, 0.9f, 0.5f, 0.28f, ScreenType.BLOOM);
            default -> new ScreenParams(1f, 1f, 1f, 0.22f, ScreenType.FLASH);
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
