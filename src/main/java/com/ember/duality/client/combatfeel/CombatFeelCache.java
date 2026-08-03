package com.ember.duality.client.combatfeel;

import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Caches resolved CombatFeelProfiles to avoid repeated registry
 * lookups during combat-heavy frames where multiple feel effects
 * may fire simultaneously.
 *
 * LRU eviction at 256 entries. Simple LinkedHashMap-based cache
 * suitable for render thread access.
 */
public final class CombatFeelCache {

    private static final Map<String, CombatFeelProfile> profiles = new LinkedHashMap<>();
    private static final Map<String, String> presetStrings = new LinkedHashMap<>();
    private static final int MAX = 256;

    private CombatFeelCache() {}

    /** Cache a profile for fast lookup. */
    public static void cacheProfile(CombatFeelProfile profile) {
        if (profiles.size() >= MAX) {
            String oldest = profiles.keySet().iterator().next();
            profiles.remove(oldest);
        }
        profiles.put(profile.getId().toString(), profile);
    }

    /** Get a cached profile by string ID. */
    public static CombatFeelProfile getProfile(String id) {
        return profiles.get(id);
    }

    /** Returns true if the profile is cached. */
    public static boolean hasProfile(String id) {
        return profiles.containsKey(id);
    }

    /** Cache a preset string mapping. */
    public static void cachePreset(String key, String value) {
        if (presetStrings.size() >= MAX) {
            String oldest = presetStrings.keySet().iterator().next();
            presetStrings.remove(oldest);
        }
        presetStrings.put(key, value);
    }

    /** Get a cached preset value. */
    public static String getPreset(String key) {
        return presetStrings.get(key);
    }

    /** Clear all caches. */
    public static void clear() {
        profiles.clear();
        presetStrings.clear();
    }

    /** Returns total cached entries. */
    public static int size() {
        return profiles.size() + presetStrings.size();
    }
}
