package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Built-in behavior for Nature element: applies periodic health regeneration at configurable tick intervals.
 */
public final class NatureBehavior implements ElementBehavior {

    public static final NatureBehavior INSTANCE = new NatureBehavior();

    private NatureBehavior() {}

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        int interval = ElementConfig.natureTickInterval != null ? ElementConfig.natureTickInterval.get() : 40;
        if (context.tickCounter() > 0 && context.tickCounter() % interval == 0 && entity.getHealth() < entity.getMaxHealth()) {
            float heal = ElementConfig.natureHealAmount != null ? ElementConfig.natureHealAmount.get().floatValue() : 1.0f;
            if (heal > 0.0f) {
                entity.heal(heal);
                return TickResult.MUTATED;
            }
        }

        return TickResult.PASS;
    }

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {}

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {}
}
