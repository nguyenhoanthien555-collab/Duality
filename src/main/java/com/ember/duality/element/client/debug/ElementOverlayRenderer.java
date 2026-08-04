package com.ember.duality.element.client.debug;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ai.ElementAiMemory;
import com.ember.duality.element.debug.ElementDebugOverlayData;
import com.ember.duality.element.debug.ElementExecutionTrace;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.debug.ElementStatistics;
import com.ember.duality.element.resistance.ResistanceProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Pure client-side GUI graphics renderer drawing the monospaced, color-coded developer debug overlay.
 */
public final class ElementOverlayRenderer {

    private ElementOverlayRenderer() {}

    public static void render(@Nonnull GuiGraphics graphics, @Nonnull LivingEntity target, @Nonnull ElementDebugOverlayData data, @Nonnull List<ElementExecutionTrace> traceEntries) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        double opacity = ElementOverlayConfig.overlayOpacity != null ? ElementOverlayConfig.overlayOpacity.get() : 0.8;
        int alpha = (int) (opacity * 255) << 24;
        int bgColor = alpha | 0x101015; // Dark semi-transparent panel background

        int startX = 10;
        int startY = 10;
        int width = 280;
        int lineHeight = 10;

        // Calculate height dynamically
        int lineCount = 28;
        if (ElementOverlayConfig.showAI != null && ElementOverlayConfig.showAI.get()) lineCount += 7;
        if (ElementOverlayConfig.showNetwork != null && ElementOverlayConfig.showNetwork.get()) lineCount += 4;
        if (ElementOverlayConfig.showProfiler != null && ElementOverlayConfig.showProfiler.get()) lineCount += 7;
        if (ElementOverlayConfig.showTracing != null && ElementOverlayConfig.showTracing.get()) lineCount += Math.min(10, traceEntries.size()) + 2;

        int totalHeight = lineCount * lineHeight + 10;

        // Draw panel background
        graphics.fill(startX - 4, startY - 4, startX + width + 4, startY + totalHeight, bgColor);
        graphics.fill(startX - 4, startY - 4, startX + width + 4, startY - 3, 0xFF55FFFF); // Cyan top border line

        int y = startY;

