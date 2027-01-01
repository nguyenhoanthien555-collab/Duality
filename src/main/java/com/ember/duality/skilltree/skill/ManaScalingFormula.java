package com.ember.duality.skilltree.skill;

/**
 * Pure Java (Minecraft-free) mana-to-damage scaling formulas for all 12 Anime Capstones.
 *
 * <p>Two distinct curves govern the 9 {@code INSTANT} burst Capstones and the 3 {@code TOGGLE_DRAIN}
 * continuous AoE/DoT Capstones:</p>
 * <ul>
 *   <li><b>INSTANT bursts</b>: Require at least {@code max(50, 0.50 * maxMana)} to cast, burn
 *       {@code 90%–100%} of current mana ({@code 95%} for {@code getsuga_eclipse}, {@code 100%} for
 *       {@code hollow_collapse}, {@code equinox_fury_lotus}, {@code rasenshuriken_spiral},
 *       {@code solar_judgment}, and {@code conqueror_wrath}), and scale damage super-linearly
 *       ({@code r^1.35}) with an <b>uncapped</b> {@code sqrt(maxMana / 100)} multiplier so huge
 *       mana pools stay massively rewarding.</li>
 *   <li><b>TOGGLE_DRAIN AoE/DoT</b>: Drain aggressively using base + {@code % maxMana} + ramp over
 *       time (plus capped duration & paused natural regen). Sample live current/max mana every tick
 *       with a soft floor of {@code 0.38x} and an <b>uncapped</b> {@code sqrt(maxMana / 100)}
 *       multiplier so high-mana players stay strong while paying steep upkeep.</li>
 * </ul>
 */
public final class ManaScalingFormula {

    public static final double BASE_MANA_ANCHOR = 100.0;

    public static final double INSTANT_MIN_FLAT_COST = 50.0;
    public static final double INSTANT_MIN_RATIO = 0.50;
    public static final double INSTANT_STANDARD_DRAIN_RATIO = 0.90;
    public static final double INSTANT_GETSUGA_DRAIN_RATIO = 0.95;
    public static final double INSTANT_FULL_DRAIN_RATIO = 1.00;

    public static final double TOGGLE_MIN_FLAT_MANA = 60.0;
    public static final double TOGGLE_MIN_START_RATIO = 0.35;
    public static final double TOGGLE_INIT_FLAT_MANA = 25.0;
    public static final double TOGGLE_INIT_RATIO = 0.18;

    public static final double INSTANT_REFERENCE_FULL_MULT = 1.30; // (0.45 + 0.85 * 1.0^1.35) * 1.0

    public static final double DOT_SOFT_FLOOR = 0.38;
    public static final double DOT_VARIABLE_WEIGHT = 0.62;
    public static final double DOT_RATIO_EXPONENT = 0.75;
    public static final double DOT_DEBUFF_TIER2_RATIO = 0.65;

    private static final String BRANCH_HOLLOW_COLLAPSE = "hollow_collapse";
    private static final String BRANCH_EQUINOX_FURY_LOTUS = "equinox_fury_lotus";
    private static final String BRANCH_RASENSHURIKEN_SPIRAL = "rasenshuriken_spiral";
    private static final String BRANCH_SOLAR_JUDGMENT = "solar_judgment";
    private static final String BRANCH_CONQUEROR_WRATH = "conqueror_wrath";
    private static final String BRANCH_GETSUGA_ECLIPSE = "getsuga_eclipse";

    private ManaScalingFormula() {}

    /**
     * Uncapped max-mana scaling factor for INSTANT burst Capstones:
     * {@code sqrt(max(100.0, maxMana) / 100.0)}.
     */
    public static double capScale(double maxMana) {
        double safeMax = Double.isFinite(maxMana) ? Math.max(BASE_MANA_ANCHOR, maxMana) : BASE_MANA_ANCHOR;
        return Math.sqrt(safeMax / BASE_MANA_ANCHOR);
    }

    /**
     * Uncapped max-mana scaling factor for TOGGLE_DRAIN AoE/DoT Capstones:
     * {@code sqrt(max(100.0, maxMana) / 100.0)}.
     */
    public static double dotCapScale(double maxMana) {
        double safeMax = Double.isFinite(maxMana) ? Math.max(BASE_MANA_ANCHOR, maxMana) : BASE_MANA_ANCHOR;
        return Math.sqrt(safeMax / BASE_MANA_ANCHOR);
    }

