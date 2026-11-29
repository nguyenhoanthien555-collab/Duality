package com.ember.duality.element.environment;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How long each entity has been standing in each environmental element, and what that earns it.
 *
 * <p>This is what makes the environment a ramp rather than a switch. Stepping into lava does not hand out
 * FIRE V; it starts a counter, and the counter buys a level every
 * {@code ticks_per_intensity_level}. Stepping out does not drop the aura either — the counter unwinds at a
 * configurable multiple of the rate it wound up, so a mob that runs out of the fire cools down instead of
 * being instantly clean. Section C of the pass asks for accumulation and decay, and this is both halves.
 *
 * <p>Keyed by element rather than by condition, because the ladder belongs to the element: wading out of
 * deep water into shallow should keep the Water counter and merely lower its ceiling, not restart it. The
 * per-element counters of one entity are held in a plain {@link HashMap} inside a
 * {@link ConcurrentHashMap} of entities — only the server thread ever touches an entity's own map, but
 * entities come and go from several event threads.
 *
 * <p>Static state to match {@code ElementStorageManager}, which holds entity element state the same way for
 * the same reason: this is server-side runtime state with an entity lifetime, not something to persist.
 */
public final class EnvironmentalExposureTracker {

    private static final Map<UUID, Map<ResourceLocation, Integer>> EXPOSURE = new ConcurrentHashMap<>();

    private EnvironmentalExposureTracker() {}

    /**
     * The intensity a given amount of exposure has earned, under a ceiling.
     *
     * <p>Starts at 1, because any exposure at all is exposure: an entity that just touched lava is on
     * FIRE I, not FIRE 0. Each further {@code ticksPerLevel} of continuous exposure adds one.
     *
     * <p>Pure and static so the ladder itself can be asserted without a world, an entity, or a tick.
     */
    public static int intensityFor(int exposureTicks, int ticksPerLevel, int ceiling) {
        if (ceiling <= 0) {
            return 0;
        }
        int safeTicksPerLevel = Math.max(1, ticksPerLevel);
        int earned = 1 + Math.max(0, exposureTicks) / safeTicksPerLevel;
        return Math.min(earned, ceiling);
    }

    /**
     * The exposure needed to have earned a given intensity, which is the inverse of
     * {@link #intensityFor}.
     *
     * <p>Used when decay lowers a level: the counter is what the ladder reads from, so bringing an aura
     * down a step means bringing the counter down to the top of the step below rather than resetting it.
     */
    public static int exposureForIntensity(int intensity, int ticksPerLevel) {
        int safeTicksPerLevel = Math.max(1, ticksPerLevel);
        return Math.max(0, (Math.max(1, intensity) - 1) * safeTicksPerLevel);
    }

    /** Adds exposure for one element and returns the new total. */
    public static int accumulate(@Nonnull UUID entityId, @Nonnull ResourceLocation element, int ticks, int cap) {
        Map<ResourceLocation, Integer> perElement = EXPOSURE.computeIfAbsent(entityId, k -> new HashMap<>());
        int updated = Math.min(Math.max(0, perElement.getOrDefault(element, 0) + Math.max(0, ticks)), Math.max(0, cap));
        perElement.put(element, updated);
        return updated;
    }

    /**
     * Removes exposure for one element and returns the new total, forgetting the element entirely at zero.
     *
     * <p>Forgetting rather than keeping a zero matters: {@link #isTracked} is what tells the handler
     * whether this entity still has environmental auras worth ticking, and an entity that keeps a zeroed
     * entry for every element it ever touched would be scanned forever.
     */
    public static int decay(@Nonnull UUID entityId, @Nonnull ResourceLocation element, int ticks) {
        Map<ResourceLocation, Integer> perElement = EXPOSURE.get(entityId);
        if (perElement == null) {
            return 0;
        }
        Integer current = perElement.get(element);
        if (current == null) {
            return 0;
        }
        int updated = current - Math.max(0, ticks);
        if (updated <= 0) {
            perElement.remove(element);
            if (perElement.isEmpty()) {
                EXPOSURE.remove(entityId);
            }
            return 0;
        }
        perElement.put(element, updated);
        return updated;
    }

    /** Current exposure for one element, or 0 if none is tracked. */
    public static int get(@Nonnull UUID entityId, @Nonnull ResourceLocation element) {
        Map<ResourceLocation, Integer> perElement = EXPOSURE.get(entityId);
        return perElement == null ? 0 : perElement.getOrDefault(element, 0);
    }

    /** Forces exposure for one element to an exact value, used when decay steps an aura down a level. */
    public static void set(@Nonnull UUID entityId, @Nonnull ResourceLocation element, int ticks) {
        if (ticks <= 0) {
            decay(entityId, element, Integer.MAX_VALUE);
            return;
        }
        EXPOSURE.computeIfAbsent(entityId, k -> new HashMap<>()).put(element, ticks);
    }

    /** Every element this entity currently carries environmental exposure for. */
    @Nonnull
    public static Map<ResourceLocation, Integer> getAll(@Nonnull UUID entityId) {
        Map<ResourceLocation, Integer> perElement = EXPOSURE.get(entityId);
        return perElement == null ? Map.of() : Map.copyOf(perElement);
    }

    /** True when this entity has any environmental exposure left to decay. */
    public static boolean isTracked(@Nonnull UUID entityId) {
        Map<ResourceLocation, Integer> perElement = EXPOSURE.get(entityId);
        return perElement != null && !perElement.isEmpty();
    }

    /** Drops all exposure for an entity, on death or on leaving the level. */
    public static void forget(@Nonnull UUID entityId) {
        EXPOSURE.remove(entityId);
    }

    /** Drops all tracked exposure. For server shutdown and for test isolation. */
    public static void clearAll() {
        EXPOSURE.clear();
    }

    /** How many entities are currently tracked, for the debug overlay and for leak assertions. */
    public static int trackedEntityCount() {
        return EXPOSURE.size();
    }
}
