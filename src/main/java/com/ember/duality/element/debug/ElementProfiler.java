package com.ember.duality.element.debug;

import com.ember.duality.element.ElementConfig;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * High-performance, zero-allocation (when disabled) profiler tracking timing metrics for all elemental operations.
 */
public final class ElementProfiler {

    public enum Operation {
        APPLICATION("Element Application"),
        TICK_UPDATE("Tick Update"),
        REACTION_EXECUTION("Reaction Execution"),
        RESISTANCE_CALCULATION("Resistance Calculation"),
        AI_EVALUATION("AI Evaluation"),
        NETWORK_SYNC("Network Synchronization"),
        SKILL_PIPELINE("Skill Pipeline"),
        TARGET_SELECTION("Target Selection"),
        EFFECT_EXECUTION("Effect Execution"),
        PROJECTILE_TICK("Projectile Tick"),
        PROJECTILE_COLLISION("Projectile Collision"),
        PROJECTILE_RENDER("Projectile Render"),
        PROJECTILE_PIPELINE("Projectile Pipeline"),
        SKILL_AI("Skill AI"),
        SKILL_SCORING("Skill Scoring"),
        SKILL_SELECTION("Skill Selection"),
        SKILL_MEMORY("Skill Memory"),
        HUD("HUD Rendering"),
        CAST("Skill Casting"),
        INPUT("Keybind Input"),
        PLAYER_CONTROLLER("Player Controller"),
        ULTIMATE("Ultimate Energy"),
        COMBO("Combo System");

        private final String displayName;

        Operation(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private static final Map<Operation, ElementPerformanceTracker> TRACKERS = new ConcurrentHashMap<>();

    static {
        for (Operation op : Operation.values()) {
            TRACKERS.put(op, new ElementPerformanceTracker(op.getDisplayName()));
        }
    }

    private static final Scope DUMMY_SCOPE = () -> {};

    private ElementProfiler() {}

    @FunctionalInterface
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    public static boolean isEnabled() {
        return ElementConfig.enableProfiling != null && ElementConfig.enableProfiling.get();
    }

    @Nonnull
    public static Scope profile(@Nonnull Operation op) {
        if (!isEnabled()) {
            return DUMMY_SCOPE;
        }
        long startNanos = System.nanoTime();
        return () -> {
            long duration = System.nanoTime() - startNanos;
            ElementPerformanceTracker tracker = TRACKERS.get(op);
            if (tracker != null) {
                tracker.record(duration);
            }
        };
    }

    public static void resetAll() {
        TRACKERS.values().forEach(ElementPerformanceTracker::reset);
    }

    @Nonnull
    public static Map<Operation, ElementStatistics> getSnapshots() {
        Map<Operation, ElementStatistics> map = new ConcurrentHashMap<>();
        TRACKERS.forEach((op, tracker) -> map.put(op, tracker.getSnapshot()));
        return Collections.unmodifiableMap(map);
    }
}
