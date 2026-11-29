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

        int cathedral = arm.indexOf("armCathedralWarden(level, key, spot)");
        int dragon = arm.indexOf("armFinalChamberDragon(level, key, spot)");
        assertTrue(cathedral >= 0 && dragon >= 0,
                "arm() no longer routes its two arenas to their own arming paths. One arena, one boss: "
                        + "the routing is the only thing that keeps the final chamber from raising a second "
                        + "Warden beside the dragon.");
        assertTrue(arm.indexOf("surface ? WardenDepthsPlacement.BOSS_CLEARANCE") >= 0
                        && arm.contains("WardenDepthsPlacement.DRAGON_CLEARANCE"),
                "arm() no longer gives the dragon headroom for its registered eight-block height. A "
                        + "Warden's three blocks would park a boss that cannot stand up.");

        String wardenPath = method("private static void armCathedralWarden(");
        String dragonPath = method("private static void armFinalChamberDragon(");
        assertTrue(wardenPath.contains("EntityType.WARDEN.create(level)"),
                "the cathedral's master is the vanilla Warden; if that has changed, the descent-gate "
                        + "contract this file does not cover has changed with it");
        assertTrue(dragonPath.contains("ModEntities.WARDEN_DRAGON.get().create(level)"),
                "the final chamber must raise the mod's own boss, not another vanilla Warden");

        // Both paths stamp and persist, which is the whole of the once-per-dungeon rule: the stamp is
        // what bossAlive finds, and a persistent boss is one a reload cannot lose.
        for (String path : new String[]{wardenPath, dragonPath}) {
            assertTrue(path.contains("setPersistenceRequired()"),
                    "an arena boss that can despawn is a dungeon whose completion a chunk unload ate");
            assertTrue(path.contains("getPersistentData().putLong(TAG_ARENA, key)"),
                    "an unstamped boss is invisible to bossAlive, so the next visit raises a second one");
        }
    }

    /**
     * The dragon wears the Godlike rank but keeps its bespoke fight. {@code MobRarityManager.setRarity}
     * records the rank so announcement, soul credit and threat gating treat it as the Godlike encounter
     * it is; {@code MobRarityApplier.apply} is the line that must stay absent, because it overwrites
     * health, damage and speed with the tier template and the dragon's fight - a pool authored at ten
     * thousand and delivered at vanilla's 1024 attribute ceiling, four phases, thresholds of its own -
     * lives in its attributes. Tagging keeps the rank; applying would delete the encounter. The
     * cathedral Warden, a stock mob, still takes both.
     */
    @Test
    void theDragonWearsGodlikeButKeepsItsAttributesAndTheWardenKeepsItsRarity() throws IOException {
        String dragonPath = method("private static void armFinalChamberDragon(");
        assertTrue(dragonPath.contains("MobRarityManager.setRarity(dragon, MobRarity.GODLIKE)"),
                "the final chamber's dragon is the depths' Godlike boss; its rank must be recorded so "
                        + "announcement, soul credit and threat gating see a Godlike encounter");
        assertFalse(dragonPath.contains("MobRarityApplier.apply"),
                "the dragon must never take the rarity attribute template: apply() overwrites its "
                        + "authored ten-thousand-health, four-phase fight with the tier's stats. Rank is "
                        + "worn (setRarity), the encounter is authored (its own attributes) - never applied");

        String wardenPath = method("private static void armCathedralWarden(");
        assertTrue(wardenPath.contains("MobRarityManager.setRarity(boss, MobRarity.LEGENDARY)")
                        && wardenPath.contains("MobRarityApplier.apply(boss, MobRarity.LEGENDARY)"),
                "the cathedral's Warden is tiered through the rarity system like every other Duality mob; "
                        + "that path must not lose its tier while the dragon wears its own");
    }

    /**
     * The once rule has to see a dragon standing in its own dungeon. {@code bossAlive} judged by the
     * arena box alone used to raise a second boss when the first gave chase, and the fix swept the
     * whole replanned dungeon - a sweep that looks for Wardens only is a sweep that finds no dragon,
     * and the same bug returns for the new boss.
     */
    @Test
    void theOccupancyTestSeesBothBossTypes() throws IOException {
        String standing = method("private static boolean bossOfArenaStanding(");
        assertTrue(standing.contains("EntityType.WARDEN") && standing.contains("ModEntities.WARDEN_DRAGON.get()"),
                "the occupancy query must look for both a stamped Warden and a stamped dragon - a dungeon "
                        + "saved under the old build still owes its chamber to a Warden");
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
