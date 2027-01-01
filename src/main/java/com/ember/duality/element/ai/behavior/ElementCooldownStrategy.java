package com.ember.duality.element.ai.behavior;

import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ai.ElementAiMemory;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Strategy evaluator enforcing global AI cooldowns, per-element cooldowns, and temporary lockouts after failure streaks.
 */
public final class ElementCooldownStrategy {

    /** Minimum global cooldown between AI elemental behaviors (8.0s). */
    public static final int MIN_GLOBAL_COOLDOWN_TICKS = 160;

    private ElementCooldownStrategy() {}

    public static boolean isElementReady(@Nonnull ElementAiMemory memory, @Nonnull ResourceLocation elementId, long currentGameTime) {
        if (memory == null || elementId == null) return false;

        // Check per-element cooldown
        if (memory.isOnCooldown(elementId, currentGameTime)) {
            return false;
        }

        // Check global behavior cooldown (enforces anti-spam floor even if config is lowered)
        int configuredCd = ElementConfig.behaviorCooldown != null ? ElementConfig.behaviorCooldown.get() : MIN_GLOBAL_COOLDOWN_TICKS;
        int globalCd = Math.max(MIN_GLOBAL_COOLDOWN_TICKS, configuredCd);
        if (currentGameTime - memory.getLastDecisionTime() < globalCd) {
            return false;
        }

        // Check failure lockout
        int maxFailures = ElementConfig.maxFailureStreak != null ? ElementConfig.maxFailureStreak.get() : 3;
        if (memory.getFailures(elementId) >= maxFailures) {
            // Lock out element until decision time advances by 100 ticks
            return (currentGameTime - memory.getLastDecisionTime()) > 100;
        }

        return true;
    }

    public static void applyCooldown(@Nonnull ElementAiMemory memory, @Nonnull ResourceLocation elementId, long currentGameTime, int cooldownTicks) {
        if (memory == null || elementId == null) return;
        memory.setCooldown(elementId, currentGameTime + Math.max(1, cooldownTicks));
    }
}
