package com.ember.duality.wardendragon.client.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.ember.duality.wardendragon.client.WardenDragonRendererMode;
import org.junit.jupiter.api.Test;

class WardenDragonPerformanceRecorderTest {
    private static final long PAYLOAD_BYTES = 12_345_678L;

    @Test
    void disabledRecorderDoesNotReadClock() {
        AtomicInteger reads = new AtomicInteger();
        WardenDragonPerformanceRecorder recorder =
                WardenDragonPerformanceRecorder.disabledForTest(() -> {
                    reads.incrementAndGet();
                    return 0;
                });

        recorder.recordForTest(weighted(1, 1, 10));

        assertEquals(0, reads.get());
        assertEquals(0, recorder.completedWindowsForTest());
    }

    @Test
    void validatesStartupConfigurationBeforeSampling() {
        var disabled = WardenDragonPerformanceRecorder.configuration(false,
                null, true, true, "invalid");
        assertFalse(disabled.enabled());
        assertEquals(0, disabled.expectedEntities());

        var weighted = WardenDragonPerformanceRecorder.configuration(true,
                "1", false, false, null);
        assertEquals(1, weighted.expectedEntities());
        assertEquals(WardenDragonRendererMode.WEIGHTED, weighted.mode());
        var rollback = WardenDragonPerformanceRecorder.configuration(true,
                "4", false, false, "rollback");
        assertEquals(4, rollback.expectedEntities());
        assertEquals(WardenDragonRendererMode.ROLLBACK, rollback.mode());

        assertThrows(IllegalStateException.class,
                () -> WardenDragonPerformanceRecorder.configuration(true,
                        null, false, false, "weighted"));
        assertThrows(IllegalStateException.class,
                () -> WardenDragonPerformanceRecorder.configuration(true,
                        "2", false, false, "weighted"));
        assertThrows(IllegalStateException.class,
                () -> WardenDragonPerformanceRecorder.configuration(true,
                        "1", true, false, "weighted"));
        assertThrows(IllegalStateException.class,
                () -> WardenDragonPerformanceRecorder.configuration(true,
                        "1", false, true, "weighted"));
        assertThrows(IllegalArgumentException.class,
                () -> WardenDragonPerformanceRecorder.configuration(true,
                        "1", false, false, "invalid"));
    }

    @Test
    void nearestRankQuantilesUseCeilingIndex() {
        long[] sorted = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10,
                11, 12, 13, 14, 15, 16, 17, 18, 19, 20};

