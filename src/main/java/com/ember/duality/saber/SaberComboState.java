package com.ember.duality.saber;

/**
 * The Secret Saber's combo counter, tick by tick — the single authority on when a wielder's flurry has
 * reached the beam finisher. Like {@link SaberAttackState} it is pure tick arithmetic with no Minecraft
 * types, so the whole contract can be driven headlessly: {@code registerSwing} at each swing's start, then
 * {@link #isFinisher()} asks whether that swing is the fifth of an unbroken combo.
 *
 * <p>Swings are counted as <em>performed</em>, not as landed hits — a swing at empty air still advances the
 * combo, matching the trigger model in {@link SaberCombat#beginSwing} where a hit and an air swing are the
 * same swing. A swing that begins more than {@link SaberRules#COMBO_WINDOW_TICKS} after the previous one
 * restarts the count at one: the finisher is earned by a sustained flurry, not by five swings spread across
 * a fight.
 */
public final class SaberComboState {

    private int count;
    private long lastSwingTick;
    private boolean hasSwing;

    private SaberComboState() {
        this.count = 0;
        this.lastSwingTick = 0L;
        this.hasSwing = false;
    }

    /** A wielder's combo before their first swing: count zero, no finisher. */
    public static SaberComboState fresh() {
        return new SaberComboState();
    }

    /**
     * Records a swing begun at {@code now}. Increments the count if this swing falls inside
     * {@link SaberRules#COMBO_WINDOW_TICKS} of the previous one; otherwise the combo lapsed and this swing
     * is the first of a new one.
     */
    public void registerSwing(long now) {
        if (hasSwing && count > 0 && now - lastSwingTick <= SaberRules.COMBO_WINDOW_TICKS) {
            count++;
        } else {
            count = 1;
        }
        lastSwingTick = now;
        hasSwing = true;
    }

    /** The current unbroken-combo length. */
    public int count() {
        return count;
    }

    /** The game tick the most recent swing began on; meaningful only once {@link #count()} > 0. */
    public long lastSwingTick() {
        return lastSwingTick;
    }

    /** Whether the current swing count has reached the beam finisher ({@link SaberRules#COMBO_FINISHER_COUNT}). */
    public boolean isFinisher() {
        return count >= SaberRules.COMBO_FINISHER_COUNT;
    }

    /**
     * Clears the count after the finisher has fired, so the next swing opens a fresh combo. The last-swing
     * tick is kept so the immediate next swing is still judged for its window against this one — starting a
     * new combo, not extending the spent one.
     */
    public void resetAfterFinisher() {
        count = 0;
    }
}
