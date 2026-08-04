package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Built-in behavior for Darkness element: marks entity with Corruption state in metadata.
 */
public final class DarknessBehavior implements ElementBehavior {

    public static final DarknessBehavior INSTANCE = new DarknessBehavior();
    public static final String CORRUPT_KEY = "duality:corrupt_marked";

    private DarknessBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (affliction != null && affliction.getMetadata() != null) {
            affliction.getMetadata().putBoolean(CORRUPT_KEY, true);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        if (affliction != null && affliction.getMetadata() != null && affliction.getMetadata().contains(CORRUPT_KEY)) {
            affliction.getMetadata().remove(CORRUPT_KEY);
        }
    }
}
