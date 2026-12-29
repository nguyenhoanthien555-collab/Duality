package com.ember.duality.worldgen;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression pins for C3 geometry fixes, H1 biome/spine sampling, H6 translations/awakening,
 * and C1/C2/C4/Phase-6 runtime contracts that require Minecraft bootstrapping to execute directly.
 */
@DisplayName("Warden Depths geometry, biome, and progression audit fixes")
class WardenDepthsGeometryFixesTest {

    private static final Path PIECE = Path.of("src", "main", "java", "com", "ember",
            "duality", "worldgen", "WardenDepthsPiece.java");
    private static final Path STRUCTURE = Path.of("src", "main", "java", "com", "ember",
            "duality", "worldgen", "WardenDepthsStructure.java");
    private static final Path DISCOVERY = Path.of("src", "main", "java", "com", "ember",
            "duality", "worldgen", "WardenDepthsDiscovery.java");
    private static final Path BOSS_CTRL = Path.of("src", "main", "java", "com", "ember",
            "duality", "worldgen", "WardenDepthsBossController.java");
    private static final Path TRACKER = Path.of("src", "main", "java", "com", "ember",
            "duality", "worldgen", "WardenDepthsCombatTracker.java");
    private static final Path SPAWNER = Path.of("src", "main", "java", "com", "ember",
            "duality", "worldgen", "WardenDepthsSpawner.java");

    @Test
    void towerCarvesDeckOpeningAndMovesStep32OffSteps30And31() throws IOException {
        String body = method(PIECE, "private void buildTower(");
        assertTrue(body.contains("clear(level, chunkBounds, 1, TOWER_DECK, 10, 3, TOWER_DECK, 12);"),
                "TOWER_DECK must carve headroom above spiral steps 29-31");
        assertTrue(body.contains("put(level, chunkBounds, 3, TOWER_DECK, 13,"),
                "step 32 must sit cleanly at (3, 13) without overwriting steps 30-31");
        assertFalse(body.contains("spiralTread(level, chunkBounds, 3, 12, step, Direction.EAST);"),
                "old step 32 call overwriting steps 30-31 must stay removed");
    }

    @Test
    void wardenComplexOpensStairFootAtZ4() throws IOException {
        String body = method(PIECE, "private void buildWardenComplex(");
        assertTrue(body.contains("if (d < 22)"),
                "buildWardenComplex must leave z = 4 open at the stair foot (d = 22..25) for Survival access");
    }

    @Test
    void libraryWingAddsWalkableBridgeAtY6() throws IOException {
        String body = method(PIECE, "private void buildLibraryWing(");
        assertTrue(body.contains("fill(level, chunkBounds, 17, 6, 9, 20, 6, 15, DARK_OAK_PLANKS);"),
                "EAST_WING must link south gallery to north gallery with a walkable bridge at y = 6");
        assertTrue(body.contains("clear(level, chunkBounds, 18, 7, 8, 19, 7, 8);")
                        && body.contains("clear(level, chunkBounds, 18, 7, 16, 19, 7, 16);"),
                "gallery fences must be cleared at both ends of the library bridge");
    }

    @Test
    void cathedralOmitsWindowCutoutsAgainstAbuttingWings() throws IOException {
        String piece = stripped(PIECE);
        assertTrue(piece.contains("WING_ABUT_MIN_Z = 10")
                        && piece.contains("WING_ABUT_MAX_Z = 34")
                        && piece.contains("WING_ABUT_MAX_Y = 19"),
                "cathedral wing abutment constants must be defined");
        String body = method(PIECE, "private void buildCathedral(");
        assertTrue(body.contains("if (!abutsWing)") && body.contains("WING_ABUT_MAX_Y + 1"),
                "cathedral must omit lancets and raise clerestory sill above y = 19 along z = 10..34");
    }

    @Test
    void arenaCeremonialStairStartsAtK0() throws IOException {
        String body = method(PIECE, "private void buildAbyssalArena(");
        assertTrue(body.contains("for (int k = 0; k < ARENA_BALCONY_Y; k++)"),
                "ceremonial stair must start at k = 0 to eliminate the 1-block balcony step drop");
    }

    @Test
    void forgePushesCrucibleDeeperToClearDoorway() throws IOException {
        String body = method(PIECE, "private void buildForge(");
        assertTrue(body.contains("xAt(maxX, 4), 1, zc - 3, xAt(maxX, 8), 2, zc + 3"),
                "forge crucible kerb must sit at depth 4..8 so the 5-wide doorway stays completely clear");
        assertTrue(body.contains("xAt(maxX, 5), 1, zc - 2, xAt(maxX, 7), 1, zc + 2, LAVA"),
                "forge lava pool must sit inside the depth 4..8 crucible");
    }

