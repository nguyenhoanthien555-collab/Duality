package com.ember.duality.element.environment;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Turns a reading of an entity's surroundings into the elements the world is currently imposing on it.
 *
 * <p>Entirely pure: no world, no entity, no tick, no static state. Everything that needs Minecraft lives in
 * {@link EnvironmentalElementHandler}; everything that needs a decision lives here. The point of the split
 * is that the rules below — one aura per element, strongest source wins, exposure earns the level — are the
 * part that can be wrong in a way a player would feel, and they are asserted headlessly.
 */
public final class EnvironmentalElementResolver {

    private EnvironmentalElementResolver() {}

    /**
     * One condition per element: the strongest of the ones that apply.
     *
     * <p>An entity can easily satisfy several conditions for the same element — a swimmer is submerged, and
     * swimming, and in water, and quite possibly also being rained on. Applying all four would be four
     * calls to {@code ElementManager} for one Water aura, each one overwriting the last's source, and the
     * intensity would land on whichever happened to be applied last rather than on the strongest thing
     * happening.
     *
     * <p>Ties break on declaration order, so the earlier-declared condition wins. That is deliberate and
     * only reachable between two conditions of the same element and the same ceiling — currently
     * {@code SWIMMING} and {@code STANDING_IN_WATER}, where preferring the former means a swimmer's aura is
     * attributed to swimming rather than to the water at their feet.
     *
     * @return element to strongest active condition, iteration-ordered by element for determinism
     */
    @Nonnull
    public static Map<ResourceLocation, EnvironmentalCondition> dominantConditions(@Nonnull EnvironmentalReading reading) {
        Set<EnvironmentalCondition> active = reading.activeConditions();
        if (active.isEmpty()) {
            return Map.of();
        }

        List<EnvironmentalCondition> ordered = new ArrayList<>(active);
        ordered.sort(Comparator
                .comparingInt(EnvironmentalCondition::maxIntensity).reversed()
                .thenComparing(Enum::ordinal));

        Map<ResourceLocation, EnvironmentalCondition> dominant = new LinkedHashMap<>();
        for (EnvironmentalCondition condition : ordered) {
            dominant.putIfAbsent(condition.element(), condition);
        }
        return dominant;
    }

    /**
     * What should be applied to the entity this reading describes, given how long it has already been
     * exposed to each element.
     *
     * <p>The exposure passed in is the total <em>before</em> this scan; the caller accumulates it and then
     * asks. Splitting it that way keeps this method a function of its arguments, so a test can ask "what
     * does 120 ticks in lava earn" without a tracker, an entity or a clock.
     *
     * @param exposureLookup total accumulated exposure ticks for an element
     * @param ticksPerLevel  exposure needed per intensity level
     */
    @Nonnull
    public static List<Entry> plan(@Nonnull EnvironmentalReading reading,
                                   @Nonnull ToIntFunction<ResourceLocation> exposureLookup,
                                   int ticksPerLevel) {
        Map<ResourceLocation, EnvironmentalCondition> dominant = dominantConditions(reading);
        if (dominant.isEmpty()) {
            return List.of();
        }

        List<Entry> plan = new ArrayList<>(dominant.size());
        for (Map.Entry<ResourceLocation, EnvironmentalCondition> e : dominant.entrySet()) {
            EnvironmentalCondition condition = e.getValue();
            int exposure = Math.max(0, exposureLookup.applyAsInt(e.getKey()));
            int intensity = EnvironmentalExposureTracker.intensityFor(exposure, ticksPerLevel, condition.maxIntensity());
            if (intensity > 0) {
                plan.add(new Entry(e.getKey(), condition, intensity));
            }
        }
        return plan;
    }

    /**
     * The exposure ceiling worth tracking for a condition: the point at which further exposure buys
     * nothing.
     *
     * <p>Without a cap the counter of anything living in lava climbs forever, so stepping out would take
     * proportionally forever to cool down. Capping at one level past the ceiling means a fully-ramped aura
     * begins decaying on the next scan after exposure ends, not minutes later.
     */
    public static int exposureCap(@Nonnull EnvironmentalCondition condition, int ticksPerLevel) {
        return EnvironmentalExposureTracker.exposureForIntensity(condition.maxIntensity(), ticksPerLevel)
                + Math.max(1, ticksPerLevel);
    }

    /**
     * One element the world wants on the entity, at the strength its exposure has earned.
     *
     * @param element   which element
     * @param condition the world state responsible, kept for attribution and for the status UI
     * @param intensity the level earned so far, at or below {@code condition.maxIntensity()}
     */
    public record Entry(@Nonnull ResourceLocation element, @Nonnull EnvironmentalCondition condition, int intensity) {}
}
