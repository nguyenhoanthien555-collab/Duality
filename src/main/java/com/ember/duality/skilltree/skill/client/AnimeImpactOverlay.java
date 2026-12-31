package com.ember.duality.skilltree.skill.client;

import com.ember.duality.Duality;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Ultra-crisp 2-3 frame (80-120ms) anime impact-frame HUD overlay.
 *
 * <p>Triggered exclusively on {@code black_flash} climaxes and high-charge
 * ({@code intensity >= 1.55f}) burst climaxes ({@code hollow_collapse}, {@code getsuga_eclipse},
 * {@code conqueror_wrath}, {@code equinox_fury_lotus}, {@code rasenshuriken_spiral},
 * {@code chidori_raikiri}). Renders high-contrast perimeter radial speed-lines (alternating
 * ink-black and branch-colored jagged wedge spikes pointing inward from all 4 screen edges)
 * plus an ultra-subtle edge vignette flash while leaving the center 65% of the screen
 * completely unobstructed.</p>
 *
 * <p>Zero per-frame heap allocations, zero external textures (pure {@code POSITION_COLOR}
 * {@code TRIANGLES}).</p>
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AnimeImpactOverlay {

    /** Minimum intensity required for non-Black-Flash burst climaxes to fire an impact frame. */
    public static final float HIGH_CHARGE_THRESHOLD = 1.55f;

    /** Clear center ellipse ratio — guarantees at least 80% of the center viewport stays untouched. */
    private static final float CENTER_CLEAR_RATIO = 0.80f;

    private static final int SPIKE_COUNT = 28;
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private static long startNanos = 0L;
    private static long activeUntilNanos = 0L;
    private static long durationNanos = 100_000_000L;
    private static float accentR = 0.85f;
    private static float accentG = 0.15f;
    private static float accentB = 0.27f;
    private static float impactStrength = 1.0f;
    private static int impactSeed = 1;

    private AnimeImpactOverlay() {}

    /**
     * Triggers an ultra-crisp 80-120ms perimeter anime impact frame.
     *
     * @param branchId  Capstone branch ID.
     * @param intensity Charge/power scale ({@code 1.0f..2.4f}).
     * @param argbColor Branch accent color in {@code 0xAARRGGBB} format.
     */
    public static void triggerImpact(String branchId, float intensity, int argbColor) {
        if (branchId == null) {
            return;
        }
        boolean isBlackFlash = "black_flash".equals(branchId);
        if (!isBlackFlash && (intensity < HIGH_CHARGE_THRESHOLD || !isEligibleHighChargeBranch(branchId))) {
            return;
        }

        float powerFrac = Mth.clamp((intensity - 1.0f) / 1.4f, 0.0f, 1.0f);
        // Ultra-crisp 70-95ms perimeter flash (2 frames max, zero smeared screen wedges)
        long ms = 70L + (long) (powerFrac * 25.0f);
        long now = System.nanoTime();

        startNanos = now;
        durationNanos = ms * 1_000_000L;
        activeUntilNanos = now + durationNanos;

        accentR = ((argbColor >> 16) & 0xFF) / 255.0f;
        accentG = ((argbColor >> 8) & 0xFF) / 255.0f;
        accentB = (argbColor & 0xFF) / 255.0f;
        impactStrength = Mth.clamp(0.58f + powerFrac * 0.16f, 0.58f, 0.74f);
        impactSeed = (int) (now ^ (now >>> 32)) ^ branchId.hashCode();
    }

    /** Immediately clears any active impact frame (called on logout, clone, and dimension change). */
    public static void clear() {
        startNanos = 0L;
        activeUntilNanos = 0L;
    }

    private static boolean isEligibleHighChargeBranch(String branchId) {
        return switch (branchId) {
            case "hollow_collapse", "getsuga_eclipse", "conqueror_wrath",
                 "equinox_fury_lotus", "rasenshuriken_spiral", "chidori_raikiri" -> true;
            default -> false;
        };
    }

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
        if (activeUntilNanos == 0L) {
            return;
        }
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) {
            return;
        }

        long now = System.nanoTime();
        if (now >= activeUntilNanos) {
            activeUntilNanos = 0L;
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null) {
            return;
        }

        float progress = Mth.clamp((float) (now - startNanos) / (float) Math.max(1L, durationNanos), 0.0f, 1.0f);
        // Full snap punch for the first 30% of the flash, then crisp instant decay to zero
        float env = progress < 0.30f ? 1.0f : (1.0f - (progress - 0.30f) / 0.70f);
        float alpha = env * env * impactStrength;
        if (alpha <= 0.01f) {
            return;
        }

        int w = event.getWindow().getGuiScaledWidth();
        int h = event.getWindow().getGuiScaledHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        Matrix4f pose = event.getGuiGraphics().pose().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        // 1. Ultra-subtle outer edge vignette flash (outer 11% border only; center 78%+ completely clear)
        float borderX = w * 0.11f;
        float borderY = h * 0.11f;
        float vigA = Mth.clamp(0.24f * alpha, 0.0f, 0.32f);
        // Top strip
        emitVignetteStrip(buf, pose, 0.0f, 0.0f, w, 0.0f, w - borderX, borderY, borderX, borderY,
                accentR, accentG, accentB, vigA);
        // Bottom strip
        emitVignetteStrip(buf, pose, w, h, 0.0f, h, borderX, h - borderY, w - borderX, h - borderY,
                accentR, accentG, accentB, vigA);
        // Left strip
        emitVignetteStrip(buf, pose, 0.0f, h, 0.0f, 0.0f, borderX, borderY, borderX, h - borderY,
                accentR, accentG, accentB, vigA);
        // Right strip
        emitVignetteStrip(buf, pose, w, 0.0f, w, h, w - borderX, h - borderY, w - borderX, borderY,
                accentR, accentG, accentB, vigA);

        // 2. High-contrast perimeter radial anime impact speed-lines pointing inward from all 4 edges
        // Center 65%+ ellipse (clearRx = hw * 0.66, clearRy = hh * 0.66) is strictly untouched!
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float clearRx = cx * CENTER_CLEAR_RATIO;
        float clearRy = cy * CENTER_CLEAR_RATIO;
        float outerRx = cx * 1.48f;
        float outerRy = cy * 1.48f;

        for (int i = 0; i < SPIKE_COUNT; i++) {
            float jitter = hashSigned(impactSeed + i * 37) * 0.032f;
            float angle = (i / (float) SPIKE_COUNT) * TWO_PI + jitter;
            float halfSpread = 0.007f + hash01(impactSeed + i * 53) * 0.009f;

            // Tip lands on or outside the 66%-88% clear perimeter ellipse
            float tipReach = 1.00f + hash01(impactSeed + i * 71) * 0.28f;
            float tx = cx + Mth.cos(angle) * (clearRx * tipReach);
            float ty = cy + Mth.sin(angle) * (clearRy * tipReach);

            float aLeft = angle - halfSpread;
            float aRight = angle + halfSpread;
            float bx0 = cx + Mth.cos(aLeft) * outerRx;
            float by0 = cy + Mth.sin(aLeft) * outerRy;
            float bx1 = cx + Mth.cos(aRight) * outerRx;
            float by1 = cy + Mth.sin(aRight) * outerRy;

            boolean isInk = (i & 1) == 0;
            boolean isWhiteFlash = (i % 6 == 3);

            float r, g, b, baseA;
            if (isInk) {
                r = 0.03f;
                g = 0.01f;
                b = 0.04f;
                baseA = Mth.clamp(0.88f * alpha, 0.0f, 0.94f);
            } else if (isWhiteFlash) {
                r = Mth.lerp(0.65f, accentR, 1.0f);
                g = Mth.lerp(0.65f, accentG, 0.98f);
                b = Mth.lerp(0.65f, accentB, 0.98f);
                baseA = Mth.clamp(0.86f * alpha, 0.0f, 0.92f);
            } else {
                r = accentR;
                g = accentG;
                b = accentB;
                baseA = Mth.clamp(0.80f * alpha, 0.0f, 0.88f);
            }
            float tipA = baseA * 0.25f;

            buf.vertex(pose, bx0, by0, 0.0f).color(r, g, b, baseA).endVertex();
            buf.vertex(pose, bx1, by1, 0.0f).color(r, g, b, baseA).endVertex();
            buf.vertex(pose, tx, ty, 0.0f).color(r, g, b, tipA).endVertex();
        }

        Tesselator.getInstance().end();

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void emitVignetteStrip(BufferBuilder buf, Matrix4f pose,
                                          float ox0, float oy0, float ox1, float oy1,
                                          float ix1, float iy1, float ix0, float iy0,
                                          float r, float g, float b, float outerAlpha) {
        // Triangle 1
        buf.vertex(pose, ox0, oy0, 0.0f).color(r, g, b, outerAlpha).endVertex();
        buf.vertex(pose, ox1, oy1, 0.0f).color(r, g, b, outerAlpha).endVertex();
        buf.vertex(pose, ix1, iy1, 0.0f).color(r, g, b, 0.0f).endVertex();
        // Triangle 2
        buf.vertex(pose, ox0, oy0, 0.0f).color(r, g, b, outerAlpha).endVertex();
        buf.vertex(pose, ix1, iy1, 0.0f).color(r, g, b, 0.0f).endVertex();
        buf.vertex(pose, ix0, iy0, 0.0f).color(r, g, b, 0.0f).endVertex();
    }

    private static float hash01(int seed) {
        int h = seed * 0x27d4eb2d;
        h = (h ^ (h >>> 15)) * 0x85ebca6b;
        h ^= (h >>> 13);
        return (h & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
    }

    private static float hashSigned(int seed) {
        return hash01(seed) * 2.0f - 1.0f;
    }
}
