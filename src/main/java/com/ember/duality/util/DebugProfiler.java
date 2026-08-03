package com.ember.duality.util;

import com.ember.duality.Duality;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight profiling utility for development diagnostics.
 *
 * Measures execution time of named operations. Results are
 * logged only at DEBUG level to avoid production overhead.
 * All timing calls are no-ops when profiling is disabled.
 *
 * Usage:
 *   long id = DebugProfiler.start("BossBarRender");
 *   // ... work ...
 *   DebugProfiler.end(id);
 */
public final class DebugProfiler {

    private static final Map<Long, ProfileEntry> active = new ConcurrentHashMap<>();
    private static final Map<String, RollingStats> stats = new ConcurrentHashMap<>();
    private static volatile boolean enabled;
    private static long counter;

    private DebugProfiler() {}

    public static void setEnabled(boolean e) { enabled = e; }
    public static boolean isEnabled() { return enabled; }

    /** Start timing an operation. Returns a handle for end(). */
    public static long start(String label) {
        if (!enabled) return -1;
        long id = ++counter;
        active.put(id, new ProfileEntry(label, System.nanoTime()));
        return id;
    }

    /** End timing and record the result. */
    public static void end(long handle) {
        if (!enabled || handle < 0) return;
        ProfileEntry entry = active.remove(handle);
        if (entry == null) return;
        long elapsedNs = System.nanoTime() - entry.startNs;

        RollingStats rs = stats.computeIfAbsent(entry.label, k -> new RollingStats());
        rs.record(elapsedNs);
    }

    /** Log a summary of all recorded timings, then reset. */
    public static void dumpAndReset() {
        if (!enabled || stats.isEmpty()) return;

        Duality.LOGGER.debug("=== DebugProfiler Summary ===");
        for (Map.Entry<String, RollingStats> e : stats.entrySet()) {
            RollingStats rs = e.getValue();
            Duality.LOGGER.debug("  {}: avg={}us  min={}us  max={}us  samples={}",
                    e.getKey(),
                    String.format("%.1f", rs.avgNs / 1000.0),
                    rs.minNs / 1000,
                    rs.maxNs / 1000,
                    rs.samples);
        }
        stats.clear();
        active.clear();
    }

    /** Log a simple counter metric. */
    public static void count(String label, int value) {
        if (!enabled) return;
        Duality.LOGGER.debug("  Profiler metric [{}]: {}", label, value);
    }

    private static class ProfileEntry {
        final String label;
        final long startNs;
        ProfileEntry(String l, long s) { label = l; startNs = s; }
    }

    private static class RollingStats {
        long minNs = Long.MAX_VALUE;
        long maxNs;
        double avgNs;
        int samples;
        void record(long ns) {
            samples++;
            avgNs = avgNs + (ns - avgNs) / samples;
            if (ns < minNs) minNs = ns;
            if (ns > maxNs) maxNs = ns;
        }
    }
}
