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

    private static final Map<ResourceLocation, ReactionDefinition> REGISTRY = new ConcurrentHashMap<>();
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
    }

    public static boolean isFrozen() {
        return frozen;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void clear() {
        frozen = false;
        REGISTRY.clear();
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
     */
    @Nonnull
    public static List<ReactionDefinition> lookup(ResourceLocation first, ResourceLocation second) {
        if (first == null || second == null || REGISTRY.isEmpty()) {
            return Collections.emptyList();
        }

        List<ReactionDefinition> matches = new ArrayList<>();
        for (ReactionDefinition def : REGISTRY.values()) {
            if (def.matches(first, second)) {
                matches.add(def);
            }
        }

        if (matches.size() > 1) {
            matches.sort((a, b) -> Integer.compare(b.getPriority(), a.getPriority()));
        }

        return Collections.unmodifiableList(matches);
    }
}
