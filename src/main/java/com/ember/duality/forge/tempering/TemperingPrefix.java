package com.ember.duality.forge.tempering;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Six Equinox Forge Tempering prefixes.
 *
 * <p>Pure Minecraft-free enum so stat scaling, bounds, and display formatting can be verified
 * directly in plain JUnit without booting ModLauncher.</p>
 */
public enum TemperingPrefix {
    RADIANT("Radiant", 0xFFD966, 0.06, 0.18, 0.15, 0.50),   // +Light Dmg, gentle regen/s
    ABYSSAL("Abyssal", 0xB366FF, 0.06, 0.18, 0.02, 0.06),   // +Dark Dmg, gentle melee lifesteal
    ASTRAL("Astral", 0x5CE1E6, 0.04, 0.14, 10.0, 36.0),     // +Crit Chance, +Max Mana
    BULWARK("Bulwark", 0x6EEB83, 2.0, 8.0, 0.03, 0.10),     // +Max HP, +Damage Reduction
    SWIFT("Swift", 0xFFE66D, 0.03, 0.10, 0.04, 0.14),       // +Move Speed, +Attack Speed
    RESONANT("Resonant", 0xE680FF, 0.04, 0.14, 0.06, 0.22); // -Skill Cooldown, +Mana Regen

    private final String displayName;
    private final int rgbColor;
    private final double minPrimary, maxPrimary;
    private final double minSecondary, maxSecondary;

    TemperingPrefix(String displayName, int rgbColor,
                    double minPrimary, double maxPrimary,
                    double minSecondary, double maxSecondary) {
        this.displayName = displayName;
        this.rgbColor = rgbColor;
        this.minPrimary = minPrimary;
        this.maxPrimary = maxPrimary;
        this.minSecondary = minSecondary;
        this.maxSecondary = maxSecondary;
    }

    public String displayName() {
        return displayName;
    }

    public int rgbColor() {
        return rgbColor;
    }

    @Nullable
    public static TemperingPrefix fromName(@Nullable String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String norm = name.trim().toUpperCase(Locale.ROOT);
        for (TemperingPrefix p : values()) {
            if (p.name().equals(norm)) {
                return p;
            }
        }
        return null;
    }

    /**
     * Maps {@code tier} (1..3) and {@code roll} (0.0..1.0) into a monotonic quality factor in {@code [0.0, 1.0]}.
     * Tier 3 with {@code roll == 1.0} always resolves to exact {@code 1.0}.
     */
    public static double qualityFactor(int tier, double roll) {
        int clampedTier = Math.max(1, Math.min(3, tier));
        double clampedRoll = Double.isFinite(roll) ? Math.max(0.0, Math.min(1.0, roll)) : 0.0;
        double low;
        double high;
        switch (clampedTier) {
            case 1 -> {
                low = 0.0;
                high = 0.40;
            }
            case 2 -> {
                low = 0.35;
                high = 0.72;
            }
            default -> {
                low = 0.68;
                high = 1.00;
            }
        }
        return low + (high - low) * clampedRoll;
    }

    private static double lerp(double min, double max, double factor) {
        return min + (max - min) * factor;
    }

    public TemperingStats computeStats(int tier, double roll) {
        double f = qualityFactor(tier, roll);
        double primary = lerp(minPrimary, maxPrimary, f);
        double secondary = lerp(minSecondary, maxSecondary, f);
        return switch (this) {
            case RADIANT -> new TemperingStats(primary, secondary, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
            case ABYSSAL -> new TemperingStats(0, 0, primary, secondary, 0, 0, 0, 0, 0, 0, 0, 0);
            case ASTRAL -> new TemperingStats(0, 0, 0, 0, primary, secondary, 0, 0, 0, 0, 0, 0);
            case BULWARK -> new TemperingStats(0, 0, 0, 0, 0, 0, primary, secondary, 0, 0, 0, 0);
            case SWIFT -> new TemperingStats(0, 0, 0, 0, 0, 0, 0, 0, primary, secondary, 0, 0);
            case RESONANT -> new TemperingStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, primary, secondary);
        };
    }

    public String formatStatSummary(int tier, double roll) {
        TemperingStats s = computeStats(tier, roll);
        return switch (this) {
            case RADIANT -> String.format(Locale.ROOT, "+%.0f%% Light Dmg, +%.2f HP/s",
                    s.lightDamageBonus() * 100.0, s.regenPerSecond());
            case ABYSSAL -> String.format(Locale.ROOT, "+%.0f%% Dark Dmg, +%.1f%% Lifesteal",
                    s.darkDamageBonus() * 100.0, s.lifestealFraction() * 100.0);
            case ASTRAL -> String.format(Locale.ROOT, "+%.1f%% Crit, +%.0f Max Mana",
                    s.critChanceBonus() * 100.0, s.maxManaBonus());
            case BULWARK -> String.format(Locale.ROOT, "+%.1f Max HP, +%.1f%% Dmg Reduction",
                    s.maxHealthBonus(), s.damageReduction() * 100.0);
            case SWIFT -> String.format(Locale.ROOT, "+%.1f%% Move Spd, +%.1f%% Atk Spd",
                    s.moveSpeedBonus() * 100.0, s.attackSpeedBonus() * 100.0);
            case RESONANT -> String.format(Locale.ROOT, "-%.1f%% Skill CD, +%.0f%% Mana Regen",
                    s.cooldownReduction() * 100.0, s.manaRegenBonus() * 100.0);
        };
    }
}
