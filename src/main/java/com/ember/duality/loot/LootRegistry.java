package com.ember.duality.loot;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Central registry of all loot definitions.
 *
 * Owns the static catalog of everything that CAN drop in Duality.
 * Definitions are registered here at mod load time. The manager
 * queries this registry at runtime to find matching loot for a
 * given LootContext.
 *
 * Supports lookup by ID, boss tag, tier, type Ã¢â‚¬â€ enabling the
 * manager to efficiently filter candidates during generation.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 10_LOOT_FRAMEWORK.md Ã‚Â§5-9 Ã¢â‚¬â€ Loot categories
 * 01_CORE_FRAMEWORK.md Ã‚Â§10 Ã¢â‚¬â€ Future Expansion
 */
public final class LootRegistry {

    /** Loot ID Ã¢â€ â€™ definition. */
    private static final Map<ResourceLocation, LootDefinition> byId = new LinkedHashMap<>();

    /** Boss tag Ã¢â€ â€™ set of loot IDs. */
    private static final Map<String, Set<ResourceLocation>> byBossTag = new HashMap<>();

    /** LootTier Ã¢â€ â€™ set of loot IDs. */
    private static final Map<LootTier, Set<ResourceLocation>> byTier = new HashMap<>();

    /** LootType Ã¢â€ â€™ set of loot IDs. */
    private static final Map<LootType, Set<ResourceLocation>> byType = new HashMap<>();

    private LootRegistry() {}

    // ===== REGISTRATION =====

    /**
     * Register a loot definition. Builds all lookup indexes.
     * Silently overwrites if the same ID is registered twice.
     */
    public static void register(LootDefinition def) {
        byId.put(def.getLootId(), def);

        // Index by boss tags
        for (String tag : def.getRequiredBossTags()) {
            byBossTag.computeIfAbsent(tag, k -> new HashSet<>()).add(def.getLootId());
        }

        // Index by tier
        byTier.computeIfAbsent(def.getTier(), k -> new HashSet<>()).add(def.getLootId());

        // Index by type
        byType.computeIfAbsent(def.getType(), k -> new HashSet<>()).add(def.getLootId());
    }

    // ===== LOOKUPS =====

    /** Get a definition by loot ID. */
    public static LootDefinition get(ResourceLocation lootId) {
        return byId.get(lootId);
    }

    /** Get all definitions that match a boss tag. */
    public static List<LootDefinition> getByBossTag(String tag) {
        Set<ResourceLocation> ids = byBossTag.get(tag);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Get all definitions of a given tier. */
    public static List<LootDefinition> getByTier(LootTier tier) {
        Set<ResourceLocation> ids = byTier.get(tier);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Get all definitions of a given type. */
    public static List<LootDefinition> getByType(LootType type) {
        Set<ResourceLocation> ids = byType.get(type);
        if (ids == null) return Collections.emptyList();
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    /** Get all definitions at or above a given tier. */
    public static List<LootDefinition> getByTierAtLeast(LootTier minTier) {
        return byId.values().stream()
                .filter(d -> d.getTier().isAtLeast(minTier))
                .toList();
    }

    /** Get all registered definitions. */
    public static Collection<LootDefinition> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    /** Returns the number of registered loot definitions. */
    public static int size() {
        return byId.size();
    }

    // ===== CANDIDATE FILTERING =====

    /** Get candidate definitions that match the given context's boss tags. */
    public static List<LootDefinition> getCandidatesForBoss(Set<String> bossTags) {
        if (bossTags.isEmpty()) {
            // No boss tags Ã¢â€ â€™ return definitions with no boss tag requirement
            return byId.values().stream()
                    .filter(d -> d.getRequiredBossTags().isEmpty())
                    .toList();
        }
        Set<ResourceLocation> candidateIds = new HashSet<>();
        for (String tag : bossTags) {
            Set<ResourceLocation> ids = byBossTag.get(tag);
            if (ids != null) candidateIds.addAll(ids);
        }
        // Also include universal drops (no boss tag requirement)
        byId.values().stream()
                .filter(d -> d.getRequiredBossTags().isEmpty())
                .forEach(d -> candidateIds.add(d.getLootId()));

        return candidateIds.stream().map(byId::get).filter(Objects::nonNull).toList();
    }
    /**
     * Drop every registered definition and all lookup indexes.
     *
     * <p>Sprint 36: this used to clear only {@code byId}. The three index maps kept their entries,
     * so after a datapack reload {@code getByBossTag}/{@code getByTier}/{@code getByType} still
     * returned IDs for definitions that no longer existed — they resolved to null through
     * {@code byId::get} and were silently filtered out, which quietly shrank every reloaded loot
     * pool and left removed entries influencing candidate sets until the next restart.
     */
    public static void clear() {
        byId.clear();
        byBossTag.clear();
        byTier.clear();
        byType.clear();
    }

}
