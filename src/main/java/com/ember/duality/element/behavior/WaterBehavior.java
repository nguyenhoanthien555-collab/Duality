package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Built-in behavior for Water element: marks entity as Wet in metadata.
 */
public final class WaterBehavior implements ElementBehavior {

    public static final WaterBehavior INSTANCE = new WaterBehavior();
    public static final String WET_KEY = "duality:wet";

    private WaterBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (entity != null) {
            entity.clearFire();
        }
        if (affliction != null && affliction.getMetadata() != null) {
            affliction.getMetadata().putBoolean(WET_KEY, true);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        if (affliction != null && affliction.getMetadata() != null && affliction.getMetadata().contains(WET_KEY)) {
            affliction.getMetadata().remove(WET_KEY);
        }
    }
}
