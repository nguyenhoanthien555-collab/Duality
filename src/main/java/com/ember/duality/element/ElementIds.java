package com.ember.duality.element;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Registry constants for all 9 built-in elements in the Duality framework.
 * Use these constants to avoid raw string typos and ensure compile-time safety.
 */
public final class ElementIds {

    private ElementIds() {}

    public static final ResourceLocation FIRE = new ResourceLocation(Duality.MOD_ID, "fire");
    public static final ResourceLocation WATER = new ResourceLocation(Duality.MOD_ID, "water");
    public static final ResourceLocation LIGHTNING = new ResourceLocation(Duality.MOD_ID, "lightning");
    public static final ResourceLocation ICE = new ResourceLocation(Duality.MOD_ID, "ice");
    public static final ResourceLocation EARTH = new ResourceLocation(Duality.MOD_ID, "earth");
    public static final ResourceLocation WIND = new ResourceLocation(Duality.MOD_ID, "wind");
    public static final ResourceLocation NATURE = new ResourceLocation(Duality.MOD_ID, "nature");
    public static final ResourceLocation LIGHT = new ResourceLocation(Duality.MOD_ID, "light");
    public static final ResourceLocation DARKNESS = new ResourceLocation(Duality.MOD_ID, "darkness");

    private static final Set<ResourceLocation> BUILT_IN_ELEMENTS;

    static {
        Set<ResourceLocation> set = new LinkedHashSet<>();
        set.add(FIRE);
        set.add(WATER);
        set.add(LIGHTNING);
        set.add(ICE);
        set.add(EARTH);
        set.add(WIND);
        set.add(NATURE);
        set.add(LIGHT);
        set.add(DARKNESS);
        BUILT_IN_ELEMENTS = Collections.unmodifiableSet(set);
    }

    /**
     * Checks if the given ResourceLocation matches one of the 9 core built-in elements.
     */
    public static boolean isBuiltIn(ResourceLocation id) {
        return id != null && BUILT_IN_ELEMENTS.contains(id);
    }

    /**
     * Returns an unmodifiable set of all built-in element IDs.
     */
    public static Set<ResourceLocation> getBuiltInElements() {
        return BUILT_IN_ELEMENTS;
    }
}
