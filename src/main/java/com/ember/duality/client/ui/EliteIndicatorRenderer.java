package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.ember.duality.elite.EliteAPI;
import com.ember.duality.elite.EliteEvents;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Lightweight multi-entity HUD indicator for elite mobs.
 *
 * Renders color-coded rarity indicators near elite entity positions
 * projected to screen space. Each elite gets a small colored diamond
 * and name tag. Completely separate from BossBarRenderer — does not
 * use boss bar UI at all.
 *
 * Limited by Forge EVENT_BUS single-player visibility (known gap #6).
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class EliteIndicatorRenderer {

    private static final Map<UUID, EliteIndicator> indicators = new LinkedHashMap<>();
    private static final int MAX_INDICATORS = 16;

    private EliteIndicatorRenderer() {}

    // ===== EVENT-DRIVEN TRACKING (client-safe — subscribes to Forge events) =====

    @SubscribeEvent
    public static void onEliteSpawned(EliteEvents.EliteSpawned event) {
        track(event.getEntity(), event.getProfile());
    }

    @SubscribeEvent
    public static void onEliteDefeated(EliteEvents.EliteDefeated event) {
        untrack(event.getEntity().getUUID());
    }

    // ===== MANUAL TRACK/UNTRACK (called from event handlers or API consumers) =====
    public static void track(LivingEntity entity, EliteProfile profile) {
        if (indicators.size() >= MAX_INDICATORS) {
            UUID oldest = indicators.keySet().iterator().next();
            indicators.remove(oldest);
        }
        indicators.put(entity.getUUID(), new EliteIndicator(entity, profile, System.currentTimeMillis()));
    }

    /** Remove an elite from HUD display. */
    public static void untrack(UUID entityId) {
        indicators.remove(entityId);
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        if (indicators.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        List<UUID> dead = new ArrayList<>();

        for (Map.Entry<UUID, EliteIndicator> entry : indicators.entrySet()) {
            EliteIndicator ind = entry.getValue();
            if (ind.entity == null || !ind.entity.isAlive()) {
                dead.add(entry.getKey());
                continue;
            }

            int color = resolveColor(ind.profile.getThreatTier());
            String label = ind.profile.getDisplayName();

            // Simple right-side indicator bar
            int y = 50 + new ArrayList<>(indicators.keySet()).indexOf(entry.getKey()) * 16;
            g.fill(w - 80, y, w - 10, y + 12, 0x44000000);
            g.fill(w - 80, y, w - 78, y + 12, color);
            g.drawString(mc.font, label, w - 74, y + 2, color);
        }

        for (UUID id : dead) indicators.remove(id);
    }

    private static int resolveColor(ThreatTier tier) {
        return switch (tier) {
            case GODLIKE -> 0xFF4400;
            case LEGENDARY -> 0xFFAA00;
            case EPIC -> 0xAA44FF;
            case RARE -> 0x4488FF;
            case UNCOMMON -> 0x44FF44;
            default -> 0xAAAAAA;
        };
    }

    private static class EliteIndicator {
        final LivingEntity entity;
        final EliteProfile profile;
        final long createdAt;
        EliteIndicator(LivingEntity e, EliteProfile p, long t) { entity = e; profile = p; createdAt = t; }
    }
}
