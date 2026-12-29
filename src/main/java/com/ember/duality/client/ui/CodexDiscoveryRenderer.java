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
            int y = startY + i * 24;
            int alpha = Math.min(255, Math.max(0, (int)(e.fadeAlpha * 255)));
            if (alpha <= 4) continue; // Avoid MC font renderer treating alpha 0..3 as opaque

            String prefix = e.completed ? "[MASTERED] " : "[DISCOVERED] ";
            String rawName = e.entryId.replace("duality:", "").replace('_', ' ').replace('.', ' ');
            String text = prefix + rawName;
            int maxTextW = Math.max(80, w - 40);
            if (mc.font.width(text) > maxTextW) {
                text = mc.font.plainSubstrByWidth(text, Math.max(40, maxTextW - 8)) + "..";
            }
            int tw = mc.font.width(text);

            int padX = 10;
            int padY = 4;
            int bx = x - tw / 2 - padX;
            int by = y - padY;
            int bw = tw + padX * 2;
            int bh = mc.font.lineHeight + padY * 2;

            // Muted v2.0 Gothic/Celestial banner frame — subtle double border + gold/cyan corner ticks
            int bgAlpha = (alpha * 200) / 255;
            int outerAlpha = (alpha * 185) / 255;
            int innerAlpha = (alpha * 165) / 255;
            int accentColor = e.completed ? 0xD4AF37 : 0x5CC8E8;
            int textColor = e.completed ? 0xF5E1A4 : 0xBCEAF7;
            int cornerColor = e.completed ? 0x5CC8E8 : 0xD4AF37;

            g.fill(bx, by, bx + bw, by + bh, (bgAlpha << 24) | 0x0A0E18);

            // Outer slate border
            int outerCol = (outerAlpha << 24) | 0x334460;
            g.fill(bx, by, bx + bw, by + 1, outerCol);
            g.fill(bx, by + bh - 1, bx + bw, by + bh, outerCol);
            g.fill(bx, by, bx + 1, by + bh, outerCol);
            g.fill(bx + bw - 1, by, bx + bw, by + bh, outerCol);

            // Subtle inner accent hairline
            int innerCol = (innerAlpha << 24) | accentColor;
            g.fill(bx + 2, by + 2, bx + bw - 2, by + 3, (innerAlpha / 2 << 24) | accentColor);
            g.fill(bx + 2, by + bh - 3, bx + bw - 2, by + bh - 2, innerCol);

            // Crisp opposite-accent corner ticks (3px arms, restrained brightness)
            int tickCol = (outerAlpha << 24) | cornerColor;
            g.fill(bx, by, bx + 3, by + 1, tickCol);
            g.fill(bx, by, bx + 1, by + 3, tickCol);
            g.fill(bx + bw - 3, by, bx + bw, by + 1, tickCol);
            g.fill(bx + bw - 1, by, bx + bw, by + 3, tickCol);
            g.fill(bx, by + bh - 1, bx + 3, by + bh, tickCol);
            g.fill(bx, by + bh - 3, bx + 1, by + bh, tickCol);
            g.fill(bx + bw - 3, by + bh - 1, bx + bw, by + bh, tickCol);
            g.fill(bx + bw - 1, by + bh - 3, bx + bw, by + bh, tickCol);

            g.drawString(mc.font, text, x - tw / 2, y, (alpha << 24) | textColor, false);
        }

        // Progress counter with subtle frame underline
        if (totalDiscovered > 0) {
            String progress = "Codex: " + totalDiscovered + " entries";
            int pw = mc.font.width(progress);
            int px = w - pw - 10;
            int py = startY - 16;
            g.fill(px - 4, py - 2, px + pw + 4, py + mc.font.lineHeight + 2, 0x800A0E18);
            g.fill(px - 4, py + mc.font.lineHeight + 1, px + pw + 4, py + mc.font.lineHeight + 2, 0x70D4AF37);
            g.drawString(mc.font, progress, px, py, 0xFFAEC0D6, false);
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
