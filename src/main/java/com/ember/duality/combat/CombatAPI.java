package com.ember.duality.combat;

import java.util.*;

/**
 * Public API for the Combat Intelligence Framework.
 *
 * All other systems query combat AI state through this interface.
 * Never access CombatManager directly.
 *
 * === USAGE ===
 * // Check what the AI is doing
 * CombatState state = CombatAPI.getCurrentState(encounterId);
 * CombatObservation obs = CombatAPI.getObservation(encounterId);
 * CombatDecision chosen = CombatAPI.getDecision(encounterId);
 *
 * // Feed data into the AI's memory (called by external systems)
 * CombatAPI.recordMeleeAttack(encounterId);
 * CombatAPI.recordHolyUsage(encounterId);
 * CombatAPI.recordDamageDealt(encounterId, 15.0);
 *
 * // Manually trigger evaluation
 * CombatAPI.requestEvaluation(encounterId);
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §9 — API Philosophy
 * 07_ADAPTIVE_BOSS_AI.md §3-5 — Observing, Learning, Counterplay
 */
public final class CombatAPI {

    private CombatAPI() {}

    // ===== QUERIES =====

    /** Returns the current AI state for an encounter, or IDLE. */
    public static CombatState getCurrentState(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        return ac != null ? ac.state : CombatState.IDLE;
    }

    /** Returns the most recent observation, or null. */
    public static CombatObservation getObservation(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        return ac != null ? ac.lastObservation : null;
    }

    /** Returns the combat memory for this encounter, or null. */
    public static CombatMemory getMemory(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        return ac != null ? ac.memory : null;
    }

    /** Returns the most recently chosen decision, or null. */
    public static CombatDecision getDecision(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        return ac != null ? ac.lastDecision : null;
    }

    /** Returns the active profile, or null. */
    public static CombatProfile getProfile(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        return ac != null ? ac.profile : null;
    }

    /** Returns true if combat AI is active for this encounter. */
    public static boolean isActive(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        return ac != null && ac.state.isActive();
    }

    // ===== MANUAL CONTROL =====

    /** Force the AI to immediately begin a new evaluation cycle. */
    public static void requestEvaluation(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null && ac.state == CombatState.RECOVERING) {
            ac.decisionCooldown = 0;
        }
    }

    /** Initialize combat AI with a custom profile. */
    public static void init(UUID encounterId, CombatProfile profile) {
        CombatManager.init(encounterId, profile);
    }

    /** Shutdown combat AI for an encounter. */
    public static void shutdown(UUID encounterId) {
        CombatManager.shutdown(encounterId);
    }

    // ===== MEMORY FEEDERS =====

    /** Record a melee attack in the AI's memory. */
    public static void recordMeleeAttack(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.incrementMelee();
    }

    /** Record a ranged attack in the AI's memory. */
    public static void recordRangedAttack(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.incrementRanged();
    }

    /** Record Holy state usage. */
    public static void recordHolyUsage(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.incrementHoly();
    }

    /** Record Dark state usage. */
    public static void recordDarkUsage(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.incrementDark();
    }

    /** Record a state switch. */
    public static void recordSwitch(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.incrementSwitch();
    }

    /** Record a heal event. */
    public static void recordHeal(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.incrementHeal();
    }

    /** Record a dodge event. */
    public static void recordDodge(UUID encounterId) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.incrementDodge();
    }

    /** Record damage dealt by the player. */
    public static void recordDamageDealt(UUID encounterId, double amount) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.recordDamageDealt(amount);
    }

    /** Record damage taken by the player. */
    public static void recordDamageTaken(UUID encounterId, double amount) {
        CombatManager.ActiveCombat ac = CombatManager.active.get(encounterId);
        if (ac != null) ac.memory.recordDamageTaken(amount);
    }
}
