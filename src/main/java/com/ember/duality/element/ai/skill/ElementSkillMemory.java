package com.ember.duality.element.ai.skill;

import com.ember.duality.element.debug.ElementProfiler;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Memory tracker recording rolling execution metrics (successes, failures, misses, interruptions, reactions) per skill and entity.
 */
public final class ElementSkillMemory {

    public record MemoryEntry(
            int successfulCasts,
            int failedCasts,
            int misses,
            int interruptions,
            int reactionSuccesses,
            int reactionFailures,
            long lastUsedTick
    ) {
        public static final MemoryEntry EMPTY = new MemoryEntry(0, 0, 0, 0, 0, 0, 0L);

        public double calculateMemoryMultiplier() {
            int total = successfulCasts + failedCasts + misses + interruptions;
            if (total == 0) return 1.0;

            double winRatio = (double) (successfulCasts + reactionSuccesses) / (total + 1);
            double penalty = (failedCasts + interruptions) * 0.15;
            return Math.max(0.2, Math.min(2.0, 1.0 + winRatio - penalty));
        }
    }

    private static final Map<UUID, Map<ResourceLocation, MemoryEntry>> ENTITY_MEMORIES = new ConcurrentHashMap<>();

    private ElementSkillMemory() {}

    public static void recordSuccess(@Nonnull UUID uuid, @Nonnull ResourceLocation skillId, long tick) {
        updateMemory(uuid, skillId, entry -> new MemoryEntry(
                entry.successfulCasts() + 1, entry.failedCasts(), entry.misses(),
                entry.interruptions(), entry.reactionSuccesses(), entry.reactionFailures(), tick
        ));
    }

    public static void recordFailure(@Nonnull UUID uuid, @Nonnull ResourceLocation skillId, long tick) {
        updateMemory(uuid, skillId, entry -> new MemoryEntry(
                entry.successfulCasts(), entry.failedCasts() + 1, entry.misses(),
                entry.interruptions(), entry.reactionSuccesses(), entry.reactionFailures(), tick
        ));
    }

    public static void recordReactionSuccess(@Nonnull UUID uuid, @Nonnull ResourceLocation skillId, long tick) {
        updateMemory(uuid, skillId, entry -> new MemoryEntry(
                entry.successfulCasts(), entry.failedCasts(), entry.misses(),
                entry.interruptions(), entry.reactionSuccesses() + 1, entry.reactionFailures(), tick
        ));
    }

    public static void recordInterruption(@Nonnull UUID uuid, @Nonnull ResourceLocation skillId, long tick) {
        updateMemory(uuid, skillId, entry -> new MemoryEntry(
                entry.successfulCasts(), entry.failedCasts(), entry.misses(),
                entry.interruptions() + 1, entry.reactionSuccesses(), entry.reactionFailures(), tick
        ));
    }

    @Nonnull
    public static MemoryEntry getMemory(@Nonnull UUID uuid, @Nonnull ResourceLocation skillId) {
        Map<ResourceLocation, MemoryEntry> map = ENTITY_MEMORIES.get(uuid);
        if (map == null) return MemoryEntry.EMPTY;
        return map.getOrDefault(skillId, MemoryEntry.EMPTY);
    }

    public static void decayMemory(@Nonnull UUID uuid, long currentTick) {
        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.SKILL_MEMORY)) {
            Map<ResourceLocation, MemoryEntry> map = ENTITY_MEMORIES.get(uuid);
            if (map == null) return;

            map.replaceAll((id, entry) -> {
                if (currentTick - entry.lastUsedTick() > 200) { // Decay every 10 seconds of inactivity
                    return new MemoryEntry(
                            Math.max(0, entry.successfulCasts() - 1),
                            Math.max(0, entry.failedCasts() - 1),
                            Math.max(0, entry.misses() - 1),
                            Math.max(0, entry.interruptions() - 1),
                            Math.max(0, entry.reactionSuccesses() - 1),
                            Math.max(0, entry.reactionFailures() - 1),
                            entry.lastUsedTick()
                    );
                }
                return entry;
            });
        }
    }

    private static void updateMemory(UUID uuid, ResourceLocation skillId, java.util.function.Function<MemoryEntry, MemoryEntry> updater) {
        Objects.requireNonNull(uuid, "UUID cannot be null");
        Objects.requireNonNull(skillId, "Skill ID cannot be null");
        ENTITY_MEMORIES.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>())
                .compute(skillId, (id, old) -> updater.apply(old == null ? MemoryEntry.EMPTY : old));
    }

    public static void clear(@Nonnull UUID uuid) {
        ENTITY_MEMORIES.remove(uuid);
    }

    public static void clearAll() {
        ENTITY_MEMORIES.clear();
    }
}
