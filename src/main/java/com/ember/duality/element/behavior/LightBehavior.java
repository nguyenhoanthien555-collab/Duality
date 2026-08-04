package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Built-in behavior for Light element: marks entity with Holy state in metadata.
 */
public final class LightBehavior implements ElementBehavior {

    public static final LightBehavior INSTANCE = new LightBehavior();
    public static final String HOLY_KEY = "duality:holy_marked";

    private LightBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (affliction != null && affliction.getMetadata() != null) {
            affliction.getMetadata().putBoolean(HOLY_KEY, true);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        if (affliction != null && affliction.getMetadata() != null && affliction.getMetadata().contains(HOLY_KEY)) {
            affliction.getMetadata().remove(HOLY_KEY);
        }
    }
}
