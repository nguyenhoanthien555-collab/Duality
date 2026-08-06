package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.ember.duality.loot.LootResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders a scrolling loot feed showing acquired rewards.
 *
 * Groups identical entries by stacking count. Displays rarity
 * colors, item icons, and quantity. Supports fade-in, hold,
 * fade-out with automatic cleanup. Max 8 visible entries.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class LootFeedRenderer {

    private static final List<LootEntry> entries = new ArrayList<>();
    private static final int MAX_VISIBLE = 8;
    private static final int ENTRY_HEIGHT = 18;
    private static final int DISPLAY_DURATION_TICKS = 120;
    private static final int FADE_TICKS = 15;

    private LootFeedRenderer() {}

    /** Add a loot result to the feed. Groups identical entries. */
    public static void show(LootResult result) {
        String id = result.getDefinition().getLootId().toString();
        // Group identical entries
        for (LootEntry e : entries) {
            if (e.lootId.equals(id)) {
                e.count += result.getQuantity();
                e.remainingTicks = DISPLAY_DURATION_TICKS;
                return;
            }
        }
        if (entries.size() >= MAX_VISIBLE) entries.remove(0);
        entries.add(new LootEntry(id, result.getDefinition().getDisplayName(),
                result.getQuantity(), result.getDefinition().getTier().getLevel(),
                DISPLAY_DURATION_TICKS, System.currentTimeMillis()));
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        List<LootEntry> expired = new ArrayList<>();
        for (LootEntry e : entries) {
            e.remainingTicks--;
            e.elapsed++;
            if (e.remainingTicks < FADE_TICKS) {
                e.fadeAlpha = (float) e.remainingTicks / FADE_TICKS;
            } else if (e.elapsed < FADE_TICKS) {
                e.fadeAlpha = (float) e.elapsed / FADE_TICKS;
            } else {
                e.fadeAlpha = 1f;
            }
            if (e.remainingTicks <= 0) expired.add(e);
        }
        entries.removeAll(expired);
    }

    // ===== RENDER =====

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        if (entries.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int startY = mc.getWindow().getGuiScaledHeight() - 120;
        int x = w - 180;

        for (int i = 0; i < entries.size(); i++) {
            LootEntry e = entries.get(i);
            int y = startY + i * (ENTRY_HEIGHT + 2);
            int alpha = (int)(e.fadeAlpha * 255);
            int color = resolveRarityColor(e.tierLevel);

            String text = e.count > 1 ? e.count + "x " + e.displayName : e.displayName;
            g.fill(x, y, x + 170, y + ENTRY_HEIGHT, (alpha / 3) << 24 | 0x000000);
            g.drawString(mc.font, text, x + 4, y + 5, (alpha << 24) | color);
        }
    }

    private static int resolveRarityColor(int tier) {
        return switch (tier) {
            case 5 -> 0xFF4400; // TRANSCENDENT
            case 4 -> 0xFF8800; // MYTHIC
            case 3 -> 0xFFCC00; // ANCIENT
            case 2 -> 0xAA44FF; // RELIC
            case 1 -> 0x44AAFF; // EXCEPTIONAL
            default -> 0xAAAAAA; // ORDINARY
        };
    }

    // ===== INNER TYPE =====

    private static class LootEntry {
        final String lootId;
        final String displayName;
        final int tierLevel;
        final long createdAt;
        int count;
        int remainingTicks;
        int elapsed;
        float fadeAlpha;

        LootEntry(String id, String n, int c, int t, int r, long ct) {
            lootId = id; displayName = n; count = c; tierLevel = t; remainingTicks = r; createdAt = ct;
        }
    }
}
