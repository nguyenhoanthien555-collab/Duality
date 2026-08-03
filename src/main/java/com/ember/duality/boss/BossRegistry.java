package com.ember.duality.boss;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

/**
 * Central registry of all boss definitions.
 *
 * Owns the mapping from identity (bossId, entityType) to BossProfile.
 * This is STATIC data Ã¢â‚¬â€ registration happens at mod load, never at runtime.
 *
 * Future bosses register here. Future data-driven loading loads into here.
 * No framework code changes needed when adding a new boss.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 09_THE_ARBITER.md Ã‚Â§12 Ã¢â‚¬â€ Future Bosses (The Boss Design Contract)
 * 01_CORE_FRAMEWORK.md Ã‚Â§10 Ã¢â‚¬â€ Future Expansion
 */
public final class BossRegistry {

    /** Boss ID Ã¢â€ â€™ profile. */
    private static final Map<ResourceLocation, BossProfile> byId = new LinkedHashMap<>();

    /** EntityType Ã¢â€ â€™ boss ID (for entity-based lookups). */
    private static final Map<EntityType<?>, ResourceLocation> byEntityType = new LinkedHashMap<>();

    private BossRegistry() {}

    // ===== REGISTRATION =====

    /**
     * Register a boss profile.
     * Silently overwrites if the same ID is registered twice.
     */
    public static void register(BossProfile profile) {
        byId.put(profile.getBossId(), profile);
    }

    /**
     * Register a boss profile with an associated entity type.
     * Enables entity-based lookups via isBoss(entity) and getProfile(entity).
     */
    public static void register(BossProfile profile, EntityType<?> entityType) {
        byId.put(profile.getBossId(), profile);
        byEntityType.put(entityType, profile.getBossId());
    }

    // ===== LOOKUPS =====

    /** Get a profile by boss ID. */
    public static BossProfile get(ResourceLocation bossId) {
        return byId.get(bossId);
    }

    /** Get a profile by entity type. */
    public static BossProfile get(EntityType<?> entityType) {
        ResourceLocation bossId = byEntityType.get(entityType);
        return bossId != null ? byId.get(bossId) : null;
    }

    /** Get a profile for an entity, if it is a registered boss. */
    public static BossProfile get(LivingEntity entity) {
        return get(entity.getType());
    }

    /** Returns true if the entity type is a registered boss. */
    public static boolean isBoss(EntityType<?> entityType) {
        return byEntityType.containsKey(entityType);
    }

    /** Returns true if the entity is a registered boss. */
    public static boolean isBoss(LivingEntity entity) {
        return isBoss(entity.getType());
    }

    /** Returns all registered boss profiles. */
    public static Collection<BossProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    /** Returns all registered boss IDs. */
    public static Set<ResourceLocation> getAllIds() {
        return Collections.unmodifiableSet(byId.keySet());
    }

    /** Returns the number of registered bosses. */
    public static int size() {
        return byId.size();
    }
    public static void clear() { byId.clear(); byEntityType.clear(); }

}
