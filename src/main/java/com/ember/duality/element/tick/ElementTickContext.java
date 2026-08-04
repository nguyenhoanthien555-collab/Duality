package com.ember.duality.element.tick;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementDefinition;

import net.minecraft.world.entity.LivingEntity;

/**
 * Execution context supplied to {@link ElementBehavior#onTick(ElementTickContext)}.
 */
public record ElementTickContext(
        LivingEntity entity,
        ElementAffliction affliction,
        ElementDefinition definition,
        long currentGameTime,
        int tickCounter
) {
    public ElementTickContext {
        if (entity == null) throw new IllegalArgumentException("Entity cannot be null in ElementTickContext");
        if (affliction == null) throw new IllegalArgumentException("Affliction cannot be null in ElementTickContext");
    }
}
