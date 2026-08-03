package com.ember.duality.loot;

/**
 * Reward quality tiers for the Loot Framework.
 *
 * Distinct from ThreatTier — this describes the REWARD, not the entity.
 * A Legendary boss drops RELIC-tier loot. A Godlike boss drops ANCIENT-tier.
 * The Arbiter drops TRANSCENDENT-tier, reserved for one-of-a-kind items.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 10_LOOT_FRAMEWORK.md §5 — Loot Identity by Threat Tier
 */
public enum LootTier {

    /** Basic materials from Common/Uncommon entities. */
    ORDINARY(0),

    /** Uncommon materials from Rare entities. */
    EXCEPTIONAL(1),

    /** Rare unique drops from Epic entities. */
    RELIC(2),

    /** Boss-specific materials from Legendary entities. */
    ANCIENT(3),

    /** One-of-a-kind items from Godlike entities. */
    MYTHIC(4),

    /** Ultimate rewards from The Arbiter. Single existence. */
    TRANSCENDENT(5);

    private final int level;

    LootTier(int level) {
        this.level = level;
    }

    public int getLevel() { return level; }

    public boolean isAtLeast(LootTier other) {
        return this.level >= other.level;
    }

    /** Returns true if this tier guarantees a unique drop on every kill. */
    public boolean isGuaranteed() {
        return this.level >= ANCIENT.level;
    }
}
