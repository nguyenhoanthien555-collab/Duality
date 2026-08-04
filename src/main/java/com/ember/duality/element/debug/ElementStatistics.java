package com.ember.duality.element.debug;

import javax.annotation.Nonnull;

/**
 * Immutable snapshot of performance metrics recorded for a specific elemental operation.
 */
public record ElementStatistics(
        @Nonnull String operationName,
        long totalExecutions,
        double averageTimeNanos,
        long maxTimeNanos,
        long minTimeNanos,
        double rollingAverageNanos,
        long lastExecutionTimeNanos
) {
    public ElementStatistics {
        if (operationName == null) operationName = "UNKNOWN";
    }

    public double getAverageTimeMillis() {
        return averageTimeNanos / 1_000_000.0;
    }

    public double getMaxTimeMillis() {
        return maxTimeNanos / 1_000_000.0;
    }

    public double getMinTimeMillis() {
        return minTimeNanos / 1_000_000.0;
    }
}
