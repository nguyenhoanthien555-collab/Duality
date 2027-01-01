package com.ember.duality.wardendragon.client.mesh;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.WardenDragonAnimationPreview;
import com.ember.duality.wardendragon.client.WardenDragonRendererMode;
import net.minecraft.world.entity.Entity;

/** Opt-in real-render timing with fixed warmup and measurement windows. */
public final class WardenDragonPerformanceRecorder {
    public static final String ENABLE_PROPERTY =
            "duality.wardenDragon.performance";
    public static final String EXPECTED_ENTITIES_PROPERTY =
            "duality.wardenDragon.performanceExpectedEntities";
    static final long WARMUP_NS = 10_000_000_000L;
    static final long WINDOW_NS = 30_000_000_000L;
    static final int WINDOW_COUNT = 3;

    public static final WardenDragonPerformanceRecorder INSTANCE =
            createFromProperties(System::nanoTime);

    private final boolean enabled;
    private final int expectedEntities;
    private final WardenDragonRendererMode mode;
    private final LongSupplier clock;
    private final AllocationCounter allocationCounter;
    private final Map<Integer, Long> frameCalls = new HashMap<>();
    private final List<Sample> samples = new ArrayList<>();
    private final List<Long> frameTimes = new ArrayList<>();
    private final Set<Integer> discoveredEntities = new HashSet<>();
    private long warmupStarted = -1;
    private long windowStarted = -1;
    private long windowAllocationStarted = -1;
    private long lastFrameStarted = -1;
    private int windowNumber;

    private WardenDragonPerformanceRecorder(boolean enabled,
            int expectedEntities, WardenDragonRendererMode mode,
            LongSupplier clock, AllocationCounter allocationCounter) {
        this.enabled = enabled;
        this.expectedEntities = expectedEntities;
        this.mode = mode;
        this.clock = clock;
        this.allocationCounter = allocationCounter;
    }

    public boolean enabled() {
        return enabled;
    }

    public synchronized void recordFrameStart() {
        if (!enabled || windowNumber >= WINDOW_COUNT) {
            return;
        }
        long now = clock.getAsLong();
        if (lastFrameStarted >= 0 && windowStarted >= 0) {
            frameTimes.add(now - lastFrameStarted);
        }
        lastFrameStarted = now;
    }

    public static WardenDragonPerformanceRecorder forTest(int entities,
            WardenDragonRendererMode mode, LongSupplier clock) {
        return new WardenDragonPerformanceRecorder(true, entities, mode,
                clock, AllocationCounter.unavailable());
    }

    static WardenDragonPerformanceRecorder disabledForTest(LongSupplier clock) {
        return new WardenDragonPerformanceRecorder(false, 0,
                WardenDragonRendererMode.WEIGHTED, clock,
                AllocationCounter.unavailable());
    }

    void recordForTest(Sample sample) {
        if (!enabled) {
            return;
        }
        record(sample);
    }

    int completedWindowsForTest() {
        return windowNumber;
    }

    public void recordWeighted(Entity entity, long generation,
            int vertices, int triangles, int submissions, int batches,
            long bindingNs, long matrixCopyNs, long skinningNs,
            long emissionNs, long totalNs, long payloadBytes) {
        if (!enabled || mode != WardenDragonRendererMode.WEIGHTED) {
            return;
        }
        record(new Sample(entity.getId(), generation, vertices, triangles,
                submissions, batches, bindingNs, matrixCopyNs, skinningNs,
                emissionNs, totalNs, payloadBytes));
    }

    public void recordRollback(Entity entity, long totalNs) {
        if (!enabled || mode != WardenDragonRendererMode.ROLLBACK) {
            return;
        }
        record(new Sample(entity.getId(), -1, -1, -1, -1, -1,
                -1, -1, -1, -1, totalNs, -1));
    }

    private synchronized void record(Sample sample) {
        if (windowNumber >= WINDOW_COUNT) {
            return;
        }
        long now = clock.getAsLong();
        discoveredEntities.add(sample.entityId);
        if (warmupStarted < 0) {
            if (discoveredEntities.size() < expectedEntities) {
                return;
            }
            warmupStarted = now;
        }
        if (windowStarted < 0) {
            if (now - warmupStarted < WARMUP_NS) {
                return;
            }
            windowStarted = now;
            windowAllocationStarted = allocationCounter.currentBytes();
        }
        samples.add(sample);
        frameCalls.merge(sample.entityId, 1L, Long::sum);
        if (now - windowStarted >= WINDOW_NS) {
            finishWindow(now);
        }
    }

