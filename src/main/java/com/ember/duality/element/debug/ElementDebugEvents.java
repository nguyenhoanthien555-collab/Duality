package com.ember.duality.element.debug;

import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nonnull;

/**
 * Event container holding Forge events for element system profiling, tracing, and debug state toggles.
 * Posted on {@link net.minecraftforge.common.MinecraftForge#EVENT_BUS}.
 */
public final class ElementDebugEvents {

    private ElementDebugEvents() {}

    /**
     * Fired when profiling metrics are recorded or summarized.
     */
    public static class ElementProfileEvent extends Event {
        private final ElementStatistics statistics;

        public ElementProfileEvent(@Nonnull ElementStatistics statistics) {
            this.statistics = statistics;
        }

        public ElementStatistics getStatistics() {
            return statistics;
        }
    }

    /**
     * Fired when a stage trace entry is appended during an execution trace session.
     */
    public static class ElementTraceEvent extends Event {
        private final ElementExecutionTrace trace;

        public ElementTraceEvent(@Nonnull ElementExecutionTrace trace) {
            this.trace = trace;
        }

        public ElementExecutionTrace getTrace() {
            return trace;
        }
    }

    /**
     * Fired when element system debugging or profiling is toggled on/off.
     */
    public static class ElementDebugToggleEvent extends Event {
        private final boolean enabled;

        public ElementDebugToggleEvent(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isEnabled() {
            return enabled;
        }
    }
}
