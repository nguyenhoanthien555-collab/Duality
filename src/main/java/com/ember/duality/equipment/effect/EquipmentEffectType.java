package com.ember.duality.equipment.effect;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.function.Consumer;

/**
 * A reusable behaviour implementation. One instance per behaviour kind, shared by every artifact
 * and relic that references it — never one per item.
 *
 * <p>Implementations are stateless: everything item-specific arrives through {@link EffectParams}
 * and {@link EquipmentEffectContext}. This is what keeps the engine closed to modification — a new
 * artifact behaviour is a new type registered at setup, not a new branch in a dispatcher.
 *
 * <p>A type implements the subset of hooks that matches how it is meant to be used. The defaults
 * are inert, so an attribute-only type overrides {@link #collectAttributes} alone and an on-hit
 * type overrides {@link #execute} alone.
 */
public interface EquipmentEffectType {

    /** Stable registry key; must match the id this type is registered under. */
    @Nonnull
    ResourceLocation id();

    /**
     * Runs the behaviour. Called only after the effect's trigger matched, all of its conditions
     * passed, and any declared cooldown had expired.
     *
     * @return true if the effect did something meaningful. Returning false when the effect was a
     *         no-op prevents a declared cooldown from being started, so a missed proc does not
     *         lock the effect out.
     */
    default boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        return false;
    }

    /**
     * Declares passive attribute modifiers for an equipped item. Called on equip and on every
     * re-sync; must be deterministic for a given params bag.
     */
    default void collectAttributes(@Nonnull EffectParams params, @Nonnull Consumer<AttributeContribution> sink) {
        // Non-attribute effects contribute nothing.
    }

    /**
     * Contributes to a summed multiplier for a query-only trigger such as
     * {@link EquipmentTrigger#SKILL_DAMAGE} or {@link EquipmentTrigger#XP_GAIN}.
     *
     * <p>Return {@code 0.0} for no contribution. Contributions from all equipped items are summed,
     * then applied as {@code base * (1 + total)} — matching how vanilla combines MULTIPLY_BASE
     * modifiers, so melee and spell scaling stay intuitively consistent.
     *
     * <p>Implementations must inspect {@code context.trigger()} when they answer more than one
     * query, and must be free of side effects: this runs inside damage resolution.
     */
    default double contributeMultiplier(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        return 0.0;
    }

    /**
     * Tooltip lines this effect contributes, resolved from the effect's own declaration so displayed
     * numbers can never drift from the numbers the engine actually applies.
     *
     * <p>Takes the whole {@link EquipmentEffect} rather than just its params because an accurate
     * line often depends on the trigger — the same {@code damage_scale} params read as a bonus on
     * {@code ATTACK} and as a drawback on {@code DAMAGE_TAKEN}. Condition qualifiers such as
     * "vs Undead" are appended by the tooltip renderer from
     * {@link EquipmentCondition#describe}, so types need not know about them.
     *
     * <p>Returning an empty list means the effect is not self-describing and the item's authored
     * summary covers it.
     */
    @Nonnull
    default List<Component> describe(@Nonnull EquipmentEffect effect) {
        return List.of();
    }
}
