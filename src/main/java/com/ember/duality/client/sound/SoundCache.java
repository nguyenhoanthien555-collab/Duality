package com.ember.duality.client.sound;

import com.ember.duality.sound.SoundProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Caches resolved Minecraft SoundEvents and SoundProfiles to avoid
 * repeated registry lookups during combat-heavy frames.
 *
 * SoundEvent lookup via ForgeRegistries is O(log n) but still
 * measurable at scale. Caching makes it O(1) after first lookup.
 */
public final class SoundCache {

    /** ResourceLocation → SoundEvent. */
    private static final Map<ResourceLocation, SoundEvent> eventCache = new ConcurrentHashMap<>();

    /** Profile ID string → SoundProfile. */
    private static final Map<String, SoundProfile> profileCache = new ConcurrentHashMap<>();

    /** Whether caching is enabled (always on, toggle for debugging). */
    private static boolean enabled = true;

    private SoundCache() {}

    // ===== SOUND EVENT CACHE =====

    /**
     * Resolve a ResourceLocation to a Minecraft SoundEvent.
     * Returns null if the sound is not registered.
     */
    public static SoundEvent resolveSound(ResourceLocation id) {
        if (enabled) {
            return eventCache.computeIfAbsent(id, ForgeRegistries.SOUND_EVENTS::getValue);
        }
        return ForgeRegistries.SOUND_EVENTS.getValue(id);
    }

    // ===== PROFILE CACHE =====

    /** Cache a SoundProfile for fast lookup by string ID. */
    public static void cacheProfile(SoundProfile profile) {
        profileCache.put(profile.getId().toString(), profile);
    }

    /** Get a cached SoundProfile by string ID. */
    public static SoundProfile getProfile(String id) {
        return profileCache.get(id);
    }

    // ===== MANAGEMENT =====

    /** Clear all caches. Called on resource reload. */
    public static void clear() {
        eventCache.clear();
        profileCache.clear();
    }

    /** Enable or disable caching (for debugging). */
    public static void setEnabled(boolean e) { enabled = e; }

    /** Returns the number of cached entries. */
    public static int size() { return eventCache.size() + profileCache.size(); }
}
