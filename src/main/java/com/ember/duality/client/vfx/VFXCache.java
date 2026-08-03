package com.ember.duality.client.vfx;

import com.ember.duality.vfx.VFXProfile;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Caches resolved VFX profiles and preset mappings to avoid repeated
 * string comparisons and profile lookups during rendering hot paths.
 *
 * Particle presets, screen presets, camera presets, and light presets
 * are resolved once and cached. The cache is designed for the render
 * thread — minimal overhead, no synchronization needed for reads
 * after the initial population.
 */
public final class VFXCache {

    /** Profile ID string → cached VFXProfile. */
    private static final Map<String, VFXProfile> profileById = new LinkedHashMap<>();

    /** Particle preset string → resolved. */
    private static final Map<String, String> presetCache = new LinkedHashMap<>();

    /** Max cache entries before eviction. */
    private static final int MAX_ENTRIES = 256;

    private VFXCache() {}

    // ===== PROFILE CACHE =====

    /** Cache a VFX profile for fast lookup. */
    public static void cacheProfile(VFXProfile profile) {
        if (profileById.size() >= MAX_ENTRIES) {
            String oldest = profileById.keySet().iterator().next();
            profileById.remove(oldest);
        }
        profileById.put(profile.getId().toString(), profile);
    }

    /** Get a cached VFX profile by string ID. */
    public static VFXProfile getProfile(String id) {
        return profileById.get(id);
    }

    /** Returns true if the profile is cached. */
    public static boolean hasProfile(String id) {
        return profileById.containsKey(id);
    }

    // ===== PRESET CACHE =====

    /** Cache a resolved preset mapping. */
    public static void cachePreset(String key, String value) {
        if (presetCache.size() >= MAX_ENTRIES) {
            String oldest = presetCache.keySet().iterator().next();
            presetCache.remove(oldest);
        }
        presetCache.put(key, value);
    }

    /** Get a cached preset value. */
    public static String getPreset(String key) {
        return presetCache.get(key);
    }

    // ===== MANAGEMENT =====

    /** Clear all caches. */
    public static void clear() {
        profileById.clear();
        presetCache.clear();
    }

    /** Returns the total number of cached entries. */
    public static int size() {
        return profileById.size() + presetCache.size();
    }
}
