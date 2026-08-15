package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;

/**
 * Built-in behavior for Fire element: ignites target and applies periodic burn damage.
 */
public final class FireBehavior implements ElementBehavior {

    public static final FireBehavior INSTANCE = new FireBehavior();

    private FireBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (entity != null && !entity.level().isClientSide()) {
            entity.setSecondsOnFire(5);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        int interval = ElementConfig.fireTickInterval != null ? ElementConfig.fireTickInterval.get() : 20;
        if (context.tickCounter() > 0 && context.tickCounter() % interval == 0) {
            float damage = ElementConfig.fireDamage != null ? ElementConfig.fireDamage.get().floatValue() : 1.5f;
            if (damage > 0.0f) {
                entity.hurt(entity.damageSources().inFire(), damage);
                return TickResult.MUTATED;
            }
        }

        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {}
}