    /** Minimum current mana required to toggle ON an AoE/DoT Capstone: {@code max(60, 0.35 * maxMana)}. */
    public static double toggleMinStartMana(double maxMana) {
        double safeMax = Double.isFinite(maxMana) ? Math.max(0.0, maxMana) : 0.0;
        return Math.max(TOGGLE_MIN_FLAT_MANA, TOGGLE_MIN_START_RATIO * safeMax);
    }

    /** Upfront mana cost on toggling ON an AoE/DoT Capstone: {@code max(25, 0.18 * maxMana)}. */
    public static double toggleInitialMana(double maxMana) {
        double safeMax = Double.isFinite(maxMana) ? Math.max(0.0, maxMana) : 0.0;
        return Math.max(TOGGLE_INIT_FLAT_MANA, TOGGLE_INIT_RATIO * safeMax);
    }

    /**
     * Aggressive per-tick mana drain for {@code TOGGLE_DRAIN} Capstones:
     * {@code ((baseDrainPerSec + maxMana * pctMaxPerSec) * (1 + rampPerSec * ageSec)) / 20.0}.
     */
    public static double computeToggleDrainPerTick(double baseDrainPerSec, double pctMaxPerSec,
                                                   double rampPerSec, double maxMana, int ageTicks) {
        double safeMax = Double.isFinite(maxMana) ? Math.max(0.0, maxMana) : 0.0;
        double ageSec = Math.max(0, ageTicks) / 20.0;
        double perSec = (Math.max(0.0, baseDrainPerSec) + safeMax * Math.max(0.0, pctMaxPerSec))
                * (1.0 + Math.max(0.0, rampPerSec) * ageSec);
        return Math.max(0.1, perSec / 20.0);
    }

    /**
     * Minimum current mana required to cast an INSTANT burst Capstone:
     * {@code max(50.0, 0.50 * maxMana)}.
     */
    public static double instantMinRequired(double maxMana) {
        double safeMax = Double.isFinite(maxMana) ? Math.max(0.0, maxMana) : 0.0;
        return Math.max(INSTANT_MIN_FLAT_COST, INSTANT_MIN_RATIO * safeMax);
    }

    /**
     * Mana drain fraction on cast for INSTANT burst branches:
     * {@code 1.00} for AoE nukes ({@code hollow_collapse}, {@code equinox_fury_lotus},
     * {@code rasenshuriken_spiral}, {@code solar_judgment}, {@code conqueror_wrath}),
     * {@code 0.95} for {@code getsuga_eclipse}, {@code 0.90} for others.
     */
    public static double instantDrainRatio(String branchId) {
        if (BRANCH_HOLLOW_COLLAPSE.equals(branchId)
                || BRANCH_EQUINOX_FURY_LOTUS.equals(branchId)
                || BRANCH_RASENSHURIKEN_SPIRAL.equals(branchId)
                || BRANCH_SOLAR_JUDGMENT.equals(branchId)
                || BRANCH_CONQUEROR_WRATH.equals(branchId)) {
            return INSTANT_FULL_DRAIN_RATIO;
        }
        if (BRANCH_GETSUGA_ECLIPSE.equals(branchId)) {
            return INSTANT_GETSUGA_DRAIN_RATIO;
        }
        return INSTANT_STANDARD_DRAIN_RATIO;
    }

    /**
     * Computes actual mana burned on an INSTANT Capstone cast:
     * {@code min(currentMana, max(minBaseCost, currentMana * drainRatio))}.
     */
    public static double computeInstantBurn(double currentMana, double maxMana,
                                            double minBaseCost, double drainRatio) {
        double safeCur = Double.isFinite(currentMana) ? Math.max(0.0, currentMana) : 0.0;
        double safeMin = Double.isFinite(minBaseCost) ? Math.max(0.0, minBaseCost) : 0.0;
        double safeDrain = Double.isFinite(drainRatio) ? clamp(drainRatio, 0.0, 1.0) : INSTANT_STANDARD_DRAIN_RATIO;
        return Math.min(safeCur, Math.max(safeMin, safeCur * safeDrain));
    }

