package com.ember.duality.saber;

/**
 * The charged-slash threshold, in one place. Hold right-click on the saber and vanilla's item-use timer
 * counts the hold for us; this class is the single authority on how long a hold must last to release a
 * charged slash rather than fizzle. Pure arithmetic, no Minecraft types, so the threshold is testable
 * headlessly — the same discipline as {@link SaberAttackState} and {@link SaberComboState}.
 */
public final class SaberChargeState {

    private SaberChargeState() {}

    /**
     * Whether a hold of {@code heldTicks} is long enough to loose a charged slash. Below
     * {@link SaberRules#CHARGE_TICKS} the release fizzles (an incomplete charge does nothing); at or past
     * it the heavy slash fires.
     */
    public static boolean isReleasable(int heldTicks) {
        return heldTicks >= SaberRules.CHARGE_TICKS;
    }
}
