package com.ember.duality.equipment.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Engine-owned timed state markers for equipment effects.
 *
 * <p>The sibling of {@link EffectCooldownStore}, answering the opposite question. A cooldown asks
 * "may this fire yet?"; a marker asks "did something happen recently?" — which is what a curse such
 * as "taking damage reduces Light power" needs: one trigger records that the wearer was hit, and a
 * separate, later query is weakened while that record is still fresh.
 *
 * <p>Markers are keyed by player and by an authored name rather than by source item, so one item can
 * set a state that another reads, and two copies of the same behaviour share one timer instead of
 * each maintaining a private one. Effects stay stateless: all state lives here.
 *
 * <p>Timing uses the level's game time, which is save-persistent and monotonic, matching
 * {@link EffectCooldownStore}. Markers are deliberately not persisted across a logout — a transient
 * combat state should not survive a session boundary.
 */
public final class EffectStateStore {

    private static final Map<UUID, Map<String, Long>> STATES = new ConcurrentHashMap<>();

    private EffectStateStore() {
    }

    /** Records that {@code key} became true now, staying true for {@code durationTicks}. */
    public static void mark(@Nonnull UUID playerId,
                            @Nonnull String key,
                            long gameTime,
                            int durationTicks) {
        if (durationTicks <= 0) {
            return;
        }
        STATES.computeIfAbsent(playerId, id -> new ConcurrentHashMap<>())
                .put(key, gameTime + durationTicks);
    }

    /** True while the marker set by {@link #mark} has not yet expired. */
    public static boolean isActive(@Nonnull UUID playerId, @Nonnull String key, long gameTime) {
        Map<String, Long> perPlayer = STATES.get(playerId);
        if (perPlayer == null) {
            return false;
        }
        Long expiresAt = perPlayer.get(key);
        return expiresAt != null && gameTime < expiresAt;
    }

    /**
     * Ticks remaining on a marker, or zero when it is not active. Exposed so a tooltip or debug
     * readout can show how long a state has left rather than only whether it is on.
     */
    public static long remaining(@Nonnull UUID playerId, @Nonnull String key, long gameTime) {
        Map<String, Long> perPlayer = STATES.get(playerId);
        if (perPlayer == null) {
            return 0L;
        }
        Long expiresAt = perPlayer.get(key);
        return expiresAt == null ? 0L : Math.max(0L, expiresAt - gameTime);
    }

    /**
     * Drops expired entries for one player. Called from the equipment poll so the map cannot grow
     * without bound during a long session.
     */
    public static void prune(@Nonnull UUID playerId, long gameTime) {
        Map<String, Long> perPlayer = STATES.get(playerId);
        if (perPlayer == null) {
            return;
        }
        perPlayer.values().removeIf(expiresAt -> gameTime >= expiresAt);
        if (perPlayer.isEmpty()) {
            STATES.remove(playerId);
        }
    }

    /** Forgets everything tracked for a player. Called on logout. */
    public static void clear(@Nonnull UUID playerId) {
        STATES.remove(playerId);
    }

    /**
     * Namespaces an authored key so two items using the same short name cannot collide with an
     * unrelated one. Applied by the effect and condition types, never by content.
     */
    @Nonnull
    public static String qualify(@Nonnull ResourceLocation owner, @Nonnull String key) {
        return key.indexOf(':') >= 0 ? key : owner.getNamespace() + ":" + key;
    }
}
