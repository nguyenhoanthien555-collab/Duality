package com.ember.duality.equipment.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;

/**
 * A reusable, registry-backed predicate that gates whether an {@link EquipmentEffect} fires.
 *
 * <p>Conditions exist so content can express "on hit, but only against undead" or "on hit, 20% of
 * the time" without the engine growing a branch per artifact. Implementations are stateless
 * singletons; all per-use data arrives through {@link EffectParams}.
 */
public interface EquipmentCondition {

    /** Stable registry key. Must match the id this condition is registered under. */
    @Nonnull
    ResourceLocation id();

    /**
     * @param context the dispatch context; {@code context.target()} may be null depending on trigger
     * @param params  the parameters declared alongside this condition by the content author
     * @return true when the owning effect is allowed to run
     */
    boolean test(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params);

    /**
     * Short qualifier appended to the owning effect's tooltip line, such as {@code vs Undead} or
     * {@code 20% chance}. Returning empty leaves the line unqualified.
     *
     * <p>Keeping this on the condition rather than on the effect type is what lets a gate be reused:
     * adding a new condition never requires editing the types it can gate.
     */
    @Nonnull
    default String describe(@Nonnull EffectParams params) {
        return "";
    }
}
