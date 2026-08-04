package com.ember.duality.element.debug;

import javax.annotation.Nonnull;
import java.util.UUID;

/**
 * Immutable stage trace record logging a specific step in the elemental execution pipeline for an entity.
 */
public record ElementExecutionTrace(
        @Nonnull UUID entityUuid,
        @Nonnull String stageName,
        @Nonnull String details,
        long timestampNanos,
        long durationNanos
) {
    public ElementExecutionTrace {
        if (stageName == null) stageName = "UNKNOWN_STAGE";
        if (details == null) details = "";
    }

    public double getDurationMillis() {
        return durationNanos / 1_000_000.0;
    }
}
