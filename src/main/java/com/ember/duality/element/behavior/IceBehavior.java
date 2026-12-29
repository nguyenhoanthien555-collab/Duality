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

import java.util.UUID;

/**
 * Built-in behavior for Ice element: stacks up to 5 applying clamped movement slow (never below
 * {@code -0.75} {@code MULTIPLY_BASE}) and Chill/Brittle vulnerability to direct physical/projectile hits.
 * Zero-allocation in tick loop when modifier is already attached.
 */
public final class IceBehavior implements ElementBehavior {

    public static final IceBehavior INSTANCE = new IceBehavior();
    public static final UUID ICE_SLOW_MODIFIER_UUID = UUID.fromString("6a117b18-472d-4c31-8f5b-9d5d852a4601");
    public static final double MIN_ICE_SLOW_MULTIPLIER = -0.75;

    private IceBehavior() {}

    /** Bonus physical/shatter damage fraction inflicted on a Brittle (Ice-afflicted) target. */
    public static float brittleBonus(int stacks) {
        if (stacks <= 0) return 0.0f;
        return Math.min(0.20f, 0.04f * stacks);
    }

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        int stacks = affliction != null ? Math.max(1, affliction.getStackCount()) : 1;
        applyModifier(entity, ElementBehavior.intensityOf(affliction), stacks);
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        applyModifier(context.entity(), context.affliction().getIntensity(),
                Math.max(1, context.affliction().getStackCount()));
        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        removeModifier(entity);
    }

    private void applyModifier(LivingEntity entity, int intensity, int stacks) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;

        double configured = ElementConfig.iceSlowAmount != null ? ElementConfig.iceSlowAmount.get() : -0.20;
        double stackFactor = 1.0 + 0.10 * (Math.min(Math.max(1, stacks), 5) - 1);
        double targetSlow = Math.max(MIN_ICE_SLOW_MULTIPLIER,
                ElementBehavior.scaleByIntensity(configured, intensity) * stackFactor);
        AttributeModifier existing = attr.getModifier(ICE_SLOW_MODIFIER_UUID);

        if (existing == null) {
            attr.addTransientModifier(new AttributeModifier(ICE_SLOW_MODIFIER_UUID, "Duality Ice Slow", targetSlow, AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (Double.compare(existing.getAmount(), targetSlow) != 0) {
            attr.removeModifier(ICE_SLOW_MODIFIER_UUID);
            attr.addTransientModifier(new AttributeModifier(ICE_SLOW_MODIFIER_UUID, "Duality Ice Slow", targetSlow, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private void removeModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null && attr.getModifier(ICE_SLOW_MODIFIER_UUID) != null) {
            attr.removeModifier(ICE_SLOW_MODIFIER_UUID);
        }
    }
}
