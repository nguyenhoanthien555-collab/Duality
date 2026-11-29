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
 * Increases experience dropped by mobs the wearer kills.
 *
 * <p>Params: {@code value} — bonus as a fraction, e.g. {@code 0.15} for +15% (default 0).
 */
public final class ExperienceBonusEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "experience_bonus");
    public static final ExperienceBonusEffectType INSTANCE = new ExperienceBonusEffectType();

    private ExperienceBonusEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public double contributeMultiplier(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        return context.trigger() == EquipmentTrigger.XP_GAIN ? params.getDouble("value", 0.0) : 0.0;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        double value = effect.params().getDouble("value", 0.0);
        if (Math.abs(value) < 1.0e-6) {
            return List.of();
        }
        String text = EffectDescriptions.percent(value) + " Experience";
        return List.of(value < 0 ? EffectDescriptions.drawback(text) : EffectDescriptions.benefit(text));
    }
}
