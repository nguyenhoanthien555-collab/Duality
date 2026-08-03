package com.ember.duality.combatfeel;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Central registry of all combat feel profiles.
 *
 * Owns the static catalog of every combat feel effect in Duality.
 * Profiles are registered at mod load time and looked up at runtime
 * by the manager to resolve effect requests.
 *
 * Supports lookup by ID, category, and tags Ã¢â‚¬â€ enabling efficient
 * resolution of contextual combat feel requests.
 */
public final class CombatFeelRegistry {

    private static final Map<ResourceLocation, CombatFeelProfile> byId = new LinkedHashMap<>();
    private static final Map<CombatFeelCategory, Set<ResourceLocation>> byCategory = new EnumMap<>(CombatFeelCategory.class);
    private static final Map<String, Set<ResourceLocation>> byTag = new HashMap<>();

    private CombatFeelRegistry() {}

    /** Register a combat feel profile. Builds all lookup indexes. */
    public static void register(CombatFeelProfile profile) {
        byId.put(profile.getId(), profile);

        byCategory.computeIfAbsent(profile.getCategory(), k -> new HashSet<>())
                .add(profile.getId());

        for (String tag : profile.getTags()) {
            byTag.computeIfAbsent(tag, k -> new HashSet<>()).add(profile.getId());
        }
    }

    /** Get a profile by ID. */
    public static CombatFeelProfile get(ResourceLocation id) {
        return byId.get(id);
    }

    /** Get all profiles in a category. */
    public static List<CombatFeelProfile> findByCategory(CombatFeelCategory category) {
        Set<ResourceLocation> ids = byCategory.get(category);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Get all profiles with a given tag. */
    public static List<CombatFeelProfile> findByTag(String tag) {
        Set<ResourceLocation> ids = byTag.get(tag);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Find the first profile matching a category and tag. */
    public static CombatFeelProfile findByCategoryAndTag(CombatFeelCategory category, String tag) {
        for (CombatFeelProfile p : byId.values()) {
            if (p.getCategory() == category && p.hasTag(tag)) return p;
        }
        return null;
    }

    /** Get all registered profiles. */
    public static Collection<CombatFeelProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    /** Returns the number of registered profiles. */
    public static int size() { return byId.size(); }
    public static void clear() { byId.clear(); }

}
