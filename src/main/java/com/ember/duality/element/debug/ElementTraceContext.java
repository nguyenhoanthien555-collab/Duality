package com.ember.duality.element.debug;

import com.ember.duality.element.ElementConfig;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Thread-safe tracing context capturing sequential execution traces for a single target entity.
 */
public final class ElementTraceContext {

    private final UUID targetUuid;
    private final List<ElementExecutionTrace> traceEntries = new ArrayList<>();

    public ElementTraceContext(@Nonnull UUID targetUuid) {
        this.targetUuid = targetUuid;
    }

    public UUID getTargetUuid() {
        return targetUuid;
    }

    public synchronized void recordStage(@Nonnull String stageName, @Nonnull String details, long durationNanos) {
        int max = ElementConfig.maxTraceEntries != null ? ElementConfig.maxTraceEntries.get() : 256;
        if (traceEntries.size() >= max) {
            traceEntries.remove(0); // Evict oldest entry
        }

        ElementExecutionTrace trace = new ElementExecutionTrace(targetUuid, stageName, details, System.nanoTime(), durationNanos);
        traceEntries.add(trace);

        MinecraftForge.EVENT_BUS.post(new ElementDebugEvents.ElementTraceEvent(trace));
    }

    public synchronized List<ElementExecutionTrace> getEntries() {
        return Collections.unmodifiableList(new ArrayList<>(traceEntries));
    }

    public synchronized void clear() {
        traceEntries.clear();
    }
}
