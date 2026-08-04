package com.ember.duality.api.element;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe API registry allowing external mods and addons to register custom element, reaction, and resistance providers.
 */
public final class ElementApiRegistry {

    private static final Map<ResourceLocation, Object> ELEMENT_PROVIDERS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Object> REACTION_PROVIDERS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Object> RESISTANCE_PROVIDERS = new ConcurrentHashMap<>();

    private ElementApiRegistry() {}

    public static boolean registerElementProvider(@Nonnull ResourceLocation id, @Nonnull Object provider) {
        if (!ApiValidator.validateProviderRegistration(id, provider)) return false;
        if (ELEMENT_PROVIDERS.containsKey(id)) {
            return false; // Prevent duplicate registration
        }
        ELEMENT_PROVIDERS.put(id, provider);
        return true;
    }

    public static boolean registerReactionProvider(@Nonnull ResourceLocation id, @Nonnull Object provider) {
        if (!ApiValidator.validateProviderRegistration(id, provider)) return false;
        if (REACTION_PROVIDERS.containsKey(id)) {
            return false;
        }
        REACTION_PROVIDERS.put(id, provider);
        return true;
    }

    public static boolean registerResistanceProvider(@Nonnull ResourceLocation id, @Nonnull Object provider) {
        if (!ApiValidator.validateProviderRegistration(id, provider)) return false;
        if (RESISTANCE_PROVIDERS.containsKey(id)) {
            return false;
        }
        RESISTANCE_PROVIDERS.put(id, provider);
        return true;
    }

    @Nonnull
    public static Map<ResourceLocation, Object> getElementProviders() {
        return Collections.unmodifiableMap(ELEMENT_PROVIDERS);
    }

    @Nonnull
    public static Map<ResourceLocation, Object> getReactionProviders() {
        return Collections.unmodifiableMap(REACTION_PROVIDERS);
    }

    @Nonnull
    public static Map<ResourceLocation, Object> getResistanceProviders() {
        return Collections.unmodifiableMap(RESISTANCE_PROVIDERS);
    }
}
