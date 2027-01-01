package com.ember.duality.entity.mob;

import com.ember.duality.worldgen.spire.CelestialSpirePiece;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Cathedral Spawn Isolation & Elemental Wisp XP-Only Contracts")
class CathedralSpawnBalanceContractTest {

    @Test
    @DisplayName("Solar Sentinel and Umbral Stalker biome modifiers are removed and NATURAL spawns blocked")
    void cathedralMobsAreExclusiveToSpire() throws Exception {
        Path sentinelMod = Path.of("src/main/resources/data/duality/forge/biome_modifier/solar_sentinel_spawns.json");
        Path stalkerMod = Path.of("src/main/resources/data/duality/forge/biome_modifier/umbral_stalker_spawns.json");
        Path wispMod = Path.of("src/main/resources/data/duality/forge/biome_modifier/elemental_wisp_spawns.json");

        assertFalse(Files.exists(sentinelMod), "solar_sentinel_spawns.json must be removed");
        assertFalse(Files.exists(stalkerMod), "umbral_stalker_spawns.json must be removed");
        assertTrue(Files.exists(wispMod), "elemental_wisp_spawns.json must remain so wisps spawn everywhere");

        String sentinelSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/entity/mob/SolarSentinelEntity.java"), StandardCharsets.UTF_8);
        String stalkerSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/entity/mob/UmbralStalkerEntity.java"), StandardCharsets.UTF_8);
        assertTrue(sentinelSrc.contains("spawnType == MobSpawnType.NATURAL || spawnType == MobSpawnType.CHUNK_GENERATION"));
        assertTrue(stalkerSrc.contains("spawnType == MobSpawnType.NATURAL || spawnType == MobSpawnType.CHUNK_GENERATION"));

        String spireSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/worldgen/spire/CelestialSpirePiece.java"), StandardCharsets.UTF_8);
        assertTrue(spireSrc.contains("SOLAR_SENTINEL"));
        assertTrue(spireSrc.contains("UMBRAL_STALKER"));
        assertTrue(spireSrc.contains("ASTRAL_ACOLYTE"));
    }

    @Test
    @DisplayName("Elemental Wisp drops XP only (empty loot table & no custom death drops)")
    void elementalWispDropsXpOnly() throws Exception {
        String wispLoot = Files.readString(
                Path.of("src/main/resources/data/duality/loot_tables/entities/elemental_wisp.json"), StandardCharsets.UTF_8);
        assertTrue(wispLoot.contains("\"pools\": []"), "elemental_wisp.json must have empty pools");

        String wispSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/entity/mob/ElementalWispEntity.java"), StandardCharsets.UTF_8);
        assertFalse(wispSrc.contains("spawnAtLocation(new ItemStack(charm))"),
                "ElementalWispEntity must not drop charms");
        assertFalse(wispSrc.contains("ModItems.LIGHT_PIECE.get()"),
                "ElementalWispEntity must not drop light/dark pieces");
    }
}
