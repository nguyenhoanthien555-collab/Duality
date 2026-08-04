package com.ember.duality.element.projectile;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry holding datapack-configured {@link ProjectileDefinition} instances.
 */
public final class ProjectileRegistry {

    private static final Map<ResourceLocation, ProjectileDefinition> REGISTRY = new ConcurrentHashMap<>();

    private ProjectileRegistry() {}

    public static void register(@Nonnull ProjectileDefinition definition) {
        Objects.requireNonNull(definition, "Definition cannot be null");
        REGISTRY.put(definition.getId(), definition);
    }

    public static boolean remove(@Nonnull ResourceLocation id) {
        if (id == null) return false;
        return REGISTRY.remove(id) != null;
    }

    @Nullable
    public static ProjectileDefinition lookup(@Nonnull ResourceLocation id) {
        if (id == null) return null;
        return REGISTRY.get(id);
    }

    public static boolean contains(@Nonnull ResourceLocation id) {
        return id != null && REGISTRY.containsKey(id);
    }

    @Nonnull
    public static Collection<ProjectileDefinition> getAll() {
        return Collections.unmodifiableCollection(new ArrayList<>(REGISTRY.values()));
    }

    public static void clear() {
        REGISTRY.clear();
    }

    public static void reload(@Nonnull Map<ResourceLocation, ProjectileDefinition> newDefinitions) {
        clear();
        if (newDefinitions != null) {
            REGISTRY.putAll(newDefinitions);
        }
    }
}
