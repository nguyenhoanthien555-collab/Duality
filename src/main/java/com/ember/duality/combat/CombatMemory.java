package com.ember.duality.combat;

import java.util.*;

/**
 * Bounded rolling memory of recent combat events.
 *
 * Stores observations over a sliding window so the AI can detect
 * patterns rather than reacting to single actions. The memory is
 * intentionally bounded — old entries are evicted when capacity
 * is reached.
 *
 * Contains rolling averages and counters for:
 * - Damage dealt / taken
 * - Melee vs ranged attack ratio
 * - Holy vs Dark state usage
 * - Switch frequency
 * - Healing events
 * - Dodge events
 *
 * === DESIGN BIBLE REFERENCE ===
 * 07_ADAPTIVE_BOSS_AI.md §3.2 — The Observation Window
 * 07_ADAPTIVE_BOSS_AI.md §4.3 — Bosses Forget
 */
public class CombatMemory {

    private final int maxEntries;
    private final Deque<CombatObservation> observations;
    private final Deque<Double> damageDealtHistory;
    private final Deque<Double> damageTakenHistory;

    // Rolling counters (incremented by external systems via CombatAPI)
    private int recentMeleeAttacks;
    private int recentRangedAttacks;
    private int recentHolyUsage;
    private int recentDarkUsage;
    private int recentSwitches;
    private int recentHeals;
    private int recentDodges;

    // Cumulative
    private double totalDamageDealt;
    private double totalDamageTaken;
    private long encounterStartTime;

    public CombatMemory(int maxEntries) {
        this.maxEntries = maxEntries;
        this.observations = new ArrayDeque<>(maxEntries);
        this.damageDealtHistory = new ArrayDeque<>(maxEntries);
        this.damageTakenHistory = new ArrayDeque<>(maxEntries);
        this.encounterStartTime = System.currentTimeMillis();
    }

    // ===== OBSERVATION STORAGE =====

    /** Add a new observation snapshot. Evicts oldest if at capacity. */
    public void record(CombatObservation obs) {
        while (observations.size() >= maxEntries) {
            observations.pollFirst();
        }
        observations.addLast(obs);
    }

    /** Returns all observations in the current window (oldest first). */
    public List<CombatObservation> getRecentObservations() {
        return new ArrayList<>(observations);
    }

    /** Returns the most recent observation, or null. */
    public CombatObservation getLatestObservation() {
        return observations.peekLast();
    }

    /** Number of observations currently stored. */
    public int observationCount() {
        return observations.size();
    }

    // ===== DAMAGE TRACKING =====

    /** Record damage dealt. */
    public void recordDamageDealt(double amount) {
        totalDamageDealt += amount;
        while (damageDealtHistory.size() >= maxEntries) {
            damageDealtHistory.pollFirst();
        }
        damageDealtHistory.addLast(amount);
    }

    /** Record damage taken. */
    public void recordDamageTaken(double amount) {
        totalDamageTaken += amount;
        while (damageTakenHistory.size() >= maxEntries) {
            damageTakenHistory.pollFirst();
        }
        damageTakenHistory.addLast(amount);
    }

    /** Rolling average of recent damage dealt. */
    public double getAverageDamageDealt() {
        int size = damageDealtHistory.size();
        if (size == 0) return 0.0;
        double sum = 0.0;
        for (double v : damageDealtHistory) {
            sum += v;
        }
        return sum / size;
    }

    /** Rolling average of recent damage taken. */
    public double getAverageDamageTaken() {
        int size = damageTakenHistory.size();
        if (size == 0) return 0.0;
        double sum = 0.0;
        for (double v : damageTakenHistory) {
            sum += v;
        }
        return sum / size;
    }

    public double getTotalDamageDealt() { return totalDamageDealt; }
    public double getTotalDamageTaken() { return totalDamageTaken; }

    /** Damage efficiency: dealt / (dealt + taken). 0.5 = even trade. */
    public double getDamageEfficiency() {
        double total = totalDamageDealt + totalDamageTaken;
        return total > 0 ? totalDamageDealt / total : 0.5;
    }

    // ===== ATTACK TYPE TRACKING =====

    public void incrementMelee() { recentMeleeAttacks++; }
    public void incrementRanged() { recentRangedAttacks++; }

    /** Ratio of melee attacks in the current window. 1.0 = all melee, 0.0 = all ranged. */
    public double getMeleeRatio() {
        int total = recentMeleeAttacks + recentRangedAttacks;
        return total > 0 ? (double) recentMeleeAttacks / total : 0.5;
    }

    // ===== STATE TRACKING =====

    public void incrementHoly() { recentHolyUsage++; }
    public void incrementDark() { recentDarkUsage++; }
    public void incrementSwitch() { recentSwitches++; }
    public void incrementHeal() { recentHeals++; }
    public void incrementDodge() { recentDodges++; }

    /** Ratio of Holy state usage. 1.0 = all Holy, 0.0 = all Dark. */
    public double getHolyRatio() {
        int total = recentHolyUsage + recentDarkUsage;
        return total > 0 ? (double) recentHolyUsage / total : 0.5;
    }

    public int getRecentSwitches() { return recentSwitches; }
    public int getRecentHeals() { return recentHeals; }
    public int getRecentDodges() { return recentDodges; }

    /** Switch frequency per observation window (switches per observation). */
    public double getSwitchFrequency() {
        int count = observations.size();
        return count > 0 ? (double) recentSwitches / count : 0.0;
    }

    // ===== WINDOW MANAGEMENT =====

    /** Reset all rolling counters. Called when the encounter ends. */
    public void resetCounters() {
        recentMeleeAttacks = 0;
        recentRangedAttacks = 0;
        recentHolyUsage = 0;
        recentDarkUsage = 0;
        recentSwitches = 0;
        recentHeals = 0;
        recentDodges = 0;
    }

    /** Full reset. Called on encounter start. */
    public void reset() {
        observations.clear();
        damageDealtHistory.clear();
        damageTakenHistory.clear();
        resetCounters();
        totalDamageDealt = 0;
        totalDamageTaken = 0;
        encounterStartTime = System.currentTimeMillis();
    }

    public long getEncounterStartTime() { return encounterStartTime; }
    public int getMaxEntries() { return maxEntries; }

    /** Returns true if enough observations exist for pattern detection. */
    public boolean hasSufficientHistory(int minObservations) {
        return observations.size() >= minObservations;
    }
}
