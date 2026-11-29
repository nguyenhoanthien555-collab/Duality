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
 * Scales healing the wearer receives.
 *
 * <p>Covers every "-N% Healing received" curse. Applies to all healing regardless of source —
 * natural regeneration, potions, relic procs — because the curse text makes no exception, and the
 * {@code LivingHealEvent} hook it binds to is the one point every heal passes through.
 *
 * <p>Params: {@code value} — modifier as a fraction, e.g. {@code -0.10} for -10% healing received
 * (default 0). Positive values increase healing, which the type supports symmetrically even though
 * the authored content currently only uses the penalty direction.
 */
public final class HealingPenaltyEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "healing_modifier");
    public static final HealingPenaltyEffectType INSTANCE = new HealingPenaltyEffectType();

    private HealingPenaltyEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public double contributeMultiplier(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        return context.trigger() == EquipmentTrigger.HEALING_RECEIVED
                ? params.getDouble("value", 0.0)
                : 0.0;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        double value = effect.params().getDouble("value", 0.0);
        if (Math.abs(value) < 1.0e-6) {
            return List.of();
        }
        String text = EffectDescriptions.percent(value) + " Healing received";
        return List.of(value < 0.0
                ? EffectDescriptions.drawback(text)
                : EffectDescriptions.benefit(text));
    }
}
