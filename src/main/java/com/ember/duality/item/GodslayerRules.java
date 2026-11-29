package com.ember.duality.item;

/**
 * The MYTHIC capstone's arithmetic, free of every Minecraft type.
 *
 * <p>Same reason {@link SoulreaperRules} and {@link LegendaryRules} exist: {@code GodslayersPrideItem}
 * extends {@code SwordItem}, and an item class cannot be class-initialised in a plain JUnit run —
 * the tier-contract suite needs to drive {@link #bonusFor} and {@link #stage} as arithmetic, not grep
 * them out of source text. Everything here is over primitives, so every number below is a number a
 * test can call.
 *
 * <p>The item class keeps its public constants as aliases of these, exactly as the Legendary weapons
 * do, so tooltips, the events handler and the existing benchmarks keep compiling. This file is the
 * single place any of the numbers is actually written down.
 */
public final class GodslayerRules {

    private GodslayerRules() {
    }

    /** Trophy ceiling. Fifteen distinct Legendary or Godlike identities. */
    public static final int MAX_TROPHIES = 15;

    /** Damage added per trophy, as a fraction. */
    public static final float BONUS_PER_TROPHY = 0.025f;

    /**
     * The most one trophy bonus may add to a single damage instance, in absolute points.
     *
     * <p>This is the guard against the bonus compounding with the rest of the mod. Because the bonus is
     * universal it necessarily sees other weapons' procs — an Eclipse Blade detonation, a Leviathan Fang
     * true strike — and 37.5% of a large proc is a much bigger number than 37.5% of a sword swing. Left
     * uncapped, the strongest single hit in the mod would grow by a third simply for holding this in the
     * off hand, which is the multiplicative stacking that a percentage bonus on top of a percentage
     * system always threatens.
     *
     * <p>6.0 is chosen so the cap binds exactly where it should: a full-strength swing of this weapon
     * (8.0 x 37.5% = 3.0) is comfortably under it and pays in full, while a 24-damage detonation is held
     * to +6.0 rather than +9.0. The weapon's own numbers are never clipped by its own safeguard.
     */
    public static final float MAX_BONUS_PER_HIT = 6.0f;

    /**
     * Trophy counts at which the weapon changes appearance.
     *
     * <p>Five stages over fifteen trophies, weighted so the last one is the cap exactly. A player at 14
     * trophies is still visibly one short, which is the point of a visual progression — if stage 5
     * arrived early the remaining trophies would be invisible.
     */
    public static final int[] STAGE_THRESHOLDS = {0, 3, 7, 11, 15};

    /** The damage fraction {@code trophies} is worth. */
    public static float bonusFraction(int trophies) {
        return BONUS_PER_TROPHY * Math.max(0, Math.min(MAX_TROPHIES, trophies));
    }

    /**
     * The absolute bonus added to a {@code base}-damage instance, after the per-hit cap.
     *
     * <p>Kept as a pure function of two floats so the cap is testable without a world, a player or an
     * event.
     */
    public static float bonusFor(float base, int trophies) {
        if (base <= 0f) return 0f;
        return Math.min(MAX_BONUS_PER_HIT, base * bonusFraction(trophies));
    }

    /** Visual stage, 1 through 5. */
    public static int stage(int trophies) {
        int stage = 1;
        for (int i = 0; i < STAGE_THRESHOLDS.length; i++) {
            if (trophies >= STAGE_THRESHOLDS[i]) stage = i + 1;
        }
        return stage;
    }
}
