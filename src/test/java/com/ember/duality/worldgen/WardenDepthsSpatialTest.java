package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Spatial validation of a planned dungeon: that no room stands in another's space, that the vertical model
 * is the one the dungeon is specified to have, that the spine really is one straight corridor, that every
 * doorway has a room on both sides of it, and that every room is the size the runtime's own offsets assume.
 * <p>
 * All of it is asserted against the plan rather than against placed blocks, which is what makes it cheap
 * enough to run over a hundred seeds and what makes a failure point at the planner. Physical generation is a
 * separate question, answered against a running server: Minecraft cannot be bootstrapped in this project's
 * unit tests at all, so anything reached through {@code WardenDepthsPiece} - which extends
 * {@code StructurePiece} and so drags in the block registry - is verified there instead.
 */
public class WardenDepthsSpatialTest {

    private static final int SEEDS = 120;
    private static final int ANCHOR_X = 16000;
    private static final int ANCHOR_Y = 70;
    private static final int ANCHOR_Z = 24000;

    /** Blocks of shared opening two rooms need for a doorway to be cuttable through their common plane. */
    private static final int DOORWAY_SPAN = 3;

    /** Side rooms the corridor may carry on each of its two sides. */
    private static final int SIDE_ROOMS_PER_SIDE = 10;

    /** Lowest block an overworld can hold, and the first level above the highest. */
    private static final int WORLD_FLOOR = -64;
    private static final int WORLD_CEILING = 320;

    /**
     * No two rooms may stand in the same space.
     * <p>
     * Rooms are meant to share wall planes — that is how one doorway serves both sides of it — so the
     * invariant is about interiors: the volume a room fits its floor, its architecture and its encounter into
     * has to be its own. A breach here is the defect that produces a chest inside a wall or a corridor
     * running through a crypt, and it is invisible in a screenshot of any single room.
     */
    @Test
    public void noTwoRoomsShareInteriorSpace() {
        for (long seed = 0; seed < SEEDS; seed++) {
            List<WardenDepthsLayout.Room> rooms = plan(seed).rooms();

            for (int i = 0; i < rooms.size(); i++) {
                for (int j = i + 1; j < rooms.size(); j++) {
                    WardenDepthsLayout.Room a = rooms.get(i);
                    WardenDepthsLayout.Room b = rooms.get(j);

                    assertFalse(overlaps(interiorOf(a.bounds()), interiorOf(b.bounds())),
                            "seed " + seed + ": " + a.type() + " at " + a.bounds() + " and " + b.type()
                                    + " at " + b.bounds() + " occupy the same space inside their walls");
                }
            }
        }
    }

    /**
     * True when two volumes share at least one block.
     * <p>
     * Written out rather than taken from {@code BoundingBox#intersects}, which compares X and Z only. The
     * dungeon stacks its arena below its corridor, so a horizontal test would call rooms overlapping that are
     * sixty blocks apart vertically.
     */
    private static boolean overlaps(BoundingBox a, BoundingBox b) {
        return a.maxX() >= b.minX() && a.minX() <= b.maxX()
                && a.maxY() >= b.minY() && a.minY() <= b.maxY()
                && a.maxZ() >= b.minZ() && a.minZ() <= b.maxZ();
    }

    /** A room's volume with its shell removed: what is left is the space only that room may use. */
    private static BoundingBox interiorOf(BoundingBox box) {
        return new BoundingBox(box.minX() + 1, box.minY() + 1, box.minZ() + 1,
                box.maxX() - 1, box.maxY() - 1, box.maxZ() - 1);
    }

