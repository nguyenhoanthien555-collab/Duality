package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Extends the duration of harmful debuffs inflicted by the wearer on enemies.
 *
 * <p>Params: {@code value} — fractional bonus, e.g. {@code 0.25} for +25% debuff duration.
 */
public final class DebuffDurationBonusEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "debuff_duration_bonus");
    public static final DebuffDurationBonusEffectType INSTANCE = new DebuffDurationBonusEffectType();

    private DebuffDurationBonusEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public double contributeMultiplier(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        return context.trigger() == EquipmentTrigger.PASSIVE ? params.getDouble("value", 0.0) : 0.0;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        double value = effect.params().getDouble("value", 0.0);
        if (Math.abs(value) < 1.0e-6) {
            return List.of();
        }
        return List.of(EffectDescriptions.benefit(EffectDescriptions.percent(value) + " Debuff Duration"));
    }
}
