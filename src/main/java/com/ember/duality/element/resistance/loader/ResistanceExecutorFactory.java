package com.ember.duality.element.resistance.loader;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Registry mapping string processor types to {@link ResistanceProfileProcessor} suppliers.
 */
public final class ResistanceExecutorFactory {

    private static final Map<String, Supplier<ResistanceProfileProcessor>> PROCESSORS = new ConcurrentHashMap<>();

    private ResistanceExecutorFactory() {}

    public static void register(@Nonnull String type, @Nonnull Supplier<ResistanceProfileProcessor> supplier) {
        Objects.requireNonNull(type, "Processor type cannot be null");
        Objects.requireNonNull(supplier, "Processor supplier cannot be null");
        PROCESSORS.put(type.toLowerCase(), supplier);
    }

    @Nullable
    public static ResistanceProfileProcessor get(@Nonnull String type) {
        if (type == null) return null;
        Supplier<ResistanceProfileProcessor> supplier = PROCESSORS.get(type.toLowerCase());
        return supplier != null ? supplier.get() : null;
    }
}
