package com.ember.duality.element.debug;

import javax.annotation.Nonnull;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe performance tracker accumulating execution timings, min/max bounds, and rolling averages.
 */
public final class ElementPerformanceTracker {

    private final String operationName;
    private final AtomicLong totalExecutions = new AtomicLong(0);
    private final AtomicLong totalDurationNanos = new AtomicLong(0);
    private final AtomicLong maxDurationNanos = new AtomicLong(0);
    private final AtomicLong minDurationNanos = new AtomicLong(Long.MAX_VALUE);
    private final AtomicLong lastDurationNanos = new AtomicLong(0);

    private volatile double rollingAverageNanos = 0.0;

    public ElementPerformanceTracker(@Nonnull String operationName) {
        this.operationName = operationName;
    }

    public void record(long durationNanos) {
        totalExecutions.incrementAndGet();
        totalDurationNanos.addAndGet(durationNanos);
        lastDurationNanos.set(durationNanos);

        // Update max
        maxDurationNanos.accumulateAndGet(durationNanos, Math::max);
        // Update min
        minDurationNanos.accumulateAndGet(durationNanos, Math::min);

        // Update rolling average (alpha = 0.1)
        synchronized (this) {
            if (rollingAverageNanos == 0.0) {
                rollingAverageNanos = durationNanos;
            } else {
                rollingAverageNanos = (rollingAverageNanos * 0.9) + (durationNanos * 0.1);
            }
        }
    }

    public void reset() {
        totalExecutions.set(0);
        totalDurationNanos.set(0);
        maxDurationNanos.set(0);
        minDurationNanos.set(Long.MAX_VALUE);
        lastDurationNanos.set(0);
        synchronized (this) {
            rollingAverageNanos = 0.0;
        }
    }

    @Nonnull
    public ElementStatistics getSnapshot() {
        long count = totalExecutions.get();
        long total = totalDurationNanos.get();
        double avg = count > 0 ? (double) total / count : 0.0;
        long min = count > 0 ? minDurationNanos.get() : 0;
        long max = maxDurationNanos.get();
        long last = lastDurationNanos.get();

        return new ElementStatistics(operationName, count, avg, max, min, rollingAverageNanos, last);
    }
}
