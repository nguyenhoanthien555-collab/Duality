package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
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
 * Built-in behavior for Wind element: a short-lived catalyst aura that applies a modest movement
 * slow to hostiles. Its elemental interaction is resolved centrally by the Firestorm reaction.
 * Zero-allocation in tick loop when transient modifier is attached.
 */
public final class WindBehavior implements ElementBehavior {

    public static final WindBehavior INSTANCE = new WindBehavior();
    public static final UUID WIND_SPEED_MODIFIER_UUID = UUID.fromString("f931d8e2-895a-4b99-a477-1c6d1d2836bb");

    private WindBehavior() {}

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
        if (entity == null || entity.level().isClientSide() || entity instanceof Player) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;

        double targetSlow = ElementBehavior.scaleByIntensity(-0.10, intensity); // -10% catalyst slow at intensity 1
        AttributeModifier existing = attr.getModifier(WIND_SPEED_MODIFIER_UUID);

        if (existing == null) {
            attr.addTransientModifier(new AttributeModifier(WIND_SPEED_MODIFIER_UUID, "Duality Wind Slow", targetSlow, AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (Double.compare(existing.getAmount(), targetSlow) != 0) {
            attr.removeModifier(WIND_SPEED_MODIFIER_UUID);
            attr.addTransientModifier(new AttributeModifier(WIND_SPEED_MODIFIER_UUID, "Duality Wind Slow", targetSlow, AttributeModifier.Operation.MULTIPLY_BASE));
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
