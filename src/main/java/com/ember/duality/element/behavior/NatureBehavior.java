package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Built-in behavior for Nature element: applies entangle slow and periodic magic damage (DOT) to hostiles,
 * preventing accidental mob healing. Uses a stable transient attribute modifier for movement slow (-10%).
 */
public final class NatureBehavior implements ElementBehavior {

    public static final NatureBehavior INSTANCE = new NatureBehavior();
    public static final UUID NATURE_SLOW_MODIFIER_UUID = UUID.fromString("d34e62a1-9481-4e2b-bb39-389f41029c88");

    private NatureBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        applyModifier(entity);
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        applyModifier(entity);

        int interval = ElementConfig.natureTickInterval != null ? ElementConfig.natureTickInterval.get() : 25;
        if (context.tickCounter() > 0 && context.tickCounter() % interval == 0) {
            float amt = ElementConfig.natureHealAmount != null ? ElementConfig.natureHealAmount.get().floatValue() : 1.0f;
            if (entity instanceof Player) {
                if (entity.getHealth() < entity.getMaxHealth() && amt > 0.0f) {
                    entity.heal(amt);
                    return TickResult.MUTATED;
                }
            } else {
                // Hostile/mob target: deal magic DOT, NEVER heal!
                if (amt > 0.0f) {
                    entity.hurt(entity.damageSources().magic(), amt);
                    return TickResult.MUTATED;
                }
            }
        }

        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        removeModifier(entity);
    }

    private void applyModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide() || entity instanceof Player) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;

        double slowAmount = -0.10; // -10% entangle slow
        AttributeModifier existing = attr.getModifier(NATURE_SLOW_MODIFIER_UUID);

        if (existing == null) {
            attr.addTransientModifier(new AttributeModifier(NATURE_SLOW_MODIFIER_UUID, "Duality Nature Entangle", slowAmount, AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (Double.compare(existing.getAmount(), slowAmount) != 0) {
            attr.removeModifier(NATURE_SLOW_MODIFIER_UUID);
            attr.addTransientModifier(new AttributeModifier(NATURE_SLOW_MODIFIER_UUID, "Duality Nature Entangle", slowAmount, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private void removeModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null && attr.getModifier(NATURE_SLOW_MODIFIER_UUID) != null) {
            attr.removeModifier(NATURE_SLOW_MODIFIER_UUID);
        }
    }
}
