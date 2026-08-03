package com.ember.duality.elite;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Central registry for EliteProfiles.
 *
 * Mirrors BossRegistry's two-map pattern:
 * - byId: ResourceLocation → EliteProfile (primary)
 * - byEntityType: EntityType → ResourceLocation (secondary, entity lookups)
 *
 * Registration is additive — later registrations overwrite earlier
 * ones with the same ID (LinkedHashMap put semantics).
 */
public final class EliteRegistry {

    private static final Map<ResourceLocation, EliteProfile> byId = new LinkedHashMap<>();
    private static final Map<EntityType<?>, List<ResourceLocation>> variantsByEntityType = new LinkedHashMap<>();

    static {
        // Register Default Elite Variants (Priority 6)
        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "ancient_zombie"))
                .displayName("Ancient Zombie")
                .title("Relic Keeper")
                .targetMobType("minecraft:zombie")
                .threatTier(ThreatTier.RARE)
                .addStatModifier("generic.max_health", "multiply", 1.5)
                .addStatModifier("generic.attack_damage", "multiply", 1.2)
                .uiHints(new EliteProfile.UiHints("#AA8800", true))
                .build(), EntityType.ZOMBIE);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "infernal_zombie"))
                .displayName("Infernal Zombie")
                .title("Hellfire Infused")
                .targetMobType("minecraft:zombie")
                .threatTier(ThreatTier.EPIC)
                .addStatModifier("generic.max_health", "multiply", 2.0)
                .addStatModifier("generic.movement_speed", "multiply", 1.2)
                .uiHints(new EliteProfile.UiHints("#FF4400", true))
                .build(), EntityType.ZOMBIE);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "echo_skeleton"))
                .displayName("Echo Skeleton")
                .title("Resonant Archer")
                .targetMobType("minecraft:skeleton")
                .threatTier(ThreatTier.RARE)
                .addStatModifier("generic.max_health", "multiply", 1.4)
                .addStatModifier("generic.attack_damage", "multiply", 1.3)
                .uiHints(new EliteProfile.UiHints("#00CCCC", true))
                .build(), EntityType.SKELETON);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "corrupted_creeper"))
                .displayName("Corrupted Creeper")
                .title("Abyssal Catalyst")
                .targetMobType("minecraft:creeper")
                .threatTier(ThreatTier.EPIC)
                .addStatModifier("generic.max_health", "multiply", 1.8)
                .addStatModifier("generic.movement_speed", "multiply", 1.15)
                .uiHints(new EliteProfile.UiHints("#AA00FF", true))
                .build(), EntityType.CREEPER);
        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "ancient_spider"))
                .displayName("Ancient Spider")
                .title("Weaver of Ages")
                .targetMobType("minecraft:spider")
                .threatTier(ThreatTier.RARE)
                .addStatModifier("generic.max_health", "multiply", 1.5)
                .addStatModifier("generic.movement_speed", "multiply", 1.25)
                .uiHints(new EliteProfile.UiHints("#996633", true))
                .build(), EntityType.SPIDER);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "frozen_skeleton"))
                .displayName("Frozen Skeleton")
                .title("Glacial Marksman")
                .targetMobType("minecraft:skeleton")
                .threatTier(ThreatTier.RARE)
                .addStatModifier("generic.max_health", "multiply", 1.6)
                .addStatModifier("generic.attack_damage", "multiply", 1.3)
                .uiHints(new EliteProfile.UiHints("#AADDFF", true))
                .build(), EntityType.SKELETON);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "plague_zombie"))
                .displayName("Plague Zombie")
                .title("Blight Bearer")
                .targetMobType("minecraft:zombie")
                .threatTier(ThreatTier.EPIC)
                .addStatModifier("generic.max_health", "multiply", 2.2)
                .addStatModifier("generic.attack_damage", "multiply", 1.4)
                .uiHints(new EliteProfile.UiHints("#33AA33", true))
                .build(), EntityType.ZOMBIE);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "infernal_creeper"))
                .displayName("Infernal Creeper")
                .title("Pyroclastic Shock")
                .targetMobType("minecraft:creeper")
                .threatTier(ThreatTier.LEGENDARY)
                .addStatModifier("generic.max_health", "multiply", 2.5)
                .addStatModifier("generic.movement_speed", "multiply", 1.3)
                .uiHints(new EliteProfile.UiHints("#FF2200", true))
                .build(), EntityType.CREEPER);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "storm_witch"))
                .displayName("Storm Witch")
                .title("Tempest Weaver")
                .targetMobType("minecraft:witch")
                .threatTier(ThreatTier.EPIC)
                .addStatModifier("generic.max_health", "multiply", 2.0)
                .uiHints(new EliteProfile.UiHints("#AA00FF", true))
                .build(), EntityType.WITCH);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "void_enderman"))
                .displayName("Void Enderman")
                .title("Abyssal Stalker")
                .targetMobType("minecraft:enderman")
                .threatTier(ThreatTier.LEGENDARY)
                .addStatModifier("generic.max_health", "multiply", 2.2)
                .addStatModifier("generic.attack_damage", "multiply", 1.5)
                .uiHints(new EliteProfile.UiHints("#5500AA", true))
                .build(), EntityType.ENDERMAN);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "crystal_slime"))
                .displayName("Crystal Slime")
                .title("Resonant Core")
                .targetMobType("minecraft:slime")
                .threatTier(ThreatTier.RARE)
                .addStatModifier("generic.max_health", "multiply", 1.8)
                .uiHints(new EliteProfile.UiHints("#00FFCC", true))
                .build(), EntityType.SLIME);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "guardian_champion"))
                .displayName("Guardian Champion")
                .title("Depth Sovereign")
                .targetMobType("minecraft:guardian")
                .threatTier(ThreatTier.EPIC)
                .addStatModifier("generic.max_health", "multiply", 2.2)
                .addStatModifier("generic.attack_damage", "multiply", 1.4)
                .uiHints(new EliteProfile.UiHints("#00AAFF", true))
                .build(), EntityType.GUARDIAN);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "corrupted_piglin"))
                .displayName("Corrupted Piglin")
                .title("Nether Vanguard")
                .targetMobType("minecraft:zoglin")
                .threatTier(ThreatTier.EPIC)
                .addStatModifier("generic.max_health", "multiply", 2.0)
                .addStatModifier("generic.attack_damage", "multiply", 1.4)
                .uiHints(new EliteProfile.UiHints("#FF7700", true))
                .build(), EntityType.ZOGLIN);

        register(EliteProfile.builder()
                .eliteId(new ResourceLocation("duality", "forsaken_vindicator"))
                .displayName("Forsaken Vindicator")
                .title("Abyssal Executioner")
                .targetMobType("minecraft:vindicator")
                .threatTier(ThreatTier.LEGENDARY)
                .addStatModifier("generic.max_health", "multiply", 2.2)
                .addStatModifier("generic.attack_damage", "multiply", 1.5)
                .uiHints(new EliteProfile.UiHints("#880000", true))
                .build(), EntityType.VINDICATOR);
    }

    private EliteRegistry() {}

    /** Register an EliteProfile by ID only. */
    public static void register(EliteProfile profile) {
        byId.put(profile.getEliteId(), profile);
    }

    /** Register an EliteProfile with its target entity type for lookups. */
    public static void register(EliteProfile profile, EntityType<?> entityType) {
        byId.put(profile.getEliteId(), profile);
        variantsByEntityType.computeIfAbsent(entityType, k -> new ArrayList<>()).add(profile.getEliteId());
    }

    /** Get a profile by elite ID. */
    public static EliteProfile get(ResourceLocation eliteId) {
        return byId.get(eliteId);
    }

    /** Get a random profile variant for an entity type. */
    public static EliteProfile get(EntityType<?> entityType) {
        List<ResourceLocation> list = variantsByEntityType.get(entityType);
        if (list == null || list.isEmpty()) return null;
        ResourceLocation selectedId = list.get(ThreadLocalRandom.current().nextInt(list.size()));
        return byId.get(selectedId);
    }

    /** Get a profile for an entity, if registered. */
    public static EliteProfile get(LivingEntity entity) {
        return get(entity.getType());
    }

    /** Returns true if this entity type has any registered elite profile. */
    public static boolean isRegistered(EntityType<?> entityType) {
        return variantsByEntityType.containsKey(entityType);
    }

    /** Returns true if this entity has a registered elite profile. */
    public static boolean isRegistered(LivingEntity entity) {
        return isRegistered(entity.getType());
    }

    /** Get all registered elite profiles. */
    public static Collection<EliteProfile> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    /** Returns the number of registered profiles. */
    public static int size() {
        return byId.size();
    }

    /** Clear all registrations. Called during reload. */
    public static void clear() {
        byId.clear();
        variantsByEntityType.clear();
    }
}
