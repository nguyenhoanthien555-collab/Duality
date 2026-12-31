package com.ember.duality.forge.tempering;

import java.util.Objects;
import java.util.Random;

/**
 * Immutable rolled Tempering entry stored inside {@code duality_tempering} item NBT.
 */
public record TemperingRoll(TemperingPrefix prefix, int tier, double roll) {

    public static final int MIN_TIER = 1;
    public static final int MAX_TIER = 3;

    public TemperingRoll {
        Objects.requireNonNull(prefix, "prefix");
        tier = Math.max(MIN_TIER, Math.min(MAX_TIER, tier));
        roll = Double.isFinite(roll) ? Math.max(0.0, Math.min(1.0, roll)) : 0.0;
    }

    /**
     * Rolls a random prefix, tier (1..3), and quality roll (0.0..1.0).
     * When {@code guaranteedMaxRoll} is true (Astral Tempering Core), forces {@code tier = 3, roll = 1.0}.
     */
    public static TemperingRoll rollPrefix(Random rng, boolean guaranteedMaxRoll) {
        Objects.requireNonNull(rng, "rng");
        TemperingPrefix[] all = TemperingPrefix.values();
        TemperingPrefix chosen = all[rng.nextInt(all.length)];
        if (guaranteedMaxRoll) {
            return new TemperingRoll(chosen, MAX_TIER, 1.0);
        }
        // Weighted tier distribution: 50% Tier I, 35% Tier II, 15% Tier III
        double tierDraw = rng.nextDouble();
        int rolledTier = tierDraw < 0.50 ? 1 : (tierDraw < 0.85 ? 2 : 3);
        double rolledQuality = Math.round(rng.nextDouble() * 100.0) / 100.0;
        return new TemperingRoll(chosen, rolledTier, rolledQuality);
    }

    public TemperingStats stats() {
        return prefix.computeStats(tier, roll);
    }

    public String romanTier() {
        return switch (tier) {
            case 1 -> "I";
            case 2 -> "II";
            default -> "III";
        };
    }

    public int rollPercent() {
        return (int) Math.round(roll * 100.0);
    }

    public String displayTitle() {
        return prefix.displayName() + " " + romanTier();
    }

    public String statSummary() {
        return prefix.formatStatSummary(tier, roll);
    }
}
