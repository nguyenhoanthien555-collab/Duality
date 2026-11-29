package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentCondition;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * Passes on a random roll, letting any effect become a proc without the effect knowing about RNG.
 *
 * <p>Params: {@code chance} — probability in {@code [0,1]} (default 1.0, i.e. always).
 */
public final class ChanceCondition implements EquipmentCondition {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "chance");
    public static final ChanceCondition INSTANCE = new ChanceCondition();

    private ChanceCondition() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean test(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        float chance = params.getFloat("chance", 1.0f);
        if (chance >= 1.0f) return true;
        if (chance <= 0.0f) return false;
        return context.random().nextFloat() < chance;
    }

    @Nonnull
    @Override
    public String describe(@Nonnull EffectParams params) {
        float chance = params.getFloat("chance", 1.0f);
        if (chance >= 1.0f) {
            return "";
        }
        return EffectDescriptions.amount(chance * 100.0f) + "% chance";
    }
}
