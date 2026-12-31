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
 * Passive flat increase to the wearer's maximum Element Skill mana pool (e.g. +50 Max Mana).
 * Reconciled on equipment poll by {@link com.ember.duality.equipment.EquipmentEffectEngine}.
 */
public final class FlatMaxManaBonusEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "flat_max_mana_bonus");
    public static final FlatMaxManaBonusEffectType INSTANCE = new FlatMaxManaBonusEffectType();

    private FlatMaxManaBonusEffectType() {}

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
        if (Math.abs(value) < 1.0e-6) return List.of();
        String text = (value > 0 ? "+" : "") + Math.round(value) + " Max Mana";
        return List.of(value < 0 ? EffectDescriptions.drawback(text) : EffectDescriptions.benefit(text));
    }
}
