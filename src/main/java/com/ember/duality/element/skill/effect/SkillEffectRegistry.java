package com.ember.duality.element.skill.effect;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry mapping skill effect names/types to custom skill effect handlers.
 */
public final class SkillEffectRegistry {

    private static final Map<ResourceLocation, SkillEffect> REGISTRY = new ConcurrentHashMap<>();

    private SkillEffectRegistry() {}

    public static void register(@Nonnull ResourceLocation id, @Nonnull SkillEffect effect) {
        Objects.requireNonNull(id, "Effect ID cannot be null");
        Objects.requireNonNull(effect, "SkillEffect cannot be null");
        REGISTRY.put(id, effect);
    }

    public static boolean remove(@Nonnull ResourceLocation id) {
        if (id == null) return false;
        return REGISTRY.remove(id) != null;
    }

    @Nullable
    public static SkillEffect lookup(@Nonnull ResourceLocation id) {
        if (id == null) return null;
        return REGISTRY.get(id);
    }

    public static boolean contains(@Nonnull ResourceLocation id) {
        return id != null && REGISTRY.containsKey(id);
    }

    @Nonnull
    public static Collection<SkillEffect> getAll() {
        return Collections.unmodifiableCollection(new ArrayList<>(REGISTRY.values()));
    }

    public static void clear() {
        REGISTRY.clear();
    }

    public static void reload(@Nonnull Map<ResourceLocation, SkillEffect> newEffects) {
        clear();
        if (newEffects != null) {
            REGISTRY.putAll(newEffects);
        }
    }
}
