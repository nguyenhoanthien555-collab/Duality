package com.ember.duality.vfx;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Central registry of all VFX profiles.
 *
 * Owns the static catalog of every visual effect in Duality.
 * Profiles are registered at mod load time. The manager queries
 * this registry at runtime to resolve VFX requests.
 *
 * Supports lookup by ID, category, and tags Ã¢â‚¬â€ enabling efficient
 * resolution of contextual visual effect requests.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 12_VFX_GUIDELINES.md Ã‚Â§2-4 Ã¢â‚¬â€ Visual Languages, Threat Visuals, Screen Effects
 * 01_CORE_FRAMEWORK.md Ã‚Â§10 Ã¢â‚¬â€ Future Expansion
 */
public final class VFXRegistry {

    /** VFX ID Ã¢â€ â€™ profile. */
    private static final Map<ResourceLocation, VFXProfile> byId = new LinkedHashMap<>();

    /** Category Ã¢â€ â€™ set of VFX IDs. */
    private static final Map<VFXCategory, Set<ResourceLocation>> byCategory = new EnumMap<>(VFXCategory.class);

    /** Tag Ã¢â€ â€™ set of VFX IDs. */
    private static final Map<String, Set<ResourceLocation>> byTag = new HashMap<>();

    private VFXRegistry() {}

    // ===== REGISTRATION =====

    /** Register a VFX profile. Builds all lookup indexes. */
    public static void register(VFXProfile profile) {
        byId.put(profile.getId(), profile);

        byCategory.computeIfAbsent(profile.getCategory(), k -> new HashSet<>())
                .add(profile.getId());

        for (String tag : profile.getTags()) {
            byTag.computeIfAbsent(tag, k -> new HashSet<>()).add(profile.getId());
        }
    }

    // ===== LOOKUPS =====

    /** Get a profile by VFX ID. */
    public static VFXProfile find(ResourceLocation id) {
        return byId.get(id);
    }

    /** Get all profiles in a category. */
    public static List<VFXProfile> findByCategory(VFXCategory category) {
        Set<ResourceLocation> ids = byCategory.get(category);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Get all profiles with a given tag. */
    public static List<VFXProfile> findByTag(String tag) {
        Set<ResourceLocation> ids = byTag.get(tag);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Find the first profile matching a category and tag. */
    public static VFXProfile findByCategoryAndTag(VFXCategory category, String tag) {
        for (VFXProfile p : byId.values()) {
            if (p.getCategory() == category && p.hasTag(tag)) return p;
        }
        return null;
    }

    /** Get all registered profiles. */
    public static Collection<VFXProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    /** Returns the number of registered VFX profiles. */
    public static int size() {
        return byId.size();
    }
    public static void clear() { byId.clear(); }

}
