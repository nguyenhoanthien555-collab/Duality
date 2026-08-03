package com.ember.duality.combat;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Represents a possible action the AI could take.
 *
 * A decision is NOT an action. It is a SCORED CANDIDATE.
 * The boss or entity consuming this framework decides what to DO
 * with the chosen decision. The framework only generates, scores,
 * and publishes the best candidate.
 *
 * Each decision has:
 * - A unique ID for tracking
 * - A priority tier (higher = more urgent)
 * - A score (0.0–1.0, computed during evaluation)
 * - A cooldown (minimum ticks between uses)
 * - A human-readable reason for debugging
 *
 * === DESIGN BIBLE REFERENCE ===
 * 07_ADAPTIVE_BOSS_AI.md §5 — Counterplay (How Bosses Respond)
 */
public class CombatDecision {

    private final String decisionId;
    private final ResourceLocation decisionType;
    private final int priority;
    private final double score;
    private final int cooldownTicks;
    private final String reason;
    private final Map<String, Object> parameters;

    private CombatDecision(Builder builder) {
        this.decisionId = builder.decisionId;
        this.decisionType = builder.decisionType;
        this.priority = builder.priority;
        this.score = builder.score;
        this.cooldownTicks = builder.cooldownTicks;
        this.reason = builder.reason;
        this.parameters = Collections.unmodifiableMap(new HashMap<>(builder.parameters));
    }

    public String getDecisionId() { return decisionId; }
    public ResourceLocation getDecisionType() { return decisionType; }
    public int getPriority() { return priority; }
    public double getScore() { return score; }
    public int getCooldownTicks() { return cooldownTicks; }
    public String getReason() { return reason; }

    @SuppressWarnings("unchecked")
    public <T> T getParameter(String key, Class<T> type) {
        Object v = parameters.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public Map<String, Object> getParameters() { return parameters; }

    /** Returns a copy of this decision with a new score. */
    public CombatDecision withScore(double newScore) {
        return new Builder()
                .decisionId(this.decisionId)
                .decisionType(this.decisionType)
                .priority(this.priority)
                .score(newScore)
                .cooldownTicks(this.cooldownTicks)
                .reason(this.reason)
                .putAllParameters(this.parameters)
                .build();
    }

    public static Builder builder() { return new Builder(); }

    // ===== WELL-KNOWN DECISION TYPES =====

    public static final ResourceLocation MELEE_ATTACK    = new ResourceLocation("duality", "melee_attack");
    public static final ResourceLocation RANGED_ATTACK   = new ResourceLocation("duality", "ranged_attack");
    public static final ResourceLocation AOE_ATTACK      = new ResourceLocation("duality", "aoe_attack");
    public static final ResourceLocation DEFEND          = new ResourceLocation("duality", "defend");
    public static final ResourceLocation RETREAT         = new ResourceLocation("duality", "retreat");
    public static final ResourceLocation GAP_CLOSE       = new ResourceLocation("duality", "gap_close");
    public static final ResourceLocation CREATE_DISTANCE = new ResourceLocation("duality", "create_distance");
    public static final ResourceLocation HEAL            = new ResourceLocation("duality", "heal");
    public static final ResourceLocation BUFF            = new ResourceLocation("duality", "buff");
    public static final ResourceLocation DEBUFF          = new ResourceLocation("duality", "debuff");
    public static final ResourceLocation SUMMON          = new ResourceLocation("duality", "summon");
    public static final ResourceLocation PHASE_TRANSITION = new ResourceLocation("duality", "phase_transition");
    public static final ResourceLocation ADAPT_RESISTANCE = new ResourceLocation("duality", "adapt_resistance");
    public static final ResourceLocation PUNISH_PATTERN  = new ResourceLocation("duality", "punish_pattern");
    public static final ResourceLocation ABILITY           = new ResourceLocation("duality", "ability");

    public static class Builder {
        private String decisionId = UUID.randomUUID().toString();
        private ResourceLocation decisionType = MELEE_ATTACK;
        private int priority;
        private double score;
        private int cooldownTicks;
        private String reason = "";
        private final Map<String, Object> parameters = new HashMap<>();

        public Builder decisionId(String id) { this.decisionId = id; return this; }
        public Builder decisionType(ResourceLocation t) { this.decisionType = t; return this; }
        public Builder priority(int p) { this.priority = p; return this; }
        public Builder score(double s) { this.score = s; return this; }
        public Builder cooldownTicks(int t) { this.cooldownTicks = t; return this; }
        public Builder reason(String r) { this.reason = r; return this; }
        public Builder putParameter(String k, Object v) { this.parameters.put(k, v); return this; }
        public Builder putAllParameters(Map<String, Object> m) { this.parameters.putAll(m); return this; }

        public CombatDecision build() { return new CombatDecision(this); }
    }
}
