package com.ember.duality.threat;

import com.ember.duality.mob.rarity.MobRarity;
import net.minecraft.ChatFormatting;

/**
 * Canonical Threat Tier as defined by 04_THREAT_FRAMEWORK.md.
 *
 * Threat is the universal language describing an entity's presence, influence,
 * and significance. It is NOT equivalent to HP, damage output, or boss status.
 *
 * This enum is the single source of truth for entity classification.
 * All systems query Threat through ThreatAPI, never through implementation details.
 *
 * Mapped 1:1 to MobRarity for backward compatibility with existing systems.
 */
public enum ThreatTier {

    COMMON("Common", ChatFormatting.GRAY, 0xAAAAAA, MobRarity.COMMON),
    UNCOMMON("Uncommon", ChatFormatting.GREEN, 0x55FF55, MobRarity.UNCOMMON),
    RARE("Rare", ChatFormatting.BLUE, 0x5555FF, MobRarity.RARE),
    EPIC("Epic", ChatFormatting.DARK_PURPLE, 0xAA00AA, MobRarity.EPIC),
    LEGENDARY("Legendary", ChatFormatting.GOLD, 0xFFAA00, MobRarity.LEGENDARY),
    GODLIKE("Godlike", ChatFormatting.DARK_RED, 0xFF0000, MobRarity.GODLIKE);

    private final String displayName;
    private final ChatFormatting color;
    private final int colorHex;
    private final MobRarity backingRarity;

    ThreatTier(String displayName, ChatFormatting color, int colorHex, MobRarity backingRarity) {
        this.displayName = displayName;
        this.color = color;
        this.colorHex = colorHex;
        this.backingRarity = backingRarity;
    }

    public String getDisplayName() { return displayName; }
    public ChatFormatting getColor() { return color; }
    public int getColorHex() { return colorHex; }

    /** The underlying MobRarity used for stat multipliers and spawning weights. */
    public MobRarity getBackingRarity() { return backingRarity; }

    // Delegate stat accessors to backing rarity
    public double getWeight() { return backingRarity.getWeight(); }
    public double getHpMultiplier() { return backingRarity.getHpMult(); }
    public double getDamageMultiplier() { return backingRarity.getDmgMult(); }
    public double getSpeedMultiplier() { return backingRarity.getSpeedMult(); }
    public double getScale() { return backingRarity.getScale(); }
    public double getKnockbackResist() { return backingRarity.getKbResist(); }
    public int getSoulValue() { return backingRarity.getSoulValue(); }
    public int getVisualLevel() { return backingRarity.getVisualLevel(); }

    public boolean isAtLeast(ThreatTier other) {
        return this.ordinal() >= other.ordinal();
    }

    /** Convert from the legacy MobRarity enum. */
    public static ThreatTier fromMobRarity(MobRarity rarity) {
        return values()[rarity.ordinal()];
    }

    /** Roll a random ThreatTier given a normalized [0, totalWeight) value. */
    public static ThreatTier roll(double roll) {
        double cumulative = 0;
        for (ThreatTier t : values()) {
            cumulative += t.getWeight();
            if (roll < cumulative) return t;
        }
        return COMMON;
    }
}
