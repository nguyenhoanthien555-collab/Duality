package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

import javax.annotation.Nonnull;

/**
 * Passes when the other entity in a combat exchange is a hostile creature ({@link Enemy}).
 */
public final class HostileAttackerCondition implements EquipmentCondition {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "hostile_attacker");
    public static final HostileAttackerCondition INSTANCE = new HostileAttackerCondition();

    private HostileAttackerCondition() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean test(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        LivingEntity other = context.target();
        return other instanceof Enemy;
    }

    @Nonnull
    @Override
    public String describe(@Nonnull EffectParams params) {
        return "from hostile mobs";
    }
}