    /**
     * Every room stands on the floor the vertical model gives it: the castle on the anchor, the underground
     * one {@code SURFACE_DROP} below it, the arena one {@code ARENA_DROP} below that.
     * <p>
     * The dungeon has exactly two vertical steps and both are walked down a staircase, so any third floor
     * level is a room the player cannot reach. Asserted per room type rather than as a range, because
     * "somewhere underground" is what a dungeon looks like when a room has quietly kept the wrong floor.
     */
    @Test
    public void everyRoomStandsOnTheFloorTheVerticalModelGivesIt() {
        int castleFloor = ANCHOR_Y;
        int corridorFloor = castleFloor - WardenDepthTier.SURFACE_DROP;
        int arenaFloor = castleFloor - WardenDepthTier.totalDescent();

        for (long seed = 0; seed < SEEDS; seed++) {
            for (WardenDepthsLayout.Room room : plan(seed).rooms()) {
                BoundingBox box = room.bounds();
                String where = "seed " + seed + ": " + room.type();

                switch (room.type()) {
                    case CATHEDRAL, WEST_WING, EAST_WING, COURTYARD, GATEHOUSE, TOWER ->
                            assertEquals(castleFloor, box.minY(), where + " belongs on the castle floor");
                    case DESCENT -> {
                        assertEquals(corridorFloor, box.minY(),
                                where + " must reach all the way down to the corridor floor");
                        assertTrue(box.maxY() >= castleFloor + WardenRoomType.CORRIDOR_SEGMENT.height(),
                                where + " must rise a full corridor section above the castle floor to roof"
                                        + " the arch it is entered through, but tops out at " + box.maxY());
                    }
                    case FINAL_BOSS_CHAMBER -> assertEquals(arenaFloor, box.minY(),
                            where + " belongs on the arena floor, " + WardenDepthTier.ARENA_DROP
                                    + " below the spine");
                    default -> assertEquals(corridorFloor, box.minY(),
                            where + " is underground and belongs on the corridor floor");
                }
            }
        }
    }

    /**
     * Undisturbed rock separates the castle from everything buried under it.
     * <p>
     * The point of the two drops is that the underground is somewhere else, not a basement: a player standing
     * in the nave should have no idea the corridor is under their feet, and mining down should not shortcut the
     * staircase the progression is gated behind. That is a statement about the gap between the corridor's roof
     * and the castle's floor, and about the arena's roof, so it is asserted rather than left to the constants
     * happening to be far enough apart.
     */
    @Test
    public void undisturbedRockSeparatesTheCastleFromWhatIsBuriedUnderIt() {
        // Enough that a floor is never the room below's ceiling, and enough to read as rock when mined into.
        final int minimumRock = 8;
        int castleFloor = ANCHOR_Y;

        for (long seed = 0; seed < SEEDS; seed++) {
            WardenDepthsLayout layout = plan(seed);

            for (WardenDepthsLayout.Room room : layout.rooms()) {
                if (room.type() != WardenRoomType.CORRIDOR_SEGMENT) {
                    continue;
                }

                int rock = castleFloor - room.bounds().maxY() - 1;
                assertEquals(WardenDepthTier.SURFACE_DROP - WardenRoomType.CORRIDOR_SEGMENT.height(), rock,
                        "seed " + seed + ": the rock between the corridor roof and the castle floor");
                assertTrue(rock >= minimumRock,
                        "seed " + seed + ": only " + rock + " blocks of rock roof the corridor");
            }

            WardenDepthsLayout.Room arena = layout.bossRoom();
            assertNotNull(arena, "seed " + seed + ": the dungeon must end in a boss chamber");

            int burial = castleFloor - arena.bounds().maxY() - 1;
            assertTrue(burial >= minimumRock,
                    "seed " + seed + ": only " + burial + " blocks of rock roof the final chamber, which is "
                            + WardenRoomType.FINAL_BOSS_CHAMBER.height() + " tall");
        }
    }

