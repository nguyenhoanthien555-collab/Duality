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
 * Passive percentage increase to the wearer's maximum Element Skill mana pool.
 * Reconciled on equipment poll by {@link com.ember.duality.equipment.EquipmentEffectEngine}.
 *
 * <p>Params: {@code value} — fractional bonus, e.g. {@code 0.15} for +15% Max Mana.
 */
public final class MaxManaBonusEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "max_mana_bonus");
    public static final MaxManaBonusEffectType INSTANCE = new MaxManaBonusEffectType();

    private MaxManaBonusEffectType() {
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
        String text = EffectDescriptions.percent(value) + " Max Mana";
        return List.of(value < 0 ? EffectDescriptions.drawback(text) : EffectDescriptions.benefit(text));
    }
}
