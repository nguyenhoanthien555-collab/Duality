package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Finds somewhere in a finished room that a mob can stand or a chest can be opened.
 * <p>
 * Warden Depths rooms are built before anything is put in them, and what a room contains is decided by its
 * type: a forge has an anvil block at its heart, a crypt a sarcophagus, a cavern a pool. Dropping a mob or a
 * chest at a room's arithmetic centre therefore lands inside the furniture about as often as not — a mob
 * sealed in stone takes suffocation damage and dies without a fight, clearing its own room, and a chest with
 * a block over its lid cannot be opened at all.
 * <p>
 * So gameplay geometry is placed against the world rather than against the plan: every position here is
 * checked for a floor that bears weight and a column of air above it, and the search walks outward from the
 * spot that was wanted until it finds one that holds. Nothing is ever forced into occupied space, and a
 * caller that gets nothing back is expected to place nothing.
 */
public final class WardenDepthsPlacement {

    /** Blocks of air a walking mob needs above its feet. */
    static final int MOB_CLEARANCE = 2;

    /** Blocks of air the dungeon's boss needs above its feet. A Warden stands nearly three high. */
    static final int BOSS_CLEARANCE = 3;

    /**
     * Blocks of air the final chamber's dragon needs above its feet. Its registered hitbox is eight
     * tall, and one spare block keeps the search from parking it under a low niche the ceiling
     * decoration leaves. The chamber's centre is open to a ceiling forty-eight up, so this bound is
     * only ever exercised by the outward search.
     */
    static final int DRAGON_CLEARANCE = 9;

    /** How far from the position asked for the search is willing to wander, on each horizontal axis. */
    static final int SEARCH_RADIUS = 8;

    private WardenDepthsPlacement() {
    }

    /** What a position has to satisfy to be used. */
    private interface Test {
        boolean holds(BlockPos pos);
    }

    /**
     * The nearest position to {@code preferred} inside {@code room} with a floor and {@code clearance}
     * blocks of air, or null if the search found none.
     */
    static BlockPos openSpot(ServerLevel level, BoundingBox room, BlockPos preferred, int radius, int clearance) {
        return search(room, preferred, radius, pos -> isOpen(level, pos, clearance));
    }

    /**
     * The nearest position to {@code preferred} inside {@code room} with a sturdy floor under its centre
     * and full 3D horizontal + vertical clearance for an entity of width {@code entityWidth}.
     */
    static BlockPos openSpot(ServerLevel level, BoundingBox room, BlockPos preferred, int radius,
                             int clearance, double entityWidth) {
        int footprintRadius = Math.max(0, (int) Math.ceil(entityWidth / 2.0D));
        return search(room, preferred, radius,
                pos -> isFootprintOpen(level, room, pos, footprintRadius, clearance));
    }

    /**
     * Whether {@code pos} is somewhere something can stand: a floor below that bears weight, and
     * {@code clearance} blocks of air from {@code pos} upward.
     */
    static boolean isOpen(ServerLevel level, BlockPos pos, int clearance) {
        BlockState floor = level.getBlockState(pos.below());
        if (!floor.isFaceSturdy(level, pos.below(), Direction.UP)) {
            return false;
        }

        for (int dy = 0; dy < clearance; dy++) {
            if (!level.getBlockState(pos.above(dy)).isAir()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Checks a sturdy centre floor plus an unobstructed box {@code [-footprintRadius, +footprintRadius]}
     * on X/Z and {@code [0, clearance)} on Y, all contained within the room interior.
     */
    static boolean isFootprintOpen(ServerLevel level, BoundingBox room, BlockPos pos,
                                   int footprintRadius, int clearance) {
        BlockState floor = level.getBlockState(pos.below());
        if (!floor.isFaceSturdy(level, pos.below(), Direction.UP)) {
            return false;
        }

        for (int dx = -footprintRadius; dx <= footprintRadius; dx++) {
            for (int dz = -footprintRadius; dz <= footprintRadius; dz++) {
                BlockPos col = pos.offset(dx, 0, dz);
                if (!isInterior(room, col)) {
                    return false;
                }
                for (int dy = 0; dy < clearance; dy++) {
                    if (!level.getBlockState(col.above(dy)).isAir()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Places a loot chest as near {@code preferred} as the room allows, and reports whether it went down.
     * <p>
     * The chest is only put somewhere a player can reach it and get it open: air over the lid, and at least
     * one neighbouring column clear enough to stand in. It is turned to face that column, so the front of
     * the chest looks into the room rather than into a wall.
     * <p>
     * §18's hard invariant, enforced here rather than assumed: a chest that exists but cannot be opened is
     * not a reward. If no position in the room satisfies both, nothing is placed and the caller is told.
     */
    static boolean placeChest(ServerLevel level, BoundingBox room, BlockPos preferred,
                              ResourceLocation table, long lootSeed) {
        return placeChestAt(level, room, preferred, table, lootSeed) != null;
    }

    /**
     * Places a loot chest as near {@code preferred} as the room allows and returns its world position,
     * or null if no reachable open position exists.
     */
    static BlockPos placeChestAt(ServerLevel level, BoundingBox room, BlockPos preferred,
                                 ResourceLocation table, long lootSeed) {
        BlockPos spot = search(room, preferred, SEARCH_RADIUS,
                pos -> isOpen(level, pos, MOB_CLEARANCE) && approachTo(level, pos) != null);
        if (spot == null) {
            return null;
        }

        Direction approach = approachTo(level, spot);
        BlockState chest = Blocks.CHEST.defaultBlockState();
        if (approach != null) {
            chest = chest.setValue(ChestBlock.FACING, approach);
        }

        level.setBlock(spot, chest, 3);

        BlockEntity blockEntity = level.getBlockEntity(spot);
        if (!(blockEntity instanceof ChestBlockEntity container)) {
            // The chest did not take - something else owns that block - so the reward has not been paid.
            return null;
        }

        container.setLootTable(table, lootSeed);
        return spot;
    }

    /** A horizontal direction from {@code pos} into a column something could stand in, or null. */
    private static Direction approachTo(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (isOpen(level, pos.relative(side), MOB_CLEARANCE)) {
                return side;
            }
        }
        return null;
    }

    /**
     * Walks outward from {@code preferred} in square rings and returns the first position that passes.
     * <p>
     * Rings rather than a full scan so the answer is the closest one to what the caller wanted, which keeps
     * a room's furniture pushing a chest aside by a block or two instead of relocating it to a corner. The
     * walls are excluded: the search never offers a position in the outer shell, so nothing is ever placed
     * in a plane this room shares with its neighbour.
     */
    private static BlockPos search(BoundingBox room, BlockPos preferred, int radius, Test test) {
        for (int ring = 0; ring <= radius; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }

                    BlockPos candidate = preferred.offset(dx, 0, dz);
                    if (!isInterior(room, candidate)) {
                        continue;
                    }
                    if (test.holds(candidate)) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    /** Whether {@code pos} is inside the room proper, walls and floor excluded. */
    private static boolean isInterior(BoundingBox room, BlockPos pos) {
        return pos.getX() > room.minX() && pos.getX() < room.maxX()
                && pos.getY() > room.minY() && pos.getY() < room.maxY()
                && pos.getZ() > room.minZ() && pos.getZ() < room.maxZ();
    }
}
