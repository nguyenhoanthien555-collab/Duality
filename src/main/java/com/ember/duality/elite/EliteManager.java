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

    /** Hard minimum cooldown enforced for any elite ability (8.0s). */
    public static final int MIN_ABILITY_COOLDOWN_TICKS = 160;
    /** Global lockout between any two abilities on the same elite (8.0s) — prevents multi-skill chaining. */
    public static final int GLOBAL_ABILITY_COOLDOWN_TICKS = 160;

    /** Runtime ability cooldowns: entity UUID → (ability ID → game tick when cooldown ends). */
    private static final Map<UUID, Map<String, Long>> abilityCooldowns = new HashMap<>();

    /** Runtime global cooldowns: entity UUID → game tick when the elite may use any ability again. */
    private static final Map<UUID, Long> globalAbilityCooldowns = new HashMap<>();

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

    /**
     * Remove elite status from an entity and drop all runtime state keyed to it.
     *
     * <p>Sprint 36: this cleared {@link #abilityCooldowns} but left the entity's entry in
     * {@code CombatManager.entityCombat}, which {@link #initCombatAI} created on attach. That map
     * is keyed by entity UUID and is ticked every server tick, so every elite that ever spawned
     * kept an AI state machine running — and its {@code CombatMemory} — for the rest of the
     * server's uptime, long after the mob was gone.
     */
    public static void detach(LivingEntity entity) {
        entity.getPersistentData().remove(TAG_ELITE_ID);
        entity.getPersistentData().remove(TAG_ELITE_ROLLED);
        abilityCooldowns.remove(entity.getUUID());
        globalAbilityCooldowns.remove(entity.getUUID());
        CombatManager.shutdownEntity(entity.getUUID());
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

    /**
     * Returns all elites currently loaded in the level.
     *
     * <p>Sprint 36: this used to build an {@code AABB} spanning {@code Integer.MIN_VALUE} to
     * {@code Integer.MAX_VALUE} on every axis and hand it to {@code getEntitiesOfClass}. Vanilla
     * turns that box into a section-by-section sweep, so the call asked the entity storage to walk
     * an effectively unbounded coordinate range — and {@code EliteAbilityEngine} runs it once per
     * second per loaded level. It also risks overflow inside the AABB maths, since those bounds are
     * widened before use.
     *
     * <p>{@code ServerLevel.getAllEntities()} iterates exactly the entities the level actually has
     * loaded, which is what this method always meant. The fallback keeps the old behaviour for a
     * non-server level, where {@code getAllEntities} is not available — no caller passes one today,
     * but the signature accepts {@code Level}, so the branch must exist.
     */
    public static List<LivingEntity> getActiveElites(net.minecraft.world.level.Level level) {
        List<LivingEntity> result = new ArrayList<>();
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            for (net.minecraft.world.entity.Entity e : serverLevel.getAllEntities()) {
                if (e instanceof LivingEntity le && isElite(le)) result.add(le);
            }
            return result;
        }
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
        // Fill the new health bar, the way MobRarityApplier does after its own multipliers.
        //
        // A MULTIPLY_BASE max_health modifier raises the ceiling without touching current health, and
        // the elite roll runs immediately after the rarity roll has already healed the mob to its
        // pre-elite maximum. A Rare zombie promoted to Ancient Revenant therefore left this method
        // holding 30 health against a 100 ceiling (base 20, rarity +0.5, elite +3.5): visibly wounded
        // on spawn, and no tougher than the plain Rare zombie it was a moment earlier, so the entire
        // authored health multiplier bought nothing. The clamp this replaces only covered the opposite
        // case, which a positive multiplier cannot produce.
        //
        // Safe against mid-fight top-ups: both callers promote at spawn — the roll in MobRarityEvents,
        // and WardenDepths' champion promotion, which is guarded by isElite() and a finalize stamp —
        // and chunk reload goes through reapply(), which re-inits combat AI without re-running this.
        entity.setHealth(entity.getMaxHealth());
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

    /** Returns the enforced cooldown in ticks, clamped to {@link #MIN_ABILITY_COOLDOWN_TICKS}. */
    public static int effectiveCooldownTicks(int authoredCooldownTicks) {
        return Math.max(MIN_ABILITY_COOLDOWN_TICKS, authoredCooldownTicks);
    }

    /** Check if an ability is off cooldown (both per-ability and global) for this entity — uses game ticks. */
    public static boolean isAbilityReady(LivingEntity entity, String abilityId, int cooldownTicks) {
        return isAbilityReady(entity.getUUID(), abilityId, entity.level().getGameTime());
    }

    /** Mark ability used — enforces both the per-ability floor and the global anti-spam lockout. */
    public static void useAbility(LivingEntity entity, String abilityId, int cooldownTicks) {
        useAbility(entity.getUUID(), abilityId, entity.level().getGameTime(), cooldownTicks);
    }
    /** UUID variant — caller must provide game time. */
    public static boolean isAbilityReady(UUID entityId, String abilityId, long gameTime) {
        Long globalReadyAt = globalAbilityCooldowns.get(entityId);
        if (globalReadyAt != null && gameTime < globalReadyAt) return false;
        Map<String, Long> cd = abilityCooldowns.get(entityId);
        if (cd == null) return true;
        Long readyAtTick = cd.get(abilityId);
        return readyAtTick == null || gameTime >= readyAtTick;
    }
    public static void useAbility(UUID entityId, String abilityId, long gameTime, int cooldownTicks) {
        int effective = effectiveCooldownTicks(cooldownTicks);
        abilityCooldowns.computeIfAbsent(entityId, k -> new HashMap<>())
                .put(abilityId, gameTime + effective);
        globalAbilityCooldowns.put(entityId, gameTime + GLOBAL_ABILITY_COOLDOWN_TICKS);
    }

    /**
     * The server's game time, for callers that hold only an entity UUID.
     *
     * <p>These two overloads used to read {@code System.currentTimeMillis() / 50} instead, and that is
     * a different clock, not an approximation of the same one. {@link #abilityCooldowns} stores deadlines
     * written by the {@code LivingEntity} overloads as {@code level.getGameTime() + cooldownTicks} —
     * ticks since the world was created, in the low millions for a mature save — while epoch
     * milliseconds over 50 is on the order of 3.5 × 10^10. The two writers share one map keyed by
     * {@code (entity UUID, ability id)}, and {@code CombatManager} gates exactly the abilities
     * {@code EliteAbilityEngine} does, so the mixing was guaranteed rather than incidental:
     *
     * <ul>
     *   <li>a deadline written in wall-clock is always far in the future to a game-time reader, so
     *       {@code EliteAbilityEngine} saw the ability as permanently on cooldown and stopped firing it;
     *   <li>a deadline written in game time is always in the past to a wall-clock reader, so
     *       {@code CombatManager} saw it as permanently ready and re-proposed it every decision.
     * </ul>
     *
     * <p>Game time is also the clock the cooldown values are authored against — {@code cooldownTicks} on
     * {@code AbilityRef} — and it pauses when the server pauses, which wall-clock does not.
     *
     * <p>Returns 0 with no server, where nothing can be on cooldown anyway: a null-safe read that keeps
     * these overloads usable from a headless test.
     */
    private static long serverGameTime() {
        net.minecraft.server.MinecraftServer server =
                net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return 0L;
        // Every dimension shares one game time: DerivedLevelData delegates getGameTime to the overworld's
        // level data, so the overworld's value is the server's value and not merely one level's.
        return server.overworld().getGameTime();
    }

    /** Convenience overloads for contexts without Level access; they read the server's game time. */
    public static boolean isAbilityReady(UUID entityId, String abilityId, int cooldownTicks) {
        return isAbilityReady(entityId, abilityId, serverGameTime());
    }
    public static void useAbility(UUID entityId, String abilityId, int cooldownTicks) {
        useAbility(entityId, abilityId, serverGameTime(), cooldownTicks);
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

    /**
     * Release runtime state when an elite leaves the level without dying.
     *
     * <p>Death is not the only way an elite stops existing: it can despawn on distance, be removed
     * by a command, or simply have its chunk unloaded. None of those fire
     * {@link LivingDeathEvent}, so before Sprint 36 the ability cooldowns and the per-entity combat
     * AI state machine for every such mob stayed in memory permanently — a slow leak that also
     * added a ticking AI entry per departed elite.
     *
     * <p>This deliberately does <strong>not</strong> touch the NBT tags. The elite identity is meant
     * to persist with the entity; {@code MobRarityEvents} calls {@link #reapply} when it joins a
     * level again, which rebuilds exactly the state released here. Dropping the runtime maps is the
     * mirror image of that, and {@link #detach} remains the only path that revokes elite status.
     */
    @SubscribeEvent
    public static void onEntityLeaveLevel(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof LivingEntity entity)) return;
        if (!isElite(entity)) return;

        abilityCooldowns.remove(entity.getUUID());
        globalAbilityCooldowns.remove(entity.getUUID());
        CombatManager.shutdownEntity(entity.getUUID());
    }
}
