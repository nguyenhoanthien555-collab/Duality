package com.ember.duality.sound;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Central registry of all sound profiles.
 *
 * Owns the static catalog of every sound in Duality.
 * Profiles are registered at mod load time. The manager
 * queries this registry at runtime to resolve sound requests.
 *
 * Supports lookup by ID, category, and tags Ã¢â‚¬â€ enabling
 * efficient resolution of contextual sound requests.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 11_SOUND_DESIGN.md Ã‚Â§2 Ã¢â‚¬â€ Dynamic Mixing
 * 01_CORE_FRAMEWORK.md Ã‚Â§10 Ã¢â‚¬â€ Future Expansion
 */
public final class SoundRegistry {

    /** Sound ID Ã¢â€ â€™ profile. */
    private static final Map<ResourceLocation, SoundProfile> byId = new LinkedHashMap<>();

    /** Category Ã¢â€ â€™ set of sound IDs. */
    private static final Map<SoundCategory, Set<ResourceLocation>> byCategory = new EnumMap<>(SoundCategory.class);

    /** Tag Ã¢â€ â€™ set of sound IDs. */
    private static final Map<String, Set<ResourceLocation>> byTag = new HashMap<>();

    private SoundRegistry() {}

    // ===== REGISTRATION =====

    /** Register a sound profile. Builds all lookup indexes. */
    public static void register(SoundProfile profile) {
        byId.put(profile.getId(), profile);

        byCategory.computeIfAbsent(profile.getCategory(), k -> new HashSet<>())
                .add(profile.getId());

        for (String tag : profile.getTags()) {
            byTag.computeIfAbsent(tag, k -> new HashSet<>()).add(profile.getId());
        }
    }

    // ===== LOOKUPS =====

    /** Get a profile by sound ID. */
    public static SoundProfile get(ResourceLocation id) {
        return byId.get(id);
    }

    /** Get all profiles in a category. */
    public static List<SoundProfile> getByCategory(SoundCategory category) {
        Set<ResourceLocation> ids = byCategory.get(category);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Get all profiles with a given tag. */
    public static List<SoundProfile> getByTag(String tag) {
        Set<ResourceLocation> ids = byTag.get(tag);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Find a profile by category and tag. */
    public static SoundProfile findByCategoryAndTag(SoundCategory category, String tag) {
        for (SoundProfile p : byId.values()) {
            if (p.getCategory() == category && p.hasTag(tag)) return p;
        }
        return null;
    }

    /** Get all registered profiles. */
    public static Collection<SoundProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    /** Returns the number of registered sounds. */
    public static int size() {
        return byId.size();
    }
    public static void clear() { byId.clear(); }

}
