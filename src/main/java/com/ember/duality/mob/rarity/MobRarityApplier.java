package com.ember.duality.mob.rarity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.UUID;

public final class MobRarityApplier {

    private static final UUID HP_MOD = UUID.fromString("a1b2c3d4-1001-4000-8000-000000000001");
    private static final UUID DMG_MOD = UUID.fromString("a1b2c3d4-1001-4000-8000-000000000002");
    private static final UUID SPD_MOD = UUID.fromString("a1b2c3d4-1001-4000-8000-000000000003");
    private static final UUID KB_MOD = UUID.fromString("a1b2c3d4-1001-4000-8000-000000000004");

    public static void apply(LivingEntity entity, MobRarity rarity) {
        if (rarity == MobRarity.COMMON) return;

        applyAttribute(entity, Attributes.MAX_HEALTH, HP_MOD, "Rarity HP", rarity.getHpMult() - 1.0);
        applyAttribute(entity, Attributes.ATTACK_DAMAGE, DMG_MOD, "Rarity DMG", rarity.getDmgMult() - 1.0);
        applyAttribute(entity, Attributes.MOVEMENT_SPEED, SPD_MOD, "Rarity SPD", rarity.getSpeedMult() - 1.0);
        applyAttribute(entity, Attributes.KNOCKBACK_RESISTANCE, KB_MOD, "Rarity KB", rarity.getKbResist() - 1.0);

        entity.setHealth(entity.getMaxHealth());

        updateName(entity, rarity);
    }

    public static void reapplyVisuals(LivingEntity entity, MobRarity rarity) {
        if (rarity == MobRarity.COMMON) return;
        updateName(entity, rarity);
    }

    private static void updateName(LivingEntity entity, MobRarity rarity) {
        MutableComponent prefix = Component.literal("[" + rarity.getDisplayName() + "] ")
                .withStyle(rarity.getColor());
        entity.setCustomName(prefix.append(entity.getType().getDescription()));
        entity.setCustomNameVisible(rarity.isAtLeast(MobRarity.EPIC));
    }

    private static void applyAttribute(LivingEntity entity, net.minecraft.world.entity.ai.attributes.Attribute attr,
                                        UUID id, String name, double multiplier) {
        AttributeInstance instance = entity.getAttribute(attr);
        if (instance == null) return;
        instance.removeModifier(id);
        if (Math.abs(multiplier) > 0.001) {
            instance.addPermanentModifier(new AttributeModifier(id, name, multiplier, operationFor(attr)));
        }
    }

    /**
     * KNOCKBACK_RESISTANCE is additive; everything else here is multiplicative.
     *
     * <p>MULTIPLY_BASE resolves to {@code base + additions} times the amount, and a mob's base knockback
     * resistance is 0 for every vanilla type that is not already immune — so {@code getKbResist() - 1.0}
     * was multiplying nothing. Godlike advertised 1.50 and moved a zombie's resistance from 0.0 to 0.0;
     * the only mobs it could ever have affected were Wardens, Withers and iron golems, whose base is
     * already 1.0 and therefore already capped. The attribute is a 0-1 scalar and ADDITION is what
     * vanilla armour uses for it, which is the same conclusion {@code ResonanceBonuses.addAttr} reached
     * for the identical bug on the player side.
     */
    private static AttributeModifier.Operation operationFor(net.minecraft.world.entity.ai.attributes.Attribute attr) {
        return attr == Attributes.KNOCKBACK_RESISTANCE
                ? AttributeModifier.Operation.ADDITION
                : AttributeModifier.Operation.MULTIPLY_BASE;
    }
}
