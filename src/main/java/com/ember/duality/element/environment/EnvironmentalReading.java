package com.ember.duality.element.environment;

import java.util.EnumSet;
import java.util.Set;

/**
 * What the world is doing to one entity at one instant, as plain booleans.
 *
 * <p>Deliberately not a {@code LivingEntity}. Every world query lives in
 * {@link EnvironmentalElementHandler#read}, and everything that <em>decides</em> from those queries lives in
 * {@link EnvironmentalElementResolver}. That split is what makes the ladder, the source precedence and the
 * decay curve assertable in a unit test: a {@code LivingEntity} cannot be constructed without bootstrapping
 * Minecraft, and a rule that can only be checked by launching the game is a rule that silently rots.
 *
 * <p>{@link EnvironmentalCondition#LIGHTNING_STRIKE} has no field here on purpose — it is an event, not a
 * state a scan can observe. See that constant's own note.
 */
public record EnvironmentalReading(
        boolean inLava,
        boolean onFire,
        boolean submerged,
        boolean swimming,
        boolean inWater,
        boolean rainedOn,
        boolean inPowderSnow,
        boolean freezing,
        boolean inVegetation
) {
    /** A reading in which nothing at all is happening. */
    public static EnvironmentalReading none() {
        return new EnvironmentalReading(false, false, false, false, false, false, false, false, false);
    }

    /**
     * Every condition this reading satisfies, including several for the same element.
     *
     * <p>Narrowing to one per element is the resolver's job, not this method's: the tracker needs to know
     * that a swimmer is also standing in water, so that stepping from deep to shallow water does not read
     * as exposure ending.
     */
    public Set<EnvironmentalCondition> activeConditions() {
        EnumSet<EnvironmentalCondition> active = EnumSet.noneOf(EnvironmentalCondition.class);
        if (inLava) active.add(EnvironmentalCondition.LAVA);
        if (onFire) active.add(EnvironmentalCondition.BURNING);
        if (submerged) active.add(EnvironmentalCondition.SUBMERGED);
        if (swimming) active.add(EnvironmentalCondition.SWIMMING);
        if (inWater) active.add(EnvironmentalCondition.STANDING_IN_WATER);
        if (rainedOn) active.add(EnvironmentalCondition.RAIN);
        if (inPowderSnow) active.add(EnvironmentalCondition.POWDER_SNOW);
        if (freezing) active.add(EnvironmentalCondition.FREEZING);
        if (inVegetation) active.add(EnvironmentalCondition.VEGETATION);
        return active;
    }

    /** True when the world is imposing nothing, so the entity's environmental auras should decay. */
    public boolean isInert() {
        return activeConditions().isEmpty();
    }
}
