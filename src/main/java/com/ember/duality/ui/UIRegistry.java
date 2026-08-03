package com.ember.duality.ui;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Central registry of all UI profiles.
 *
 * Owns the static catalog of every UI element in Duality.
 * Profiles are registered at mod load time. The manager queries
 * this registry at runtime to resolve UI requests.
 *
 * Supports lookup by ID, category, and tags Ã¢â‚¬â€ enabling efficient
 * resolution of contextual UI element requests.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 13_UI_UX.md Ã¢â‚¬â€ UI Registry and Organization
 * 01_CORE_FRAMEWORK.md Ã‚Â§10 Ã¢â‚¬â€ Future Expansion
 */
public final class UIRegistry {

    /** UI ID Ã¢â€ â€™ profile. */
    private static final Map<ResourceLocation, UIProfile> byId = new LinkedHashMap<>();

    /** Category Ã¢â€ â€™ set of UI IDs. */
    private static final Map<UICategory, Set<ResourceLocation>> byCategory = new EnumMap<>(UICategory.class);

    /** Tag Ã¢â€ â€™ set of UI IDs. */
    private static final Map<String, Set<ResourceLocation>> byTag = new HashMap<>();

    private UIRegistry() {}

    // ===== REGISTRATION =====

    /** Register a UI profile. Builds all lookup indexes. */
    public static void register(UIProfile profile) {
        byId.put(profile.getId(), profile);

        byCategory.computeIfAbsent(profile.getCategory(), k -> new HashSet<>())
                .add(profile.getId());

        for (String tag : profile.getTags()) {
            byTag.computeIfAbsent(tag, k -> new HashSet<>()).add(profile.getId());
        }
    }

    // ===== LOOKUPS =====

    /** Get a profile by UI ID. */
    public static UIProfile get(ResourceLocation id) {
        return byId.get(id);
    }

    /** Get all profiles in a category. */
    public static List<UIProfile> findByCategory(UICategory category) {
        Set<ResourceLocation> ids = byCategory.get(category);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Get all profiles with a given tag. */
    public static List<UIProfile> findByTag(String tag) {
        Set<ResourceLocation> ids = byTag.get(tag);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Find the first profile matching a category and tag. */
    public static UIProfile findByCategoryAndTag(UICategory category, String tag) {
        for (UIProfile p : byId.values()) {
            if (p.getCategory() == category && p.hasTag(tag)) return p;
        }
        return null;
    }

    /** Get all registered profiles. */
    public static Collection<UIProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    /** Returns the number of registered UI profiles. */
    public static int size() {
        return byId.size();
    }
    public static void clear() { byId.clear(); }

}
