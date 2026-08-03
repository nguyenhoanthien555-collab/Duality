package com.ember.duality.elite;

import com.ember.duality.Duality;
import com.ember.duality.combat.CombatManager;
import com.ember.duality.combat.CombatProfile;
import com.ember.duality.mob.rarity.MobRarityApplier;
import com.ember.duality.mob.rarity.MobRarityManager;
import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * Single authority for elite mob lifecycle management.
 *
 * Uses entity.getPersistentData() (NBT-based, persistent) —
 * following MobRarityManager's exact pattern, NOT BossManager's
 * in-memory ConcurrentHashMap pattern.
 *
 * Responsibilities:
 * - Attach/detach EliteProfile references to living entities via NBT
 * - Apply stat modifiers on elite spawn
 * - Initialize per-entity Combat Intelligence state
 * - Handle elite death cleanup
 * - Publish EliteEvents on state transitions
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EliteManager {

    /** NBT key for the elite profile ID stored on the entity. */
    static final String TAG_ELITE_ID = "duality_elite_id";
    /** NBT key for whether this entity has been elite-rolled. */
    static final String TAG_ELITE_ROLLED = "duality_elite_rolled";

    /** Runtime ability cooldowns: entity UUID → (ability ID → game tick when cooldown ends). */
    private static final Map<UUID, Map<String, Long>> abilityCooldowns = new HashMap<>();

    /** EliteProfile lookup cache: profile ID string → profile. */
    private static final Map<String, EliteProfile> profileCache = new HashMap<>();

    private EliteManager() {}

    // ===== ATTACH / DETACH =====

    /** Attach an elite profile to an entity. Stores the profile ID in persistent NBT. */
    public static void attach(LivingEntity entity, EliteProfile profile) {
        entity.getPersistentData().putString(TAG_ELITE_ID, profile.getEliteId().toString());
        entity.getPersistentData().putBoolean(TAG_ELITE_ROLLED, true);
        profileCache.put(profile.getEliteId().toString(), profile);
        applyStatModifiers(entity, profile);
        initCombatAI(entity, profile);
        Duality.LOGGER.debug("Elite attached: {} → {} ({})",
                entity.getUUID(), profile.getEliteId(), profile.getDisplayName());
    }

    /** Remove elite status from an entity. */
    public static void detach(LivingEntity entity) {
        entity.getPersistentData().remove(TAG_ELITE_ID);
        entity.getPersistentData().remove(TAG_ELITE_ROLLED);
        abilityCooldowns.remove(entity.getUUID());
    }

    /** Re-apply combat AI on chunk reload (stat modifiers persist via NBT). */
    public static void reapply(LivingEntity entity, EliteProfile profile) {
        initCombatAI(entity, profile);
        Duality.LOGGER.debug("Elite reapplied on chunk reload: {} → {}",
                entity.getUUID(), profile.getEliteId());
    }

    // ===== QUERIES =====

    /** Returns true if the entity has an elite profile attached. */
    public static boolean isElite(LivingEntity entity) {
        return entity.getPersistentData().contains(TAG_ELITE_ID)
                && entity.getPersistentData().getBoolean(TAG_ELITE_ROLLED);
    }

    /** Get the EliteProfile for an entity, or null. */
    public static EliteProfile getProfile(LivingEntity entity) {
        if (!isElite(entity)) return null;
        String idStr = entity.getPersistentData().getString(TAG_ELITE_ID);
        EliteProfile cached = profileCache.get(idStr);
        if (cached != null) return cached;
        EliteProfile found = EliteRegistry.get(new ResourceLocation(idStr));
        if (found != null) profileCache.put(idStr, found);
        return found;
    }

    /** Returns all active elites in memory (entities with the NBT tag). */
    public static List<LivingEntity> getActiveElites(net.minecraft.world.level.Level level) {
        List<LivingEntity> result = new ArrayList<>();
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(
                        Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE,
                        Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE))) {
            if (isElite(le)) result.add(le);
        }
        return result;
    }

    // ===== STAT MODIFIERS =====

    private static void applyStatModifiers(LivingEntity entity, EliteProfile profile) {
        for (EliteProfile.StatModifier mod : profile.getStatModifiers()) {
            net.minecraft.world.entity.ai.attributes.Attribute attr = resolveAttribute(mod.attribute());
            if (attr == null) continue;
            AttributeInstance inst = entity.getAttribute(attr);
            if (inst == null) continue;
            UUID id = UUID.nameUUIDFromBytes(("elite_" + profile.getEliteId() + "_" + mod.attribute()).getBytes());
            inst.removeModifier(id);
            AttributeModifier.Operation op = "add".equals(mod.operation())
                    ? AttributeModifier.Operation.ADDITION
                    : AttributeModifier.Operation.MULTIPLY_BASE;
            inst.addPermanentModifier(new AttributeModifier(id, "Elite " + mod.attribute(), mod.value(), op));
        }
        if (entity.getHealth() > entity.getMaxHealth()) entity.setHealth(entity.getMaxHealth());
    }

    private static net.minecraft.world.entity.ai.attributes.Attribute resolveAttribute(String name) {
        return switch (name) {
            case "minecraft:generic.max_health", "generic.max_health" -> Attributes.MAX_HEALTH;
            case "minecraft:generic.attack_damage", "generic.attack_damage" -> Attributes.ATTACK_DAMAGE;
            case "minecraft:generic.movement_speed", "generic.movement_speed" -> Attributes.MOVEMENT_SPEED;
            case "minecraft:generic.knockback_resistance", "generic.knockback_resistance" -> Attributes.KNOCKBACK_RESISTANCE;
            case "minecraft:generic.armor", "generic.armor" -> Attributes.ARMOR;
            case "minecraft:generic.armor_toughness", "generic.armor_toughness" -> Attributes.ARMOR_TOUGHNESS;
            case "minecraft:generic.attack_speed", "generic.attack_speed" -> Attributes.ATTACK_SPEED;
            default -> null;
        };
    }

    // ===== COMBAT AI =====

    private static void initCombatAI(LivingEntity entity, EliteProfile profile) {
        CombatProfile cp = buildCombatProfile(profile);
        CombatManager.initForEntity(entity.getUUID(), cp);
    }

    private static CombatProfile buildCombatProfile(EliteProfile profile) {
        EliteProfile.AiModifiers ai = profile.getAiModifiers();
        CombatProfile.Builder b = CombatProfile.builder()
                .profileId(new ResourceLocation("duality", "elite_" + profile.getEliteId().getPath()));

        if (ai != null && ai.aggression() != null) {
            switch (ai.aggression()) {
                case "high" -> b.aggressionBias(0.8).defenseWeight(0.2).observationWindowTicks(80);
                case "low" -> b.aggressionBias(0.2).defenseWeight(0.7).observationWindowTicks(180);
                case "berserk" -> b.aggressionBias(1.0).defenseWeight(0.0).observationWindowTicks(50);
                default -> b.aggressionBias(0.5).defenseWeight(0.5).observationWindowTicks(120);
            }
        }

        b.adaptationRate(0.3).patternThreshold(0.4).maxMemoryEntries(30)
                .decisionCooldownTicks(30).displayName("Elite " + profile.getDisplayName());
        b.putConfig("elite_id", profile.getEliteId().toString());
        return b.build();
    }

    // ===== ABILITY COOLDOWNS =====

    /** Check if an ability is off cooldown for this entity — uses game ticks. */
    public static boolean isAbilityReady(LivingEntity entity, String abilityId, int cooldownTicks) {
        Map<String, Long> cd = abilityCooldowns.get(entity.getUUID());
        if (cd == null) return true;
        Long readyAtTick = cd.get(abilityId);
        return readyAtTick == null || entity.level().getGameTime() >= readyAtTick;
    }

    /** Mark ability used — cooldown in game ticks. */
    public static void useAbility(LivingEntity entity, String abilityId, int cooldownTicks) {
        abilityCooldowns.computeIfAbsent(entity.getUUID(), k -> new HashMap<>())
                .put(abilityId, entity.level().getGameTime() + cooldownTicks);
    }
    /** UUID variant — caller must provide game time. */
    public static boolean isAbilityReady(UUID entityId, String abilityId, long gameTime) {
        Map<String, Long> cd = abilityCooldowns.get(entityId);
        if (cd == null) return true;
        Long readyAtTick = cd.get(abilityId);
        return readyAtTick == null || gameTime >= readyAtTick;
    }
    public static void useAbility(UUID entityId, String abilityId, long gameTime, int cooldownTicks) {
        abilityCooldowns.computeIfAbsent(entityId, k -> new HashMap<>())
                .put(abilityId, gameTime + cooldownTicks);
    }
    /** Fallback: approximate game ticks from system time (for contexts without Level access). */
    public static boolean isAbilityReady(UUID entityId, String abilityId, int cooldownTicks) {
        return isAbilityReady(entityId, abilityId, System.currentTimeMillis() / 50);
    }
    public static void useAbility(UUID entityId, String abilityId, int cooldownTicks) {
        useAbility(entityId, abilityId, System.currentTimeMillis() / 50, cooldownTicks);
    }

    // ===== DEATH HANDLER =====

    @SubscribeEvent
    public static void onEntityDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        LivingEntity entity = event.getEntity();
        if (!isElite(entity)) return;

        EliteProfile profile = getProfile(entity);
        if (profile != null) {
            MinecraftForge.EVENT_BUS.post(new EliteEvents.EliteDefeated(entity, profile));
        }
        detach(entity);
    }
}
