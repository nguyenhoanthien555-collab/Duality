package com.ember.duality.worldgen;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The final chamber's interior is laid out in local offsets hand-placed against the room's footprint, and
 * the runtime measures its load-bearing positions against the same offsets: {@code finalBossSpawn} is the
 * box corner plus {@code ARENA_CENTRE}, and {@code finalRewardPos} the corner plus the dais band. When the
 * chamber was widened from 101 to 131, every one of those offsets moved — and each one had to move for a
 * reason that is a property of the room, not of the number. These pins hold the properties, so the next
 * resize moves the interior as a composition rather than as a scatter of constants that each drift on
 * their own.
 * <p>
 * Source pins, like the audit suites: the constants are private and the builder needs a world, so what is
 * asserted is the source text the geometry is written in.
 */
@DisplayName("The final chamber's interior tracks its footprint")
class WardenArenaGeometryTest {

    private static final Path PIECE = Path.of("src", "main", "java", "com", "ember",
            "duality", "worldgen", "WardenDepthsPiece.java");
    private static final Path ROOM_TYPE = Path.of("src", "main", "java", "com", "ember",
            "duality", "worldgen", "WardenRoomType.java");

    /** The outermost of the two floor rings, squared: r2 <= 400 is the ring the piers must stand clear of. */
    private static final int RING_OUTER_R2 = 400;

    @Test
    @DisplayName("the boss spawns at the exact centre of the floor, whatever the room's width")
    void bossSpawnsAtTheCentreOfTheFloor() throws IOException {
        int cross = footprint();
        assertEquals(1, cross % 2, "the chamber's cross is forced odd by rollCross; a pin on an odd cross"
                + " would hold for a room that is no longer centred on its parent's doorway");
        int centre = constant("ARENA_CENTRE");
        assertEquals((cross - 1) / 2, centre,
                "ARENA_CENTRE is the offset finalBossSpawn measures from the box corner, and the two floor"
                        + " rings are laid around it - only the room's own centre is that spot");
    }

    @Test
    @DisplayName("the ceremonial stair is centred on the arena, inside the walls")
    void theCeremonialStairIsCentredOnTheArena() throws IOException {
        int cross = footprint();
        int centre = constant("ARENA_CENTRE");
        int west = constant("ARENA_STAIR_WEST");
        int east = constant("ARENA_STAIR_EAST");

        assertEquals(2 * centre, west + east,
                "the flight the player descends must face the arena's centre, or the room reads aslant"
                        + " however big it is");
        assertTrue(west - 1 >= 1 && east + 1 <= cross - 2,
                "the stair's rails sit against the north wall's inner face, not in it");
    }

    @Test
    @DisplayName("the dais keeps its stand-off from the south wall, clear of the stair's foot")
    void theDaisKeepsItsStandOffFromTheSouthWall() throws IOException {
        int cross = footprint();
        int from = constant("ARENA_DAIS_FROM");
        int to = constant("ARENA_DAIS_TO");
        int balconyTo = constant("ARENA_BALCONY_TO");
        int stairFoot = balconyTo + WardenDepthTier.ARENA_DROP - 1;

        assertEquals(cross - 4, to,
                "the reredos stands three blocks off the south wall's inner face, as it did at 101"
                        + " (97 == 101 - 4); finalRewardPos measures the box corner against this band");
        assertEquals(to - 5, from, "the dais is six deep, tread to reredos");
        assertTrue(from - 2 > stairFoot,
                "the arena floor between the bottom of the ceremonial stair and the dais's front tread"
                        + " must be open - that span is the room's fighting length");
    }

    @Test
    @DisplayName("the piers stand outside the fighting ring, clear of the stair, the dais and the walls")
    void thePiersStandOutsideTheRingAndClearOfTheFurniture() throws IOException {
        int cross = footprint();
        int centre = constant("ARENA_CENTRE");
        int west = constant("ARENA_STAIR_WEST");
        int east = constant("ARENA_STAIR_EAST");
        int daisFrom = constant("ARENA_DAIS_FROM");

        List<int[]> piers = piers();
        for (int[] pier : piers) {
            int x0 = pier[0];
            int z0 = pier[1];
            // The pier's spread base, the widest thing it puts on the floor.
            int bx0 = x0 - 1;
            int bx1 = x0 + 5;
            int bz0 = z0 - 1;
            int bz1 = z0 + 5;

            assertTrue(bx0 >= 1 && bz0 >= 1 && bx1 <= cross - 2 && bz1 <= cross - 2,
                    "pier at " + x0 + "," + z0 + " must stand inside the shell");
            assertTrue(clearOfRing(bx0, bz0, bx1, bz1, centre),
                    "pier at " + x0 + "," + z0 + " must stand outside the outer floor ring - the centre is"
                            + " the boss's floor and a pier in it is a pillar fought through");
            assertTrue(bz1 < daisFrom,
                    "pier at " + x0 + "," + z0 + " must not crowd the dais");
            assertTrue(bx1 < west - 1 || bx0 > east + 1,
                    "pier at " + x0 + "," + z0 + " must not stand in the ceremonial stair's width");
        }
    }

