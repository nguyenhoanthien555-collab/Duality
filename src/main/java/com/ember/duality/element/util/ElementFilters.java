package com.ember.duality.element.util;

import com.ember.duality.element.AfflictionSnapshot;

import java.util.*;
import java.util.function.Predicate;

/**
 * High-performance filtering and sorting utilities for lists of {@link AfflictionSnapshot}.
 */
public final class ElementFilters {

    private ElementFilters() {}

    public static List<AfflictionSnapshot> filter(Collection<AfflictionSnapshot> elements, Predicate<AfflictionSnapshot> predicate) {
        if (elements == null || elements.isEmpty() || predicate == null) {
            return Collections.emptyList();
        }
        List<AfflictionSnapshot> result = new ArrayList<>();
        for (AfflictionSnapshot s : elements) {
            if (s != null && predicate.test(s)) {
                result.add(s);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static Optional<AfflictionSnapshot> findFirst(Collection<AfflictionSnapshot> elements, Predicate<AfflictionSnapshot> predicate) {
        if (elements == null || elements.isEmpty() || predicate == null) {
            return Optional.empty();
        }
        for (AfflictionSnapshot s : elements) {
            if (s != null && predicate.test(s)) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    public static Optional<AfflictionSnapshot> selectHighest(Collection<AfflictionSnapshot> elements, Comparator<AfflictionSnapshot> comparator) {
        if (elements == null || elements.isEmpty() || comparator == null) {
            return Optional.empty();
        }
        AfflictionSnapshot best = null;
        for (AfflictionSnapshot s : elements) {
            if (s == null) continue;
            if (best == null || comparator.compare(s, best) < 0) {
                best = s;
            }
        }
        return Optional.ofNullable(best);
    }
}