    /**
     * The spine is one long straight corridor, not a chain of corridors that happens to connect.
     * <p>
     * Every segment has to share the one before it's X span, its floor and its roof, and start exactly on the
     * plane the previous segment ends at. A segment offset by even one block turns the run into a dogleg with a
     * pillar in the middle of it, and the seam the two share stops lining up with the doorway cut through it.
     */
    @Test
    public void theSpineIsOneStraightCorridor() {
        for (long seed = 0; seed < SEEDS; seed++) {
            List<BoundingBox> spine = segmentsOf(plan(seed));
            assertEquals(WardenDepthsGenerator.CORRIDOR_SEGMENTS, spine.size(),
                    "seed " + seed + ": the corridor must be built from every segment it plans for");

            BoundingBox first = spine.get(0);
            for (int i = 0; i < spine.size(); i++) {
                BoundingBox segment = spine.get(i);
                String where = "seed " + seed + ", corridor segment " + i;

                assertEquals(first.minX(), segment.minX(), where + " runs off the corridor's west wall");
                assertEquals(first.maxX(), segment.maxX(), where + " runs off the corridor's east wall");
                assertEquals(first.minY(), segment.minY(), where + " steps off the corridor's floor");
                assertEquals(first.maxY(), segment.maxY(), where + " breaks the corridor's roof line");

                if (i > 0) {
                    assertEquals(spine.get(i - 1).maxZ(), segment.minZ(),
                            where + " does not begin where the segment before it ends");
                }
            }
        }
    }

    /** The corridor's segments in the order they were planned, which is the order they are walked. */
    private static List<BoundingBox> segmentsOf(WardenDepthsLayout layout) {
        List<BoundingBox> segments = new ArrayList<>();
        for (WardenDepthsLayout.Room room : layout.rooms()) {
            if (room.type() == WardenRoomType.CORRIDOR_SEGMENT) {
                segments.add(room.bounds());
            }
        }
        return segments;
    }

    /**
     * Every doorway has a room on both sides of it.
     * <p>
     * A doorway is one hole in one shared wall, recorded by both rooms that use it. If only one side records
     * it, one side of the wall is cut and the other is not, and the player walks up to a doorway in a room and
     * finds stone behind it — which is the failure the runtime cannot detect and a screenshot of either room
     * on its own does not show.
     */
    @Test
    public void everyDoorwayHasARoomOnBothSidesOfIt() {
        for (long seed = 0; seed < SEEDS; seed++) {
            List<WardenDepthsLayout.Room> rooms = plan(seed).rooms();

            for (WardenDepthsLayout.Room room : rooms) {
                for (Direction side : room.doorways()) {
                    assertTrue(answeredThrough(rooms, room, side),
                            "seed " + seed + ": " + room.type() + " at " + room.bounds() + " opens " + side
                                    + " onto no room that opens back");
                }
            }
        }
    }

    /**
     * Whether any room stands against {@code room}'s {@code side} wall and records the same doorway from its
     * own side. Asked of every room rather than of the one the planner attached, because what matters to a
     * player is that the hole leads into a room that agrees there is a hole.
     */
    private static boolean answeredThrough(List<WardenDepthsLayout.Room> rooms, WardenDepthsLayout.Room room,
                                           Direction side) {
        for (WardenDepthsLayout.Room other : rooms) {
            if (other != room && meetsThrough(room.bounds(), other.bounds(), side)
                    && other.doorways().contains(side.getOpposite())) {
                return true;
            }
        }
        return false;
    }

    /** Whether {@code other} shares {@code box}'s {@code side} wall over enough of it to cut a doorway. */
    private static boolean meetsThrough(BoundingBox box, BoundingBox other, Direction side) {
        boolean touching = switch (side) {
            case NORTH -> other.maxZ() == box.minZ();
            case SOUTH -> other.minZ() == box.maxZ();
            case WEST -> other.maxX() == box.minX();
            case EAST -> other.minX() == box.maxX();
            default -> false;
        };
        if (!touching) {
            return false;
        }

        int across = side.getAxis() == Direction.Axis.Z
                ? shared(box.minX(), box.maxX(), other.minX(), other.maxX())
                : shared(box.minZ(), box.maxZ(), other.minZ(), other.maxZ());
        int vertical = shared(box.minY(), box.maxY(), other.minY(), other.maxY());
        return across >= DOORWAY_SPAN && vertical >= DOORWAY_SPAN;
    }

    /** Blocks two spans have in common; zero or less when they do not meet at all. */
    private static int shared(int aMin, int aMax, int bMin, int bMax) {
        return Math.min(aMax, bMax) - Math.max(aMin, bMin) + 1;
    }

