package com.ember.duality.equipment.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Engine-owned counters for equipment effects.
 *
 * <p>The third of the state primitives, alongside {@link EffectCooldownStore} and
 * {@link EffectStateStore}. A cooldown answers "may this fire yet?", a marker answers "did something
 * happen recently?", and a stack answers "how many times, and against whom?" — which is what a relic
 * built on accumulating hits needs, and which neither of the other two can express: a cooldown
 * carries no count and a marker carries no count either, only a deadline.
 *
 * <p>An entry is three things at once, because a counter that is any two of them is wrong:
 * <ul>
 *   <li>a <b>count</b>, so a threshold can be reached;</li>
 *   <li>an <b>expiry</b>, so walking away from a fight drops the progress rather than banking it
 *       until the next one;</li>
 *   <li>an optional <b>bound target</b>, so stacks built on one enemy do not detonate on another.
 *       Without this a player could accumulate on a passive animal and cash out on a boss.</li>
 * </ul>
 *
 * <p>Keyed by player and by authored name rather than by source item, matching
 * {@link EffectStateStore}: two copies of one relic then share a single counter instead of each
 * running a private one, which is what stops duplicate equipment from multiplying a proc.
 *
 * <p>Timing uses the level's game time, which is save-persistent and monotonic. Counters are
 * deliberately not persisted across a logout — mid-combat progress should not survive a session
 * boundary.
 */
public final class EffectStackStore {

    private static final Map<UUID, Map<String, Entry>> STACKS = new ConcurrentHashMap<>();

    private EffectStackStore() {
    }

    /**
     * One counter: how many, until when, and against whom.
     *
     * <p>Mutable rather than a record because {@link #add} updates a live entry in place; replacing
     * it would race with a concurrent read on the same player from a different trigger.
     */
    private static final class Entry {
        private int count;
        private long expiresAt;
        @Nullable
        private UUID boundTarget;

        private Entry(int count, long expiresAt, @Nullable UUID boundTarget) {
            this.count = count;
            this.expiresAt = expiresAt;
            this.boundTarget = boundTarget;
        }
    }

    /**
     * Adds one to the counter and returns the new total.
     *
     * <p>Restarts from one — rather than continuing — when the previous entry has expired, or when
     * it was bound to a different target than the one passed here. Every add refreshes the window,
     * so a counter only decays once the wearer stops making progress on it.
     *
     * @param target the entity this progress is against, or null to leave the counter unbound
     * @param windowTicks how long the counter survives without further progress; a value of zero or
     *                    less means the counter never times out on its own
     * @return the count after this addition, always at least 1
     */
    public static int add(@Nonnull UUID playerId,
                          @Nonnull String key,
                          @Nullable UUID target,
                          long gameTime,
                          int windowTicks) {
        Map<String, Entry> perPlayer = STACKS.computeIfAbsent(playerId, id -> new ConcurrentHashMap<>());
        long expiresAt = windowTicks > 0 ? gameTime + windowTicks : Long.MAX_VALUE;
        Entry entry = perPlayer.get(key);
        if (entry == null) {
            perPlayer.put(key, new Entry(1, expiresAt, target));
            return 1;
        }
        synchronized (entry) {
            boolean stale = gameTime >= entry.expiresAt;
            boolean switchedTarget = target != null && entry.boundTarget != null
                    && !entry.boundTarget.equals(target);
            entry.count = (stale || switchedTarget) ? 1 : entry.count + 1;
            entry.expiresAt = expiresAt;
            entry.boundTarget = target;
            return entry.count;
        }
    }

    /** Current count, or zero when nothing is tracked or the window has closed. */
    public static int count(@Nonnull UUID playerId, @Nonnull String key, long gameTime) {
        Map<String, Entry> perPlayer = STACKS.get(playerId);
        if (perPlayer == null) {
            return 0;
        }
        Entry entry = perPlayer.get(key);
        if (entry == null) {
            return 0;
        }
        synchronized (entry) {
            return gameTime >= entry.expiresAt ? 0 : entry.count;
        }
    }

    /**
     * Ticks remaining before the counter decays, or zero when it is not tracking anything. Exposed
     * for the same reason as {@link EffectStateStore#remaining} — a readout can show the window.
     */
    public static long remaining(@Nonnull UUID playerId, @Nonnull String key, long gameTime) {
        Map<String, Entry> perPlayer = STACKS.get(playerId);
        if (perPlayer == null) {
            return 0L;
        }
        Entry entry = perPlayer.get(key);
        if (entry == null) {
            return 0L;
        }
        synchronized (entry) {
            return entry.expiresAt == Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(0L, entry.expiresAt - gameTime);
        }
    }

    /**
     * Empties the counter and returns what it held.
     *
     * <p>The consuming read: a threshold effect spends the whole accumulation in one act, so taking
     * the count and clearing it must not be two separate calls that another trigger could interleave.
     */
    public static int consume(@Nonnull UUID playerId, @Nonnull String key, long gameTime) {
        Map<String, Entry> perPlayer = STACKS.get(playerId);
        if (perPlayer == null) {
            return 0;
        }
        Entry entry = perPlayer.remove(key);
        if (entry == null) {
            return 0;
        }
        if (perPlayer.isEmpty()) {
            STACKS.remove(playerId);
        }
        synchronized (entry) {
            return gameTime >= entry.expiresAt ? 0 : entry.count;
        }
    }

    /**
     * Drops decayed entries for one player. Called from the equipment poll so the map cannot grow
     * without bound during a long session.
     */
    public static void prune(@Nonnull UUID playerId, long gameTime) {
        Map<String, Entry> perPlayer = STACKS.get(playerId);
        if (perPlayer == null) {
            return;
        }
        perPlayer.values().removeIf(entry -> {
            synchronized (entry) {
                return gameTime >= entry.expiresAt;
            }
        });
        if (perPlayer.isEmpty()) {
            STACKS.remove(playerId);
        }
    }

    /** Forgets everything tracked for a player. Called on logout. */
    public static void clear(@Nonnull UUID playerId) {
        STACKS.remove(playerId);
    }

    /**
     * Namespaces an authored key so two items using the same short name cannot collide with an
     * unrelated one. Applied by the effect types, never by content. Matches
     * {@link EffectStateStore#qualify} so the two stores name things the same way.
     */
    @Nonnull
    public static String qualify(@Nonnull ResourceLocation owner, @Nonnull String key) {
        return key.indexOf(':') >= 0 ? key : owner.getNamespace() + ":" + key;
    }
}