    @Test
    @DisplayName("the sculk band clears the rings and the piers: the clean floor keeps its share")
    void theSculkBandClearsTheRingAndThePiers() throws IOException {
        int centre = constant("ARENA_CENTRE");
        int clean = sculkExclusion();
        int ringOuter = 20;

        assertTrue(clean > ringOuter,
                "the sculk-free square must clear the outer floor ring, or the inlay the centre is read"
                        + " by would be speckled around its own rim");

        for (int[] pier : piers()) {
            for (int x : new int[]{pier[0] - 1, pier[0] + 5}) {
                for (int z : new int[]{pier[1] - 1, pier[1] + 5}) {
                    assertTrue(Math.abs(x - centre) <= clean && Math.abs(z - centre) <= clean,
                            "pier at " + pier[0] + "," + pier[1] + " must stand on the clean floor, not on"
                                    + " the sculk band - its base is read as built, not infested");
                }
            }
        }
    }

    @Test
    @DisplayName("the lights stay inside the room and off the piers")
    void theLightsStayInsideTheRoom() throws IOException {
        int cross = footprint();
        String source = Files.readString(PIECE);

        assertTrue(source.contains("for (int t = 12; t <= inZ - 3; t += 12)"),
                "the wall brackets' run is measured against the room's own inner face, so it stretches"
                        + " with a resize instead of bunching at one end");

        // maxY - 12 is the arena's chain length alone; other rooms hang their chandeliers at other depths.
        Matcher m = Pattern.compile("chandelier\\(level, chunkBounds, (\\d+), (\\d+), maxY - 1, maxY - 12")
                .matcher(source);
        int found = 0;
        while (m.find()) {
            found++;
            int x = Integer.parseInt(m.group(1));
            int z = Integer.parseInt(m.group(2));
            assertTrue(x > 1 && x < cross - 2 && z > 1 && z < cross - 2,
                    "chandelier at " + x + "," + z + " hangs inside the shell");
            for (int[] pier : piers()) {
                assertTrue(x < pier[0] - 1 || x > pier[0] + 5 || z < pier[1] - 1 || z > pier[1] + 5,
                        "chandelier at " + x + "," + z + " hangs down the same column as the pier at "
                                + pier[0] + "," + pier[1]);
            }
        }
        assertEquals(4, found, "four chandeliers, one over each quarter of the fighting floor");
    }

    /** The chamber's cross span, asserted square against its length as it stands in the enum. */
    private static int footprint() throws IOException {
        Matcher m = Pattern.compile(
                "FINAL_BOSS_CHAMBER\\((\\d+), (\\d+), (\\d+), (\\d+), (\\d+)\\)").matcher(Files.readString(ROOM_TYPE));
        assertTrue(m.find(), "FINAL_BOSS_CHAMBER must be a plain literal footprint");
        int cross = Integer.parseInt(m.group(1));
        int length = Integer.parseInt(m.group(4));
        assertEquals(cross, length, "the chamber is square: ARENA_CENTRE is one constant for both axes");
        return cross;
    }

    private static int constant(String name) throws IOException {
        Matcher m = Pattern.compile("int " + name + "\\s*=\\s*(\\d+)").matcher(Files.readString(PIECE));
        assertTrue(m.find(), name + " must exist as an int-literal constant");
        return Integer.parseInt(m.group(1));
    }

    /** The four pier call sites, as (x0, z0) pairs. */
    private static List<int[]> piers() throws IOException {
        Matcher m = Pattern.compile("arenaPillar\\(level, chunkBounds, maxY, (\\d+), (\\d+)\\)")
                .matcher(Files.readString(PIECE));
        List<int[]> found = new ArrayList<>();
        while (m.find()) {
            found.add(new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))});
        }
        assertEquals(4, found.size(), "the chamber has exactly four piers");
        return found;
    }

    /** The sculk-free half-width, from the exclusion in the sculk loop. */
    private static int sculkExclusion() throws IOException {
        Matcher m = Pattern.compile("Math\\.abs\\(x - ARENA_CENTRE\\) <= (\\d+) && Math\\.abs\\(z - ARENA_CENTRE\\) <= (\\d+)")
                .matcher(Files.readString(PIECE));
        assertTrue(m.find(), "the sculk exclusion must be the paired-abs guard it has always been");
        int x = Integer.parseInt(m.group(1));
        int z = Integer.parseInt(m.group(2));
        assertEquals(x, z, "the clean floor is square, like the room");
        return x;
    }

    /** Whether the box keeps any distance from the centre of more than the outer ring's radius. */
    private static boolean clearOfRing(int bx0, int bz0, int bx1, int bz1, int centre) {
        int dx = Math.max(Math.max(bx0 - centre, centre - bx1), 0);
        int dz = Math.max(Math.max(bz0 - centre, centre - bz1), 0);
        return dx * dx + dz * dz > RING_OUTER_R2;
    }
}