    private void finishWindow(long now) {
        Window report = analyze(windowNumber + 1, now - windowStarted,
                expectedEntities, mode, samples, frameCalls, frameTimes,
                allocationCounter.delta(windowAllocationStarted));
        log(report);
        windowNumber++;
        samples.clear();
        frameCalls.clear();
        frameTimes.clear();
        windowStarted = windowNumber < WINDOW_COUNT ? now : -1;
        windowAllocationStarted = allocationCounter.currentBytes();
    }

    static Window analyze(int number, long durationNs, int expectedEntities,
            WardenDragonRendererMode mode, List<Sample> samples,
            Map<Integer, Long> calls, List<Long> frameTimes,
            long allocatedBytes) {
        List<String> reasons = new ArrayList<>();
        if (calls.size() != expectedEntities) {
            reasons.add("entities=" + calls.size() + "/" + expectedEntities);
        }
        long minCalls = calls.values().stream().min(Long::compare).orElse(0L);
        long maxCalls = calls.values().stream().max(Long::compare).orElse(0L);
        if (minCalls < 30) reasons.add("calls<30");
        if (maxCalls > 0 && minCalls * 100 < maxCalls * 95) {
            reasons.add("call-imbalance");
        }
        Set<Long> generations = new HashSet<>();
        Set<Long> payloadSizes = new HashSet<>();
        for (Sample sample : samples) {
            if (sample.totalNs < 0) reasons.add("negative-duration");
            if (mode == WardenDragonRendererMode.WEIGHTED) {
                generations.add(sample.generation);
                payloadSizes.add(sample.payloadBytes);
                // 39,960 is the deduplicated vertex count the parser produces
                // from the decimated companion's 39,960 raw packed vertices; anything
                // else is mesh-count drift by definition.
                if (sample.vertices != 39_960 || sample.triangles != 40_583
                        || sample.submissions != 121_749
                        || sample.batches != 3) {
                    reasons.add("mesh-count-drift");
                }
                if (sample.payloadBytes <= 0) {
                    reasons.add("invalid-payload-bytes");
                }
            }
        }
        if (mode == WardenDragonRendererMode.WEIGHTED
                && generations.size() != 1) reasons.add("generation-drift");
        if (mode == WardenDragonRendererMode.WEIGHTED
                && payloadSizes.size() != 1) reasons.add("payload-drift");
        return new Window(number, durationNs, expectedEntities, calls.size(),
                minCalls, maxCalls, samples.size(), mode,
                generations.stream().findFirst().orElse(-1L),
                payloadSizes.stream().findFirst().orElse(-1L),
                stats(frameTimes),
                stats(samples, Sample::bindingNs),
                stats(samples, Sample::matrixCopyNs),
                stats(samples, Sample::skinningNs),
                stats(samples, Sample::emissionNs),
                stats(samples, Sample::totalNs), allocatedBytes,
                List.copyOf(new java.util.LinkedHashSet<>(reasons)));
    }

    private static Stats stats(List<Long> values) {
        long[] sorted = values.stream().mapToLong(Long::longValue)
                .filter(value -> value >= 0).sorted().toArray();
        return stats(sorted);
    }

    private static Stats stats(List<Sample> samples,
            java.util.function.ToLongFunction<Sample> value) {
        long[] values = samples.stream().mapToLong(value).filter(v -> v >= 0)
                .sorted().toArray();
        return stats(values);
    }

    private static Stats stats(long[] values) {
        if (values.length == 0) return Stats.NOT_APPLICABLE;
        long sum = 0;
        for (long item : values) sum += item;
        return new Stats(values.length, sum, values[0], quantile(values, .50),
                quantile(values, .95), quantile(values, .99),
                values[values.length - 1]);
    }

    static long quantile(long[] sorted, double probability) {
        if (sorted.length == 0) {
            throw new IllegalArgumentException("empty data");
        }
        int index = Math.max(0,
                (int)Math.ceil(probability * sorted.length) - 1);
        return sorted[index];
    }

