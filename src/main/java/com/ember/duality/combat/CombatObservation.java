package com.ember.duality.combat;

import com.ember.duality.balance.BalanceZone;
import com.ember.duality.encounter.EncounterState;
import com.ember.duality.presence.PresenceLevel;
import com.ember.duality.threat.ThreatTier;

import java.util.*;

/**
 * Immutable snapshot of the combat situation at a single point in time.
 *
 * Contains ONLY observations — measured facts about the current state.
 * No calculations happen outside the constructor. No gameplay logic.
 *
 * This is what the AI "sees" when it evaluates the situation.
 * Observations are consumed by CombatManager during the EVALUATING phase
 * and used to score potential decisions.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 07_ADAPTIVE_BOSS_AI.md §3 — The Observing Boss (What Bosses Observe)
 */
public class CombatObservation {

    // --- Distance & Positioning ---
    private final double distanceToTarget;
    private final boolean targetInMeleeRange;
    private final boolean targetInRangedRange;

    // --- Health ---
    private final float selfHealthPercent;
    private final float targetHealthPercent;
    private final boolean selfHealthCritical;
    private final boolean targetHealthCritical;
    private final boolean targetHealingRecently;

    // --- Duality State ---
    private final String targetActiveState;       // "HOLY", "UNHOLY", or null
    private final int targetCorruptionPercent;
    private final BalanceZone targetBalanceZone;
    private final double holyUsageRatio;           // 0.0 = all dark, 1.0 = all holy
    private final double darkUsageRatio;

    // --- Encounter ---
    private final EncounterState encounterState;
    private final long encounterDurationTicks;
    private final ThreatTier threatTier;
    private final PresenceLevel presenceLevel;

    // --- Recent Activity ---
    private final boolean targetSwitchedRecently;
    private final int recentSwitchCount;
    private final boolean perfectBalanceActive;
    private final boolean balanceBreakActive;
    private final boolean equinoxSlashUsed;

    // --- Damage ---
    private final double recentDamageDealt;
    private final double recentDamageTaken;
    private final double damageEfficiency;          // dealt / (dealt + taken)

    // --- Meta ---
    private final long timestamp;
    private final Map<String, Object> extra;

    private CombatObservation(Builder builder) {
        this.distanceToTarget = builder.distanceToTarget;
        this.targetInMeleeRange = builder.targetInMeleeRange;
        this.targetInRangedRange = builder.targetInRangedRange;
        this.selfHealthPercent = builder.selfHealthPercent;
        this.targetHealthPercent = builder.targetHealthPercent;
        this.selfHealthCritical = builder.selfHealthCritical;
        this.targetHealthCritical = builder.targetHealthCritical;
        this.targetHealingRecently = builder.targetHealingRecently;
        this.targetActiveState = builder.targetActiveState;
        this.targetCorruptionPercent = builder.targetCorruptionPercent;
        this.targetBalanceZone = builder.targetBalanceZone;
        this.holyUsageRatio = builder.holyUsageRatio;
        this.darkUsageRatio = builder.darkUsageRatio;
        this.encounterState = builder.encounterState;
        this.encounterDurationTicks = builder.encounterDurationTicks;
        this.threatTier = builder.threatTier;
        this.presenceLevel = builder.presenceLevel;
        this.targetSwitchedRecently = builder.targetSwitchedRecently;
        this.recentSwitchCount = builder.recentSwitchCount;
        this.perfectBalanceActive = builder.perfectBalanceActive;
        this.balanceBreakActive = builder.balanceBreakActive;
        this.equinoxSlashUsed = builder.equinoxSlashUsed;
        this.recentDamageDealt = builder.recentDamageDealt;
        this.recentDamageTaken = builder.recentDamageTaken;
        this.damageEfficiency = builder.damageEfficiency;
        this.timestamp = builder.timestamp;
        this.extra = Collections.unmodifiableMap(new HashMap<>(builder.extra));
    }

