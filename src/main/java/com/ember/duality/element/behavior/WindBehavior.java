package com.ember.duality.element.behavior;

import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.resistance.WindResistanceManager;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

import java.util.UUID;

/**
 * Built-in behavior for Wind element: a short-lived catalyst aura.
 * <ul>
 *   <li><b>Players &amp; allies:</b> haste/speed bonus driven by {@link ElementConfig#windSpeedBonus}.</li>
 *   <li><b>Hostiles ({@link Enemy}):</b> knockback amplification (no longer an Ice-clone slow).</li>
 *   <li><b>Swirlable auras:</b> applies a gentle {@link WindResistanceManager} shred to other active
 *       non-Wind elemental auras on the target without downgrading stronger reaction shreds.</li>
 * </ul>
 */
public final class WindBehavior implements ElementBehavior {

    public static final WindBehavior INSTANCE = new WindBehavior();
    public static final UUID WIND_SPEED_MODIFIER_UUID = UUID.fromString("f931d8e2-895a-4b99-a477-1c6d1d2836bb");
    private static final float AMBIENT_WIND_RES_REDUCTION = 0.15f;
    private static final int AMBIENT_WIND_RES_DURATION_TICKS = 100;

    private WindBehavior() {}

    /** Knockback amplification fraction applied to Wind-afflicted hostiles. */
    public static double knockbackAmplification(int intensity) {
        return Math.min(0.65, ElementBehavior.scaleByIntensity(0.35, intensity));
    }

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        applyModifier(entity, ElementBehavior.intensityOf(affliction));
        applySwirlResistanceShred(entity);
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

    private void applySwirlResistanceShred(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return;
        for (AfflictionSnapshot active : ElementAPI.getElements(entity)) {
            if (!ElementIds.WIND.equals(active.elementId())) {
                WindResistanceManager.applyReduction(
                        entity, active.elementId(), AMBIENT_WIND_RES_REDUCTION, AMBIENT_WIND_RES_DURATION_TICKS);
            }
        }
    }

    private void applyModifier(LivingEntity entity, int intensity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;

        // Hostiles receive knockback amplification via ElementStatusCombatHandler, never an Ice-clone slow.
        if (entity instanceof Enemy) {
            if (attr.getModifier(WIND_SPEED_MODIFIER_UUID) != null) {
                attr.removeModifier(WIND_SPEED_MODIFIER_UUID);
            }
            return;
        }

        double configured = ElementConfig.windSpeedBonus != null ? ElementConfig.windSpeedBonus.get() : 0.20;
        double bonus = Math.min(0.50, Math.max(0.0, configured));
        AttributeModifier existing = attr.getModifier(WIND_SPEED_MODIFIER_UUID);

        if (existing == null) {
            attr.addTransientModifier(new AttributeModifier(WIND_SPEED_MODIFIER_UUID, "Duality Wind Haste", bonus, AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (Double.compare(existing.getAmount(), bonus) != 0) {
            attr.removeModifier(WIND_SPEED_MODIFIER_UUID);
            attr.addTransientModifier(new AttributeModifier(WIND_SPEED_MODIFIER_UUID, "Duality Wind Haste", bonus, AttributeModifier.Operation.MULTIPLY_BASE));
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