        // ===== 1. HEADER =====
        graphics.drawString(font, "--- DUALITY ELEMENT DEBUG ---", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
        y += lineHeight;

        double distance = mc.player != null ? mc.player.distanceTo(target) : 0.0;
        String headerText = String.format("Entity: %s [%s] (%s)",
                target.getDisplayName().getString(),
                ElementOverlayFormatter.shortenUuid(target.getUUID()),
                ElementOverlayFormatter.formatDistance(distance));
        graphics.drawString(font, headerText, startX, y, ElementOverlayFormatter.COLOR_WHITE, false);
        y += lineHeight * 2;

        // ===== 2. ACTIVE AFFLICTIONS =====
        graphics.drawString(font, "[ Active Afflictions ]", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
        y += lineHeight;

        Collection<ElementAffliction> afflictions = data.afflictions();
        if (afflictions.isEmpty()) {
            graphics.drawString(font, "  (None)", startX, y, ElementOverlayFormatter.COLOR_GRAY, false);
            y += lineHeight;
        } else {
            for (ElementAffliction a : afflictions) {
                String line = String.format("  - %s: Lvl %d | %dt remaining | Stacks: %d",
                        a.getElementId().getPath(),
                        a.getIntensity(),
                        a.getRemainingDuration(),
                        a.getStackCount());
                graphics.drawString(font, line, startX, y, ElementOverlayFormatter.COLOR_GREEN, false);
                y += lineHeight;
            }
        }
        y += 4;

        // ===== 3. PENDING REACTIONS =====
        graphics.drawString(font, "[ Pending Reactions ]", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
        y += lineHeight;

        List<ResourceLocation> pending = data.pendingReactions();
        if (pending.isEmpty()) {
            graphics.drawString(font, "  No pending reactions", startX, y, ElementOverlayFormatter.COLOR_GRAY, false);
            y += lineHeight;
        } else {
            for (ResourceLocation r : pending) {
                graphics.drawString(font, "  - " + r.getPath() + " (Ready)", startX, y, ElementOverlayFormatter.COLOR_YELLOW, false);
                y += lineHeight;
            }
        }
        y += 4;

        // ===== 4. RESISTANCE PROFILE =====
        graphics.drawString(font, "[ Resistance Profile ]", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
        y += lineHeight;

        ResistanceProfile profile = data.resistanceProfile();
        String resSummary = String.format("  Generic: %.2fx | Reaction: %.2fx | DoT: %.2fx",
                profile.getGenericDamageMultiplier(),
                profile.getReactionMultiplier(),
                profile.getDamageOverTimeMultiplier());
        graphics.drawString(font, resSummary, startX, y, ElementOverlayFormatter.COLOR_WHITE, false);
        y += lineHeight + 4;

        // ===== 5. AI (Configurable) =====
        if (ElementOverlayConfig.showAI != null && ElementOverlayConfig.showAI.get()) {
            graphics.drawString(font, "[ AI Decision Engine ]", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
            y += lineHeight;

            String profileName = data.behaviorProfile() != null && data.behaviorProfile().getId() != null ? data.behaviorProfile().getId().getPath() : "BALANCED";
            graphics.drawString(font, "  Behavior: " + profileName, startX, y, ElementOverlayFormatter.COLOR_WHITE, false);
            y += lineHeight;

            String activeDec = data.activeAiDecision() != null ? data.activeAiDecision().elementId().getPath() : "None";
            graphics.drawString(font, "  Current Decision: " + activeDec, startX, y, ElementOverlayFormatter.COLOR_YELLOW, false);
            y += lineHeight;

            ElementAiMemory memory = com.ember.duality.element.ai.ElementAiManager.getMemory(target.getUUID());
            String streakText = String.format("  Streak: Succ=%d | Fail=%d | LastFail=%s",
                    memory.getSuccessStreak(),
                    memory.getFailureStreak(),
                    memory.getLastFailedElement() != null ? memory.getLastFailedElement().getPath() : "None");
            graphics.drawString(font, streakText, startX, y, ElementOverlayFormatter.COLOR_GRAY, false);
            y += lineHeight + 4;
        }

        // ===== 6. CHAIN SYSTEM =====
        graphics.drawString(font, "[ Chain Reaction Engine ]", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
        y += lineHeight;

        String chainText = String.format("  Depth: %d | Queued: %d | Cycle Protection: ACTIVE", data.currentChainDepth(), 0);
        graphics.drawString(font, chainText, startX, y, ElementOverlayFormatter.COLOR_WHITE, false);
        y += lineHeight + 4;

        // ===== 7. NETWORK (Configurable) =====
        if (ElementOverlayConfig.showNetwork != null && ElementOverlayConfig.showNetwork.get()) {
            graphics.drawString(font, "[ Network Synchronization ]", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
            y += lineHeight;

            int color = data.isNetworkDirty() ? ElementOverlayFormatter.COLOR_YELLOW : ElementOverlayFormatter.COLOR_GREEN;
            graphics.drawString(font, "  Dirty State: " + (data.isNetworkDirty() ? "DIRTY (Pending Sync)" : "CLEAN (Synced)"), startX, y, color, false);
            y += lineHeight + 4;
        }

        // ===== 8. PROFILER (Configurable) =====
        if (ElementOverlayConfig.showProfiler != null && ElementOverlayConfig.showProfiler.get()) {
            graphics.drawString(font, "[ Performance Profiler ]", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
            y += lineHeight;

            Map<ElementProfiler.Operation, ElementStatistics> profStats = ElementProfiler.getSnapshots();
            if (profStats.isEmpty()) {
                graphics.drawString(font, "  (Profiling Disabled)", startX, y, ElementOverlayFormatter.COLOR_GRAY, false);
                y += lineHeight;
            } else {
                for (Map.Entry<ElementProfiler.Operation, ElementStatistics> entry : profStats.entrySet()) {
                    ElementStatistics stat = entry.getValue();
                    String line = String.format("  %-12s: Avg=%.3fms | Max=%.3fms | N=%d",
                            entry.getKey().name(),
                            stat.getAverageTimeMillis(),
                            stat.getMaxTimeMillis(),
                            stat.totalExecutions());
                    graphics.drawString(font, line, startX, y, ElementOverlayFormatter.COLOR_GREEN, false);
                    y += lineHeight;
                }
            }
            y += 4;
        }

        // ===== 9. TRACING (Configurable) =====
        if (ElementOverlayConfig.showTracing != null && ElementOverlayConfig.showTracing.get() && !traceEntries.isEmpty()) {
            graphics.drawString(font, "[ Execution Traces (Latest 10) ]", startX, y, ElementOverlayFormatter.COLOR_HEADER, false);
            y += lineHeight;

            int count = 0;
            for (int i = traceEntries.size() - 1; i >= 0 && count < 10; i--, count++) {
                ElementExecutionTrace trace = traceEntries.get(i);
                String line = String.format("  [%s] %s: %s (%.3fms)",
                        trace.stageName(),
                        trace.details(),
                        trace.stageName(),
                        trace.getDurationMillis());
                graphics.drawString(font, line, startX, y, ElementOverlayFormatter.COLOR_YELLOW, false);
                y += lineHeight;
            }
        }
    }
}