    /**
     * Clamped instant mana ratio {@code r = clamp(spentMana / max(1, maxMana), 0.35, 1.0)}.
     */
    public static double computeInstantRatio(double spentMana, double maxMana) {
        double safeMax = Double.isFinite(maxMana) ? Math.max(1.0, maxMana) : 1.0;
        double safeSpent = Double.isFinite(spentMana) ? Math.max(0.0, spentMana) : 0.0;
        return clamp(safeSpent / safeMax, INSTANT_MIN_RATIO, 1.0);
    }

    /**
     * Damage multiplier for INSTANT burst Capstones:
     * {@code (0.45 + 0.85 * pow(r, 1.35)) * capScale(maxMana)}.
     */
    public static double computeInstantPowerMult(double spentMana, double maxMana) {
        double r = computeInstantRatio(spentMana, maxMana);
        return (0.45 + 0.85 * Math.pow(r, 1.35)) * capScale(maxMana);
    }

    /**
     * Armor pierce fraction for INSTANT burst Capstones:
     * {@code clamp(basePierce + 0.30 * r, 0.30, 0.85)}.
     */
    public static double computeInstantArmorPierce(double basePierce, double spentMana, double maxMana) {
        double safeBase = Double.isFinite(basePierce) ? basePierce : 0.30;
        double r = computeInstantRatio(spentMana, maxMana);
        return clamp(safeBase + 0.30 * r, 0.30, 0.85);
    }

    /**
     * Debuff amplifier tier (0-indexed for Minecraft {@code MobEffectInstance}) for INSTANT bursts:
     * {@code r >= 0.80 -> 2 (Level III)}, {@code r >= 0.55 -> 1 (Level II)}, else {@code 0 (Level I)}.
     */
    public static int computeInstantDebuffTier(double spentMana, double maxMana) {
        double r = computeInstantRatio(spentMana, maxMana);
        if (r >= 0.80) {
            return 2;
        }
        if (r >= 0.55) {
            return 1;
        }
        return 0;
    }

    /**
     * Debuff duration in ticks for INSTANT bursts:
     * {@code round(baseTicks * (0.70 + 0.60 * r))}.
     */
    public static int computeInstantDebuffDuration(int baseTicks, double spentMana, double maxMana) {
        if (baseTicks <= 0) {
            return 0;
        }
        double r = computeInstantRatio(spentMana, maxMana);
        return (int) Math.round(baseTicks * (0.70 + 0.60 * r));
    }

    /**
     * Clamped live mana ratio for TOGGLE_DRAIN AoE/DoT skills:
     * {@code clamp(currentMana / max(1, maxMana), 0.0, 1.0)}.
     */
    public static double computeDotRatio(double currentMana, double maxMana) {
        double safeMax = Double.isFinite(maxMana) ? Math.max(1.0, maxMana) : 1.0;
        double safeCur = Double.isFinite(currentMana) ? Math.max(0.0, currentMana) : 0.0;
        return clamp(safeCur / safeMax, 0.0, 1.0);
    }

    /**
     * Live per-tick damage multiplier for TOGGLE_DRAIN AoE/DoT Capstones:
     * {@code (0.38 + 0.62 * pow(r, 0.75)) * dotCapScale(maxMana)}.
     * Soft floor {@code 0.38 * dotCapScale(maxMana)} ensures damage never drops to zero.
     */
    public static double computeDotPowerMult(double currentMana, double maxMana) {
        double r = computeDotRatio(currentMana, maxMana);
        return (DOT_SOFT_FLOOR + DOT_VARIABLE_WEIGHT * Math.pow(r, DOT_RATIO_EXPONENT)) * dotCapScale(maxMana);
    }

    /**
     * Debuff amplifier (0-indexed) for TOGGLE_DRAIN AoE/DoT Capstones:
     * {@code r >= 0.65 ? 1 (Level II) : 0 (Level I)}.
     */
    public static int computeDotDebuffAmplifier(double currentMana, double maxMana) {
        return computeDotRatio(currentMana, maxMana) >= DOT_DEBUFF_TIER2_RATIO ? 1 : 0;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
