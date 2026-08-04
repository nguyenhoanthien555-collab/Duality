package com.ember.duality.element.util;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementDefinition;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.element.SourceType;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Predicate;

/**
 * Common functional predicates for querying {@link AfflictionSnapshot} instances.
 */
public final class ElementPredicates {

    private ElementPredicates() {}

    public static Predicate<AfflictionSnapshot> hasTag(ResourceLocation tag) {
        if (tag == null) return s -> false;
        return s -> {
            ElementDefinition def = ElementRegistry.get(s.elementId());
            return def != null && def.hasTag(tag);
        };
    }

    public static Predicate<AfflictionSnapshot> hasMinStacks(int minStacks) {
        return s -> s != null && s.stackCount() >= minStacks;
    }

    public static Predicate<AfflictionSnapshot> hasMinIntensity(int minIntensity) {
        return s -> s != null && s.intensity() >= minIntensity;
    }

    public static Predicate<AfflictionSnapshot> hasSourceType(SourceType sourceType) {
        if (sourceType == null) return s -> false;
        return s -> s != null && s.source() != null && s.source().type() == sourceType;
    }

    public static Predicate<AfflictionSnapshot> hasPriorityAtLeast(int minPriority) {
        return s -> {
            if (s == null) return false;
            ElementDefinition def = ElementRegistry.get(s.elementId());
            return def != null && def.getPriority() >= minPriority;
        };
    }
}
