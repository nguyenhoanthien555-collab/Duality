package com.ember.duality.worldgen;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Whether the cavern still re-faces its own boundary planes with rock that vanilla cannot replace.
 *
 * <p>Read from source rather than exercised, for the constraint {@link WardenDepthsProgressTest} and the
 * item suites document: {@code WardenDepthsPiece} cannot be loaded here at all. Its palette constants are
 * {@code Blocks.X.defaultBlockState()} in static initialisers, so touching the class throws
 * {@code ExceptionInInitializerError: Not bootstrapped}, and a real {@code postProcess} needs a
 * {@code WorldGenLevel} that only a running game provides. What is checked instead is the one line the
 * defect turned on.
 *
 * <p>The defect: the re-facing loop wrote {@code cavernRock}, whose palette is a quarter plain deepslate.
 * Plain deepslate is in {@code #minecraft:stone_ore_replaceables}, and this structure generates in
 * {@code surface_structures}, which runs before {@code UNDERGROUND_ORES}. A measurement over all four
 * cavern rooms of a generated dungeon found 26% of the deepslate-rolled face cells overwritten afterwards
 * by ore, dirt, gravel, andesite, granite and diorite blobs, while the three rocks in no such tag lost
 * nothing. On the roof plane each of those was a hole: a gravel blob fell at the first block update and the
 * water table resting on the roof poured down the shaft, which flooded the room deep enough that a garrison
 * zombie standing in it drowned and converted. Three such columns existed in the probe world; regenerating
 * the same seed with the faces filtered left the identical aquifer sitting on solid rock.
 *
 * <p>So the invariant is a split, and both halves are asserted: the planes the room shares with the terrain
 * get the filtered palette, and the roughening one block inside the wall keeps all four rocks, because a
 * blob that eats a cell there changes nothing and the room is supposed to look like a cave.
 */
class WardenDepthsCavernFaceTest {

    private static final Path SOURCE =
            Path.of("src", "main", "java", "com", "ember", "duality", "worldgen", "WardenDepthsPiece.java");

    @Test
    void theCavernRefacesItsOwnPlanesThroughTheFilteredPalette() throws IOException {
        String body = method("private void buildCavern(");

        int face = body.indexOf("cavernFace(");
        int rock = body.indexOf("cavernRock(");
        assertTrue(face >= 0, "buildCavern no longer calls cavernFace at all. The loop that re-dresses the "
                + "room's boundary planes is the one place the ore blobs can reach, so if it has gone back to "
                + "cavernRock the roof leaks again.");
        assertTrue(body.contains("put(level, chunkBounds, x, y, z, cavernFace(x, y, z));"),
                "the re-facing loop's write is no longer cavernFace(x, y, z). Whatever replaced it has to be "
                        + "free of blocks in #stone_ore_replaceables or #deepslate_ore_replaceables, or vanilla "
                        + "will punch holes in the planes this room shares with the terrain.");
        assertTrue(rock < 0 || face < rock,
                "the first palette call in buildCavern is cavernRock, not cavernFace. The re-facing loop comes "
                        + "first in this method, so that ordering means the boundary planes are being written "
                        + "with the unfiltered palette.");
    }

    /**
     * The filter itself: one rock in, plain deepslate swapped for cobbled, everything else untouched.
     */
    @Test
    void theFacePaletteDropsTheOnlyOreReplaceableRock() throws IOException {
        String body = method("private BlockState cavernFace(");

        assertTrue(body.contains("cavernRock(x, y, z)"),
                "cavernFace no longer derives its rock from cavernRock, so the two palettes can now drift "
                        + "apart and the cavern's faces will stop matching its interior.");
        assertTrue(body.contains("is(Blocks.DEEPSLATE)") && body.contains("COBBLED_DEEPSLATE"),
                "cavernFace no longer swaps plain deepslate for cobbled deepslate. That swap is the whole "
                        + "fix: plain deepslate is the only block in this palette that vanilla's ore blobs are "
                        + "allowed to replace after the room is built.");
        assertFalse(body.contains("DRIPSTONE") || body.contains("SCULK"),
                "cavernFace now names the other rocks. It is supposed to pass them through untouched - "
                        + "dripstone and sculk are in no ore-replaceable tag, and re-listing them here means a "
                        + "future palette change silently stops reaching the faces.");
    }

    /**
     * And the half that must not change: inside the wall, the cavern keeps all four rocks.
     */
    @Test
    void theRougheningInsideTheRoomKeepsTheWholePalette() throws IOException {
        assertTrue(method("private BlockState cavernRock(").contains("DEEPSLATE"),
                "cavernRock has stopped offering plain deepslate. Filtering it here as well would be the "
                        + "wrong fix: it costs the cavern a quarter of its speckle for no benefit, since a blob "
                        + "that replaces a cell one step inside the wall is invisible and harmless.");
        assertTrue(method("private void buildCavern(").contains("cavernRock("),
                "buildCavern no longer roughens with cavernRock. The fix was meant to be confined to the "
                        + "boundary planes; if the interior went with it, the room lost its variation.");
    }

    /**
     * One method's text, comments stripped.
     *
     * <p>Stripping is not cosmetic here: the javadoc on {@code cavernFace} names {@code cavernRock},
     * {@code deepslate} and the tags it exists to explain, so a scan that kept prose would pass on the
     * comment alone and never look at the code.
     */
    private static String method(String signature) throws IOException {
        assertTrue(Files.isRegularFile(SOURCE), SOURCE + " is missing, so nothing below is checking anything.");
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
