package com.ember.duality.equipment.effect;

/**
 * A mutable view of the damage exchange that caused an effect to fire.
 *
 * <p>Exists so effect implementations can scale or add damage without importing Forge event
 * classes. The engine copies the final {@link #amount()} back onto the originating event after all
 * effects for that hit have been dispatched, so ordering between effects is additive-safe.
 */
public final class DamageInteraction {

    private final boolean incoming;
    private final float originalAmount;
    private float amount;

    public DamageInteraction(float amount, boolean incoming) {
        this.originalAmount = amount;
        this.amount = amount;
        this.incoming = incoming;
    }

    /** The damage value as modified so far by this dispatch pass. */
    public float amount() {
        return amount;
    }

    /** The damage value before any equipment effect touched it. */
    public float originalAmount() {
        return originalAmount;
    }

    /** True when the wearer is the victim; false when the wearer is the attacker. */
    public boolean isIncoming() {
        return incoming;
    }

    public void setAmount(float value) {
        this.amount = Math.max(0.0f, value);
    }

    public void multiply(float factor) {
        setAmount(this.amount * factor);
    }

    public void add(float flat) {
        setAmount(this.amount + flat);
    }

    /** True when this pass changed the value, letting the engine skip a redundant event write. */
    public boolean isModified() {
        return Math.abs(amount - originalAmount) > 1.0e-5f;
    }
}
