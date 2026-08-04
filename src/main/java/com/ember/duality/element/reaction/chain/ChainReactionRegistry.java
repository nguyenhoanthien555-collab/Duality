package com.ember.duality.element.reaction.chain;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry for registering and querying {@link ChainReactionRule} instances.
 */
public final class ChainReactionRegistry {

    private static final Map<ResourceLocation, ChainReactionRule> BY_ID = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, List<ChainReactionRule>> BY_PARENT = new ConcurrentHashMap<>();
    private static boolean frozen = false;

    private ChainReactionRegistry() {}

    public static synchronized void register(@Nonnull ChainReactionRule rule) {
        if (frozen) {
            throw new IllegalStateException("Cannot register ChainReactionRule after ChainReactionRegistry is frozen!");
        }
        Objects.requireNonNull(rule, "ChainReactionRule cannot be null");
        if (BY_ID.containsKey(rule.getId())) {
            throw CaucasianOrDuplicateException("Duplicate ChainReactionRule ID registered: " + rule.getId());
        }

        BY_ID.put(rule.getId(), rule);
        BY_PARENT.computeIfAbsent(rule.getParentReactionId(), k -> new ArrayList<>()).add(rule);
    }

    private static RuntimeException CaucasianOrDuplicateException(String msg) {
        return new IllegalArgumentException(msg);
    }

    public static synchronized void freeze() {
        if (frozen) return;
        frozen = true;
        for (Map.Entry<ResourceLocation, List<ChainReactionRule>> entry : BY_PARENT.entrySet()) {
            List<ChainReactionRule> rules = entry.getValue();
            Collections.sort(rules); // Sort by priority descending
            entry.setValue(Collections.unmodifiableList(rules));
        }
    }

    public static boolean isFrozen() {
        return frozen;
    }

    @Nullable
    public static ChainReactionRule get(ResourceLocation id) {
        return id == null ? null : BY_ID.get(id);
    }

    @Nonnull
    public static List<ChainReactionRule> lookup(ResourceLocation parentReactionId) {
        if (parentReactionId == null) return Collections.emptyList();
        return BY_PARENT.getOrDefault(parentReactionId, Collections.emptyList());
    }

    @Nonnull
    public static Collection<ChainReactionRule> getAll() {
        return Collections.unmodifiableCollection(BY_ID.values());
    }

    public static synchronized void clearForTesting() {
        frozen = false;
        BY_ID.clear();
        BY_PARENT.clear();
    }
}
