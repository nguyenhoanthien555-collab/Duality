package com.ember.duality.element.reaction.loader;

import com.ember.duality.element.reaction.ReactionExecutor;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Registry mapping string executor types (e.g. "steam", "burning") to {@link ReactionExecutor} suppliers.
 */
public final class ReactionExecutorFactory {

    private static final Map<String, Supplier<ReactionExecutor>> FACTORIES = new ConcurrentHashMap<>();

    private ReactionExecutorFactory() {}

    public static void register(@Nonnull String type, @Nonnull Supplier<ReactionExecutor> supplier) {
        Objects.requireNonNull(type, "Executor type cannot be null");
        Objects.requireNonNull(supplier, "Executor supplier cannot be null");
        FACTORIES.put(type.toLowerCase(), supplier);
    }

    @Nullable
    public static ReactionExecutor create(@Nonnull String type) {
        if (type == null) return null;
        Supplier<ReactionExecutor> supplier = FACTORIES.get(type.toLowerCase());
        return supplier != null ? supplier.get() : null;
    }

    public static boolean hasExecutor(@Nonnull String type) {
        return type != null && FACTORIES.containsKey(type.toLowerCase());
    }
}
