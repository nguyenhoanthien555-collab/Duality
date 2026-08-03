package com.ember.duality.loot;

import java.util.*;

/**
 * Immutable result of a loot generation roll.
 *
 * Contains the definition that was rolled, the quantity awarded,
 * the raw roll value (for debugging/analytics), any bonus flags
 * that were triggered, and a human-readable reason string.
 *
 * LootResult is handed to the presentation layer — inventory managers,
 * HUD notifications, VFX systems. The Loot Framework never spawns
 * items or modifies inventories directly.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 10_LOOT_FRAMEWORK.md §6 — Boss Rewards (The Boss Drop Contract)
 */
public class LootResult {

    private final LootDefinition definition;
    private final int quantity;
    private final double rollValue;
    private final Set<String> bonusFlags;
    private final String generationReason;
    private final long generatedTime;
    private final Map<String, Object> metadata;

    private LootResult(Builder builder) {
        this.definition = builder.definition;
        this.quantity = builder.quantity;
        this.rollValue = builder.rollValue;
        this.bonusFlags = Collections.unmodifiableSet(new HashSet<>(builder.bonusFlags));
        this.generationReason = builder.generationReason;
        this.generatedTime = builder.generatedTime;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public LootDefinition getDefinition() { return definition; }
    public int getQuantity() { return quantity; }
    public double getRollValue() { return rollValue; }
    public Set<String> getBonusFlags() { return bonusFlags; }
    public String getGenerationReason() { return generationReason; }
    public long getGeneratedTime() { return generatedTime; }

    public boolean hasBonus(String flag) { return bonusFlags.contains(flag); }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private LootDefinition definition;
        private int quantity = 1;
        private double rollValue;
        private final Set<String> bonusFlags = new HashSet<>();
        private String generationReason = "";
        private long generatedTime = System.currentTimeMillis();
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder definition(LootDefinition d) { this.definition = d; return this; }
        public Builder quantity(int q) { this.quantity = q; return this; }
        public Builder rollValue(double v) { this.rollValue = v; return this; }
        public Builder addBonusFlag(String f) { this.bonusFlags.add(f); return this; }
        public Builder generationReason(String r) { this.generationReason = r; return this; }
        public Builder generatedTime(long t) { this.generatedTime = t; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public LootResult build() {
            if (definition == null) throw new IllegalStateException("definition is required");
            return new LootResult(this);
        }
    }
}