    /**
     * The whole route is walkable in one direction, from the cathedral to the boss chamber.
     * <p>
     * Followed through each room's recorded exit rather than by looking rooms up by type, because the exit is
     * what the dungeon's architecture is cut to: a segment whose exit points sideways at a side room is a
     * corridor that stops in the middle of the dungeon however many segments were planned. The route is
     * cathedral, stairwell, every corridor segment, the Final Gate, the chamber - and nothing else.
     */
    @Test
    public void theCriticalPathRunsFromTheCathedralToTheBossChamber() {
        for (long seed = 0; seed < SEEDS; seed++) {
            List<WardenDepthsLayout.Room> rooms = plan(seed).rooms();
            WardenDepthsLayout.Room room = rooms.get(0);
            assertSame(WardenRoomType.CATHEDRAL, room.type(), "seed " + seed + ": the path starts in the cathedral");

            List<WardenRoomType> walked = new ArrayList<>();
            walked.add(room.type());

            while (room.exit() != null) {
                WardenDepthsLayout.Room next = spineThrough(rooms, room, room.exit());
                assertNotNull(next, "seed " + seed + ": " + room.type() + " exits " + room.exit()
                        + " onto nothing, so the path stops after " + walked);
                room = next;
                walked.add(room.type());
                assertTrue(walked.size() <= rooms.size(), "seed " + seed + ": the path loops: " + walked);
            }

            assertSame(WardenRoomType.FINAL_BOSS_CHAMBER, walked.get(walked.size() - 1),
                    "seed " + seed + ": the path must end at the boss chamber, but ran " + walked);
            assertEquals(WardenDepthsGenerator.CORRIDOR_SEGMENTS + 4, walked.size(),
                    "seed " + seed + ": expected cathedral, stairwell, every segment, gate and chamber - got "
                            + walked);
        }
    }

    /** The next room along the critical path: the one on the spine standing against {@code side}. */
    private static WardenDepthsLayout.Room spineThrough(List<WardenDepthsLayout.Room> rooms,
                                                        WardenDepthsLayout.Room room, Direction side) {
        for (WardenDepthsLayout.Room other : rooms) {
            if (other != room && other.type().isSpine() && meetsThrough(room.bounds(), other.bounds(), side)
                    && other.doorways().contains(side.getOpposite())) {
                return other;
            }
        }
        return null;
    }

    /**
     * Side rooms hang off the corridor and nowhere else, ten to a side at most, with exactly one of them a
     * safe room.
     * <p>
     * Every side room shares a wall with the corridor, so its X face has to be one of the corridor's two walls
     * - a room floating beside the spine is one the player never finds. The cap is what keeps the dungeon to
     * the twenty rooms it is specified to have, and the single safe room is the one place in the dungeon the
     * player can stop.
     */
    @Test
    public void sideRoomsHangOffTheCorridorWithinTheirBudget() {
        for (long seed = 0; seed < SEEDS; seed++) {
            WardenDepthsLayout layout = plan(seed);
            BoundingBox corridor = segmentsOf(layout).get(0);
            int east = 0;
            int west = 0;
            int safeRooms = 0;

            for (WardenDepthsLayout.Room room : layout.rooms()) {
                if (!isSideRoom(room.type())) {
                    continue;
                }

                BoundingBox box = room.bounds();
                if (box.minX() == corridor.maxX()) {
                    east++;
                } else if (box.maxX() == corridor.minX()) {
                    west++;
                } else {
                    fail("seed " + seed + ": " + room.type() + " at " + box
                            + " shares neither wall of the corridor at " + corridor);
                }

                if (room.type() == WardenRoomType.SAFE_ROOM) {
                    safeRooms++;
                }
            }

            assertTrue(east <= SIDE_ROOMS_PER_SIDE, "seed " + seed + ": " + east + " rooms east of the corridor");
            assertTrue(west <= SIDE_ROOMS_PER_SIDE, "seed " + seed + ": " + west + " rooms west of the corridor");
            assertEquals(2 * SIDE_ROOMS_PER_SIDE, east + west,
                    "seed " + seed + ": the corridor lost side rooms to collisions");
            assertEquals(1, safeRooms, "seed " + seed + ": the dungeon needs exactly one safe room");
        }
    }

