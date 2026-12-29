package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeMod;

import java.util.UUID;

/**
 * Built-in behavior for Water element: marks entity as Wet/Soaked/Conductive in metadata,
 * clears vanilla fire, opens Aura Vulnerabilities to Fire/Lightning/Ice, dampens outgoing fire
 * damage from soaked attackers, and grants mild swim comfort to players.
 */
public final class WaterBehavior implements ElementBehavior {

    public static final WaterBehavior INSTANCE = new WaterBehavior();
    public static final String WET_KEY = "duality:wet";
    public static final UUID WATER_SWIM_SPEED_MODIFIER_UUID = UUID.fromString("a14c72e9-3b60-4f18-8c2d-95e0b1a47d12");

    private static final double PLAYER_SWIM_COMFORT_BONUS = 0.15;
    public static final float SOAKED_FIRE_DAMPEN_MULTIPLIER = 0.85f;

    private WaterBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (entity != null) {
            entity.clearFire();
            applySwimComfort(entity);
        }
        if (affliction != null && affliction.getMetadata() != null) {
            affliction.getMetadata().putBoolean(WET_KEY, true);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        applySwimComfort(context.entity());
        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        if (affliction != null && affliction.getMetadata() != null && affliction.getMetadata().contains(WET_KEY)) {
            affliction.getMetadata().remove(WET_KEY);
        }
        removeSwimComfort(entity);
    }

    private void applySwimComfort(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide() || !(entity instanceof Player)) return;
        AttributeInstance swimAttr = entity.getAttribute(ForgeMod.SWIM_SPEED.get());
        if (swimAttr == null) return;

        AttributeModifier existing = swimAttr.getModifier(WATER_SWIM_SPEED_MODIFIER_UUID);
        if (existing == null) {
            swimAttr.addTransientModifier(new AttributeModifier(
                    WATER_SWIM_SPEED_MODIFIER_UUID,
                    "Duality Water Swim Comfort",
                    PLAYER_SWIM_COMFORT_BONUS,
                    AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private void removeSwimComfort(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance swimAttr = entity.getAttribute(ForgeMod.SWIM_SPEED.get());
        if (swimAttr != null && swimAttr.getModifier(WATER_SWIM_SPEED_MODIFIER_UUID) != null) {
            swimAttr.removeModifier(WATER_SWIM_SPEED_MODIFIER_UUID);
        }
    }
}
