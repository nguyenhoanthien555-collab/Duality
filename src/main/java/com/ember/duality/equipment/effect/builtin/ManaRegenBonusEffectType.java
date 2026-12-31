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
import java.util.Locale;

/**
 * Passive flat increase to mana regeneration rate in mana per second (e.g. +1.5/s).
 * Converted to per-tick by {@link com.ember.duality.equipment.EquipmentEffectEngine}.
 */
public final class ManaRegenBonusEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "mana_regen_bonus");
    public static final ManaRegenBonusEffectType INSTANCE = new ManaRegenBonusEffectType();

    private ManaRegenBonusEffectType() {}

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
        String text = String.format(Locale.ROOT, "%+.1f/s Mana Regen", value);
        return List.of(value < 0 ? EffectDescriptions.drawback(text) : EffectDescriptions.benefit(text));
    }
}
