package com.ember.duality.element.behavior;

import com.ember.duality.element.ElementAffliction;
import com.ember.duality.element.ElementEvents;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.tick.ElementBehavior;
import com.ember.duality.element.tick.ElementDamageHelper;
import com.ember.duality.element.tick.ElementTickContext;
import com.ember.duality.element.tick.TickResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Built-in behavior for Darkness element: stacks up to 5 applying hybrid flat (-2.0+) and percentage
 * armor shred consistently across hostiles and players (never passive villagers/pets), subtle healing
 * cut, and capped periodic entropy damage.
 */
public final class DarknessBehavior implements ElementBehavior {

    public static final DarknessBehavior INSTANCE = new DarknessBehavior();
    public static final String CORRUPT_KEY = "duality:corrupt_marked";
    public static final UUID DARKNESS_ARMOR_MODIFIER_UUID = UUID.fromString("e57f12a9-08b2-4d51-9f7a-821b01c349d6");
    public static final UUID DARKNESS_FLAT_ARMOR_MODIFIER_UUID = UUID.fromString("f68023ba-19c3-4e62-808b-932c12d45ae7");

    private static final float MAX_DOT_DAMAGE = 6.0f;

    private DarknessBehavior() {}

    /** Fraction of incoming healing suppressed while afflicted by Darkness stacks. */
    public static float healingReduction(int stacks) {
        if (stacks <= 0) return 0.0f;
        return Math.min(0.50f, 0.15f + 0.07f * (stacks - 1));
    }

    @Override
    public void onApplied(LivingEntity entity, ElementAffliction affliction) {
        if (entity == null) return;
        if (affliction != null && affliction.getMetadata() != null) {
            affliction.getMetadata().putBoolean(CORRUPT_KEY, true);
        }

        if (!entity.level().isClientSide()) {
            int stacks = affliction != null ? Math.max(1, affliction.getStackCount()) : 1;
            applyArmorShred(entity, ElementBehavior.intensityOf(affliction), stacks);
        }
    }

    @Override
    public TickResult onTick(ElementTickContext context) {
        LivingEntity entity = context.entity();
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) {
            return TickResult.PASS;
        }

        int intensity = context.affliction().getIntensity();
        int stacks = Math.max(1, context.affliction().getStackCount());
        applyArmorShred(entity, intensity, stacks);

        if (context.tickCounter() > 0 && context.tickCounter() % 20 == 0) {
            float stackFactor = 1.0f + 0.15f * (Math.min(stacks, 5) - 1);
            float damage = Math.min(MAX_DOT_DAMAGE, ElementBehavior.scaleByIntensity(1.0f, intensity) * stackFactor);
            if (ElementDamageHelper.dealElementDot(
                    entity, ElementIds.DARKNESS, damage, context.affliction().getSource(),
                    entity.damageSources().wither())) {
                return TickResult.MUTATED;
            }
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

    private void applyArmorShred(LivingEntity entity, int intensity, int stacks) {
        if (entity == null || entity.level().isClientSide()) return;
        if (!(entity instanceof Enemy) && !(entity instanceof Player)) return;
        AttributeInstance attr = entity.getAttribute(Attributes.ARMOR);
        if (attr == null) return;

        int clampedStacks = Math.min(Math.max(1, stacks), 5);
        double pctShred = Math.max(-0.60,
                ElementBehavior.scaleByIntensity(-0.10, intensity) * (1.0 + 0.15 * (clampedStacks - 1)));
        double flatShred = Math.max(-8.0, -2.0 - 0.75 * (clampedStacks - 1));

        reconcile(attr, DARKNESS_ARMOR_MODIFIER_UUID, "Duality Darkness Armor Shred %",
                pctShred, AttributeModifier.Operation.MULTIPLY_BASE);
        reconcile(attr, DARKNESS_FLAT_ARMOR_MODIFIER_UUID, "Duality Darkness Armor Shred Flat",
                flatShred, AttributeModifier.Operation.ADDITION);
    }

    private static void reconcile(AttributeInstance attr, UUID uuid, String name,
                                  double amount, AttributeModifier.Operation op) {
        AttributeModifier existing = attr.getModifier(uuid);
        if (existing == null) {
            attr.addTransientModifier(new AttributeModifier(uuid, name, amount, op));
        } else if (Double.compare(existing.getAmount(), amount) != 0) {
            attr.removeModifier(uuid);
            attr.addTransientModifier(new AttributeModifier(uuid, name, amount, op));
        }
    }

    private void removeArmorShred(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        AttributeInstance attr = entity.getAttribute(Attributes.ARMOR);
        if (attr == null) return;
        if (attr.getModifier(DARKNESS_ARMOR_MODIFIER_UUID) != null) {
            attr.removeModifier(DARKNESS_ARMOR_MODIFIER_UUID);
        }
        if (attr.getModifier(DARKNESS_FLAT_ARMOR_MODIFIER_UUID) != null) {
            attr.removeModifier(DARKNESS_FLAT_ARMOR_MODIFIER_UUID);
        }
    }
}
