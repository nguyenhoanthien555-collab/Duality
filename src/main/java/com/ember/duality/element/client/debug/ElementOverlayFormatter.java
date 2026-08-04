package com.ember.duality.element.client.debug;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe cached formatter avoiding per-frame String allocations for debug HUD overlay elements.
 */
public final class ElementOverlayFormatter {

    // Color definitions (ARGB)
    public static final int COLOR_HEADER = 0xFF55FFFF;   // Aqua / Cyan
    public static final int COLOR_GREEN = 0xFF55FF55;    // Green (Healthy / Enabled)
    public static final int COLOR_YELLOW = 0xFFFFFF55;   // Yellow (Warning)
    public static final int COLOR_RED = 0xFFFF5555;      // Red (Errors / High Value)
    public static final int COLOR_GRAY = 0xFFAAAAAA;     // Gray (Inactive / Passive)
    public static final int COLOR_WHITE = 0xFFFFFFFF;    // White (Default Text)

    private static final Map<Integer, String> INT_CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, String> UUID_CACHE = new ConcurrentHashMap<>();

    private ElementOverlayFormatter() {}

    @Nonnull
    public static String formatInt(int val) {
        if (val >= -10 && val <= 100) {
            return INT_CACHE.computeIfAbsent(val, String::valueOf);
        }
        return String.valueOf(val);
    }

    @Nonnull
    public static String shortenUuid(@Nonnull UUID uuid) {
        if (uuid == null) return "N/A";
        return UUID_CACHE.computeIfAbsent(uuid, u -> u.toString().substring(0, 8));
    }

    @Nonnull
    public static String formatFloat(float val) {
        return String.format("%.2fx", val);
    }

    @Nonnull
    public static String formatMillis(double millis) {
        return String.format("%.3fms", millis);
    }

    @Nonnull
    public static String formatDistance(double dist) {
        return String.format("%.1fm", dist);
    }
}
