package com.ember.duality.item;

/**
 * Dedicated-server-safe primitive bridge passing live blocking state from
 * {@code VoidforgedAegisGeoRenderer} into {@link VoidforgedAegisItem#aegisAnimation}.
 *
 * <p>GeckoLib 4.8 leaves {@code DataTickets.ENTITY} null on held {@code GeoItem} animation passes,
 * which previously prevented the {@code block} clip ({@code void_core} + {@code edge_blades}) from
 * ever playing while holding right-click. Contains zero client-only class references.
 */
public final class AegisClientAnimBridge {

    private static final ThreadLocal<Boolean> BLOCKING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private AegisClientAnimBridge() {}

    public static void setBlocking(boolean blocking) {
        BLOCKING.set(blocking);
    }

    public static void clear() {
        BLOCKING.set(Boolean.FALSE);
    }

    public static boolean isBlocking() {
        return Boolean.TRUE.equals(BLOCKING.get());
    }
}
