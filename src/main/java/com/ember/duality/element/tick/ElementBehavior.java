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
}
