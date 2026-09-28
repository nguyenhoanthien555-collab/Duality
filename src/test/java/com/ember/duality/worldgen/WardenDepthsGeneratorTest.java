package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class WardenDepthsGeneratorTest {

    @Test
    public void testSafeRoomGuaranteeAndRoomCount() {
        for (int seed = 0; seed < 100; seed++) {
            WardenDepthsLayout layout = WardenDepthsGenerator.plan(seed, new BlockPos(0, 60, 0));
            List<WardenDepthsLayout.Room> rooms = layout.rooms();

            int safeRooms = 0;
            int combatRooms = 0;
            int corridorSegments = 0;

            for (WardenDepthsLayout.Room room : rooms) {
                if (room.type() == WardenRoomType.SAFE_ROOM) {
                    safeRooms++;
                } else if (room.type() == WardenRoomType.COMBAT_ROOM || room.type() == WardenRoomType.CRYPT
                           || room.type() == WardenRoomType.FORGE || room.type() == WardenRoomType.CAVERN
                           || room.type() == WardenRoomType.FORTRESS_HALL || room.type() == WardenRoomType.WARDEN_COMPLEX) {
                    combatRooms++;
                } else if (room.type() == WardenRoomType.CORRIDOR_SEGMENT) {
                    corridorSegments++;
                }
            }

            assertTrue(safeRooms >= 1, "Must generate at least 1 safe room, failed on seed " + seed);
            assertTrue(corridorSegments == 10, "Must generate exactly 10 corridor segments, failed on seed " + seed);
            assertTrue(safeRooms + combatRooms <= 20, "Must not generate more than 20 side rooms, failed on seed " + seed);
        }
    }

    /**
     * The rest of the intended dungeon, held alongside the counts above: the surface castle, the descent
     * that links it to the corridor, and the two rooms the corridor ends at.
     * <p>
     * These are the pieces the reference window used to cut off — the gate and the boss chamber sit at the
     * far end of a 515-block dungeon — so their presence in the plan is worth stating as a requirement
     * rather than leaving implied by the room count.
     */
    @Test
    public void everySeedPlansTheWholeIntendedDungeon() {
        for (int seed = 0; seed < 100; seed++) {
            WardenDepthsLayout layout = WardenDepthsGenerator.plan(seed, new BlockPos(0, 60, 0));

            assertSame(WardenRoomType.CATHEDRAL, layout.rooms().get(0).type(),
                    "the surface castle must be the origin room, seed " + seed);
            assertEquals(1, count(layout, WardenRoomType.CATHEDRAL),
                    "exactly one surface castle, seed " + seed);
            assertEquals(1, count(layout, WardenRoomType.DESCENT),
                    "exactly one descent linking surface to corridor, seed " + seed);
            assertEquals(1, count(layout, WardenRoomType.FINAL_GATE),
                    "exactly one Final Gate, seed " + seed);
            assertEquals(1, count(layout, WardenRoomType.FINAL_BOSS_CHAMBER),
                    "exactly one Final Boss Chamber, seed " + seed);
            assertSame(WardenRoomType.FINAL_BOSS_CHAMBER, layout.bossRoom().type(),
                    "the dungeon's boss arena must be the boss chamber, seed " + seed);

            // The boss chamber is the reason the dungeon outgrew a single structure start; hold its size.
            // 131, widened from the 101 it was first drawn at so the dragon has floor to fight on — the
            // widest room the shard grid can still carry (ten chunks straddled, an eight-chunk window).
            assertEquals(131, layout.bossRoom().bounds().getXSpan(),
                    "the Final Boss Chamber must keep its full width, seed " + seed);
            assertEquals(131, layout.bossRoom().bounds().getZSpan(),
                    "the Final Boss Chamber must keep its full depth, seed " + seed);

            // Forty-eight, not the sixty it was first drawn at. The chamber hangs ARENA_DROP below the corridor,
            // which itself hangs SURFACE_DROP below the castle floor, so the rock left over its ceiling is
            // totalDescent() - height: eighteen blocks at 48, and six at 60. Six is not enough on sloping
            // ground, where a column can run well below the median the anchor is taken from, and a boss arena
            // whose roof opens onto the surface is not a boss arena.
            assertEquals(48, layout.bossRoom().bounds().getYSpan(),
                    "the Final Boss Chamber must keep its full height, seed " + seed);
            assertEquals(18, WardenDepthTier.totalDescent() - layout.bossRoom().bounds().getYSpan(),
                    "the Final Boss Chamber must stay buried under the castle floor, seed " + seed);
        }
    }

    private static int count(WardenDepthsLayout layout, WardenRoomType type) {
        int found = 0;
        for (WardenDepthsLayout.Room room : layout.rooms()) {
            if (room.type() == type) {
                found++;
            }
        }
        return found;
    }
}
