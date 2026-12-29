package com.ember.duality.worldgen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * The final chamber's boss: the Warden Dragon, once for the life of the dungeon.
 *
 * <p>The cathedral keeps its Legendary Warden - {@code WardenDepthsDescentGateTest} and the
 * progress tests pin that half, and nothing here may disturb it. What this file pins is the other
 * arena: the chamber at the end of the corridor raises the Warden Dragon as the depths' Godlike boss -
 * it wears the Godlike rank (recorded, not applied, so its authored fight survives) - and the
 * once-per-dungeon rule - the arena stamp - covers it the same way it covers a Warden.
 *
 * <p>Source-pinned for the same reason the descent gate is: the controller drags a {@code Level}
 * behind it and cannot be constructed in this suite. The tokens are the architecture.
 */
class WardenDepthsFinalBossTest {

    private static final Path SOURCE = Path.of("src", "main", "java", "com", "ember", "duality",
            "worldgen", "WardenDepthsBossController.java");
    private static final Path PLACEMENT = Path.of("src", "main", "java", "com", "ember", "duality",
            "worldgen", "WardenDepthsPlacement.java");

    /**
     * The chamber at the bottom of the dungeon raises the dragon, and only the cathedral raises a
     * Warden - the two arming paths are the whole of what can put a boss in an arena, so each arena
     * has exactly one kind of boss and exactly one of them.
     */
    @Test
    void theFinalChamberRaisesTheDragonAndOnlyTheCathedralRaisesAWarden() throws IOException {
        String arm = method("private static void arm(");

        int cathedral = arm.indexOf("armCathedralWarden(level, key, spot, store)");
        int dragon = arm.indexOf("armFinalChamberDragon(level, key, spot, store)");
        assertTrue(cathedral >= 0 && dragon >= 0,
                "arm() no longer routes its two arenas to their own arming paths.");
        assertTrue(arm.contains("WardenDepthsPlacement.BOSS_CLEARANCE")
                        && arm.contains("WardenDepthsPlacement.DRAGON_CLEARANCE")
                        && arm.contains("DRAGON_WIDTH"),
                "arm() must give the dragon both vertical clearance and 3D horizontal footprint clearance.");

        String wardenPath = method("private static boolean armCathedralWarden(");
        String dragonPath = method("private static boolean armFinalChamberDragon(");
        assertTrue(wardenPath.contains("EntityType.WARDEN.create(level)"),
                "the cathedral's master is the vanilla Warden");
        assertTrue(dragonPath.contains("ModEntities.WARDEN_DRAGON.get().create(level)"),
                "the final chamber must raise the mod's own boss, not another vanilla Warden");

        for (String path : new String[]{wardenPath, dragonPath}) {
            assertTrue(path.contains("setPersistenceRequired()"),
                    "an arena boss that can despawn is a dungeon whose completion a chunk unload ate");
            assertTrue(path.contains("getPersistentData().putLong(TAG_ARENA, key)"),
                    "an unstamped boss is invisible to bossAlive, so the next visit raises a second one");
            assertTrue(path.contains("store.recordActiveBoss("),
                    "active boss UUID must be persisted after addFreshEntity succeeds");
        }
    }

    /**
     * H2: The Warden Dragon is a bespoke boss outside the MobRarity ladder (no GODLIKE tag spam,
     * no [Godlike] name hijack, no triple rarity loot). The Cathedral's vanilla Warden keeps LEGENDARY.
     */
    @Test
    void theDragonStaysOutsideRarityLadderAndTheWardenKeepsLegendary() throws IOException {
        String dragonPath = method("private static boolean armFinalChamberDragon(");
        assertFalse(dragonPath.contains("MobRarityManager.setRarity"),
                "armFinalChamberDragon must NOT call MobRarityManager.setRarity on WardenDragonEntity");
        assertFalse(dragonPath.contains("MobRarityApplier.apply"),
                "armFinalChamberDragon must never apply the rarity attribute template");

        String wardenPath = method("private static boolean armCathedralWarden(");
        assertTrue(wardenPath.contains("MobRarityManager.setRarity(boss, MobRarity.LEGENDARY)")
                        && wardenPath.contains("MobRarityApplier.apply(boss, MobRarity.LEGENDARY)"),
                "the cathedral's Warden keeps its LEGENDARY rarity tier");
    }

    /** H2: Chunk-unloaded persisted boss UUID counts as alive so 131x131 arenas cannot duplicate dragons. */
    @Test
    void bossAliveProtectsUnloadedChunkViaPersistedUuid() throws IOException {
        String alive = method("private static boolean bossAlive(");
        assertTrue(alive.contains("activeBossUuid(") && alive.contains("isPositionEntityTicking("),
                "bossAlive must check persisted activeBossUuid and treat unloaded chunks as alive");
    }

    /**
     * The once rule has to see both boss types standing in their dungeon.
     */
    @Test
    void theOccupancyTestSeesBothBossTypes() throws IOException {
        String standing = method("private static Mob bossOfArenaStanding(");
        assertTrue(standing.contains("EntityType.WARDEN") && standing.contains("ModEntities.WARDEN_DRAGON.get()"),
                "the occupancy query must look for both a stamped Warden and a stamped dragon");
        assertTrue(standing.contains("belongsTo(boss, arena)"),
                "the stamp decides occupancy, not the entity type");
    }

    /**
     * A death resolves its arena through the stamp, not through a boss type: cathedrals owe their
     * deaths to Wardens, final chambers to dragons, and the guard has to admit both or the final
     * chamber can be cleared without ever recording its defeat - after which it re-arms forever.
     */
    @Test
    void eitherBossDeathResolvesItsArena() throws IOException {
        String death = method("public static void onBossDeath(");
        assertTrue(death.contains("instanceof Mob boss"),
                "onBossDeath must admit any mob carrying the arena stamp; a Warden-only guard never "
                        + "records the dragon's death and the chamber re-arms for the life of the save");
        assertTrue(death.contains("data.contains(TAG_ARENA)"),
                "the stamp is the discriminator; nothing else may gate the death path");
    }

    /** The dragon's headroom is a placement concern with its own name, not a bare number at the call. */
    @Test
    void dragonHeadroomLivesInOneNamedPlace() throws IOException {
        assertTrue(Files.isRegularFile(PLACEMENT), PLACEMENT + " is missing");
        String placement = Files.readString(PLACEMENT)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
        assertTrue(placement.contains("DRAGON_CLEARANCE = 9"),
                "the dragon's clearance is a named placement bound; a literal at the call site is the "
                        + "Warden's three-block headroom waiting to be copy-pasted onto a boss three times "
                        + "its height");
    }

    /**
     * One method's text, comments stripped, so a scan cannot pass on the prose that explains the rule.
     */
    private static String method(String signature) throws IOException {
        assertTrue(Files.isRegularFile(SOURCE), SOURCE + " is missing, so nothing above is checking anything.");
        String source = Files.readString(SOURCE)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");

        int from = source.indexOf(signature);
        assertTrue(from >= 0, "no method matching '" + signature + "' in " + SOURCE + ". It was renamed or "
                + "removed; point this test at whatever replaced it rather than deleting the check.");
        int to = source.indexOf("\n    private ", from + signature.length());
        return to < 0 ? source.substring(from) : source.substring(from, to);
    }
}
