package com.ember.duality.equipment.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Engine-owned cooldown bookkeeping for triggered effects.
 *
 * <p>Cooldowns live here rather than inside effect implementations so every effect type gets them
 * for free and stays stateless. Keys are scoped by player, source item and effect slot, so two
 * artifacts declaring the same effect type each keep their own timer, and equipping a duplicate
 * does not share one.
 *
 * <p>Timing uses the level's game time, which is save-persistent and monotonic, rather than wall
 * clock or player tick counts.
 */
public final class EffectCooldownStore {

    private static final Map<UUID, Map<String, Long>> COOLDOWNS = new ConcurrentHashMap<>();

    private EffectCooldownStore() {
    }

    private static String key(@Nonnull ResourceLocation sourceItemId, int effectIndex) {
        return sourceItemId + "#" + effectIndex;
    }

    /** True when the effect may fire right now. */
    public static boolean isReady(@Nonnull UUID playerId,
                                  @Nonnull ResourceLocation sourceItemId,
                                  int effectIndex,
                                  long gameTime) {
        Map<String, Long> perPlayer = COOLDOWNS.get(playerId);
        if (perPlayer == null) return true;
        Long readyAt = perPlayer.get(key(sourceItemId, effectIndex));
        return readyAt == null || gameTime >= readyAt;
    }

    /** Starts the cooldown. A non-positive duration is a no-op, so uncapped effects cost nothing. */
    public static void arm(@Nonnull UUID playerId,
                           @Nonnull ResourceLocation sourceItemId,
                           int effectIndex,
                           long gameTime,
                           int cooldownTicks) {
        if (cooldownTicks <= 0) return;
        // Sprint 36: the inner map was a plain HashMap while the outer one is concurrent, and while
        // the sibling EffectStateStore.mark already used a ConcurrentHashMap here. prune() mutates
        // this map through removeIf while isReady() reads it, so the two stores must not disagree
        // about their thread-safety guarantees.
        COOLDOWNS.computeIfAbsent(playerId, id -> new ConcurrentHashMap<>())
                .put(key(sourceItemId, effectIndex), gameTime + cooldownTicks);
    }

    /**
     * Drops expired entries for one player. Called from the equipment poll so the map cannot grow
     * without bound during a long session.
     */
    public static void prune(@Nonnull UUID playerId, long gameTime) {
        Map<String, Long> perPlayer = COOLDOWNS.get(playerId);
        if (perPlayer == null) return;
        perPlayer.values().removeIf(readyAt -> gameTime >= readyAt);
        if (perPlayer.isEmpty()) {
            COOLDOWNS.remove(playerId);
        }
    }

    /** Forgets everything tracked for a player. Called on logout. */
    public static void clear(@Nonnull UUID playerId) {
        COOLDOWNS.remove(playerId);
    }
}
