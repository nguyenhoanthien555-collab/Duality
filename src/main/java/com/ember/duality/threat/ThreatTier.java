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
 * The six spawn tiers map 1:1 to MobRarity for backward compatibility with existing systems.
 * TRANSCENDENT — the seventh tier, added by the 2026-09-12 revision of 04 — sits above the spawn
 * system entirely: reserved for exactly one summoned entity (the Arbiter), never rolled by
 * {@link #roll}, and never mapped to a MobRarity.
 */
public enum ThreatTier {

    COMMON("Common", ChatFormatting.GRAY, 0xAAAAAA, MobRarity.COMMON),
    UNCOMMON("Uncommon", ChatFormatting.GREEN, 0x55FF55, MobRarity.UNCOMMON),
    RARE("Rare", ChatFormatting.BLUE, 0x5555FF, MobRarity.RARE),
    EPIC("Epic", ChatFormatting.DARK_PURPLE, 0xAA00AA, MobRarity.EPIC),
    LEGENDARY("Legendary", ChatFormatting.GOLD, 0xFFAA00, MobRarity.LEGENDARY),
    GODLIKE("Godlike", ChatFormatting.DARK_RED, 0xFF0000, MobRarity.GODLIKE),

    /**
     * The seventh tier: above Godlike and outside the spawn system. Appended last so the six
     * spawn tiers keep their ordinals — {@link #fromMobRarity} still indexes MobRarity 0–5 onto
     * tiers 0–5, and every serialized consumer of this enum writes names, not ordinals (audited
     * 2026-09-12: ContentLoader JSON and CodexManager NBT both go through {@code valueOf}).
     */
    TRANSCENDENT("Transcendent", ChatFormatting.WHITE, 0xFFFFFF);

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

    /** For tiers beyond the spawn system, which have no backing rarity. */
    ThreatTier(String displayName, ChatFormatting color, int colorHex) {
        this(displayName, color, colorHex, null);
    }

    public String getDisplayName() { return displayName; }
    public ChatFormatting getColor() { return color; }
    public int getColorHex() { return colorHex; }

    /** The underlying MobRarity used for stat multipliers and spawning weights. Null for TRANSCENDENT. */
    public MobRarity getBackingRarity() { return backingRarity; }

    // Delegate stat accessors to backing rarity. TRANSCENDENT has none, so its delegates answer
    // as a tier outside the spawn system must: zero roll weight ({@link #roll} can therefore
    // never return it), neutral multipliers if anything ever consults them, full knockback
    // resistance, and no soul economy — the Arbiter is not a farm. Visual level reads at
    // Godlike intensity so VFX keyed on it does not spike past its tuned range.
    public double getWeight() { return backingRarity == null ? 0.0 : backingRarity.getWeight(); }
    public double getHpMultiplier() { return backingRarity == null ? 1.0 : backingRarity.getHpMult(); }
    public double getDamageMultiplier() { return backingRarity == null ? 1.0 : backingRarity.getDmgMult(); }
    public double getSpeedMultiplier() { return backingRarity == null ? 1.0 : backingRarity.getSpeedMult(); }
    public double getScale() { return backingRarity == null ? 1.0 : backingRarity.getScale(); }
    public double getKnockbackResist() { return backingRarity == null ? 1.0 : backingRarity.getKbResist(); }
    public int getSoulValue() { return backingRarity == null ? 0 : backingRarity.getSoulValue(); }
    public int getVisualLevel() { return backingRarity == null ? MobRarity.GODLIKE.getVisualLevel() : backingRarity.getVisualLevel(); }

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
