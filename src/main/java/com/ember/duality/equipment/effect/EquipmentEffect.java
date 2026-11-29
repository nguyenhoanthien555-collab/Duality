package com.ember.duality.equipment.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * One declared behaviour on an artifact or relic: a reference to an {@link EquipmentEffectType},
 * the parameters it runs with, the trigger it binds to, and the conditions that gate it.
 *
 * <p>This is the unit that {@code ArtifactProfile} and {@code RelicProfile} carry. Content authors
 * compose these; they do not write engine code. Instances are immutable and shared across all
 * players wearing the item.
 */
public final class EquipmentEffect {

    private final ResourceLocation typeId;
    private final EquipmentTrigger trigger;
    private final EffectParams params;
    private final List<ConditionSpec> conditions;
    private final int cooldownTicks;
    private final String descriptionKey;
    private final boolean silent;

    private EquipmentEffect(Builder builder) {
        this.typeId = builder.typeId;
        this.trigger = builder.trigger;
        this.params = builder.resolveParams();
        this.conditions = List.copyOf(builder.conditions);
        this.cooldownTicks = builder.cooldownTicks;
        this.descriptionKey = builder.descriptionKey;
        this.silent = builder.silent;
    }

    public static Builder builder(@Nonnull ResourceLocation typeId) {
        return new Builder(typeId);
    }

    @Nonnull
    public ResourceLocation typeId() {
        return typeId;
    }

    @Nonnull
    public EquipmentTrigger trigger() {
        return trigger;
    }

    @Nonnull
    public EffectParams params() {
        return params;
    }

    @Nonnull
    public List<ConditionSpec> conditions() {
        return conditions;
    }

    /** Zero means no cooldown; otherwise the engine enforces this per player, per effect. */
    public int cooldownTicks() {
        return cooldownTicks;
    }

    /**
     * Optional translation key describing this effect in tooltips. Empty means the effect is
     * silent and the item's own tooltip lines cover it.
     */
    @Nonnull
    public String descriptionKey() {
        return descriptionKey;
    }

    public boolean hasDescription() {
        return !descriptionKey.isEmpty();
    }

    /**
     * Whether this effect contributes no tooltip line of its own.
     *
     * <p>Distinct from {@link #hasDescription}, which substitutes wording. Silent means the item
     * already states this behaviour elsewhere on the tooltip — a curse line, or a companion effect
     * that describes the pair — so letting the type describe itself as well would print the same
     * mechanic twice.
     */
    public boolean isSilent() {
        return silent;
    }

    @Override
    public String toString() {
        return "EquipmentEffect[" + typeId + " on " + trigger + " " + params + "]";
    }

    public static final class Builder {
        private final ResourceLocation typeId;
        private final EffectParams.Builder paramBuilder = EffectParams.builder();
        private final List<ConditionSpec> conditions = new ArrayList<>(2);
        private EquipmentTrigger trigger = EquipmentTrigger.PASSIVE;
        private EffectParams explicitParams = null;
        private int cooldownTicks = 0;
        private String descriptionKey = "";
        private boolean silent = false;

        private Builder(@Nonnull ResourceLocation typeId) {
            this.typeId = typeId;
        }

        public Builder trigger(@Nonnull EquipmentTrigger trigger) {
            this.trigger = trigger;
            return this;
        }

        /** Replaces all accumulated params with a pre-built bag. */
        public Builder params(@Nonnull EffectParams params) {
            this.explicitParams = params;
            return this;
        }

        /** Accumulates a single param. Repeated calls build up one bag; last write wins per key. */
        public Builder param(@Nonnull String key, @Nonnull Object value) {
            paramBuilder.put(key, value);
            this.explicitParams = null;
            return this;
        }

        public Builder condition(@Nonnull ConditionSpec spec) {
            this.conditions.add(spec);
            return this;
        }

        public Builder condition(@Nonnull ResourceLocation conditionId) {
            return condition(ConditionSpec.of(conditionId));
        }

        public Builder condition(@Nonnull ResourceLocation conditionId, @Nonnull String key, @Nonnull Object value) {
            return condition(ConditionSpec.of(conditionId, key, value));
        }

        public Builder cooldownTicks(int ticks) {
            this.cooldownTicks = Math.max(0, ticks);
            return this;
        }

        public Builder descriptionKey(@Nonnull String key) {
            this.descriptionKey = key;
            return this;
        }

        /** Suppresses this effect's generated tooltip line. See {@link EquipmentEffect#isSilent()}. */
        public Builder silent() {
            this.silent = true;
            return this;
        }

        EffectParams resolveParams() {
            return explicitParams != null ? explicitParams : paramBuilder.build();
        }

        public EquipmentEffect build() {
            return new EquipmentEffect(this);
        }
    }
}
