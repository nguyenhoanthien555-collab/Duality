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
 * Built-in behavior for Earth element: applies knockback resistance modifier using a stable UUID.
 * Zero-allocation in tick loop when modifier is already attached.
 */
public final class EarthBehavior implements ElementBehavior {

    public static final EarthBehavior INSTANCE = new EarthBehavior();
    public static final UUID EARTH_KNOCKBACK_MODIFIER_UUID = UUID.fromString("b2c5890a-11e4-4d22-92ab-63e843f55099");
    public static final UUID EARTH_ATTACK_SPEED_MODIFIER_UUID = UUID.fromString("c3d6901b-22f5-5e33-a3bc-74f954066100");

    private EarthBehavior() {}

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
        AttributeInstance kbAttr = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            double targetValue = ElementConfig.earthKnockbackResistance != null ? ElementConfig.earthKnockbackResistance.get() : 0.30;
            AttributeModifier existing = kbAttr.getModifier(EARTH_KNOCKBACK_MODIFIER_UUID);

            if (existing == null) {
                kbAttr.addTransientModifier(new AttributeModifier(EARTH_KNOCKBACK_MODIFIER_UUID, "Duality Earth Knockback Resistance", targetValue, AttributeModifier.Operation.ADDITION));
            } else if (Double.compare(existing.getAmount(), targetValue) != 0) {
                kbAttr.removeModifier(EARTH_KNOCKBACK_MODIFIER_UUID);
                kbAttr.addTransientModifier(new AttributeModifier(EARTH_KNOCKBACK_MODIFIER_UUID, "Duality Earth Knockback Resistance", targetValue, AttributeModifier.Operation.ADDITION));
            }
        }

        AttributeInstance atkSpdAttr = entity.getAttribute(Attributes.ATTACK_SPEED);
        if (atkSpdAttr != null) {
            double atkSlow = -0.15; // -15% attack speed
            AttributeModifier existingAtk = atkSpdAttr.getModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID);
            if (existingAtk == null) {
                atkSpdAttr.addTransientModifier(new AttributeModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID, "Duality Earth Heavy Stagger", atkSlow, AttributeModifier.Operation.MULTIPLY_BASE));
            }
        }
    }

    private void removeModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance kbAttr = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null && kbAttr.getModifier(EARTH_KNOCKBACK_MODIFIER_UUID) != null) {
            kbAttr.removeModifier(EARTH_KNOCKBACK_MODIFIER_UUID);
        }
        AttributeInstance atkSpdAttr = entity.getAttribute(Attributes.ATTACK_SPEED);
        if (atkSpdAttr != null && atkSpdAttr.getModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID) != null) {
            atkSpdAttr.removeModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID);
        }
    }
}
