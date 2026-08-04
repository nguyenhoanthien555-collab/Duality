package com.ember.duality.element.ai;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-mob AI memory tracking decision history, execution metrics, streaks, failure counters, and element cooldowns.
 */
public final class ElementAiMemory {

    private ResourceLocation lastElement;
    private ResourceLocation lastReaction;
    private ResourceLocation lastSuccessfulElement;
    private ResourceLocation lastFailedElement;
    private long lastDecisionTime;

    private int successfulExecutions;
    private int failedExecutions;
    private int successStreak;
    private int failureStreak;

    private final Map<ResourceLocation, Integer> recentFailures = new ConcurrentHashMap<>();
    private final Map<ResourceLocation, Long> cooldowns = new ConcurrentHashMap<>();

    public ElementAiMemory() {}

    @Nullable
    public ResourceLocation getLastElement() {
        return lastElement;
    }

    public void setLastElement(@Nullable ResourceLocation lastElement) {
        this.lastElement = lastElement;
    }

    @Nullable
    public ResourceLocation getLastReaction() {
        return lastReaction;
    }

    public void setLastReaction(@Nullable ResourceLocation lastReaction) {
        this.lastReaction = lastReaction;
    }

    @Nullable
    public ResourceLocation getLastSuccessfulElement() {
        return lastSuccessfulElement;
    }

    @Nullable
    public ResourceLocation getLastFailedElement() {
        return lastFailedElement;
    }

    public long getLastDecisionTime() {
        return lastDecisionTime;
    }

    public void setLastDecisionTime(long lastDecisionTime) {
        this.lastDecisionTime = lastDecisionTime;
    }

    public int getSuccessfulExecutions() {
        return successfulExecutions;
    }

    public int getFailedExecutions() {
        return failedExecutions;
    }

    public int getSuccessStreak() {
        return successStreak;
    }

    public int getFailureStreak() {
        return failureStreak;
    }

    public int getFailures(@Nonnull ResourceLocation elementId) {
        return recentFailures.getOrDefault(elementId, 0);
    }

    public void recordSuccess(@Nonnull ResourceLocation elementId) {
        this.lastSuccessfulElement = elementId;
        this.successfulExecutions++;
        this.successStreak++;
        this.failureStreak = 0;
        this.recentFailures.remove(elementId);
    }

    public void recordFailure(@Nonnull ResourceLocation elementId) {
        this.lastFailedElement = elementId;
        this.failedExecutions++;
        this.failureStreak++;
        this.successStreak = 0;
        this.recentFailures.merge(elementId, 1, Integer::sum);
    }

    public boolean isOnCooldown(@Nonnull ResourceLocation elementId, long currentGameTime) {
        Long expireTime = cooldowns.get(elementId);
        return expireTime != null && currentGameTime < expireTime;
    }

    public void setCooldown(@Nonnull ResourceLocation elementId, long expireGameTime) {
        cooldowns.put(elementId, expireGameTime);
    }

    public void clear() {
        lastElement = null;
        lastReaction = null;
        lastSuccessfulElement = null;
        lastFailedElement = null;
        successfulExecutions = 0;
        failedExecutions = 0;
        successStreak = 0;
        failureStreak = 0;
        recentFailures.clear();
        cooldowns.clear();
    }
}
