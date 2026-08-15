package com.ember.duality.worldgen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;
import java.util.Set;

/**
 * Immutable plan of a Warden Depths dungeon.
 * <p>
 * Pure data: {@link WardenDepthsGenerator} produces it from a seeded random source, and
 * {@link WardenDepthsPiece} turns each room into blocks. Keeping the plan free of world access means
 * layout rules can change without touching placement, and vice versa.
 *
 * @param rooms chambers along the critical path, entrance first and boss room last
 */
public record WardenDepthsLayout(List<Room> rooms) {

    /**
     * The boss arena the dungeon ends at.
     * <p>
     * Always the last room: the planner emits the critical path in one pass and appends the arena to the
     * end of it, so every route through the dungeon terminates here. Nothing is ever planned past it.
     */
    public Room bossRoom() {
        return this.rooms.get(this.rooms.size() - 1);
    }

    /**
     * A single chamber.
     *
     * @param type     what the room is, which decides its interior detail
     * @param tier     progression section the room belongs to, carrying its floor and threat index
     * @param bounds   absolute world-space extent, walls included; neighbouring rooms share a wall
     * @param doorways horizontal sides carrying an opening to a neighbour
     * @param exit     side leading to the next room, or {@code null} for the last room on the path
     */
    public record Room(WardenRoomType type, WardenDepthTier tier, BoundingBox bounds,
                       Set<Direction> doorways, Direction exit) {
    }
}
