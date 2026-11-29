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
        applyModifier(entity, ElementBehavior.intensityOf(affliction));
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        applyModifier(context.entity(), context.affliction().getIntensity());
        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        removeModifier(entity);
    }

    private void applyModifier(LivingEntity entity, int intensity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance kbAttr = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            // Left flat on purpose. This one is granted TO the afflicted entity, so scaling it with
            // intensity would make a Masterwork Earth charm harder to fight than a Basic one.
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
            double atkSlow = ElementBehavior.scaleByIntensity(-0.15, intensity); // -15% attack speed at intensity 1
            AttributeModifier existingAtk = atkSpdAttr.getModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID);
            if (existingAtk == null) {
                atkSpdAttr.addTransientModifier(new AttributeModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID, "Duality Earth Heavy Stagger", atkSlow, AttributeModifier.Operation.MULTIPLY_BASE));
            } else if (Double.compare(existingAtk.getAmount(), atkSlow) != 0) {
                // The knockback branch above always reconciled a changed amount; this one never did.
                // Harmless while the value was a hardcoded constant, wrong the moment it varies by rung:
                // re-applying Earth at a higher intensity would have kept the first cast's stagger.
                atkSpdAttr.removeModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID);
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