    // --- Getters ---
    public double getDistanceToTarget() { return distanceToTarget; }
    public boolean isTargetInMeleeRange() { return targetInMeleeRange; }
    public boolean isTargetInRangedRange() { return targetInRangedRange; }
    public float getSelfHealthPercent() { return selfHealthPercent; }
    public float getTargetHealthPercent() { return targetHealthPercent; }
    public boolean isSelfHealthCritical() { return selfHealthCritical; }
    public boolean isTargetHealthCritical() { return targetHealthCritical; }
    public boolean isTargetHealingRecently() { return targetHealingRecently; }
    public String getTargetActiveState() { return targetActiveState; }
    public int getTargetCorruptionPercent() { return targetCorruptionPercent; }
    public BalanceZone getTargetBalanceZone() { return targetBalanceZone; }
    public double getHolyUsageRatio() { return holyUsageRatio; }
    public double getDarkUsageRatio() { return darkUsageRatio; }
    public EncounterState getEncounterState() { return encounterState; }
    public long getEncounterDurationTicks() { return encounterDurationTicks; }
    public ThreatTier getThreatTier() { return threatTier; }
    public PresenceLevel getPresenceLevel() { return presenceLevel; }
    public boolean isTargetSwitchedRecently() { return targetSwitchedRecently; }
    public int getRecentSwitchCount() { return recentSwitchCount; }
    public boolean isPerfectBalanceActive() { return perfectBalanceActive; }
    public boolean isBalanceBreakActive() { return balanceBreakActive; }
    public boolean isEquinoxSlashUsed() { return equinoxSlashUsed; }
    public double getRecentDamageDealt() { return recentDamageDealt; }
    public double getRecentDamageTaken() { return recentDamageTaken; }
    public double getDamageEfficiency() { return damageEfficiency; }
    public long getTimestamp() { return timestamp; }

    @SuppressWarnings("unchecked")
    public <T> T getExtra(String key, Class<T> type) {
        Object v = extra.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private double distanceToTarget = Double.MAX_VALUE;
        private boolean targetInMeleeRange;
        private boolean targetInRangedRange;
        private float selfHealthPercent = 1.0f;
        private float targetHealthPercent = 1.0f;
        private boolean selfHealthCritical;
        private boolean targetHealthCritical;
        private boolean targetHealingRecently;
        private String targetActiveState;
        private int targetCorruptionPercent;
        private BalanceZone targetBalanceZone = BalanceZone.PERFECT_BALANCE;
        private double holyUsageRatio;
        private double darkUsageRatio;
        private EncounterState encounterState = EncounterState.INACTIVE;
        private long encounterDurationTicks;
        private ThreatTier threatTier = ThreatTier.COMMON;
        private PresenceLevel presenceLevel = PresenceLevel.CALM;
        private boolean targetSwitchedRecently;
        private int recentSwitchCount;
        private boolean perfectBalanceActive;
        private boolean balanceBreakActive;
        private boolean equinoxSlashUsed;
        private double recentDamageDealt;
        private double recentDamageTaken;
        private double damageEfficiency = 0.5;
        private long timestamp = System.currentTimeMillis();
        private final Map<String, Object> extra = new HashMap<>();

        public Builder distanceToTarget(double d) { this.distanceToTarget = d; return this; }
        public Builder targetInMeleeRange(boolean b) { this.targetInMeleeRange = b; return this; }
        public Builder targetInRangedRange(boolean b) { this.targetInRangedRange = b; return this; }
        public Builder selfHealthPercent(float p) { this.selfHealthPercent = p; return this; }
        public Builder targetHealthPercent(float p) { this.targetHealthPercent = p; return this; }
        public Builder selfHealthCritical(boolean b) { this.selfHealthCritical = b; return this; }
        public Builder targetHealthCritical(boolean b) { this.targetHealthCritical = b; return this; }
        public Builder targetHealingRecently(boolean b) { this.targetHealingRecently = b; return this; }
        public Builder targetActiveState(String s) { this.targetActiveState = s; return this; }
        public Builder targetCorruptionPercent(int p) { this.targetCorruptionPercent = p; return this; }
        public Builder targetBalanceZone(BalanceZone z) { this.targetBalanceZone = z; return this; }
        public Builder holyUsageRatio(double r) { this.holyUsageRatio = r; return this; }
        public Builder darkUsageRatio(double r) { this.darkUsageRatio = r; return this; }
        public Builder encounterState(EncounterState s) { this.encounterState = s; return this; }
        public Builder encounterDurationTicks(long t) { this.encounterDurationTicks = t; return this; }
        public Builder threatTier(ThreatTier t) { this.threatTier = t; return this; }
        public Builder presenceLevel(PresenceLevel l) { this.presenceLevel = l; return this; }
        public Builder targetSwitchedRecently(boolean b) { this.targetSwitchedRecently = b; return this; }
        public Builder recentSwitchCount(int c) { this.recentSwitchCount = c; return this; }
        public Builder perfectBalanceActive(boolean b) { this.perfectBalanceActive = b; return this; }
        public Builder balanceBreakActive(boolean b) { this.balanceBreakActive = b; return this; }
        public Builder equinoxSlashUsed(boolean b) { this.equinoxSlashUsed = b; return this; }
        public Builder recentDamageDealt(double d) { this.recentDamageDealt = d; return this; }
        public Builder recentDamageTaken(double d) { this.recentDamageTaken = d; return this; }
        public Builder damageEfficiency(double e) { this.damageEfficiency = e; return this; }
        public Builder timestamp(long t) { this.timestamp = t; return this; }
        public Builder putExtra(String k, Object v) { this.extra.put(k, v); return this; }

        public CombatObservation build() { return new CombatObservation(this); }
    }
}
