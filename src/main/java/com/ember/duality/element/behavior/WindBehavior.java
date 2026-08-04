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
 * Built-in behavior for Wind element: applies movement speed bonus modifier using a stable UUID.
 * Zero-allocation in tick loop when modifier is already attached.
 */
public final class WindBehavior implements ElementBehavior {

    public static final WindBehavior INSTANCE = new WindBehavior();
    public static final UUID WIND_SPEED_MODIFIER_UUID = UUID.fromString("f931d8e2-895a-4b99-a477-1c6d1d2836bb");

    private WindBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        applyModifier(entity);
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        applyModifier(context.entity());
        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        removeModifier(entity);
    }

    private void applyModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;

        double targetBonus = ElementConfig.windSpeedBonus != null ? ElementConfig.windSpeedBonus.get() : 0.20;
        AttributeModifier existing = attr.getModifier(WIND_SPEED_MODIFIER_UUID);

        if (existing == null) {
            attr.addTransientModifier(new AttributeModifier(WIND_SPEED_MODIFIER_UUID, "Duality Wind Speed", targetBonus, AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (Double.compare(existing.getAmount(), targetBonus) != 0) {
            attr.removeModifier(WIND_SPEED_MODIFIER_UUID);
            attr.addTransientModifier(new AttributeModifier(WIND_SPEED_MODIFIER_UUID, "Duality Wind Speed", targetBonus, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private void removeModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr != null && attr.getModifier(WIND_SPEED_MODIFIER_UUID) != null) {
            attr.removeModifier(WIND_SPEED_MODIFIER_UUID);
        }
    }
}
