package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Built-in behavior for Lightning element: applies periodic shock damage at configurable tick intervals.
 */
public final class LightningBehavior implements ElementBehavior {

    public static final LightningBehavior INSTANCE = new LightningBehavior();

    private LightningBehavior() {}

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        int interval = ElementConfig.lightningTickInterval != null ? ElementConfig.lightningTickInterval.get() : 20;
        if (context.tickCounter() > 0 && context.tickCounter() % interval == 0) {
            float damage = ElementConfig.lightningDamage != null ? ElementConfig.lightningDamage.get().floatValue() : 1.5f;
            damage = ElementBehavior.scaleByIntensity(damage, context.affliction().getIntensity());
            if (damage > 0.0f) {
                entity.hurt(entity.damageSources().magic(), damage);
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
