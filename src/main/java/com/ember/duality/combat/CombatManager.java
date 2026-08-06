package com.ember.duality.combat;

import com.ember.duality.Duality;
import com.ember.duality.elite.EliteAPI;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.presence.PresenceAPI;
import com.ember.duality.presence.PresenceLevel;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for the Combat Intelligence pipeline.
 *
 * Manages the OBSERVE â†’ EVALUATE â†’ DECIDE â†’ EXECUTE â†’ RECOVER cycle
 * for each active encounter. Each encounter has its own AI state,
 * profile, memory, and current decision.
 *
 * Pipeline (per tick, per active encounter):
 * 1. OBSERVE   â€” gather CombatObservation from current game state
 * 2. EVALUATE  â€” compare observation against memory for patterns
 * 3. DECIDE    â€” generate candidate decisions, score them, pick best
 * 4. EXECUTE   â€” publish CombatEvents.DecisionChosen
 * 5. RECOVER   â€” cooldown before next cycle
 *
 * Does NOT execute: attacks, pathfinding, movement, animations,
 * abilities, particles, sounds, or any gameplay. Those systems
 * subscribe to CombatEvents.DecisionChosen.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 07_ADAPTIVE_BOSS_AI.md Â§3-5 â€” Observing, Learning, Counterplay
 * 01_CORE_FRAMEWORK.md Â§5-6 â€” Event-Driven Architecture
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class CombatManager {

    /** Encounter UUID â†’ active combat AI state (boss encounters). */
    static final Map<UUID, ActiveCombat> active = new ConcurrentHashMap<>();

    /** Entity UUID â†’ active combat AI state (per-entity, e.g. elites). */
    static final Map<UUID, ActiveCombat> entityCombat = new ConcurrentHashMap<>();

    /** How often the AI ticks (every N server ticks). */
    private static final int AI_TICK_INTERVAL = 10; // every 0.5s

    private CombatManager() {}

    // ===== LIFECYCLE =====

    /** Initialize combat AI for an encounter (boss path). */
    public static void init(UUID encounterId, CombatProfile profile) {
        ActiveCombat ac = new ActiveCombat(encounterId, profile);
        active.put(encounterId, ac);
        transition(ac, CombatState.OBSERVING);
        Duality.LOGGER.debug("Combat AI initialized: encounter={} profile={}",
                encounterId, profile.getProfileId());
    }

    /** Initialize combat AI for a specific entity (elite path, additive). */
    public static void initForEntity(UUID entityId, CombatProfile profile) {
        ActiveCombat ac = new ActiveCombat(entityId, profile);
        entityCombat.put(entityId, ac);
        transition(ac, CombatState.OBSERVING);
        Duality.LOGGER.debug("Combat AI initialized (entity): entity={} profile={}",
                entityId, profile.getProfileId());
    }

    /** Remove combat AI when encounter ends. */
    public static void shutdown(UUID encounterId) {
        ActiveCombat ac = active.remove(encounterId);
        if (ac != null) {
            transition(ac, CombatState.IDLE);
            Duality.LOGGER.debug("Combat AI shutdown: encounter={}", encounterId);
        }
    }

    /**
     * Remove per-entity combat AI (elite path).
     *
     * <p>Counterpart to {@link #initForEntity}, which had none before Sprint 36. {@link #shutdown}
     * only ever touched the encounter map, so entries added to {@link #entityCombat} were never
     * removed by anything: every elite that spawned left a state machine being ticked by
     * {@link #onServerTick} for the remaining uptime of the server. Idempotent — safe to call for
     * an entity that was never initialised.
     */
    public static void shutdownEntity(UUID entityId) {
        ActiveCombat ac = entityCombat.remove(entityId);
        if (ac != null) {
            transition(ac, CombatState.IDLE);
            Duality.LOGGER.debug("Combat AI shutdown (entity): entity={}", entityId);
        }
    }

    // ===== STATE TRANSITIONS =====

    private static void transition(ActiveCombat ac, CombatState newState) {
        CombatState old = ac.state;
        if (old == newState) return;
        if (!old.canTransitionTo(newState)) {
            Duality.LOGGER.warn("Combat AI invalid transition: {} â†’ {} for encounter={}",
                    old, newState, ac.encounterId);
            return;
        }
        ac.state = newState;
        MinecraftForge.EVENT_BUS.post(new CombatEvents.StateChanged(old, newState, ac.profile));
    }

    // ===== PIPELINE =====

    /** Build an observation from current game state. Does NOT require a Player reference. */
    private static CombatObservation observe(ActiveCombat ac) {
        return CombatObservation.builder()
                .threatTier(ac.lastThreatTier)
                .presenceLevel(ac.lastPresenceLevel)
                .encounterState(ac.lastEncounterState)
                .encounterDurationTicks(ac.encounterDuration)
                .timestamp(System.currentTimeMillis())
                .build();
    }

    /** Score a decision against the profile and current observation. */
    private static double score(CombatDecision decision, CombatObservation obs, CombatMemory memory,
                                 CombatProfile profile) {
        double score = 0.5; // baseline

        // Adjust by profile aggression bias
        if (isOffensiveType(decision.getDecisionType())) {
            score += (profile.getAggressionBias() - 0.5) * 0.4;
        }
        if (isDefensiveType(decision.getDecisionType())) {
            score += (profile.getDefenseWeight() - 0.5) * 0.4;
        }

        // Situational adjustments
        if (obs.isSelfHealthCritical() && isDefensiveType(decision.getDecisionType())) {
            score += 0.2;
        }
        if (obs.isTargetHealthCritical() && isOffensiveType(decision.getDecisionType())) {
            score += 0.2;
        }
        if (obs.isTargetHealingRecently() && isOffensiveType(decision.getDecisionType())) {
            score += 0.15; // Pressure the healer
        }

        // Pattern-based adaptation
        double holyRatio = memory.getHolyRatio();
        if (holyRatio > 0.8 && decision.getDecisionType().equals(CombatDecision.ADAPT_RESISTANCE)) {
            score += profile.getAdaptationRate() * 0.3;
        }
        double switchFreq = memory.getSwitchFrequency();
        if (switchFreq < 0.05 && decision.getDecisionType().equals(CombatDecision.PUNISH_PATTERN)) {
            score += profile.getAdaptationRate() * 0.25;
        }

        // Ability decisions: slight boost scaled by aggression, competes on equal footing
        if (decision.getDecisionType().equals(CombatDecision.ABILITY)) {
            score += profile.getAggressionBias() * 0.15;
        }

        return Math.max(0.0, Math.min(1.0, score));
    }

    /** Generate candidate decisions based on profile and observation. */
    private static List<CombatDecision> generateCandidates(CombatObservation obs, CombatMemory memory,
                                                            CombatProfile profile, UUID entityId) {
        List<CombatDecision> candidates = new ArrayList<>();

        // Always include basic options
        candidates.add(CombatDecision.builder()
                .decisionType(CombatDecision.MELEE_ATTACK)
                .priority(1).cooldownTicks(20)
                .reason("Standard engagement").build());

        candidates.add(CombatDecision.builder()
                .decisionType(CombatDecision.RANGED_ATTACK)
                .priority(1).cooldownTicks(30)
                .reason("Ranged option").build());

        // Defensive options
        if (obs.isSelfHealthCritical() || profile.getDefenseWeight() > 0.5) {
            candidates.add(CombatDecision.builder()
                    .decisionType(CombatDecision.DEFEND)
                    .priority(2).cooldownTicks(40)
                    .reason("Self-preservation").build());

            candidates.add(CombatDecision.builder()
                    .decisionType(CombatDecision.RETREAT)
                    .priority(2).cooldownTicks(60)
                    .reason("Create breathing room").build());
        }

        // Offensive options
        if (profile.getAggressionBias() > 0.5 || obs.isTargetHealthCritical()) {
            candidates.add(CombatDecision.builder()
                    .decisionType(CombatDecision.AOE_ATTACK)
                    .priority(2).cooldownTicks(50)
                    .reason("Pressure the target").build());

            candidates.add(CombatDecision.builder()
                    .decisionType(CombatDecision.GAP_CLOSE)
                    .priority(1).cooldownTicks(30)
                    .reason("Close the distance").build());
        }

        // Adaptation options (only when sufficient history exists)
        if (memory.hasSufficientHistory(5)) {
            double holyRatio = memory.getHolyRatio();
            if (holyRatio > 0.7) {
                candidates.add(CombatDecision.builder()
                        .decisionType(CombatDecision.ADAPT_RESISTANCE)
                        .priority(2).cooldownTicks(80)
                        .reason("Adapt to Holy over-reliance (ratio=" + String.format("%.2f", holyRatio) + ")")
                        .putParameter("resist_type", "holy").build());
            } else if (holyRatio < 0.3) {
                candidates.add(CombatDecision.builder()
                        .decisionType(CombatDecision.ADAPT_RESISTANCE)
                        .priority(2).cooldownTicks(80)
                        .reason("Adapt to Dark over-reliance (ratio=" + String.format("%.2f", holyRatio) + ")")
                        .putParameter("resist_type", "dark").build());
            }

            if (memory.getSwitchFrequency() < 0.05 && memory.observationCount() > 10) {
                candidates.add(CombatDecision.builder()
                        .decisionType(CombatDecision.PUNISH_PATTERN)
                        .priority(3).cooldownTicks(100)
                        .reason("Player is not switching states â€” punish predictability")
                        .putParameter("pattern", "static_state").build());
            }
        }

        // Ability candidates — gated by EliteAPI.isAbilityReady (elite path)
        if (entityId != null) {
            // Check if this entity has an active EliteProfile with abilities
            String eliteIdStr = profile.getConfig("elite_id", String.class);
            if (eliteIdStr != null) {
                EliteProfile eliteProfile = EliteAPI.getProfile(new net.minecraft.resources.ResourceLocation(eliteIdStr));
                if (eliteProfile != null) {
                    for (EliteProfile.AbilityRef ability : eliteProfile.getAbilities()) {
                        if (EliteAPI.isAbilityReady(entityId, ability.abilityId(), ability.cooldownTicks())) {
                            candidates.add(CombatDecision.builder()
                                    .decisionType(CombatDecision.ABILITY)
                                    .priority(2).cooldownTicks(ability.cooldownTicks())
                                    .reason("Ability: " + ability.abilityId())
                                    .putParameter("ability_id", ability.abilityId())
                                    .putParameter("entity_uuid", entityId.toString())
                                    .build());
                        }
                    }
                }
            }
        }

        return candidates;
    }

    /** Score all candidates and pick the best. */
    private static CombatDecision chooseBest(List<CombatDecision> candidates, CombatObservation obs,
                                              CombatMemory memory, CombatProfile profile) {
        CombatDecision best = null;
        double bestScore = -1.0;

        for (CombatDecision candidate : candidates) {
            double s = score(candidate, obs, memory, profile);
            candidate = candidate.withScore(s);

            // Priority breaks ties
            double effective = s + candidate.getPriority() * 0.05;

            if (effective > bestScore) {
                bestScore = effective;
                best = candidate;
            }
        }

        return best;
    }

    // ===== TICK-DRIVEN PIPELINE =====

    /** Advance the AI pipeline for all active encounters. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        for (Map.Entry<UUID, ActiveCombat> entry : active.entrySet()) {
            processTick(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<UUID, ActiveCombat> entry : entityCombat.entrySet()) {
            processTick(entry.getKey(), entry.getValue());
        }
    }

    private static void processTick(UUID id, ActiveCombat ac) {
        ac.tickCounter++;

        if (ac.tickCounter % AI_TICK_INTERVAL != 0) return;

        switch (ac.state) {
                case OBSERVING -> {
                    CombatObservation obs = observe(ac);
                    ac.memory.record(obs);
                    ac.lastObservation = obs;
                    MinecraftForge.EVENT_BUS.post(new CombatEvents.ObservationCreated(obs, ac.memory));
                    transition(ac, CombatState.EVALUATING);
                }
                case EVALUATING -> {
                    transition(ac, CombatState.DECIDING);
                }
                case DECIDING -> {
                    CombatObservation obs = ac.lastObservation;
                    if (obs == null) {
                        transition(ac, CombatState.OBSERVING);
                        break;
                    }

                    List<CombatDecision> candidates = generateCandidates(obs, ac.memory, ac.profile, id);
                    CombatDecision chosen = chooseBest(candidates, obs, ac.memory, ac.profile);

                    if (chosen != null) {
                        ac.lastDecision = chosen;
                        MinecraftForge.EVENT_BUS.post(new CombatEvents.DecisionGenerated(
                                obs, ac.profile, chosen, candidates.size()));
                        transition(ac, CombatState.EXECUTING);
                    } else {
                        transition(ac, CombatState.RECOVERING);
                    }
                }
                case EXECUTING -> {
                    if (ac.lastDecision != null) {
                        MinecraftForge.EVENT_BUS.post(new CombatEvents.DecisionChosen(
                                ac.lastDecision, ac.profile));
                        // If this was an ability decision, start its cooldown
                        if (ac.lastDecision.getDecisionType().equals(CombatDecision.ABILITY)) {
                            String abilityId = ac.lastDecision.getParameter("ability_id", String.class);
                            String entityUuidStr = ac.lastDecision.getParameter("entity_uuid", String.class);
                            if (abilityId != null && entityUuidStr != null) {
                                try {
                                    UUID eid = UUID.fromString(entityUuidStr);
                                    EliteAPI.useAbility(eid, abilityId, ac.lastDecision.getCooldownTicks());
                                } catch (IllegalArgumentException ignored) {}
                            }
                        }
                    }
                    ac.decisionCooldown = ac.profile.getDecisionCooldownTicks();
                    transition(ac, CombatState.RECOVERING);
                }
                case RECOVERING -> {
                    ac.decisionCooldown -= AI_TICK_INTERVAL;
                    if (ac.decisionCooldown <= 0) {
                        transition(ac, CombatState.OBSERVING);
                    }
                }
            }
        }
    
    // ===== AUTO-WIRING TO ENCOUNTER EVENTS =====

    /** When a Legendary+ encounter starts, init combat AI. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        if (!event.getContext().getThreatTier().isAtLeast(ThreatTier.LEGENDARY)) return;

        CombatProfile profile = selectProfile(event.getContext().getThreatTier());
        init(event.getContext().getEncounterId(), profile);
    }

    /** When an encounter ends, shutdown combat AI. */
    @SubscribeEvent
    public static void onEncounterEnded(EncounterEvents.Ended event) {
        shutdown(event.getContext().getEncounterId());
    }

    /** Clean up all AI state on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        for (UUID id : new ArrayList<>(active.keySet())) {
            shutdown(id);
        }
        // Sprint 36: entityCombat was left untouched here. Both maps are static, so they outlive
        // the server — any elite AI still registered would carry over into the next world loaded in
        // the same process and keep ticking against UUIDs that no longer exist there.
        for (UUID id : new ArrayList<>(entityCombat.keySet())) {
            shutdownEntity(id);
        }
    }

    // ===== PROFILE SELECTION =====

    /** Select a default profile based on Threat Tier. */
    private static CombatProfile selectProfile(ThreatTier tier) {
        return switch (tier) {
            case LEGENDARY -> CombatProfile.judge();
            case GODLIKE -> CombatProfile.patient();
            default -> CombatProfile.aggressive();
        };
    }

    // ===== DECISION TYPE HELPERS =====

    private static boolean isOffensiveType(net.minecraft.resources.ResourceLocation type) {
        return type.equals(CombatDecision.MELEE_ATTACK)
                || type.equals(CombatDecision.RANGED_ATTACK)
                || type.equals(CombatDecision.AOE_ATTACK)
                || type.equals(CombatDecision.GAP_CLOSE)
                || type.equals(CombatDecision.PUNISH_PATTERN);
    }

    private static boolean isDefensiveType(net.minecraft.resources.ResourceLocation type) {
        return type.equals(CombatDecision.DEFEND)
                || type.equals(CombatDecision.RETREAT)
                || type.equals(CombatDecision.CREATE_DISTANCE)
                || type.equals(CombatDecision.HEAL);
    }

    // ===== INNER TYPE =====

    static class ActiveCombat {
        final UUID encounterId;
        final CombatProfile profile;
        final CombatMemory memory;
        CombatState state;
        int tickCounter;
        int decisionCooldown;

        CombatObservation lastObservation;
        CombatDecision lastDecision;

        // Cached context from encounter (populated externally)
        ThreatTier lastThreatTier = ThreatTier.COMMON;
        PresenceLevel lastPresenceLevel = PresenceLevel.CALM;
        com.ember.duality.encounter.EncounterState lastEncounterState =
                com.ember.duality.encounter.EncounterState.INACTIVE;
        long encounterDuration;

        ActiveCombat(UUID encounterId, CombatProfile profile) {
            this.encounterId = encounterId;
            this.profile = profile;
            this.memory = new CombatMemory(profile.getMaxMemoryEntries());
            this.state = CombatState.IDLE;
        }
    }
}
