package com.ember.duality.mob.rarity;

import com.ember.duality.mob.rarity.MobRarityRollCalculator.DimensionBand;
import com.ember.duality.mob.rarity.MobRarityRollCalculator.Weights;
import net.minecraft.world.entity.MobSpawnType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Mob Rarity v3.0.0 Spawn Rebalance & Contextual Roll Calculator")
class MobRarityRollCalculatorTest {

    private static final double EPS = 1.0e-9;

    @Test
    @DisplayName("Base Overworld weights are 86 / 10.5 / 2.6 / 0.75 / 0.14 / 0.01 (sum = 100.00)")
    void baseWeightsMatchV3Spec() throws IOException {
        assertEquals(86.00, MobRarity.COMMON.getWeight(), EPS);
        assertEquals(10.50, MobRarity.UNCOMMON.getWeight(), EPS);
        assertEquals(2.60, MobRarity.RARE.getWeight(), EPS);
        assertEquals(0.75, MobRarity.EPIC.getWeight(), EPS);
        assertEquals(0.14, MobRarity.LEGENDARY.getWeight(), EPS);
        assertEquals(0.01, MobRarity.GODLIKE.getWeight(), EPS);

        Weights base = Weights.defaults();
        assertEquals(100.00, base.total(), EPS);

        String configSrc = Files.readString(
                Path.of("src", "main", "java", "com", "ember", "duality", "registry", "DualityConfig.java"),
                StandardCharsets.UTF_8);
        assertTrue(configSrc.contains("defineInRange(\"common_weight\", 86.0"));
        assertTrue(configSrc.contains("defineInRange(\"uncommon_weight\", 10.5"));
        assertTrue(configSrc.contains("defineInRange(\"rare_weight\", 2.6"));
        assertTrue(configSrc.contains("defineInRange(\"epic_weight\", 0.75"));
        assertTrue(configSrc.contains("defineInRange(\"legendary_weight\", 0.14"));
        assertTrue(configSrc.contains("defineInRange(\"godlike_weight\", 0.01"));
    }

    @Test
    @DisplayName("Overworld starter safe zone (<500 blocks): Godlike = 0, Legendary x0.2, Epic x0.45")
    void safeZoneLocksGodlikeAndReducesHighTiers() {
        Weights base = Weights.defaults();
        Weights w = MobRarityRollCalculator.computeContextualWeights(
                base, 250.0, DimensionBand.OVERWORLD, 64.0, false, MobSpawnType.NATURAL);

        assertEquals(0.0, w.godlike(), EPS, "Godlike must be completely locked inside 0..500 blocks");
        assertEquals(base.legendary() * 0.2, w.legendary(), EPS);
        assertEquals(base.epic() * 0.45, w.epic(), EPS);
        assertEquals(base.rare(), w.rare(), EPS);

        // Even at u = 0.999999999, Godlike can never roll in the starter safe zone
        assertNotEquals(MobRarity.GODLIKE, w.roll(0.999999999));

        // Even in Deepslate (Y < 0) inside 500 blocks, Godlike stays 0.0
        Weights deepSafe = MobRarityRollCalculator.computeContextualWeights(
                base, 100.0, DimensionBand.OVERWORLD, -40.0, true, MobSpawnType.NATURAL);
        assertEquals(0.0, deepSafe.godlike(), EPS);
    }

    @Test
    @DisplayName("Distance bands: 500-2000 = 1.0x, 2000-5000 = 1.35x/1.5x, 5000+ = 1.75x/2.2x")
    void distanceScalingBands() {
        Weights base = Weights.defaults();

        Weights mid = MobRarityRollCalculator.computeContextualWeights(
                base, 1000.0, DimensionBand.OVERWORLD, 64.0, false, MobSpawnType.NATURAL);
        assertEquals(base.rare(), mid.rare(), EPS);
        assertEquals(base.epic(), mid.epic(), EPS);
        assertEquals(base.legendary(), mid.legendary(), EPS);
        assertEquals(base.godlike(), mid.godlike(), EPS);

        Weights far = MobRarityRollCalculator.computeContextualWeights(
                base, 3000.0, DimensionBand.OVERWORLD, 64.0, false, MobSpawnType.NATURAL);
        assertEquals(base.rare() * 1.35, far.rare(), EPS);
        assertEquals(base.epic() * 1.35, far.epic(), EPS);
        assertEquals(base.legendary() * 1.5, far.legendary(), EPS);
        assertEquals(base.godlike() * 1.5, far.godlike(), EPS);

        Weights frontier = MobRarityRollCalculator.computeContextualWeights(
                base, 6500.0, DimensionBand.OVERWORLD, 64.0, false, MobSpawnType.NATURAL);
        assertEquals(base.rare() * 1.75, frontier.rare(), EPS);
        assertEquals(base.epic() * 1.75, frontier.epic(), EPS);
        assertEquals(base.legendary() * 2.2, frontier.legendary(), EPS);
        assertEquals(base.godlike() * 2.2, frontier.godlike(), EPS);
    }

