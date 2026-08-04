package com.ember.duality.element.tick;

/**
 * Immutable record returned by {@link ElementBehavior#onTick(ElementTickContext)}
 * to signal tick execution outcome, state changes, or forced expiration.
 */
public record TickResult(
        boolean stateChanged,
        boolean shouldExpire,
        boolean cancelDefaultDurationDecrement
) {
    public static final TickResult PASS = new TickResult(false, false, false);
    public static final TickResult MUTATED = new TickResult(true, false, false);
    public static final TickResult EXPIRE = new TickResult(true, true, false);
    public static final TickResult NO_DECREMENT = new TickResult(false, false, true);

    public static TickResult of(boolean stateChanged, boolean shouldExpire, boolean cancelDefaultDurationDecrement) {
        if (!stateChanged && !shouldExpire && !cancelDefaultDurationDecrement) return PASS;
        return new TickResult(stateChanged, shouldExpire, cancelDefaultDurationDecrement);
    }
}