    private static void log(Window report) {
        Duality.LOGGER.info(
                "WD_G1_PERF_WINDOW mode={} window={} durationNs={} entities={}/{} "
                        + "calls={} range={}..{} generation={} packedPayloadBytes={} "
                        + "frame={} binding={} matrixCopy={} skinning={} emission={} total={} "
                        + "renderThreadAllocatedBytes={} gpuNs=UNKNOWN valid={} reasons={}",
                report.mode.propertyValue(), report.number,
                report.durationNs, report.observedEntities,
                report.expectedEntities, report.sampleCount, report.minCalls,
                report.maxCalls, report.generation, report.payloadBytes,
                report.frame, report.binding, report.matrixCopy, report.skinning,
                report.emission, report.total, report.allocatedBytes,
                report.reasons.isEmpty(),
                report.reasons.isEmpty() ? "none"
                        : String.join(";", report.reasons));
    }

    private static WardenDragonPerformanceRecorder createFromProperties(
            LongSupplier clock) {
        Configuration configuration = configuration(
                Boolean.getBoolean(ENABLE_PROPERTY),
                System.getProperty(EXPECTED_ENTITIES_PROPERTY),
                Boolean.getBoolean(WeightedMeshDiagnosticLogger.ENABLE_PROPERTY),
                WardenDragonAnimationPreview.enabled(),
                System.getProperty(WardenDragonRendererMode.PROPERTY));
        return new WardenDragonPerformanceRecorder(configuration.enabled,
                configuration.expectedEntities, configuration.mode, clock,
                configuration.enabled ? AllocationCounter.create()
                        : AllocationCounter.unavailable());
    }

    static Configuration configuration(boolean enabled, String expectedValue,
            boolean diagnostics, boolean preview, String modeValue) {
        if (!enabled) {
            return new Configuration(false, 0, WardenDragonRendererMode.WEIGHTED);
        }
        if (diagnostics || preview) {
            throw new IllegalStateException(
                    "Warden Dragon performance mode is incompatible with diagnostics and animation preview");
        }
        int expected;
        try {
            expected = Integer.parseInt(expectedValue == null ? "" : expectedValue);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException(
                    "Performance expected entities must be 1 or 4", exception);
        }
        if (expected != 1 && expected != 4) {
            throw new IllegalStateException(
                    "Performance expected entities must be 1 or 4");
        }
        return new Configuration(true, expected,
                WardenDragonRendererMode.parse(modeValue));
    }

    record Configuration(boolean enabled, int expectedEntities,
            WardenDragonRendererMode mode) {}

    public record Sample(int entityId, long generation, int vertices,
            int triangles, int submissions, int batches, long bindingNs,
            long matrixCopyNs, long skinningNs, long emissionNs, long totalNs,
            long payloadBytes) {}

    public record Stats(int count, long sum, long min, long p50, long p95,
            long p99, long max) {
        static final Stats NOT_APPLICABLE =
                new Stats(0, 0, -1, -1, -1, -1, -1);

        @Override
        public String toString() {
            if (count == 0) return "NOT_APPLICABLE";
            return String.format(Locale.ROOT,
                    "n=%d/sum=%d/min=%d/p50=%d/p95=%d/p99=%d/max=%d",
                    count, sum, min, p50, p95, p99, max);
        }
    }

    public record Window(int number, long durationNs, int expectedEntities,
            int observedEntities, long minCalls, long maxCalls,
            int sampleCount, WardenDragonRendererMode mode, long generation,
            long payloadBytes, Stats frame, Stats binding, Stats matrixCopy,
            Stats skinning, Stats emission, Stats total, long allocatedBytes,
            List<String> reasons) {}

    private interface AllocationCounter {
        long currentBytes();

        default long delta(long start) {
            long end = currentBytes();
            return start >= 0 && end >= start ? end - start : -1;
        }

        static AllocationCounter unavailable() {
            return () -> -1;
        }

        static AllocationCounter create() {
            java.lang.management.ThreadMXBean bean =
                    ManagementFactory.getThreadMXBean();
            if (!(bean instanceof com.sun.management.ThreadMXBean allocation)
                    || !allocation.isThreadAllocatedMemorySupported()) {
                return unavailable();
            }
            if (!allocation.isThreadAllocatedMemoryEnabled()) {
                try {
                    allocation.setThreadAllocatedMemoryEnabled(true);
                } catch (RuntimeException exception) {
                    return unavailable();
                }
            }
            long thread = Thread.currentThread().getId();
            return () -> allocation.getThreadAllocatedBytes(thread);
        }
    }
}
