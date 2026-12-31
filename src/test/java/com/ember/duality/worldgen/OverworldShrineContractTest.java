package com.ember.duality.worldgen;

import com.ember.duality.worldgen.shrine.OverworldShrineType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class OverworldShrineContractTest {

    @Test
    @DisplayName("All 3 Overworld Mini-Boss Shrine structure JSONs exist and target Overworld")
    void structureJsonsExistAndAreValid() throws IOException {
        assertEquals(3, OverworldShrineType.values().length);
        for (OverworldShrineType type : OverworldShrineType.values()) {
            assertEquals(type, OverworldShrineType.fromId(type.structureId()));
            assertTrue(type.guardianMaxHealth() >= 200.0, type + " guardian should be a mid-game mini-boss (>=200 HP)");
            assertFalse(type.guardianName().isBlank());

            Path structureJson = Path.of("src/main/resources/data/duality/worldgen/structure/"
                    + type.structureId() + ".json");
            assertTrue(Files.isRegularFile(structureJson), "Missing structure JSON: " + structureJson);
            JsonObject obj = JsonParser.parseString(Files.readString(structureJson, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals("duality:" + type.structureId(), obj.get("type").getAsString());
            assertEquals("#minecraft:is_overworld", obj.get("biomes").getAsString());
            assertEquals("surface_structures", obj.get("step").getAsString());
        }
    }

    @Test
    @DisplayName("overworld_shrines structure_set lists all 3 shrines with sane spacing and separation")
    void structureSetHasGenerousSpacingAndAllThreeShrines() throws IOException {
        Path setPath = Path.of("src/main/resources/data/duality/worldgen/structure_set/overworld_shrines.json");
        assertTrue(Files.isRegularFile(setPath), "Missing overworld_shrines.json structure_set");

        JsonObject obj = JsonParser.parseString(Files.readString(setPath, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray structures = obj.getAsJsonArray("structures");
        Set<String> listed = new HashSet<>();
        for (int i = 0; i < structures.size(); i++) {
            JsonObject entry = structures.get(i).getAsJsonObject();
            listed.add(entry.get("structure").getAsString());
            assertTrue(entry.get("weight").getAsInt() >= 1);
        }
        assertEquals(Set.of("duality:sunlit_obelisk", "duality:umbral_cairn", "duality:equinox_wayshrine"), listed);

        JsonObject placement = obj.getAsJsonObject("placement");
        assertEquals("minecraft:random_spread", placement.get("type").getAsString());
        int spacing = placement.get("spacing").getAsInt();
        int separation = placement.get("separation").getAsInt();
        assertTrue(spacing >= 32, "Shrine spacing must be generous (>= 32 chunks), got " + spacing);
        assertTrue(separation >= 12 && separation < spacing,
                "Separation must be >= 12 and strictly less than spacing, got " + separation + "/" + spacing);
        assertTrue(placement.get("salt").getAsInt() > 0);
    }

    @Test
    @DisplayName("All 3 shrine chest loot tables exist, parse, and reference valid chest pools")
    void chestLootTablesExistAndAreValid() throws IOException {
        for (OverworldShrineType type : OverworldShrineType.values()) {
            String rel = type.chestLootTable().replace("duality:", "");
            Path lootPath = Path.of("src/main/resources/data/duality/loot_tables/" + rel + ".json");
            assertTrue(Files.isRegularFile(lootPath), "Missing shrine loot table: " + lootPath);
            JsonObject obj = JsonParser.parseString(Files.readString(lootPath, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals("minecraft:chest", obj.get("type").getAsString());
            JsonArray pools = obj.getAsJsonArray("pools");
            assertNotNull(pools);
            assertTrue(pools.size() >= 1, "Shrine loot table must have at least 1 pool: " + rel);
        }
    }

    @Test
    @DisplayName("ModStructures and ModStructurePieces register all 3 shrines and the shared piece")
    void registryRegistrationsPresent() throws IOException {
        String modStructures = Files.readString(
                Path.of("src/main/java/com/ember/duality/worldgen/ModStructures.java"), StandardCharsets.UTF_8);
        String modPieces = Files.readString(
                Path.of("src/main/java/com/ember/duality/worldgen/ModStructurePieces.java"), StandardCharsets.UTF_8);

        assertTrue(modStructures.contains("\"sunlit_obelisk\""));
        assertTrue(modStructures.contains("\"umbral_cairn\""));
        assertTrue(modStructures.contains("\"equinox_wayshrine\""));
        assertTrue(modPieces.contains("\"overworld_shrine_piece\""));

        // Medium #4: dry-land ocean-floor check prevents floating over oceans/rivers
        String structSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/worldgen/shrine/OverworldShrineStructure.java"),
                StandardCharsets.UTF_8);
        assertTrue(structSrc.contains("Heightmap.Types.OCEAN_FLOOR_WG"),
                "OverworldShrineStructure must check OCEAN_FLOOR_WG for dry land");
        assertTrue(structSrc.contains("oceanFloorY < surfaceY - 1"),
                "OverworldShrineStructure must reject water columns where oceanFloorY < surfaceY - 1");

        // Low #9: single-shot drop guard prevents duplicate mini-boss drops
        String eventsSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/worldgen/shrine/OverworldShrineBossEvents.java"),
                StandardCharsets.UTF_8);
        assertTrue(eventsSrc.contains("duality_loot_dropped"),
                "OverworldShrineBossEvents must guard drops with duality_loot_dropped");
    }
}
