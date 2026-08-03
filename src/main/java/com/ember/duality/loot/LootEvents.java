package com.ember.duality.loot;

import net.minecraftforge.eventbus.api.Event;

import java.util.List;

/**
 * Custom Forge events for the Loot Framework.
 *
 * Other systems subscribe to these events to react to loot generation
 * without polling. Fired on the Forge EVENT_BUS.
 *
 * The framework generates LootResults and publishes events.
 * Inventory systems, HUD, VFX, and sound systems consume them.
 * The framework never spawns items directly.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 01_CORE_FRAMEWORK.md §5 — Event-Driven Architecture
 * 10_LOOT_FRAMEWORK.md §6 — Boss Rewards
 */
public final class LootEvents {

    private LootEvents() {}

    /** Fired when loot generation begins for a context. */
    public static class LootGenerationStarted extends Event {
        private final LootContext context;
        public LootGenerationStarted(LootContext ctx) { this.context = ctx; }
        public LootContext getContext() { return context; }
    }

    /** Fired when an individual loot definition is rolled. */
    public static class LootRolled extends Event {
        private final LootDefinition definition;
        private final LootContext context;
        private final double rollValue;
        private boolean success;
        public LootRolled(LootDefinition def, LootContext ctx, double roll) {
            this.definition = def;
            this.context = ctx;
            this.rollValue = roll;
            this.success = true;
        }
        public LootDefinition getDefinition() { return definition; }
        public LootContext getContext() { return context; }
        public double getRollValue() { return rollValue; }
        public boolean isSuccess() { return success; }
        public void setSuccess(boolean s) { this.success = s; }
    }

    /** Fired when a LootResult is generated from a successful roll. */
    public static class LootGenerated extends Event {
        private final LootResult lootResult;
        private final LootContext context;
        public LootGenerated(LootResult result, LootContext ctx) {
            this.lootResult = result;
            this.context = ctx;
        }
        public LootResult getLootResult() { return lootResult; }
        public LootContext getContext() { return context; }
    }

    /** Fired when loot is actually granted to a player. */
    public static class LootGranted extends Event {
        private final LootResult lootResult;
        private final java.util.UUID playerId;
        public LootGranted(LootResult result, java.util.UUID playerId) {
            this.lootResult = result;
            this.playerId = playerId;
        }
        public LootResult getLootResult() { return lootResult; }
        public java.util.UUID getPlayerId() { return playerId; }
    }

    /** Fired when loot generation is modified mid-process (cancellable modification). */
    public static class LootModified extends Event {
        private final LootContext context;
        private final List<LootResult> results;
        public LootModified(LootContext ctx, List<LootResult> results) {
            this.context = ctx;
            this.results = results;
        }
        public LootContext getContext() { return context; }
        public List<LootResult> getResults() { return results; }
    }

    /** Fired when a loot definition's conditions fail evaluation. */
    public static class LootRejected extends Event {
        private final LootDefinition definition;
        private final LootContext context;
        private final String reason;
        public LootRejected(LootDefinition def, LootContext ctx, String reason) {
            this.definition = def;
            this.context = ctx;
            this.reason = reason;
        }
        public LootDefinition getDefinition() { return definition; }
        public LootContext getContext() { return context; }
        public String getReason() { return reason; }
    }
}
