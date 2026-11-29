package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Renders Codex discovery notifications — book glow particles,
 * small toast with entry name, and discovery progress counter.
 *
 * Auto-cleans after display duration. Supports "discovered"
 * and "completed" actions for different visual treatments.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class CodexDiscoveryRenderer {

    private static final List<DiscoveryEntry> entries = new ArrayList<>();
    private static final int MAX_VISIBLE = 3;
    private static final int DISPLAY_TICKS = 80;
    private static final int FADE_TICKS = 12;

    private static int totalDiscovered;

    private CodexDiscoveryRenderer() {}

    /** Show a discovery notification. */
    public static void show(String action, String entryId) {
        if (entries.size() >= MAX_VISIBLE) entries.remove(0);

        boolean completed = "completed".equals(action);
        entries.add(new DiscoveryEntry(entryId, completed, DISPLAY_TICKS, System.currentTimeMillis()));
        totalDiscovered++;

        // Spawn book glow particles around the player
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            for (int i = 0; i < 8; i++) {
                double angle = Math.random() * Math.PI * 2;
                double dist = 1.5 + Math.random();
                mc.level.addParticle(ParticleTypes.ENCHANT,
                        mc.player.getX() + Math.cos(angle) * dist,
                        mc.player.getY() + 1.0 + Math.random(),
                        mc.player.getZ() + Math.sin(angle) * dist,
                        0, 0.05, 0);
            }
        }
    }

    // ===== TICK =====

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        List<DiscoveryEntry> expired = new ArrayList<>();
        for (DiscoveryEntry e : entries) {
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
        int startY = 70;
        int x = w / 2;

        for (int i = 0; i < entries.size(); i++) {
            DiscoveryEntry e = entries.get(i);
            int y = startY + i * 20;
            int alpha = (int)(e.fadeAlpha * 255);

            String prefix = e.completed ? "[MASTERED] " : "[DISCOVERED] ";
            String text = prefix + e.entryId.replace("duality:", "").replace('.', ' ');
            int tw = mc.font.width(text);

            int color = e.completed ? 0xFFD700 : 0xAAFFAA;
            g.drawString(mc.font, text, x - tw / 2, y, (alpha << 24) | color);
        }

        // Progress counter
        if (totalDiscovered > 0) {
            String progress = "Codex: " + totalDiscovered + " entries";
            int pw = mc.font.width(progress);
            g.drawString(mc.font, progress, w - pw - 10, startY - 16, 0x88AAAA);
        }
    }

    // ===== INNER TYPE =====

    private static class DiscoveryEntry {
        final String entryId;
        final boolean completed;
        final long createdAt;
        int remainingTicks;
        int elapsed;
        float fadeAlpha;

        DiscoveryEntry(String id, boolean c, int r, long ct) {
            entryId = id; completed = c; remainingTicks = r; createdAt = ct;
        }
    }
}
