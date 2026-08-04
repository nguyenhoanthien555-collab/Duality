package com.ember.duality.element.tick;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.behavior.*;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registry mapping elemental {@link ResourceLocation} IDs to their corresponding {@link ElementBehavior} implementations.
 */
public final class ElementBehaviorRegistry {

    private static final Map<ResourceLocation, ElementBehavior> BEHAVIORS = new ConcurrentHashMap<>();

    private ElementBehaviorRegistry() {}

    public static void register(@Nonnull ResourceLocation elementId, @Nonnull ElementBehavior behavior) {
        if (elementId == null || behavior == null) return;
        BEHAVIORS.put(elementId, behavior);
    }

    @Nonnull
    public static ElementBehavior get(ResourceLocation elementId) {
        if (elementId == null) return ElementBehavior.NO_OP;
        return BEHAVIORS.getOrDefault(elementId, ElementBehavior.NO_OP);
    }

    public static boolean contains(ResourceLocation elementId) {
        return elementId != null && BEHAVIORS.containsKey(elementId);
    }

    public static void unregister(ResourceLocation elementId) {
        if (elementId != null) {
            BEHAVIORS.remove(elementId);
        }
    }

    /**
     * Registers all 9 built-in element behaviors during common setup.
     */
    public static void registerBuiltInBehaviors() {
        register(ElementIds.FIRE, FireBehavior.INSTANCE);
        register(ElementIds.WATER, WaterBehavior.INSTANCE);
        register(ElementIds.LIGHTNING, LightningBehavior.INSTANCE);
        register(ElementIds.ICE, IceBehavior.INSTANCE);
        register(ElementIds.EARTH, EarthBehavior.INSTANCE);
        register(ElementIds.WIND, WindBehavior.INSTANCE);
        register(ElementIds.NATURE, NatureBehavior.INSTANCE);
        register(ElementIds.LIGHT, LightBehavior.INSTANCE);
        register(ElementIds.DARKNESS, DarknessBehavior.INSTANCE);
    }
}
