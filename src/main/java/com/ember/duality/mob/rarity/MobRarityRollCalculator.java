package com.ember.duality.mob.rarity;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobSpawnType;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * Pure, headless-testable contextual weight calculator for natural {@link MobRarity} rolls.
 *
 * <p>Implements the Duality v3.0.0 natural spawn rebalance:
 * <ul>
 *   <li>Base Overworld weights: 78.00 / 15.00 / 5.20 / 1.55 / 0.23 / 0.02 (sum = 100.00).</li>
 *   <li>Distance from world origin {@code (0, 0)}:
 *       <ul>
 *         <li>{@code 0..500} (Overworld starter safe zone): Godlike = 0.0 (locked), Legendary x0.2, Epic x0.45.</li>
 *         <li>{@code 500..2000}: 1.0x.</li>
 *         <li>{@code 2000..5000}: Rare/Epic x1.35, Legendary/Godlike x1.5.</li>
 *         <li>{@code 5000+}: Rare/Epic x1.75, Legendary/Godlike x2.2 (capped safely).</li>
 *       </ul>
 *   </li>
 *   <li>Dimension & depth:
 *       <ul>
 *         <li>Overworld {@code Y < 0} (deepslate): Epic/Legendary/Godlike x1.25.</li>
 *         <li>Nether: Epic x1.45, Legendary/Godlike x1.6.</li>
 *         <li>End: Epic x1.9, Legendary/Godlike x2.4.</li>
 *       </ul>
 *   </li>
 *   <li>World Events ({@code blood_moon} / {@code eclipse} / {@code corruption_storm}):
 *       Epic x1.4, Legendary x1.5, <strong>never multiplies Godlike</strong>.</li>
 *   <li>Anti-farm spawn-type safeguards (applied last, absolute):
 *       <ul>
 *         <li>{@link MobSpawnType#SPAWNER}: hard cap at {@link MobRarity#RARE} (Epic/Legendary/Godlike = 0).</li>
 *         <li>{@link MobSpawnType#EVENT}: hard cap at {@link MobRarity#LEGENDARY} with Legendary x0.25,
 *             Godlike = 0 (prevents Skeletal Siege Godlike Arrival loops).</li>
 *       </ul>
 *   </li>
 * </ul>
 */
public final class MobRarityRollCalculator {

    public static final double DEFAULT_COMMON_WEIGHT = 86.00;
    public static final double DEFAULT_UNCOMMON_WEIGHT = 10.50;
    public static final double DEFAULT_RARE_WEIGHT = 2.60;
    public static final double DEFAULT_EPIC_WEIGHT = 0.75;
    public static final double DEFAULT_LEGENDARY_WEIGHT = 0.14;
    public static final double DEFAULT_GODLIKE_WEIGHT = 0.01;

    public static final double SAFE_ZONE_RADIUS = 500.0;
    public static final double MID_ZONE_RADIUS = 2000.0;
    public static final double FAR_ZONE_RADIUS = 5000.0;

    // Safe upper multiplier caps relative to base weights so extreme End + 5000+ + event stacks
    // stay bounded and Godlike remains a rare world-level encounter.
    public static final double MAX_RARE_MULTIPLIER = 2.2;
    public static final double MAX_EPIC_MULTIPLIER = 3.0;
    public static final double MAX_LEGENDARY_MULTIPLIER = 3.5;
    public static final double MAX_GODLIKE_MULTIPLIER = 3.0;

    /** Boss-exclusive item paths that random rarity mobs must never drop. */
    private static final Set<String> BOSS_EXCLUSIVE_PATHS = Set.of(
            "dragon_essence",
            "dragon_soul",
            "nether_soul",
            "withered_heart",
            "warden_heart",
            "echo_core",
            "arbiters_fragment",
            "memory_of_the_first",
            "transcendent_essence",
            "solariel_feather",
            "gilded_armillary_core",
            "equinox_heart",
            "arbiter_halo_relic",
            "dawn_seraph_trophy",
            "seraphic_choir_chalice",
            "gilded_zenith_signet",
            "wardens_sundered_idol"
    );

    private MobRarityRollCalculator() {
    }

    /**
     * Returns true if {@code itemId} is a boss-exclusive drop that must never be rolled by
     * random rarity-tagged mobs (zombies, skeletons, etc.). Kept here (headless, no ModItems
     * static init) so both {@link MobRarityLoot} and unit tests can query it safely.
     */
    public static boolean isBossExclusiveItem(@Nullable ResourceLocation itemId) {
        if (itemId == null) return false;
        String path = itemId.getPath();
        return path.startsWith("sovereign_")
                || path.startsWith("warden_dragon")
                || BOSS_EXCLUSIVE_PATHS.contains(path);
    }

    public enum DimensionBand {
        OVERWORLD,
        NETHER,
        END,
        OTHER
    }

    public record Weights(
            double common,
            double uncommon,
            double rare,
            double epic,
            double legendary,
            double godlike
    ) {
        public static Weights defaults() {
            return new Weights(
                    DEFAULT_COMMON_WEIGHT,
                    DEFAULT_UNCOMMON_WEIGHT,
                    DEFAULT_RARE_WEIGHT,
                    DEFAULT_EPIC_WEIGHT,
                    DEFAULT_LEGENDARY_WEIGHT,
                    DEFAULT_GODLIKE_WEIGHT
            );
        }

        public double total() {
            return common + uncommon + rare + epic + legendary + godlike;
        }

        public double of(MobRarity rarity) {
            return switch (rarity) {
                case COMMON -> common;
                case UNCOMMON -> uncommon;
                case RARE -> rare;
                case EPIC -> epic;
                case LEGENDARY -> legendary;
                case GODLIKE -> godlike;
            };
        }

        /**
         * Rolls a {@link MobRarity} given a uniform sample {@code u} in {@code [0, 1)}.
         * Falls back to {@link MobRarity#COMMON} if all weights are non-positive.
         */
        public MobRarity roll(double uniform01) {
            double total = total();
            if (total <= 0.0 || !Double.isFinite(total)) {
                return MobRarity.COMMON;
            }
            double clamped = Math.max(0.0, Math.min(Math.nextDown(1.0), uniform01));
            double roll = clamped * total;

            double cumulative = common;
            if (roll < cumulative) return MobRarity.COMMON;
            cumulative += uncommon;
            if (roll < cumulative) return MobRarity.UNCOMMON;
            cumulative += rare;
            if (roll < cumulative) return MobRarity.RARE;
            cumulative += epic;
            if (roll < cumulative) return MobRarity.EPIC;
            cumulative += legendary;
            if (roll < cumulative) return MobRarity.LEGENDARY;
            return godlike > 0.0 ? MobRarity.GODLIKE : highestNonZero();
        }

        private MobRarity highestNonZero() {
            if (godlike > 0.0) return MobRarity.GODLIKE;
            if (legendary > 0.0) return MobRarity.LEGENDARY;
            if (epic > 0.0) return MobRarity.EPIC;
            if (rare > 0.0) return MobRarity.RARE;
            if (uncommon > 0.0) return MobRarity.UNCOMMON;
            return MobRarity.COMMON;
        }
    }

    /**
     * Computes contextual spawn weights from base config weights and spawn environment.
     */
    public static Weights computeContextualWeights(
            Weights base,
            double distanceFromSpawn,
            DimensionBand dimension,
            double posY,
            boolean threatWorldEventActive,
            @Nullable MobSpawnType spawnType
    ) {
        double baseCommon = sanitize(base.common());
        double baseUncommon = sanitize(base.uncommon());
        double baseRare = sanitize(base.rare());
        double baseEpic = sanitize(base.epic());
        double baseLegendary = sanitize(base.legendary());
        double baseGodlike = sanitize(base.godlike());

        double common = baseCommon;
        double uncommon = baseUncommon;
        double rare = baseRare;
        double epic = baseEpic;
        double legendary = baseLegendary;
        double godlike = baseGodlike;

        DimensionBand dim = dimension == null ? DimensionBand.OTHER : dimension;
        double dist = Double.isFinite(distanceFromSpawn) ? Math.max(0.0, distanceFromSpawn) : 0.0;

        // 1. Distance from world spawn (0, 0)
        if (dist < SAFE_ZONE_RADIUS) {
            if (dim == DimensionBand.OVERWORLD || dim == DimensionBand.OTHER) {
                godlike = 0.0;
                legendary *= 0.2;
                epic *= 0.45;
            }
        } else if (dist >= FAR_ZONE_RADIUS) {
            rare *= 1.75;
            epic *= 1.75;
            legendary *= 2.2;
            godlike *= 2.2;
        } else if (dist >= MID_ZONE_RADIUS) {
            rare *= 1.35;
            epic *= 1.35;
            legendary *= 1.5;
            godlike *= 1.5;
        }

        // 2. Dimension & depth scaling
        switch (dim) {
            case OVERWORLD -> {
                if (posY < 0.0) {
                    epic *= 1.25;
                    legendary *= 1.25;
                    godlike *= 1.25;
                }
            }
            case NETHER -> {
                epic *= 1.45;
                legendary *= 1.6;
                godlike *= 1.6;
            }
            case END -> {
                epic *= 1.9;
                legendary *= 2.4;
                godlike *= 2.4;
            }
            case OTHER -> {
                // Keep base distance scaling without extra dimension bonus.
            }
        }

        // 3. World events (Blood Moon / Eclipse / Corruption Storm): boost Epic & Legendary only,
        // never Godlike.
        if (threatWorldEventActive) {
            epic *= 1.4;
            legendary *= 1.5;
        }

        // Safe upper caps relative to base weights
        rare = Math.min(rare, baseRare * MAX_RARE_MULTIPLIER);
        epic = Math.min(epic, baseEpic * MAX_EPIC_MULTIPLIER);
        legendary = Math.min(legendary, baseLegendary * MAX_LEGENDARY_MULTIPLIER);
        godlike = Math.min(godlike, baseGodlike * MAX_GODLIKE_MULTIPLIER);

        // 4. Spawn-type anti-farm safeguards (absolute ceiling, applied last)
        if (spawnType == MobSpawnType.SPAWNER) {
            epic = 0.0;
            legendary = 0.0;
            godlike = 0.0;
        } else if (spawnType == MobSpawnType.EVENT) {
            legendary *= 0.25;
            godlike = 0.0;
        }

        return new Weights(common, uncommon, rare, epic, legendary, godlike);
    }

    /**
     * Convenience helper that computes contextual weights and immediately rolls a tier.
     */
    public static MobRarity roll(
            Weights base,
            double distanceFromSpawn,
            DimensionBand dimension,
            double posY,
            boolean threatWorldEventActive,
            @Nullable MobSpawnType spawnType,
            double uniform01
    ) {
        return computeContextualWeights(
                base, distanceFromSpawn, dimension, posY, threatWorldEventActive, spawnType
        ).roll(uniform01);
    }

    private static double sanitize(double value) {
        return Double.isFinite(value) && value > 0.0 ? value : 0.0;
    }
}
