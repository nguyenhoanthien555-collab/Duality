package com.ember.duality.equipment.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * A condition reference plus the parameters it should be evaluated with.
 *
 * <p>Kept separate from {@link EquipmentCondition} so a single stateless condition implementation
 * (for example {@code duality:chance}) can be reused by many effects at different thresholds.
 */
public record ConditionSpec(@Nonnull ResourceLocation conditionId, @Nonnull EffectParams params) {

    public static ConditionSpec of(@Nonnull ResourceLocation conditionId) {
        return new ConditionSpec(conditionId, EffectParams.EMPTY);
    }

    public static ConditionSpec of(@Nonnull ResourceLocation conditionId, @Nonnull String key, @Nonnull Object value) {
        return new ConditionSpec(conditionId, EffectParams.of(key, value));
    }
}
