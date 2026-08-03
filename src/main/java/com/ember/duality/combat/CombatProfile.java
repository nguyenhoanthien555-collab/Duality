package com.ember.duality.combat;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Defines an AI personality profile for combat intelligence.
 *
 * A profile is a named set of configuration values that shape how
 * the AI observes, evaluates, and decides. Different bosses, elite
 * enemies, and even future Relic companions can each have their own
 * profile without changing any framework code.
 *
 * Profiles contain ONLY configuration — no gameplay logic, no execution.
 *
 * === WELL-KNOWN PROFILES ===
 * AGGRESSIVE  — short observation window, high offense weight
 * PATIENT     — long observation window, values counter-attacks
 * HUNTER      — prefers ranged engagement, stalks openings
 * DEFENSIVE   — values survival, reactive decision-making
 * JUDGE       — balanced, adapts to player patterns
 * BERSERKER   — minimal evaluation, high-risk decisions
 *
 * === DESIGN BIBLE REFERENCE ===
 * 07_ADAPTIVE_BOSS_AI.md §2 — Adaptive Philosophy
 * 07_ADAPTIVE_BOSS_AI.md §11 — Adaptation by Threat Tier
 */
public class CombatProfile {

    private final ResourceLocation profileId;
    private final String displayName;
    private final int observationWindowTicks;
    private final int decisionCooldownTicks;
    private final double aggressionBias;
    private final double defenseWeight;
    private final double adaptationRate;
    private final double patternThreshold;
    private final int maxMemoryEntries;
    private final Map<String, Object> config;

    private CombatProfile(Builder builder) {
        this.profileId = builder.profileId;
        this.displayName = builder.displayName;
        this.observationWindowTicks = builder.observationWindowTicks;
        this.decisionCooldownTicks = builder.decisionCooldownTicks;
        this.aggressionBias = builder.aggressionBias;
        this.defenseWeight = builder.defenseWeight;
        this.adaptationRate = builder.adaptationRate;
        this.patternThreshold = builder.patternThreshold;
        this.maxMemoryEntries = builder.maxMemoryEntries;
        this.config = Collections.unmodifiableMap(new HashMap<>(builder.config));
    }

    public ResourceLocation getProfileId() { return profileId; }
    public String getDisplayName() { return displayName; }
    public int getObservationWindowTicks() { return observationWindowTicks; }
    public int getDecisionCooldownTicks() { return decisionCooldownTicks; }
    public double getAggressionBias() { return aggressionBias; }
    public double getDefenseWeight() { return defenseWeight; }
    public double getAdaptationRate() { return adaptationRate; }
    public double getPatternThreshold() { return patternThreshold; }
    public int getMaxMemoryEntries() { return maxMemoryEntries; }

    @SuppressWarnings("unchecked")
    public <T> T getConfig(String key, Class<T> type) {
        Object v = config.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    // ===== WELL-KNOWN PROFILES =====

    public static final ResourceLocation AGGRESSIVE = new ResourceLocation("duality", "aggressive");
    public static final ResourceLocation PATIENT    = new ResourceLocation("duality", "patient");
    public static final ResourceLocation HUNTER     = new ResourceLocation("duality", "hunter");
    public static final ResourceLocation DEFENSIVE  = new ResourceLocation("duality", "defensive");
    public static final ResourceLocation JUDGE      = new ResourceLocation("duality", "judge");
    public static final ResourceLocation BERSERKER  = new ResourceLocation("duality", "berserker");

    // ===== PRESET FACTORIES =====

    public static CombatProfile aggressive() {
        return builder().profileId(AGGRESSIVE).displayName("Aggressive")
                .observationWindowTicks(100).decisionCooldownTicks(40)
                .aggressionBias(0.8).defenseWeight(0.1).adaptationRate(0.3)
                .patternThreshold(0.4).maxMemoryEntries(30).build();
    }

    public static CombatProfile patient() {
        return builder().profileId(PATIENT).displayName("Patient")
                .observationWindowTicks(200).decisionCooldownTicks(60)
                .aggressionBias(0.3).defenseWeight(0.5).adaptationRate(0.5)
                .patternThreshold(0.6).maxMemoryEntries(50).build();
    }

    public static CombatProfile hunter() {
        return builder().profileId(HUNTER).displayName("Hunter")
                .observationWindowTicks(160).decisionCooldownTicks(50)
                .aggressionBias(0.5).defenseWeight(0.3).adaptationRate(0.4)
                .patternThreshold(0.5).maxMemoryEntries(40).build();
    }

    public static CombatProfile defensive() {
        return builder().profileId(DEFENSIVE).displayName("Defensive")
                .observationWindowTicks(180).decisionCooldownTicks(30)
                .aggressionBias(0.2).defenseWeight(0.8).adaptationRate(0.5)
                .patternThreshold(0.5).maxMemoryEntries(40).build();
    }

    public static CombatProfile judge() {
        return builder().profileId(JUDGE).displayName("Judge")
                .observationWindowTicks(140).decisionCooldownTicks(60)
                .aggressionBias(0.5).defenseWeight(0.5).adaptationRate(0.6)
                .patternThreshold(0.6).maxMemoryEntries(60).build();
    }

    public static CombatProfile berserker() {
        return builder().profileId(BERSERKER).displayName("Berserker")
                .observationWindowTicks(60).decisionCooldownTicks(20)
                .aggressionBias(1.0).defenseWeight(0.0).adaptationRate(0.2)
                .patternThreshold(0.3).maxMemoryEntries(20).build();
    }

    // ===== BUILDER =====

    public static class Builder {
        private ResourceLocation profileId = new ResourceLocation("duality", "custom");
        private String displayName = "Custom";
        private int observationWindowTicks = 140;
        private int decisionCooldownTicks = 40;
        private double aggressionBias = 0.5;
        private double defenseWeight = 0.5;
        private double adaptationRate = 0.5;
        private double patternThreshold = 0.5;
        private int maxMemoryEntries = 40;
        private final Map<String, Object> config = new HashMap<>();

        public Builder profileId(ResourceLocation id) { this.profileId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder observationWindowTicks(int t) { this.observationWindowTicks = t; return this; }
        public Builder decisionCooldownTicks(int t) { this.decisionCooldownTicks = t; return this; }
        public Builder aggressionBias(double b) { this.aggressionBias = clamp(b); return this; }
        public Builder defenseWeight(double w) { this.defenseWeight = clamp(w); return this; }
        public Builder adaptationRate(double r) { this.adaptationRate = clamp(r); return this; }
        public Builder patternThreshold(double t) { this.patternThreshold = clamp(t); return this; }
        public Builder maxMemoryEntries(int m) { this.maxMemoryEntries = m; return this; }
        public Builder putConfig(String k, Object v) { this.config.put(k, v); return this; }

        private static double clamp(double v) { return Math.max(0.0, Math.min(1.0, v)); }

        public CombatProfile build() { return new CombatProfile(this); }
    }
}
