package com.ember.duality.item;

/**
 * Elemental-application progression for Charm variants. Tiers intentionally increase aura
 * strength and persistence rather than direct skill damage.
 */
public enum ElementCharmTier {
    BASE("", 0, 1.00),
    PLUS("+", 1, 1.15),
    GREATER("Greater ", 1, 1.30),
    SUPERIOR("Superior ", 2, 1.45),
    MASTERWORK("Masterwork ", 2, 1.60);

    private final String displayPrefix;
    private final int intensityBonus;
    private final double durationMultiplier;

    ElementCharmTier(String displayPrefix, int intensityBonus, double durationMultiplier) {
        this.displayPrefix = displayPrefix;
        this.intensityBonus = intensityBonus;
        this.durationMultiplier = durationMultiplier;
    }

    public String getDisplayPrefix() {
        return displayPrefix;
    }

    public int getIntensityBonus() {
        return intensityBonus;
    }

    public double getDurationMultiplier() {
        return durationMultiplier;
    }

    public ElementCharmTier next() {
        int nextOrdinal = ordinal() + 1;
        return nextOrdinal < values().length ? values()[nextOrdinal] : null;
    }
}
