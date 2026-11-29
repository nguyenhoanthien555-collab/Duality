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
 * Built-in behavior for Darkness element: applies Wither I, -15% armor shred, and periodic entropy damage.
 * Uses a stable transient attribute modifier for armor shred.
 */
public final class DarknessBehavior implements ElementBehavior {

    public static final DarknessBehavior INSTANCE = new DarknessBehavior();
    public static final String CORRUPT_KEY = "duality:corrupt_marked";
    public static final UUID DARKNESS_ARMOR_MODIFIER_UUID = UUID.fromString("e57f12a9-08b2-4d51-9f7a-821b01c349d6");

    private DarknessBehavior() {}

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (entity == null) return;
        if (affliction != null && affliction.getMetadata() != null) {
            affliction.getMetadata().putBoolean(CORRUPT_KEY, true);
        }

        if (!entity.level().isClientSide() && !(entity instanceof Player)) {
            applyArmorShred(entity, ElementBehavior.intensityOf(affliction));
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        int intensity = context.affliction().getIntensity();
        applyArmorShred(entity, intensity);

        if (context.tickCounter() > 0 && context.tickCounter() % 20 == 0) {
            entity.hurt(entity.damageSources().wither(), ElementBehavior.scaleByIntensity(1.0f, intensity));
            return TickResult.MUTATED;
        }

        return TickResult.PASS;
    }

    @Override
    public void onRemoved(LivingEntity entity, ElementAffliction affliction, ElementEvents.RemovalReason reason) {
        if (affliction != null && affliction.getMetadata() != null && affliction.getMetadata().contains(CORRUPT_KEY)) {
            affliction.getMetadata().remove(CORRUPT_KEY);
        }
        removeArmorShred(entity);
    }

    private void applyArmorShred(LivingEntity entity, int intensity) {
        if (entity == null || entity.level().isClientSide() || entity instanceof Player) return;
        AttributeInstance attr = entity.getAttribute(Attributes.ARMOR);
        if (attr == null) return;

        double shredAmount = ElementBehavior.scaleByIntensity(-0.15, intensity); // -15% armor at intensity 1
        AttributeModifier existing = attr.getModifier(DARKNESS_ARMOR_MODIFIER_UUID);

        if (existing == null) {
            attr.addTransientModifier(new AttributeModifier(DARKNESS_ARMOR_MODIFIER_UUID, "Duality Darkness Armor Shred", shredAmount, AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (Double.compare(existing.getAmount(), shredAmount) != 0) {
            attr.removeModifier(DARKNESS_ARMOR_MODIFIER_UUID);
            attr.addTransientModifier(new AttributeModifier(DARKNESS_ARMOR_MODIFIER_UUID, "Duality Darkness Armor Shred", shredAmount, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private void removeArmorShred(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.ARMOR);
        if (attr != null && attr.getModifier(DARKNESS_ARMOR_MODIFIER_UUID) != null) {
            attr.removeModifier(DARKNESS_ARMOR_MODIFIER_UUID);
        }
    }
}
