package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the world-space anchoring of the Warden Depths layout.
 * <p>
 * The regression being protected against: the planner built the origin room's {@link BoundingBox}
 * around absolute {@code (0, 0)} instead of the structure anchor. Every later room is positioned
 * relative to that origin, so the whole {@code StructureStart} landed near world origin while the
 * structure was registered in a distant chunk. {@code /locate} still reported the structure, but no
 * piece ever intersected the chunks being generated, so nothing was placed.
 */
public class WardenDepthsAnchorTest {

    private static final int ANCHOR_X = 16000;
    private static final int ANCHOR_Y = 70;
    private static final int ANCHOR_Z = 24000;

    /** The origin Cathedral must start exactly at the anchor, never at {@code (0, 0)}. */
    @Test
    public void originRoomStartsAtAnchorAndNotAtWorldOrigin() {
        WardenDepthsLayout layout = plan(1234L, ANCHOR_X, ANCHOR_Y, ANCHOR_Z);
        WardenDepthsLayout.Room origin = layout.rooms().get(0);

        assertSame(WardenRoomType.CATHEDRAL, origin.type(), "room 0 is the origin Cathedral");

        BoundingBox bounds = origin.bounds();
        assertEquals(ANCHOR_X, bounds.minX(), "Cathedral minX must be the anchor X");
        assertEquals(ANCHOR_Y, bounds.minY(), "Cathedral minY must be the anchor Y");
        assertEquals(ANCHOR_Z, bounds.minZ(), "Cathedral minZ must be the anchor Z");

        assertNotEquals(0, bounds.minX(), "Cathedral must not fall back to world origin X");
        assertNotEquals(0, bounds.minZ(), "Cathedral must not fall back to world origin Z");
    }

    /**
     * Every room, not just the origin, must be anchored. Planning the same seed at two anchors has to
     * translate every bounding box by exactly the anchor delta — which can only hold if no room mixes
     * in an absolute coordinate.
     */
    @Test
    public void everyRoomTranslatesWithTheAnchor() {
        int dx = 16000;
        int dz = 24000;

        for (long seed = 0; seed < 25; seed++) {
            WardenDepthsLayout atOrigin = plan(seed, 0, ANCHOR_Y, 0);
            WardenDepthsLayout atAnchor = plan(seed, dx, ANCHOR_Y, dz);

            List<WardenDepthsLayout.Room> a = atOrigin.rooms();
            List<WardenDepthsLayout.Room> b = atAnchor.rooms();
            assertEquals(a.size(), b.size(), "same seed must plan the same room count, seed " + seed);

            for (int i = 0; i < a.size(); i++) {
                BoundingBox from = a.get(i).bounds();
                BoundingBox to = b.get(i).bounds();
                String where = "room " + i + " (" + a.get(i).type() + "), seed " + seed;

                assertSame(a.get(i).type(), b.get(i).type(), where);
                assertEquals(from.minX() + dx, to.minX(), where + " minX");
                assertEquals(from.maxX() + dx, to.maxX(), where + " maxX");
                assertEquals(from.minZ() + dz, to.minZ(), where + " minZ");
                assertEquals(from.maxZ() + dz, to.maxZ(), where + " maxZ");
                assertEquals(from.minY(), to.minY(), where + " minY");
                assertEquals(from.maxY(), to.maxY(), where + " maxY");
            }
        }
    }

    /** No room may sit near world origin once the dungeon is anchored far away. */
    @Test
    public void noRoomStraysBackToWorldOrigin() {
        for (long seed = 0; seed < 25; seed++) {
            for (WardenDepthsLayout.Room room : plan(seed, ANCHOR_X, ANCHOR_Y, ANCHOR_Z).rooms()) {
                BoundingBox bounds = room.bounds();
                String where = room.type() + ", seed " + seed;

                assertTrue(Math.abs(bounds.minX() - ANCHOR_X) < 1024,
                        where + " drifted far from the anchor in X: " + bounds.minX());
                assertTrue(Math.abs(bounds.minZ() - ANCHOR_Z) < 1024,
                        where + " drifted far from the anchor in Z: " + bounds.minZ());
            }
        }
    }

    /** Bounding boxes must be well formed and inside overworld build height. */
    @Test
    public void boundingBoxesAreValidAndInsideWorldHeight() {
        for (long seed = 0; seed < 25; seed++) {
            for (WardenDepthsLayout.Room room : plan(seed, ANCHOR_X, ANCHOR_Y, ANCHOR_Z).rooms()) {
                BoundingBox bounds = room.bounds();
                String where = room.type() + ", seed " + seed;

                assertTrue(bounds.getXSpan() > 0, where + " has a non-positive X span");
                assertTrue(bounds.getYSpan() > 0, where + " has a non-positive Y span");
                assertTrue(bounds.getZSpan() > 0, where + " has a non-positive Z span");
                assertTrue(bounds.minX() <= bounds.maxX(), where + " has inverted X bounds");
                assertTrue(bounds.minY() <= bounds.maxY(), where + " has inverted Y bounds");
                assertTrue(bounds.minZ() <= bounds.maxZ(), where + " has inverted Z bounds");

                assertTrue(bounds.minY() >= -64, where + " starts below the world floor: " + bounds.minY());
                assertTrue(bounds.maxY() < 320, where + " reaches above build height: " + bounds.maxY());
            }
        }
    }

    private static WardenDepthsLayout plan(long seed, int x, int y, int z) {
        return WardenDepthsGenerator.plan(seed, new BlockPos(x, y, z));
    }
}
