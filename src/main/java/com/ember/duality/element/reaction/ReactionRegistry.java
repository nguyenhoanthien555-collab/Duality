package com.ember.duality.element.reaction;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry for elemental reaction definitions.
 * Supports dynamic datapack reloading and freeze lifecycle.
 */
public final class ReactionRegistry {

    private record PairKey(ResourceLocation a, ResourceLocation b) {
        static PairKey of(ResourceLocation first, ResourceLocation second) {
            return first.compareTo(second) <= 0 ? new PairKey(first, second) : new PairKey(second, first);
        }
    }

    private static final Map<ResourceLocation, ReactionDefinition> REGISTRY = new ConcurrentHashMap<>();
    private static volatile Map<PairKey, List<ReactionDefinition>> PAIR_CACHE = Collections.emptyMap();
    private static volatile boolean frozen = false;

    private ReactionRegistry() {}

    public static synchronized void register(@Nonnull ReactionDefinition definition) {
        if (frozen) {
            throw new IllegalStateException("Cannot register reaction " + definition.getId() + " - ReactionRegistry is frozen!");
        }
        if (definition == null || definition.getId() == null) {
            throw new IllegalArgumentException("ReactionDefinition and ID cannot be null");
        }
        if (REGISTRY.containsKey(definition.getId())) {
            throw new IllegalStateException("Duplicate reaction registration for ID: " + definition.getId());
        }
        REGISTRY.put(definition.getId(), definition);
        rebuildPairCache();
    }

    public static boolean isFrozen() {
        return frozen;
    }

    public static synchronized void freeze() {
        frozen = true;
        rebuildPairCache();
    }

    public static synchronized void clear() {
        frozen = false;
        REGISTRY.clear();
        PAIR_CACHE = Collections.emptyMap();
    }

    public static synchronized void reload(@Nonnull Collection<ReactionDefinition> definitions) {
        clear();
        if (definitions != null) {
            for (ReactionDefinition def : definitions) {
                if (def != null && def.getId() != null) {
                    REGISTRY.put(def.getId(), def);
                }
            }
        }
        freeze();
    }

    private static void rebuildPairCache() {
        if (REGISTRY.isEmpty()) {
            PAIR_CACHE = Collections.emptyMap();
            return;
        }
        Map<PairKey, List<ReactionDefinition>> next = new HashMap<>();
        for (ReactionDefinition def : REGISTRY.values()) {
            PairKey key = PairKey.of(def.getPrimaryElement(), def.getSecondaryElement());
            next.computeIfAbsent(key, ignored -> new ArrayList<>()).add(def);
        }
        Map<PairKey, List<ReactionDefinition>> frozenMap = new HashMap<>(next.size());
        for (Map.Entry<PairKey, List<ReactionDefinition>> entry : next.entrySet()) {
            List<ReactionDefinition> list = entry.getValue();
            if (list.size() > 1) {
                list.sort((a, b) -> Integer.compare(b.getPriority(), a.getPriority()));
            }
            frozenMap.put(entry.getKey(), Collections.unmodifiableList(list));
        }
        PAIR_CACHE = Collections.unmodifiableMap(frozenMap);
    }

    @Nullable
    public static ReactionDefinition get(ResourceLocation id) {
        if (id == null) return null;
        return REGISTRY.get(id);
    }

    public static boolean contains(ResourceLocation id) {
        return id != null && REGISTRY.containsKey(id);
    }

    @Nonnull
    public static Collection<ReactionDefinition> getAll() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    /**
     * Looks up all registered reactions matching the specified element pair, ordered by priority descending.
     * Uses an O(1) immutable pair cache rebuilt only on registration/reload for zero-allocation hot paths.
     */
    @Nonnull
    public static List<ReactionDefinition> lookup(ResourceLocation first, ResourceLocation second) {
        if (first == null || second == null || REGISTRY.isEmpty()) {
            return Collections.emptyList();
        }
        List<ReactionDefinition> candidates = PAIR_CACHE.get(PairKey.of(first, second));
        if (candidates == null || candidates.isEmpty()) {
            return Collections.emptyList();
        }
        // Fast-path: common case where every cached candidate permits reverse order.
        if (candidates.size() == 1 && candidates.get(0).matches(first, second)) {
            return candidates;
        }
        boolean allMatch = true;
        for (ReactionDefinition def : candidates) {
            if (!def.matches(first, second)) {
                allMatch = false;
                break;
            }
        }
        if (allMatch) {
            return candidates;
        }
        List<ReactionDefinition> matches = new ArrayList<>(candidates.size());
        for (ReactionDefinition def : candidates) {
            if (def.matches(first, second)) {
                matches.add(def);
            }
        }
        return matches.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(matches);
    }
}
