package com.ember.duality.loot;

import com.ember.duality.threat.ThreatTier;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * Immutable static definition of a loot entry.
 *
 * Defines WHAT can drop, its rarity, and under what CONDITIONS
 * it becomes available. This is registration data — the template
 * from which LootResults are generated at runtime.
 *
 * Conditions are data-driven. A definition can require:
 * - Specific boss tags ("arbiter", "warden")
 * - Minimum Threat Tier
 * - Specific encounter result (VICTORY, FAILURE)
 * - Minimum Affinity threshold
 * - Active world event type
 *
 * No runtime logic. Pure configuration.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 10_LOOT_FRAMEWORK.md §5-6 — Loot Identity, Boss Rewards
 */
public class LootDefinition {

    private final ResourceLocation lootId;
    private final String displayName;
    private final LootTier tier;
    private final LootType type;
    private final double weight;
    private final int minQuantity;
    private final int maxQuantity;
    private final boolean guaranteed;
    private final boolean firstKillOnly;
    private final Set<String> requiredBossTags;
    private final ThreatTier requiredThreat;
    private final String requiredEncounterResult;
    private final int requiredAffinity;
    private final ResourceLocation requiredWorldEvent;
    private final Map<String, Object> conditions;
    private final Map<String, Object> metadata;

    private LootDefinition(Builder builder) {
        this.lootId = builder.lootId;
        this.displayName = builder.displayName;
        this.tier = builder.tier;
        this.type = builder.type;
        this.weight = builder.weight;
        this.minQuantity = builder.minQuantity;
        this.maxQuantity = builder.maxQuantity;
        this.guaranteed = builder.guaranteed;
        this.firstKillOnly = builder.firstKillOnly;
        this.requiredBossTags = Collections.unmodifiableSet(new HashSet<>(builder.requiredBossTags));
        this.requiredThreat = builder.requiredThreat;
        this.requiredEncounterResult = builder.requiredEncounterResult;
        this.requiredAffinity = builder.requiredAffinity;
        this.requiredWorldEvent = builder.requiredWorldEvent;
        this.conditions = Collections.unmodifiableMap(new HashMap<>(builder.conditions));
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public ResourceLocation getLootId() { return lootId; }
    public String getDisplayName() { return displayName; }
    public LootTier getTier() { return tier; }
    public LootType getType() { return type; }
    public double getWeight() { return weight; }
    public int getMinQuantity() { return minQuantity; }
    public int getMaxQuantity() { return maxQuantity; }
    public boolean isGuaranteed() { return guaranteed; }
    public boolean isFirstKillOnly() { return firstKillOnly; }
    public Set<String> getRequiredBossTags() { return requiredBossTags; }
    public ThreatTier getRequiredThreat() { return requiredThreat; }
    public String getRequiredEncounterResult() { return requiredEncounterResult; }
    public int getRequiredAffinity() { return requiredAffinity; }
    public ResourceLocation getRequiredWorldEvent() { return requiredWorldEvent; }

    @SuppressWarnings("unchecked")
    public <T> T getCondition(String key, Class<T> type) {
        Object v = conditions.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private ResourceLocation lootId;
        private String displayName = "Unknown Loot";
        private LootTier tier = LootTier.ORDINARY;
        private LootType type = LootType.ITEM;
        private double weight = 1.0;
        private int minQuantity = 1;
        private int maxQuantity = 1;
        private boolean guaranteed;
        private boolean firstKillOnly;
        private final Set<String> requiredBossTags = new HashSet<>();
        private ThreatTier requiredThreat;
        private String requiredEncounterResult;
        private int requiredAffinity;
        private ResourceLocation requiredWorldEvent;
        private final Map<String, Object> conditions = new HashMap<>();
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder lootId(ResourceLocation id) { this.lootId = id; return this; }
        public Builder displayName(String n) { this.displayName = n; return this; }
        public Builder tier(LootTier t) { this.tier = t; return this; }
        public Builder type(LootType t) { this.type = t; return this; }
        public Builder weight(double w) { this.weight = w; return this; }
        public Builder minQuantity(int q) { this.minQuantity = q; return this; }
        public Builder maxQuantity(int q) { this.maxQuantity = q; return this; }
        public Builder guaranteed(boolean g) { this.guaranteed = g; return this; }
        public Builder firstKillOnly(boolean f) { this.firstKillOnly = f; return this; }
        public Builder addRequiredBossTag(String t) { this.requiredBossTags.add(t); return this; }
        public Builder requiredThreat(ThreatTier t) { this.requiredThreat = t; return this; }
        public Builder requiredEncounterResult(String r) { this.requiredEncounterResult = r; return this; }
        public Builder requiredAffinity(int a) { this.requiredAffinity = a; return this; }
        public Builder requiredWorldEvent(ResourceLocation e) { this.requiredWorldEvent = e; return this; }
        public Builder putCondition(String k, Object v) { this.conditions.put(k, v); return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public LootDefinition build() {
            if (lootId == null) throw new IllegalStateException("lootId is required");
            return new LootDefinition(this);
        }
    }
}
