package com.ember.duality.element.tick;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementEvents;
import net.minecraft.world.entity.LivingEntity;

/**
 * Pluggable per-element tick and lifecycle behavior interface.
 * Implementations encapsulate specific elemental tick actions without modifying core storage or tick handlers.
 */
public interface ElementBehavior {

    /**
     * Called on each server tick for an active elemental affliction.
     * Return {@link TickResult#PASS} by default.
     */
    default TickResult onTick(ElementTickContext context) {
        return TickResult.PASS;
    }

    /**
     * Called when an elemental affliction of this type is successfully applied to an entity.
     */
    default void onApplied(LivingEntity entity, ElementAffliction affliction) {}

    /**
     * Called when an elemental affliction of this type is removed or expires from an entity.
     */
    default void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {}

    /**
     * Default No-Op ElementBehavior instance used when no custom behavior is registered.
     */
    ElementBehavior NO_OP = new ElementBehavior() {};

    /**
     * Reads an affliction's intensity defensively, for the lifecycle callbacks whose affliction
     * argument is nullable. {@link ElementTickContext} already guarantees a non-null affliction.
     */
    static int intensityOf(ElementAffliction affliction) {
        return affliction == null ? 1 : Math.max(1, affliction.getIntensity());
    }

    /**
     * Scales a behavior's base magnitude by the affliction's intensity.
     *
     * <p>Intensity is what the Element Charm ladder actually sells: every rung adds +1 on top of the
     * skill's own base ({@code ElementCharmTier} +0 through +4, so 1-5 for most skills and 2-6 for
     * Lightning and Void Burst), the charm tooltip quotes it, and it is synced to the client and drawn
     * in the affliction overlay. Until this helper existed no behavior read it, so a Masterwork charm's
     * aura hit exactly as hard as a Basic charm's and the ladder's headline number bought nothing.
     *
     * <p>The curve is deliberately sublinear: {@code base * (1 + 0.25 * (intensity - 1))}, so the five
     * charm rungs land on x1.00 / x1.25 / x1.50 / x1.75 / x2.00 and the maxIntensity ceiling of 10
     * (see {@code ElementRegistry}) tops out at x3.25. Straight linear scaling would have taken a
     * Masterwork fire aura to roughly 120 total burn damage against a Basic charm's 15, which is a
     * rebalance of the whole element system rather than a repair of one dead field.
     *
     * <p>Intended for magnitudes that get worse for the afflicted entity as intensity rises. Values
     * that <em>help</em> the target - Earth's knockback resistance, for one - are deliberately left
     * flat, because scaling them would make higher charm rungs strictly worse to cast.
     */
    static float scaleByIntensity(float base, int intensity) {
        return (float) (base * intensityFactor(intensity));
    }

    /**
     * {@code double} overload of {@link #scaleByIntensity(float, int)}, for attribute modifier amounts.
     */
    static double scaleByIntensity(double base, int intensity) {
        return base * intensityFactor(intensity);
    }

    private static double intensityFactor(int intensity) {
        int clamped = Math.min(Math.max(intensity, 1), 10);
        return 1.0 + 0.25 * (clamped - 1);
    }
}
