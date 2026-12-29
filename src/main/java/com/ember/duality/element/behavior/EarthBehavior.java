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
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Built-in behavior for Earth element: splits ally/player vs hostile identity.
 * <ul>
 *   <li><b>Allies &amp; players:</b> knockback resistance (Left flat on purpose) + minor armor poise,
 *       with no attack-speed penalty.</li>
 *   <li><b>Hostiles ({@link Enemy}):</b> gravity pull-down when airborne, extra knockback vulnerability,
 *       and poise-break attack-damage weakness (never gifting knockback resistance to enemies).</li>
 * </ul>
 */
public final class EarthBehavior implements ElementBehavior {

    public static final EarthBehavior INSTANCE = new EarthBehavior();
    public static final UUID EARTH_KNOCKBACK_MODIFIER_UUID = UUID.fromString("b2c5890a-11e4-4d22-92ab-63e843f55099");
    /** Retained for modifier-UUID invariant checks; no longer applied (replaced by poise-break on hostiles). */
    public static final UUID EARTH_ATTACK_SPEED_MODIFIER_UUID = UUID.fromString("c3d6901b-22f5-5e33-a3bc-74f954066100");
    public static final UUID EARTH_POISE_ARMOR_MODIFIER_UUID = UUID.fromString("d4e7012c-33a6-4f44-b4cd-85a065177211");
    public static final UUID EARTH_POISE_DAMAGE_MODIFIER_UUID = UUID.fromString("e5f8123d-44b7-4a55-95de-96b176288322");

    private static final double ALLY_POISE_ARMOR = 2.0;

    private EarthBehavior() {}

    /** Extra knockback multiplier fraction suffered by Earth-afflicted hostiles. */
    public static double knockbackVulnerability(int intensity) {
        return Math.min(0.50, ElementBehavior.scaleByIntensity(0.20, intensity));
    }

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        applyModifier(entity, ElementBehavior.intensityOf(affliction));
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        int intensity = context.affliction().getIntensity();
        applyModifier(entity, intensity);

        // Hostile gravity drag: curbs jumping/knock-up on Earth-weighted enemies.
        if (entity instanceof Enemy && !entity.level().isClientSide() && entity.isAlive()
                && !entity.onGround() && !entity.isInWater()) {
            Vec3 vel = entity.getDeltaMovement();
            if (vel.y > -0.8) {
                double pull = Math.min(0.08, ElementBehavior.scaleByIntensity(0.03, intensity));
                entity.setDeltaMovement(vel.x, vel.y - pull, vel.z);
                entity.hurtMarked = true;
            }
        }
        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        removeModifier(entity);
    }

    private void applyModifier(LivingEntity entity, int intensity) {
        if (entity == null || entity.level().isClientSide()) return;

        // Clear deprecated attack-speed penalty if present from an older save/version.
        AttributeInstance atkSpdAttr = entity.getAttribute(Attributes.ATTACK_SPEED);
        if (atkSpdAttr != null && atkSpdAttr.getModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID) != null) {
            atkSpdAttr.removeModifier(EARTH_ATTACK_SPEED_MODIFIER_UUID);
        }

        if (entity instanceof Enemy) {
            removeAttr(entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE), EARTH_KNOCKBACK_MODIFIER_UUID);
            removeAttr(entity.getAttribute(Attributes.ARMOR), EARTH_POISE_ARMOR_MODIFIER_UUID);

            AttributeInstance dmgAttr = entity.getAttribute(Attributes.ATTACK_DAMAGE);
            if (dmgAttr != null) {
                double weakness = Math.max(-0.30, ElementBehavior.scaleByIntensity(-0.08, intensity));
                AttributeModifier existingDmg = dmgAttr.getModifier(EARTH_POISE_DAMAGE_MODIFIER_UUID);
                if (existingDmg == null) {
                    dmgAttr.addTransientModifier(new AttributeModifier(EARTH_POISE_DAMAGE_MODIFIER_UUID, "Duality Earth Poise Break", weakness, AttributeModifier.Operation.MULTIPLY_BASE));
                } else if (Double.compare(existingDmg.getAmount(), weakness) != 0) {
                    dmgAttr.removeModifier(EARTH_POISE_DAMAGE_MODIFIER_UUID);
                    dmgAttr.addTransientModifier(new AttributeModifier(EARTH_POISE_DAMAGE_MODIFIER_UUID, "Duality Earth Poise Break", weakness, AttributeModifier.Operation.MULTIPLY_BASE));
                }
            }
            return;
        }

        removeAttr(entity.getAttribute(Attributes.ATTACK_DAMAGE), EARTH_POISE_DAMAGE_MODIFIER_UUID);

        AttributeInstance kbAttr = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            // Left flat on purpose. This one is granted TO allies/players, keeping poise predictable.
            double targetValue = ElementConfig.earthKnockbackResistance != null ? ElementConfig.earthKnockbackResistance.get() : 0.30;
            AttributeModifier existing = kbAttr.getModifier(EARTH_KNOCKBACK_MODIFIER_UUID);

            if (existing == null) {
                kbAttr.addTransientModifier(new AttributeModifier(EARTH_KNOCKBACK_MODIFIER_UUID, "Duality Earth Knockback Resistance", targetValue, AttributeModifier.Operation.ADDITION));
            } else if (Double.compare(existing.getAmount(), targetValue) != 0) {
                kbAttr.removeModifier(EARTH_KNOCKBACK_MODIFIER_UUID);
                kbAttr.addTransientModifier(new AttributeModifier(EARTH_KNOCKBACK_MODIFIER_UUID, "Duality Earth Knockback Resistance", targetValue, AttributeModifier.Operation.ADDITION));
            }
        }

        AttributeInstance armorAttr = entity.getAttribute(Attributes.ARMOR);
        if (armorAttr != null && armorAttr.getModifier(EARTH_POISE_ARMOR_MODIFIER_UUID) == null) {
            armorAttr.addTransientModifier(new AttributeModifier(EARTH_POISE_ARMOR_MODIFIER_UUID, "Duality Earth Armor Poise", ALLY_POISE_ARMOR, AttributeModifier.Operation.ADDITION));
        }
    }

    private void removeModifier(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        removeAttr(entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE), EARTH_KNOCKBACK_MODIFIER_UUID);
        removeAttr(entity.getAttribute(Attributes.ATTACK_SPEED), EARTH_ATTACK_SPEED_MODIFIER_UUID);
        removeAttr(entity.getAttribute(Attributes.ARMOR), EARTH_POISE_ARMOR_MODIFIER_UUID);
        removeAttr(entity.getAttribute(Attributes.ATTACK_DAMAGE), EARTH_POISE_DAMAGE_MODIFIER_UUID);
    }

    private static void removeAttr(AttributeInstance attr, UUID uuid) {
        if (attr != null && attr.getModifier(uuid) != null) {
            attr.removeModifier(uuid);
        }
    }
}
