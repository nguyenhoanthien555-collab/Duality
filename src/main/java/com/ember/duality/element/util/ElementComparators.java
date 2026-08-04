package com.ember.duality.element.util;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;

import java.util.Comparator;

/**
 * Common comparators for ordering {@link AfflictionSnapshot} instances.
 */
public final class ElementComparators {

    private ElementComparators() {}

    /**
     * Orders snapshots by element definition priority in descending order (highest priority first).
     */
    public static final Comparator<AfflictionSnapshot> BY_PRIORITY = (a, b) -> {
        ElementDefinition defA = ElementRegistry.get(a.elementId());
        ElementDefinition defB = ElementRegistry.get(b.elementId());
        int pA = defA != null ? defA.getPriority() : 0;
        int pB = defB != null ? defB.getPriority() : 0;
        return Integer.compare(pB, pA);
    };

    /**
     * Orders snapshots by intensity in descending order (highest intensity first).
     */
    public static final Comparator<AfflictionSnapshot> BY_INTENSITY = (a, b) -> Integer.compare(b.intensity(), a.intensity());

    /**
     * Orders snapshots by stack count in descending order (highest stacks first).
     */
    public static final Comparator<AfflictionSnapshot> BY_STACKS = (a, b) -> Integer.compare(b.stackCount(), a.stackCount());

    /**
     * Orders snapshots by remaining duration in descending order (longest duration first).
     */
    public static final Comparator<AfflictionSnapshot> BY_DURATION = (a, b) -> Integer.compare(b.remainingDuration(), a.remainingDuration());
}