    @Test
    @DisplayName("Dimension & depth scaling: Overworld Y<0 x1.25, Nether x1.45/1.6, End x1.9/2.4")
    void dimensionAndDepthScaling() {
        Weights base = Weights.defaults();

        Weights deepslate = MobRarityRollCalculator.computeContextualWeights(
                base, 1000.0, DimensionBand.OVERWORLD, -32.0, false, MobSpawnType.NATURAL);
        assertEquals(base.epic() * 1.25, deepslate.epic(), EPS);
        assertEquals(base.legendary() * 1.25, deepslate.legendary(), EPS);
        assertEquals(base.godlike() * 1.25, deepslate.godlike(), EPS);

        Weights nether = MobRarityRollCalculator.computeContextualWeights(
                base, 1000.0, DimensionBand.NETHER, 64.0, false, MobSpawnType.NATURAL);
        assertEquals(base.epic() * 1.45, nether.epic(), EPS);
        assertEquals(base.legendary() * 1.6, nether.legendary(), EPS);
        assertEquals(base.godlike() * 1.6, nether.godlike(), EPS);

        Weights end = MobRarityRollCalculator.computeContextualWeights(
                base, 1000.0, DimensionBand.END, 64.0, false, MobSpawnType.NATURAL);
        assertEquals(base.epic() * 1.9, end.epic(), EPS);
        assertEquals(base.legendary() * 2.4, end.legendary(), EPS);
        assertEquals(base.godlike() * 2.4, end.godlike(), EPS);
    }

    @Test
    @DisplayName("World events boost Epic (x1.4) & Legendary (x1.5) but NEVER multiply Godlike")
    void worldEventsNeverMultiplyGodlike() {
        Weights base = Weights.defaults();
        Weights normal = MobRarityRollCalculator.computeContextualWeights(
                base, 1000.0, DimensionBand.OVERWORLD, 64.0, false, MobSpawnType.NATURAL);
        Weights event = MobRarityRollCalculator.computeContextualWeights(
                base, 1000.0, DimensionBand.OVERWORLD, 64.0, true, MobSpawnType.NATURAL);

        assertEquals(normal.epic() * 1.4, event.epic(), EPS);
        assertEquals(normal.legendary() * 1.5, event.legendary(), EPS);
        assertEquals(normal.godlike(), event.godlike(), EPS,
                "World events must not multiply Godlike weight");
    }

    @Test
    @DisplayName("Spawner hard-caps at RARE; Event spawns block GODLIKE and scale Legendary x0.25")
    void antiFarmSpawnTypeCaps() {
        Weights base = Weights.defaults();

        // Worst-case extreme environment: End, 8000 blocks out, world event active
        Weights spawner = MobRarityRollCalculator.computeContextualWeights(
                base, 8000.0, DimensionBand.END, 64.0, true, MobSpawnType.SPAWNER);
        assertTrue(spawner.rare() > 0.0);
        assertEquals(0.0, spawner.epic(), EPS, "Spawner mobs must never roll Epic");
        assertEquals(0.0, spawner.legendary(), EPS, "Spawner mobs must never roll Legendary");
        assertEquals(0.0, spawner.godlike(), EPS, "Spawner mobs must never roll Godlike");
        assertFalse(spawner.roll(0.999999999).isAtLeast(MobRarity.EPIC));

        Weights eventNaturalBaseline = MobRarityRollCalculator.computeContextualWeights(
                base, 1000.0, DimensionBand.OVERWORLD, 64.0, false, MobSpawnType.NATURAL);
        Weights eventSpawn = MobRarityRollCalculator.computeContextualWeights(
                base, 1000.0, DimensionBand.OVERWORLD, 64.0, false, MobSpawnType.EVENT);
        assertEquals(0.0, eventSpawn.godlike(), EPS, "Event wave mobs must never roll Godlike");
        assertEquals(eventNaturalBaseline.legendary() * 0.25, eventSpawn.legendary(), EPS,
                "Event wave mobs must scale Legendary weight by x0.25");
        assertNotEquals(MobRarity.GODLIKE, eventSpawn.roll(0.999999999));
    }
}
