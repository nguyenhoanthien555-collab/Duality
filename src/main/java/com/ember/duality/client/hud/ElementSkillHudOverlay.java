package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.client.ClientSkillData;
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
 * HUD overlay rendering the player's Mana Bar above the hotbar.
 *
 * <p>The bar is hidden by default and only appears while mana is changing, then fades out, so the
 * HUD leaves no permanent element on screen.
 *
 * <p>Sprint 3.1 presentation pass: the bar is a quarter narrower than the hotbar-width original,
 * gains a rounded outline, eases its filled width toward the true value instead of snapping,
 * flashes white for a moment when mana is spent, and shifts to orange/red while mana is low.
 * None of this changes what is rendered <em>from</em> — the overlay still reads only
 * {@link ClientSkillData}, so no packet, capability or save data is involved.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ElementSkillHudOverlay {

    private ElementSkillHudOverlay() {}

    /** Time a HUD element stays fully opaque after the value it tracks last changed. */
    private static final long FADE_DELAY_MS = 1500;
    /** Time the element takes to fade from opaque to fully invisible once the delay elapses. */
    private static final long FADE_DURATION_MS = 1000;

    /** Bar width. The pre-Sprint-3.1 bar spanned the full 182px hotbar; this is 25% narrower. */
    private static final int BAR_WIDTH = 136;
    /** Bar height, one pixel taller than the original 4 to give the outline something to enclose. */
    private static final int BAR_HEIGHT = 5;

    /** Fraction of max mana below which the fill turns orange, then red as it approaches empty. */
    private static final float LOW_MANA_THRESHOLD = 0.20f;
    /** Upper end of the band over which the low-mana colour blends back to the normal blue. */
    private static final float LOW_MANA_BLEND_END = 0.32f;

    /** How long the white consumption flash lasts. */
    private static final long FLASH_DURATION_MS = 180;
    /** Peak opacity of the consumption flash. */
    private static final float FLASH_STRENGTH = 0.55f;

    /** Exponential easing rate of the displayed fill, in reciprocal seconds. */
    private static final float EASE_RATE = 12.0f;
    /** Fill fraction difference below which easing is considered finished and simply snaps. */
    private static final float EASE_EPSILON = 0.0015f;

    private static final int COLOR_OUTLINE = 0xFF0A0A12;
    private static final int COLOR_BACKDROP = 0xAA000000;
    private static final int COLOR_NORMAL = 0xFF00AAFF;
    private static final int COLOR_LOW = 0xFFFFA020;
    private static final int COLOR_CRITICAL = 0xFFFF3020;

    /** Fill fraction currently drawn, eased toward the real fraction each frame. */
    private static float displayedFraction = -1.0f;
    /** Nanosecond stamp of the previous frame, used to make easing frame-rate independent. */
    private static long lastFrameNanos = 0L;
    /** Wall-clock stamp of the last drop in mana, driving the consumption flash. */
    private static long lastSpendMs = 0L;
    /** Real fill fraction observed last frame, used to detect a drop. */
    private static float previousFraction = -1.0f;

    /**
     * Visibility curve shared by every element of the skill HUD: fully opaque while the tracked
     * value is changing or within {@link #FADE_DELAY_MS} of the last change, then a smooth fade to
     * zero. Returns 0 when the value has never changed, so the HUD starts hidden.
     */
    private static float fadeAlpha(long lastChangeMs) {
        if (lastChangeMs <= 0) return 0.0f;
        long elapsed = System.currentTimeMillis() - lastChangeMs;
        if (elapsed <= FADE_DELAY_MS) return 1.0f;
        if (elapsed >= FADE_DELAY_MS + FADE_DURATION_MS) return 0.0f;
        return 1.0f - (float) (elapsed - FADE_DELAY_MS) / (float) FADE_DURATION_MS;
    }

    /** Scales the alpha byte of an ARGB colour by {@code alpha}, preserving its RGB channels. */
    private static int withAlpha(int argb, float alpha) {
        int scaled = (int) (((argb >>> 24) & 0xFF) * alpha);
        return (scaled << 24) | (argb & 0x00FFFFFF);
    }

    /** Per-channel linear blend between two ARGB colours. */
    private static int lerpColor(int from, int to, float t) {
        float k = Mth.clamp(t, 0.0f, 1.0f);
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = (from >>> shift) & 0xFF;
            int b = (to >>> shift) & 0xFF;
            out |= ((int) (a + (b - a) * k) & 0xFF) << shift;
        }
        return out;
    }

    /**
     * Fill colour for a given fill fraction: normal blue above {@link #LOW_MANA_BLEND_END}, orange
     * at {@link #LOW_MANA_THRESHOLD}, and red as the bar empties. The band between threshold and
     * blend-end exists so the colour shift reads as a warning ramp rather than a hard pop.
     */
    private static int fillColor(float fraction) {
        if (fraction >= LOW_MANA_BLEND_END) return COLOR_NORMAL;
        if (fraction <= LOW_MANA_THRESHOLD) {
            return lerpColor(COLOR_CRITICAL, COLOR_LOW, fraction / LOW_MANA_THRESHOLD);
        }
        float t = (fraction - LOW_MANA_THRESHOLD) / (LOW_MANA_BLEND_END - LOW_MANA_THRESHOLD);
        return lerpColor(COLOR_LOW, COLOR_NORMAL, t);
    }

    /**
     * Fills a rectangle with its four corner pixels omitted, which reads as a 1px rounded corner at
     * GUI scale. {@link GuiGraphics} offers no primitive for this, and a texture would mean shipping
     * a sprite sheet for a five-pixel-tall bar.
     */
    private static void roundedRect(GuiGraphics g, int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) return;
        if (width <= 2 || height <= 2) {
            g.fill(x, y, x + width, y + height, color);
            return;
        }
        g.fill(x, y + 1, x + width, y + height - 1, color);
        g.fill(x + 1, y, x + width - 1, y + 1, color);
        g.fill(x + 1, y + height - 1, x + width - 1, y + height, color);
    }

    /**
     * Advances {@link #displayedFraction} toward {@code target} using a frame-rate independent
     * exponential ease, and stamps {@link #lastSpendMs} when the true value drops.
     *
     * @return the eased fraction to draw this frame
     */
    private static float advance(float target) {
        long now = System.nanoTime();
        float deltaSeconds = lastFrameNanos == 0L ? 0.0f : (now - lastFrameNanos) / 1_000_000_000.0f;
        lastFrameNanos = now;
        // Guard against a stale stamp from a paused or freshly loaded world producing a huge step.
        deltaSeconds = Mth.clamp(deltaSeconds, 0.0f, 0.25f);

        if (previousFraction >= 0.0f && target < previousFraction - EASE_EPSILON) {
            lastSpendMs = System.currentTimeMillis();
        }
        previousFraction = target;

        if (displayedFraction < 0.0f) {
            displayedFraction = target;
            return displayedFraction;
        }
        if (Math.abs(target - displayedFraction) <= EASE_EPSILON) {
            displayedFraction = target;
            return displayedFraction;
        }
        displayedFraction += (target - displayedFraction) * Mth.clamp(deltaSeconds * EASE_RATE, 0.0f, 1.0f);
        return displayedFraction;
    }

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        double maxMana = ClientSkillData.getMaxMana();
        float manaAlpha = maxMana > 0 ? fadeAlpha(ClientSkillData.getLastManaChangeMs()) : 0.0f;

        // Mana has not changed recently: draw nothing at all so the HUD disappears completely.
        // The easing state is reset so the bar does not animate from a stale width when it returns.
        if (manaAlpha <= 0.0f) {
            displayedFraction = -1.0f;
            previousFraction = -1.0f;
            lastFrameNanos = 0L;
            return;
        }

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.HUD)) {
            GuiGraphics g = event.getGuiGraphics();
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int screenHeight = mc.getWindow().getGuiScaledHeight();

            int baseX = screenWidth / 2 - BAR_WIDTH / 2;
            int baseY = screenHeight - 22 - 20;

            float target = Mth.clamp((float) (ClientSkillData.getCurrentMana() / maxMana), 0.0f, 1.0f);
            float fraction = advance(target);
            int fillWidth = Math.round(fraction * BAR_WIDTH);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            // Outline sits one pixel outside the bar so the bar's own width stays exactly BAR_WIDTH.
            roundedRect(g, baseX - 1, baseY - 1, BAR_WIDTH + 2, BAR_HEIGHT + 2,
                    withAlpha(COLOR_OUTLINE, manaAlpha));
            roundedRect(g, baseX, baseY, BAR_WIDTH, BAR_HEIGHT, withAlpha(COLOR_BACKDROP, manaAlpha));
            roundedRect(g, baseX, baseY, fillWidth, BAR_HEIGHT,
                    withAlpha(fillColor(fraction), manaAlpha));

            long sinceSpend = System.currentTimeMillis() - lastSpendMs;
            if (lastSpendMs > 0 && sinceSpend < FLASH_DURATION_MS) {
                float flash = (1.0f - (float) sinceSpend / FLASH_DURATION_MS) * FLASH_STRENGTH;
                roundedRect(g, baseX, baseY, BAR_WIDTH, BAR_HEIGHT,
                        withAlpha(0xFFFFFFFF, flash * manaAlpha));
            }

            RenderSystem.disableBlend();
        }
    }
}
