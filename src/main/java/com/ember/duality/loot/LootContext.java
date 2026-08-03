package com.ember.duality.loot;

import com.ember.duality.boss.BossContext;
import com.ember.duality.boss.BossProfile;
import com.ember.duality.encounter.EncounterContext;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable runtime snapshot of the context in which loot is generated.
 *
 * Contains everything the LootManager needs to evaluate conditions
 * and roll rewards: what boss was defeated, by whom, under what
 * circumstances, and with what level of mastery exhibited.
 *
 * This is the "story" of the encounter — the data that lets the
 * framework decide what the player has earned.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 10_LOOT_FRAMEWORK.md §3 — Risk and Reward
 * 10_LOOT_FRAMEWORK.md §5 — Loot Identity by Threat Tier
 */
public class LootContext {

    private final BossProfile bossProfile;
    private final BossContext bossContext;
    private final ThreatTier threatTier;
    private final EncounterContext encounterContext;
    private final ResourceLocation presenceLevel;
    private final String combatResult;
    private final long elapsedTime;
    private final int deaths;
    private final double damageTaken;
    private final int perfectBalanceCount;
    private final int balanceBreakCount;
    private final int affinity;
    private final ResourceLocation worldEvent;
    private final Set<UUID> participants;
    private final ResourceLocation difficulty;
    private final ResourceLocation dimension;
    private final Map<String, Object> metadata;

    private LootContext(Builder builder) {
        this.bossProfile = builder.bossProfile;
        this.bossContext = builder.bossContext;
        this.threatTier = builder.threatTier;
        this.encounterContext = builder.encounterContext;
        this.presenceLevel = builder.presenceLevel;
        this.combatResult = builder.combatResult;
        this.elapsedTime = builder.elapsedTime;
        this.deaths = builder.deaths;
        this.damageTaken = builder.damageTaken;
        this.perfectBalanceCount = builder.perfectBalanceCount;
        this.balanceBreakCount = builder.balanceBreakCount;
        this.affinity = builder.affinity;
        this.worldEvent = builder.worldEvent;
        this.participants = Collections.unmodifiableSet(new HashSet<>(builder.participants));
        this.difficulty = builder.difficulty;
        this.dimension = builder.dimension;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public BossProfile getBossProfile() { return bossProfile; }
    public BossContext getBossContext() { return bossContext; }
    public ThreatTier getThreatTier() { return threatTier; }
    public EncounterContext getEncounterContext() { return encounterContext; }
    public ResourceLocation getPresenceLevel() { return presenceLevel; }
    public String getCombatResult() { return combatResult; }
    public long getElapsedTime() { return elapsedTime; }
    public int getDeaths() { return deaths; }
    public double getDamageTaken() { return damageTaken; }
    public int getPerfectBalanceCount() { return perfectBalanceCount; }
    public int getBalanceBreakCount() { return balanceBreakCount; }
    public int getAffinity() { return affinity; }
    public ResourceLocation getWorldEvent() { return worldEvent; }
    public Set<UUID> getParticipants() { return participants; }
    public ResourceLocation getDifficulty() { return difficulty; }
    public ResourceLocation getDimension() { return dimension; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private BossProfile bossProfile;
        private BossContext bossContext;
        private ThreatTier threatTier = ThreatTier.COMMON;
        private EncounterContext encounterContext;
        private ResourceLocation presenceLevel;
        private String combatResult = "VICTORY";
        private long elapsedTime;
        private int deaths;
        private double damageTaken;
        private int perfectBalanceCount;
        private int balanceBreakCount;
        private int affinity;
        private ResourceLocation worldEvent;
        private final Set<UUID> participants = new HashSet<>();
        private ResourceLocation difficulty;
        private ResourceLocation dimension;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder bossProfile(BossProfile p) { this.bossProfile = p; return this; }
        public Builder bossContext(BossContext c) { this.bossContext = c; return this; }
        public Builder threatTier(ThreatTier t) { this.threatTier = t; return this; }
        public Builder encounterContext(EncounterContext c) { this.encounterContext = c; return this; }
        public Builder presenceLevel(ResourceLocation l) { this.presenceLevel = l; return this; }
        public Builder combatResult(String r) { this.combatResult = r; return this; }
        public Builder elapsedTime(long t) { this.elapsedTime = t; return this; }
        public Builder deaths(int d) { this.deaths = d; return this; }
        public Builder damageTaken(double d) { this.damageTaken = d; return this; }
        public Builder perfectBalanceCount(int c) { this.perfectBalanceCount = c; return this; }
        public Builder balanceBreakCount(int c) { this.balanceBreakCount = c; return this; }
        public Builder affinity(int a) { this.affinity = a; return this; }
        public Builder worldEvent(ResourceLocation e) { this.worldEvent = e; return this; }
        public Builder addParticipant(UUID p) { this.participants.add(p); return this; }
        public Builder difficulty(ResourceLocation d) { this.difficulty = d; return this; }
        public Builder dimension(ResourceLocation d) { this.dimension = d; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public LootContext build() {
            return new LootContext(this);
        }
    }
}