        assertEquals(10, WardenDragonPerformanceRecorder.quantile(sorted, .50));
        assertEquals(19, WardenDragonPerformanceRecorder.quantile(sorted, .95));
        assertEquals(20, WardenDragonPerformanceRecorder.quantile(sorted, .99));
        assertThrows(IllegalArgumentException.class,
                () -> WardenDragonPerformanceRecorder.quantile(new long[0], .50));
    }

    @Test
    void validatesWeightedCountsGenerationPayloadAndEntityBalance() {
        List<WardenDragonPerformanceRecorder.Sample> samples = new ArrayList<>();
        Map<Integer, Long> calls = new HashMap<>();
        for (int entity = 1; entity <= 4; entity++) {
            calls.put(entity, 40L);
            for (int call = 0; call < 40; call++) {
                samples.add(weighted(entity, 7, call + 1));
            }
        }

        WardenDragonPerformanceRecorder.Window valid =
                WardenDragonPerformanceRecorder.analyze(1, 30_000_000_000L,
                        4, WardenDragonRendererMode.WEIGHTED, samples, calls,
                        List.of(10L, 20L, 30L, 40L), -1);

        assertTrue(valid.reasons().isEmpty());
        assertEquals(WardenDragonRendererMode.WEIGHTED, valid.mode());
        assertEquals(7, valid.generation());
        assertEquals(PAYLOAD_BYTES, valid.payloadBytes());
        assertEquals(20, valid.frame().p50());
        assertEquals(40, valid.frame().p95());
        assertEquals(40, valid.frame().p99());
        assertEquals(20, valid.total().p50());
        assertEquals(38, valid.total().p95());
        assertEquals(40, valid.total().p99());

        List<WardenDragonPerformanceRecorder.Sample> drift =
                new ArrayList<>(samples);
        // The submissions value is the old quads-mode count (four chains per triangle), so this
        // sample doubles as proof that a silent revert of the triangles-mode emission cannot
        // pass a window: it is mesh-count drift by definition. The vertex count is the raw
        // pre-deduplication count, off by one from the deduplicated 172,019.
        drift.add(new WardenDragonPerformanceRecorder.Sample(1, 8,
                172_018, 125_436, 501_744, 8,
                1, 2, 3, 4, 5, PAYLOAD_BYTES + 1));
        Map<Integer, Long> imbalanced = Map.of(1, 100L, 2, 30L);
        WardenDragonPerformanceRecorder.Window invalid =
                WardenDragonPerformanceRecorder.analyze(2, 30_000_000_000L,
                        4, WardenDragonRendererMode.WEIGHTED,
                        drift, imbalanced, List.of(), -1);

        assertFalse(invalid.reasons().isEmpty());
        assertTrue(invalid.reasons().contains("entities=2/4"));
        assertTrue(invalid.reasons().contains("call-imbalance"));
        assertTrue(invalid.reasons().contains("mesh-count-drift"));
        assertTrue(invalid.reasons().contains("generation-drift"));
        assertTrue(invalid.reasons().contains("payload-drift"));
    }

    @Test
    void warmupAndThreeWindowsAdvanceDeterministically() {
        AtomicLong now = new AtomicLong();
        WardenDragonPerformanceRecorder recorder =
                WardenDragonPerformanceRecorder.forTest(1,
                        WardenDragonRendererMode.WEIGHTED, now::get);

        recorder.recordForTest(weighted(1, 1, 1));
        now.set(WardenDragonPerformanceRecorder.WARMUP_NS);
        recorder.recordForTest(weighted(1, 1, 2));
        assertEquals(0, recorder.completedWindowsForTest());

        for (int window = 1; window <= WardenDragonPerformanceRecorder.WINDOW_COUNT;
                window++) {
            now.set(WardenDragonPerformanceRecorder.WARMUP_NS
                    + window * WardenDragonPerformanceRecorder.WINDOW_NS);
            recorder.recordForTest(weighted(1, 1, window + 2));
            assertEquals(window, recorder.completedWindowsForTest());
        }
    }

    @Test
    void recordsConsecutiveFrameDurationsInsideMeasurementWindows() {
        AtomicLong now = new AtomicLong();
        WardenDragonPerformanceRecorder recorder =
                WardenDragonPerformanceRecorder.forTest(1,
                        WardenDragonRendererMode.WEIGHTED, now::get);

        recorder.recordForTest(weighted(1, 1, 1));
        now.set(WardenDragonPerformanceRecorder.WARMUP_NS);
        recorder.recordForTest(weighted(1, 1, 2));
        recorder.recordFrameStart();
        now.addAndGet(16_000_000L);
        recorder.recordFrameStart();
        now.addAndGet(WardenDragonPerformanceRecorder.WINDOW_NS);
        recorder.recordForTest(weighted(1, 1, 3));

        assertEquals(1, recorder.completedWindowsForTest());
    }

    @Test
    void rollbackMarksWeightedStagesAndPayloadNotApplicable() {
        List<WardenDragonPerformanceRecorder.Sample> samples = new ArrayList<>();
        for (int call = 0; call < 30; call++) {
            samples.add(rollback(1, call + 1));
        }
        WardenDragonPerformanceRecorder.Window window =
                WardenDragonPerformanceRecorder.analyze(1, 30_000_000_000L,
                        1, WardenDragonRendererMode.ROLLBACK, samples,
                        Map.of(1, 30L), List.of(16L, 17L), -1);

        assertTrue(window.reasons().isEmpty());
        assertEquals(-1, window.generation());
        assertEquals(-1, window.payloadBytes());
        assertEquals("NOT_APPLICABLE", window.binding().toString());
        assertEquals(15, window.total().p50());
    }

    private static WardenDragonPerformanceRecorder.Sample weighted(
            int entity, long generation, long total) {
        return new WardenDragonPerformanceRecorder.Sample(entity, generation,
                172_019, 125_436, 376_308, 8,
                1, 2, 3, 4, total, PAYLOAD_BYTES);
    }

    private static WardenDragonPerformanceRecorder.Sample rollback(
            int entity, long total) {
        return new WardenDragonPerformanceRecorder.Sample(entity, -1,
                -1, -1, -1, -1, -1, -1, -1, -1, total, -1);
    }
}
