package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossContext;
import com.ember.duality.boss.BossProfile;
import com.ember.duality.client.ClientRenderContext;
import com.ember.duality.registry.DualityConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Renders boss health bar, phase indicator, enrage meter, and boss title.
 *
 * Consumes BossContext snapshots — never owns boss state.
 * Supports multiple boss visual styles via BossProfile tags.
 * Smooth HP interpolation, phase transition animations, and damage flash.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class BossBarRenderer {

    private static BossContext currentBoss;
    private static float displayHp = 1f;
    private static float displayMaxHp = 1f;
    private static float flashAlpha;
    private static float phaseAlpha;
    private static String phaseText = "";
    private static long phaseStartTime;
    private static long lastDamageTime;

    private static final int BAR_WIDTH = 200;
    private static final int BAR_HEIGHT = 8;
    private static final float HP_LERP = 0.15f;
    private static final float FLASH_DECAY = 0.08f;
    private static final int PHASE_DISPLAY_TICKS = 40;

    /**
     * The ordinary vanilla Warden is bridged into the Boss Framework by WardenBossHandler so it
     * keeps its Echo Core drop, codex unlock and boss music — but it was never meant to carry an
     * on-screen health bar. Suppress its bar here only. The Warden Dragon boss draws its own native
     * {@link net.minecraft.server.level.ServerBossEvent} on the entity and never routes through this
     * renderer, so it is unaffected.
     */
    private static final ResourceLocation VANILLA_WARDEN_BOSS_ID = new ResourceLocation("duality", "warden");
    private static final ResourceLocation WARDEN_DRAGON_BOSS_ID = new ResourceLocation("duality", "warden_dragon");
    private static final ResourceLocation DAWN_SERAPH_BOSS_ID = new ResourceLocation("duality", "dawn_seraph");
    private static final ResourceLocation ENDER_DRAGON_BOSS_ID = new ResourceLocation("duality", "ender_dragon");

    private BossBarRenderer() {}

    // ===== UPDATE =====

    /** Update the current boss context from dispatch. */
    public static void update(BossContext context, String action) {
        ResourceLocation bossId = context.getProfile().getBossId();
        if (VANILLA_WARDEN_BOSS_ID.equals(bossId)
                || WARDEN_DRAGON_BOSS_ID.equals(bossId)
                || DAWN_SERAPH_BOSS_ID.equals(bossId)
                || ENDER_DRAGON_BOSS_ID.equals(bossId)) {
            return;
        }
        switch (action) {
            case "spawned", "phase_changed", "enraged" -> {
                if (currentBoss == null || !currentBoss.getBossUuid().equals(context.getBossUuid())) {
                    displayHp = context.getHpPercent();
                    displayMaxHp = context.getHpPercent();
                }
                currentBoss = context;
                if (action.equals("phase_changed")) {
                    phaseText = context.getPhase().getPath().replace("_", " ").toUpperCase();
                    phaseAlpha = 1f;
                    phaseStartTime = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0;
                }
                if (action.equals("enraged")) {
                    flashAlpha = 0.6f;
                }
            }
            case "defeated" -> {
                if (currentBoss != null && currentBoss.getBossUuid().equals(context.getBossUuid())) {
                    currentBoss = null;
                }
            }
        }
    }

    /** Set HP for interpolation and flash. */
    public static void setHp(float currentHp, float maxHp) {
        float newPercent = maxHp > 0 ? currentHp / maxHp : 0f;
        if (newPercent < displayHp - 0.02f) {
            flashAlpha = 0.3f;
            lastDamageTime = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0;
        }
        displayMaxHp = newPercent;
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        if (currentBoss == null) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null) return;
        if (mc.level == null) return;
        long tick = mc.level.getGameTime();
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int y = 35;

        // Smooth HP interpolation driven by config
        float lerpSpeed = (DualityConfig.bossHpLerpSpeed != null && DualityConfig.COMMON_SPEC.isLoaded())
                ? (float) Math.max(0.01, Math.min(1.0, DualityConfig.bossHpLerpSpeed.get()))
                : HP_LERP;
        displayHp += (displayMaxHp - displayHp) * lerpSpeed;
        flashAlpha = Math.max(0, flashAlpha - FLASH_DECAY);

        BossProfile profile = currentBoss.getProfile();
        int color = resolveColor(profile);
        int darkColor = darken(color, 0.5f);

        // Background bar
        int x = (w - BAR_WIDTH) / 2;
        g.fill(x - 1, y - 1, x + BAR_WIDTH + 1, y + BAR_HEIGHT + 1, 0xCC000000);
        g.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, 0x44000000);

        // HP fill with interpolation
        int fillW = (int) (BAR_WIDTH * displayHp);
        g.fill(x, y, x + fillW, y + BAR_HEIGHT, color);

        // Damage flash overlay
        if (flashAlpha > 0.01f) {
            int flashColor = (int)(flashAlpha * 255) << 24 | 0xFFFFFF;
            g.fill(x, y, x + fillW, y + BAR_HEIGHT, flashColor);
        }

        // Boss name
        Component name = Component.literal(profile.getDisplayName());
        int nameW = mc.font.width(name);
        g.drawString(mc.font, name, (w - nameW) / 2, y - 12, 0xFFFFFF);

        // HP text
        String hpText = String.format("%.0f%%", displayHp * 100);
        int hpW = mc.font.width(hpText);
        g.drawString(mc.font, hpText, (w - hpW) / 2, y + BAR_HEIGHT + 2, 0xCCCCCC);

        // Phase text (fading)
        if (phaseAlpha > 0.01f) {
            long elapsed = tick - phaseStartTime;
            phaseAlpha = Math.max(0, 1f - (float) elapsed / PHASE_DISPLAY_TICKS);
            int phaseW = mc.font.width(phaseText);
            g.drawString(mc.font, phaseText, (w - phaseW) / 2, y - 24,
                    (int)(phaseAlpha * 255) << 24 | 0xFFD700);
        }

        // Enrage indicator
        if (currentBoss.getState() == com.ember.duality.boss.BossState.ENRAGED) {
            String enrage = "ENRAGED";
            int eW = mc.font.width(enrage);
            g.drawString(mc.font, enrage, (w - eW) / 2, y - 36, 0xFF3333);
        }
    }

    private static int resolveColor(BossProfile profile) {
        if (profile.hasTag("godlike")) return 0xFF4400;
        if (profile.hasTag("legendary")) return 0xFFAA00;
        return switch (profile.getThreatTier()) {
            case GODLIKE -> 0xFF2200;
            case LEGENDARY -> 0xFF8800;
            case EPIC -> 0xAA44FF;
            default -> 0xCC3333;
        };
    }

    private static int darken(int color, float factor) {
        int r = (int)(((color >> 16) & 0xFF) * factor);
        int g = (int)(((color >> 8) & 0xFF) * factor);
        int b = (int)((color & 0xFF) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