    @Test
    void cavernAddsRailingAtBrokenBridgeEnd() throws IOException {
        String body = method(PIECE, "private void buildCavern(");
        assertTrue(body.contains("fill(level, chunkBounds, xAt(maxX, CAVERN_DECK_TO), CAVERN_DECK_Y + 1, 1,")
                        && body.contains("xAt(maxX, CAVERN_DECK_TO), CAVERN_DECK_Y + 1, 2, IRON_BARS);"),
                "broken cavern bridge end must be railed at d = CAVERN_DECK_TO, z = 1..2");
    }

    @Test
    void biomeTagUsesContinentalLandBiomesOnly() throws IOException {
        try (InputStream stream = WardenDepthsGeometryFixesTest.class.getClassLoader()
                .getResourceAsStream("data/duality/tags/worldgen/biome/has_structure/warden_depths.json")) {
            assertNotNull(stream);
            Set<String> biomes = new HashSet<>();
            for (JsonElement el : JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("values")) {
                biomes.add(el.getAsString());
            }
            assertFalse(biomes.contains("#minecraft:is_overworld"));
            assertTrue(biomes.contains("minecraft:plains"));
            assertTrue(biomes.contains("minecraft:dark_forest"));
            assertTrue(biomes.contains("minecraft:meadow"));
            for (String banned : new String[]{
                    "minecraft:ocean", "minecraft:deep_ocean", "minecraft:river",
                    "minecraft:beach", "minecraft:jagged_peaks", "minecraft:frozen_peaks", "minecraft:stony_peaks"
            }) {
                assertFalse(biomes.contains(banned), "biome tag must exclude " + banned);
            }
        }
    }

    @Test
    void structureSamplesOceanFloorAlongSouthernSpine() throws IOException {
        String src = stripped(STRUCTURE);
        assertTrue(src.contains("Heightmap.Types.OCEAN_FLOOR_WG"), "findAnchor must use OCEAN_FLOOR_WG");
        assertFalse(src.contains("WORLD_SURFACE_WG"), "findAnchor must not rely on WORLD_SURFACE_WG");
        assertTrue(src.contains("{100, 200, 300, 390, 450}"), "findAnchor must sample the 452-block southern spine");
    }

    @Test
    void discoveryCentersOnPlayerAndChecksLayoutContains() throws IOException {
        String src = stripped(DISCOVERY);
        assertTrue(src.contains("discoverer.blockPosition()"), "awakening must center on discovering player");
        assertTrue(src.contains("layout.contains(room.getBoundingBox())"), "layout lookup must guard legacy pieces");
    }

    @Test
    void spawnerWidesCathedralScatterAndCountsChampionsAfterAdd() throws IOException {
        String src = stripped(SPAWNER);
        assertTrue(src.contains("CATHEDRAL_SCATTER = 14"), "Cathedral scatter must be widened to 14");
        int addIdx = src.indexOf("level.addFreshEntity(mob)");
        int incIdx = src.indexOf("champions++");
        assertTrue(addIdx >= 0 && incIdx > addIdx, "champions++ must execute only after addFreshEntity returns true");
    }

    @Test
    void progressionMessagesAreTranslatableAndShardLookupsIterateAllStarts() throws IOException {
        String boss = stripped(BOSS_CTRL);
        String tracker = stripped(TRACKER);
        assertTrue(boss.contains("startsForStructure(SectionPos.of(pos), structure)")
                        && boss.contains("BlockPos.of(key).offset(1, 1, 1)"));
        assertTrue(tracker.contains("startsForStructure(SectionPos.of(pos), structure)")
                        && tracker.contains("BlockPos.of(roomKey).offset(1, 1, 1)"));
        assertTrue(boss.contains("message.duality.warden_depths.descent_opened"));
        assertTrue(boss.contains("message.duality.warden_depths.final_reward"));
        assertTrue(tracker.contains("message.duality.warden_depths.encounter_progress"));
        assertTrue(tracker.contains("message.duality.warden_depths.final_gate_opened"));
        assertFalse(boss.contains("An ancient mechanism activates"));
        assertFalse(boss.contains("The Depths yield their prize."));
        assertFalse(tracker.contains("The Final Gate has opened!"));
        assertTrue(tracker.contains("BlockEvent.EntityPlaceEvent"),
                "combat tracker must protect seal/dais and track player-placed blocks");
    }

    private static String stripped(Path path) throws IOException {
        return Files.readString(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    private static String method(Path path, String signature) throws IOException {
        String source = stripped(path);
        int from = source.indexOf(signature);
        assertTrue(from >= 0, "missing " + signature + " in " + path);
        int to = source.indexOf("\n    private ", from + signature.length());
        return to < 0 ? source.substring(from) : source.substring(from, to);
    }
}
