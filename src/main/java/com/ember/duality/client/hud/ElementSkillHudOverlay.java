package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.client.ClientSkillData;
import com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/**
 * HUD overlay rendering the fading Mana Bar above the hotbar and two compact dark-slate minimalist
 * {@code [G]} / {@code [H]} Element Charm badges beside it (clear of the hotbar, offhand slot,
 * hearts/food/armor/air bars, chat, and top-center Balance Gauge).
 *
 * <p>Reads only {@link ClientSkillData} and {@link ElementRegistry}. Both Charm badges hide
 * completely when neither slot is equipped and no cooldown or channel is active.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ElementSkillHudOverlay {

    private ElementSkillHudOverlay() {}

    private static final long FADE_DELAY_MS = 1500;
    private static final long FADE_DURATION_MS = 1000;

    private static final int BAR_WIDTH = 136;
    private static final int BAR_HEIGHT = 5;

    private static final int BADGE_SIZE = 22;
    private static final int BADGE_GAP = 4;
    /** Offset from screen center placing badges cleanly to the right of vanilla food/air/hotbar edges. */
    private static final int BADGE_CENTER_OFFSET_X = 94;
    private static final int CHANNEL_STRIP_HEIGHT = 2;

    private static final float LOW_MANA_THRESHOLD = 0.20f;
    private static final float LOW_MANA_BLEND_END = 0.32f;

    private static final long FLASH_DURATION_MS = 180;
    private static final float FLASH_STRENGTH = 0.55f;

    private static final float EASE_RATE = 12.0f;
    private static final float EASE_EPSILON = 0.0015f;

    private static final int COLOR_OUTLINE = 0xFF0A0A12;
    private static final int COLOR_BACKDROP = 0xAA000000;
    private static final int COLOR_NORMAL = 0xFF00AAFF;
    private static final int COLOR_LOW = 0xFFFFA020;
    private static final int COLOR_CRITICAL = 0xFFFF3020;

    private static final int COLOR_SLATE_BG = 0xD80D131D;
    private static final int COLOR_SLATE_BORDER = 0xFF283444;
    private static final int COLOR_CD_MASK = 0xA805070B;

    private static float displayedFraction = -1.0f;
    private static long lastFrameNanos = 0L;
    private static long lastSpendMs = 0L;
    private static float previousFraction = -1.0f;

    private static float fadeAlpha(long lastChangeMs) {
        if (lastChangeMs <= 0) return 0.0f;
        long elapsed = System.currentTimeMillis() - lastChangeMs;
        if (elapsed <= FADE_DELAY_MS) return 1.0f;
        if (elapsed >= FADE_DELAY_MS + FADE_DURATION_MS) return 0.0f;
        return 1.0f - (float) (elapsed - FADE_DELAY_MS) / (float) FADE_DURATION_MS;
    }

    private static int withAlpha(int argb, float alpha) {
        int scaled = (int) (((argb >>> 24) & 0xFF) * Mth.clamp(alpha, 0.0f, 1.0f));
        return (scaled << 24) | (argb & 0x00FFFFFF);
    }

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

    private static int fillColor(float fraction) {
        if (fraction >= LOW_MANA_BLEND_END) return COLOR_NORMAL;
        if (fraction <= LOW_MANA_THRESHOLD) {
            return lerpColor(COLOR_CRITICAL, COLOR_LOW, fraction / LOW_MANA_THRESHOLD);
        }
        float t = (fraction - LOW_MANA_THRESHOLD) / (LOW_MANA_BLEND_END - LOW_MANA_THRESHOLD);
        return lerpColor(COLOR_LOW, COLOR_NORMAL, t);
    }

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

    private static void drawBadgeBorder(GuiGraphics g, int x, int y, int size, int color) {
        g.fill(x + 1, y, x + size - 1, y + 1, color);
        g.fill(x + 1, y + size - 1, x + size - 1, y + size, color);
        g.fill(x, y + 1, x + 1, y + size - 1, color);
        g.fill(x + size - 1, y + 1, x + size, y + size - 1, color);
    }

    private static float advance(float target) {
        long now = System.nanoTime();
        float deltaSeconds = lastFrameNanos == 0L ? 0.0f : (now - lastFrameNanos) / 1_000_000_000.0f;
        lastFrameNanos = now;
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

    private static int resolveElementColor(String elementIdStr) {
        if (elementIdStr == null || elementIdStr.isEmpty()) return 0xFF7A8BA3;
        ResourceLocation id = ResourceLocation.tryParse(elementIdStr);
        ElementDefinition def = id != null ? ElementRegistry.get(id) : null;
        return def != null ? (0xFF000000 | (def.getColor() & 0x00FFFFFF)) : 0xFF7A8BA3;
    }

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        double maxMana = ClientSkillData.getMaxMana();
        float manaAlpha = maxMana > 0 ? fadeAlpha(ClientSkillData.getLastManaChangeMs()) : 0.0f;

        S2CPlayerSkillStatePacket.SlotSync slot0 = ClientSkillData.getSlot(0);
        S2CPlayerSkillStatePacket.SlotSync slot1 = ClientSkillData.getSlot(1);
        float cd0 = ClientSkillData.getInterpolatedRemainingCooldownTicks(0);
        float cd1 = ClientSkillData.getInterpolatedRemainingCooldownTicks(1);
        boolean anyCooldown = cd0 > 0.0f || cd1 > 0.0f;
        int channelSlot = ClientSkillData.getActiveChannelSlot();
        float channelProgress = ClientSkillData.getChannelProgress();
        boolean isChanneling = channelSlot >= 0 && channelProgress > 0.0f;
        boolean anyEquipped = slot0.isEquipped() || slot1.isEquipped();

        boolean drawMana = manaAlpha > 0.0f;
        boolean drawBadges = anyEquipped || anyCooldown || isChanneling;

        if (!drawMana) {
            displayedFraction = -1.0f;
            previousFraction = -1.0f;
            lastFrameNanos = 0L;
        }
        if (!drawMana && !drawBadges) {
            return;
        }

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.HUD)) {
            GuiGraphics g = event.getGuiGraphics();
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int screenHeight = mc.getWindow().getGuiScaledHeight();

            int baseX = screenWidth / 2 - BAR_WIDTH / 2;
            int baseY = screenHeight - 22 - 20;

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            if (drawMana) {
                float target = Mth.clamp((float) (ClientSkillData.getCurrentMana() / maxMana), 0.0f, 1.0f);
                float fraction = advance(target);
                int fillWidth = Math.round(fraction * BAR_WIDTH);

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
            }

            if (drawBadges) {
                float badgeAlpha = (drawMana || anyCooldown || isChanneling) ? 1.0f : 0.62f;
                int badgeY = baseY - 7;
                int badge0X = screenWidth / 2 + BADGE_CENTER_OFFSET_X;
                int badge1X = badge0X + BADGE_SIZE + BADGE_GAP;

                // Clamp cleanly inside narrow viewports so badges never clip off the right screen edge.
                int maxRight = screenWidth - 4;
                if (badge1X + BADGE_SIZE > maxRight) {
                    badge1X = maxRight - BADGE_SIZE;
                    badge0X = badge1X - BADGE_SIZE - BADGE_GAP;
                }

                renderCharmBadge(g, mc, badge0X, badgeY, "G", slot0, cd0,
                        channelSlot == 0 ? channelProgress : 0.0f, badgeAlpha);
                renderCharmBadge(g, mc, badge1X, badgeY, "H", slot1, cd1,
                        channelSlot == 1 ? channelProgress : 0.0f, badgeAlpha);
            }

            RenderSystem.disableBlend();
        }
    }

    private static void renderCharmBadge(GuiGraphics g, Minecraft mc, int x, int y, String keyLabel,
                                         S2CPlayerSkillStatePacket.SlotSync slot, float remainingCdTicks,
                                         float channelProgress, float alpha) {
        boolean equipped = slot.isEquipped();
        int elemColor = equipped ? resolveElementColor(slot.elementId()) : COLOR_SLATE_BORDER;

        // Dark-slate minimalist card body + crisp element-colored rim.
        roundedRect(g, x, y, BADGE_SIZE, BADGE_SIZE, withAlpha(COLOR_SLATE_BG, alpha));
        drawBadgeBorder(g, x, y, BADGE_SIZE,
                withAlpha(equipped ? elemColor : COLOR_SLATE_BORDER, alpha * (equipped ? 0.90f : 0.55f)));

        if (equipped) {
            // Subtle element dot in bottom-right corner when ready, or faint accent behind text.
            int dotColor = withAlpha(elemColor, alpha * (remainingCdTicks > 0.0f ? 0.45f : 0.95f));
            g.fill(x + BADGE_SIZE - 5, y + BADGE_SIZE - 5, x + BADGE_SIZE - 2, y + BADGE_SIZE - 2, dotColor);
        }

        // Compact keycap tag in top-left corner, clearly separated from the cooldown readout below.
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + 2.5f, y + 2.0f, 0.0f);
        pose.scale(0.62f, 0.62f, 1.0f);
        int keyColor = withAlpha(equipped ? 0xFFF2F6FC : 0xFF7B8798, alpha);
        g.drawString(mc.font, keyLabel, 0, 0, keyColor, false);
        pose.popPose();

        // Vertical cooldown sweep + compact numeric seconds readout.
        if (remainingCdTicks > 0.0f) {
            float total = Math.max(remainingCdTicks, slot.totalCooldownTicks());
            float ratio = total > 0.0f ? Mth.clamp(remainingCdTicks / total, 0.0f, 1.0f) : 1.0f;
            int maskHeight = Math.max(1, Math.round((BADGE_SIZE - 2) * ratio));
            g.fill(x + 1, y + BADGE_SIZE - 1 - maskHeight, x + BADGE_SIZE - 1, y + BADGE_SIZE - 1,
                    withAlpha(COLOR_CD_MASK, alpha));

            float seconds = remainingCdTicks / 20.0f;
            String cdText = seconds >= 10.0f
                    ? String.valueOf(Math.round(seconds))
                    : String.format(Locale.ROOT, "%.1f", seconds);
            pose.pushPose();
            float scale = 0.72f;
            float textW = mc.font.width(cdText) * scale;
            pose.translate(x + (BADGE_SIZE - textW) * 0.5f, y + 11.5f, 0.0f);
            pose.scale(scale, scale, 1.0f);
            g.drawString(mc.font, cdText, 0, 0, withAlpha(0xFFFFFFFF, alpha), true);
            pose.popPose();
        } else if (equipped) {
            // Subtle lower-center ready bar matching element color.
            g.fill(x + 4, y + BADGE_SIZE - 7, x + BADGE_SIZE - 7, y + BADGE_SIZE - 5,
                    withAlpha(elemColor, alpha * 0.75f));
        }

        // Thin cast-channel progress strip right beneath the badge while channeling this slot.
        if (channelProgress > 0.0f) {
            int stripY = y + BADGE_SIZE + 1;
            g.fill(x, stripY, x + BADGE_SIZE, stripY + CHANNEL_STRIP_HEIGHT, withAlpha(COLOR_OUTLINE, alpha));
            int fillW = Math.max(1, Math.round(BADGE_SIZE * Mth.clamp(channelProgress, 0.0f, 1.0f)));
            g.fill(x, stripY, x + fillW, stripY + CHANNEL_STRIP_HEIGHT, withAlpha(elemColor, alpha));
        }
    }
}