    /**
     * Every room is exactly the size its type specifies, in all three dimensions, and every type is a fixed
     * size to begin with.
     * <p>
     * The room boxes are what the runtime's local offsets are measured against: the Final Gate's seal is a
     * band of z inside a 15-long room, the arena's dais a band of z inside a 131-square one, and the boss's
     * spawn its centre. Those are the load-bearing positions in the dungeon's last two rooms - the gate the
     * progression opens, the floor the final boss stands on, and the chest the whole dungeon pays out to - and
     * they are offsets rather than fractions, so a room that is not the size it is supposed to be puts them in
     * a wall. The footprints are pinned here for that reason.
     * <p>
     * Which horizontal span is which depends on the wall a room was attached through, so the pair is compared
     * unordered rather than assigned to X and Z.
     */
    @Test
    public void everyRoomHasTheFootprintItsTypeSpecifies() {
        for (long seed = 0; seed < SEEDS; seed++) {
            for (WardenDepthsLayout.Room room : plan(seed).rooms()) {
                BoundingBox box = room.bounds();
                WardenRoomType type = room.type();
                String where = "seed " + seed + ": " + type + " at " + box;

                int length = type.rollLength(RandomSource.create(seed));
                assertEquals(length, type.rollLength(RandomSource.create(~seed)),
                        type + " must be one fixed size, or the runtime's local offsets have nothing to"
                                + " measure against");

                int cross = type.cross();
                assertEquals(type.height(), box.getYSpan(), where + " is not the height its type gives it");
                assertTrue((box.getXSpan() == cross && box.getZSpan() == length)
                                || (box.getZSpan() == cross && box.getXSpan() == length),
                        where + " is " + box.getXSpan() + " by " + box.getZSpan() + ", not the " + cross
                                + " by " + length + " its type specifies");
            }
        }
    }

    /**
     * A dungeon anchored anywhere in its legal range still fits inside the world.
     * <p>
     * {@code WardenDepthsStructure} clamps the terrain floor it samples into a window: far enough above the
     * world floor for the whole descent, far enough below the ceiling for the towers. Whether that window is
     * wide enough is a property of the room table rather than of the clamp, and it is what stands between a
     * mountain-top dungeon losing its battlements and a seabed one losing the bottom of its boss chamber.
     * Checked at both ends of the window, which is where it gives way first.
     */
    @Test
    public void aDungeonFitsInTheWorldAnywhereInItsLegalAnchorRange() {
        int lowest = WardenDepthTier.lowestLegalFloor(WORLD_FLOOR);
        int highest = WardenDepthTier.highestLegalFloor(WORLD_CEILING);
        assertTrue(lowest < highest, "the legal anchor range is empty: " + lowest + ".." + highest);

        for (long seed = 0; seed < SEEDS; seed++) {
            for (int anchorY : new int[] {lowest, highest}) {
                WardenDepthsLayout layout =
                        WardenDepthsGenerator.plan(seed, new BlockPos(ANCHOR_X, anchorY, ANCHOR_Z));

                for (WardenDepthsLayout.Room room : layout.rooms()) {
                    BoundingBox box = room.bounds();
                    String where = "seed " + seed + " anchored at " + anchorY + ": " + room.type();

                    assertTrue(box.minY() >= WORLD_FLOOR,
                            where + " reaches down to " + box.minY() + ", below the world floor");
                    assertTrue(box.maxY() < WORLD_CEILING,
                            where + " reaches up to " + box.maxY() + ", through the build height ceiling");
                }
            }
        }
    }

    /** Whether the room type is one of the ones hung off the corridor rather than built on the path. */
    private static boolean isSideRoom(WardenRoomType type) {
        return switch (type) {
            case COMBAT_ROOM, CRYPT, FORGE, CAVERN, FORTRESS_HALL, WARDEN_COMPLEX, SAFE_ROOM -> true;
            default -> false;
        };
    }

    private static WardenDepthsLayout plan(long seed) {
        return WardenDepthsGenerator.plan(seed, new BlockPos(ANCHOR_X, ANCHOR_Y, ANCHOR_Z));
    }
}
