package com.ember.duality.equipment.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable, typed parameter bag handed to an {@link EquipmentEffectType} at execution time.
 *
 * <p>Exists so effect behaviour can be authored as data rather than as Java constants: an
 * {@code ignite} type reads {@code seconds}, a {@code mob_effect} type reads {@code effect},
 * {@code duration} and {@code amplifier}. Every accessor takes an explicit fallback, so a missing
 * or mistyped key degrades to a documented default instead of throwing during combat.
 */
public final class EffectParams {

    public static final EffectParams EMPTY = new EffectParams(Collections.emptyMap());

    private final Map<String, Object> values;

    private EffectParams(@Nonnull Map<String, Object> values) {
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Convenience for the overwhelmingly common single-value case. */
    public static EffectParams of(@Nonnull String key, @Nonnull Object value) {
        return builder().put(key, value).build();
    }

    public boolean has(@Nonnull String key) {
        return values.containsKey(key);
    }

    public double getDouble(@Nonnull String key, double fallback) {
        Object v = values.get(key);
        return v instanceof Number n ? n.doubleValue() : fallback;
    }

    public int getInt(@Nonnull String key, int fallback) {
        Object v = values.get(key);
        return v instanceof Number n ? n.intValue() : fallback;
    }

    public float getFloat(@Nonnull String key, float fallback) {
        Object v = values.get(key);
        return v instanceof Number n ? n.floatValue() : fallback;
    }

    public boolean getBoolean(@Nonnull String key, boolean fallback) {
        Object v = values.get(key);
        return v instanceof Boolean b ? b : fallback;
    }

    @Nonnull
    public String getString(@Nonnull String key, @Nonnull String fallback) {
        Object v = values.get(key);
        return v instanceof String s ? s : fallback;
    }

    /** Returns the value as a ResourceLocation, or null when absent or unparseable. */
    @Nullable
    public ResourceLocation getId(@Nonnull String key) {
        Object v = values.get(key);
        if (v instanceof ResourceLocation rl) return rl;
        if (v instanceof String s) return ResourceLocation.tryParse(s);
        return null;
    }

    @Override
    public String toString() {
        return "EffectParams" + values;
    }

    public static final class Builder {
        private final Map<String, Object> values = new LinkedHashMap<>();

        public Builder put(@Nonnull String key, @Nonnull Object value) {
            values.put(key, value);
            return this;
        }

        public EffectParams build() {
            return values.isEmpty() ? EMPTY : new EffectParams(values);
        }
    }
}
