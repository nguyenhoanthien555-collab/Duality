package com.ember.duality.trident;

/**
 * Dedicated-server-safe primitive bridge passing active render-frame state from
 * {@code PrimordialTridentItemRenderer} into {@link PrimordialTridentItem#idleAnimation}.
 *
 * <p>GeckoLib 4.8 leaves {@code DataTickets.ENTITY} null on held {@code GeoItem} animation passes,
 * which previously prevented {@code COMMAND} from ever playing while charging a trident in hand.
 * Contains zero client-only class references so dedicated servers load it cleanly.
 */
public final class TridentClientAnimBridge {

    private static final ThreadLocal<State> CURRENT = ThreadLocal.withInitial(State::new);

    private TridentClientAnimBridge() {}

    public static void set(boolean charging, boolean swinging, float chargeProgress, boolean awakened) {
        State s = CURRENT.get();
        s.charging = charging;
        s.swinging = swinging;
        s.chargeProgress = chargeProgress;
        s.awakened = awakened;
    }

    public static void clear() {
        State s = CURRENT.get();
        s.charging = false;
        s.swinging = false;
        s.chargeProgress = 0.0F;
        s.awakened = false;
    }

    public static boolean isCharging() {
        return CURRENT.get().charging;
    }

    public static boolean isSwinging() {
        return CURRENT.get().swinging;
    }

    public static float getChargeProgress() {
        return CURRENT.get().chargeProgress;
    }

    public static boolean isAwakened() {
        return CURRENT.get().awakened;
    }

    private static final class State {
        boolean charging;
        boolean swinging;
        float chargeProgress;
        boolean awakened;
    }
}
