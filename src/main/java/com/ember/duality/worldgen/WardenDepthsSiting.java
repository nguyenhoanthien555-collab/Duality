package com.ember.duality.worldgen;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides where a Warden Depths dungeon sits and which chunk each of its rooms is generated from.
 * <p>
 * <strong>Why this class exists.</strong> Vanilla only ever places a structure piece from the chunk its
 * {@code StructureStart} was registered in, and it only finds that start from nearby chunks:
 * {@code ChunkGenerator.createReferences} scans the starts of chunks within {@link #REFERENCE_RADIUS} of the
 * chunk being generated and records a reference only for those. Everything downstream — {@code Beardifier},
 * {@code StructureStart.placeInChunk}, and therefore {@code StructurePiece.postProcess} — reads those
 * references. A start can consequently only build inside a 17x17-chunk window centred on itself, roughly
 * 272 blocks a side. The Warden Depths is around 163 x 515 blocks, so a single start physically cannot
 * reach its own far end and the back two thirds of the dungeon never received a {@code postProcess} call.
 * <p>
 * <strong>What this class does about it.</strong> One dungeon is registered as several starts instead of
 * one — a <em>shard</em> per {@link #SHARD_SPACING}-aligned chunk — and every room is handed to the shard
 * that can reach all of it. The dungeon itself is unchanged: the same planner, the same rooms, the same
 * world-space coordinates. Only the bookkeeping of which start carries which room is new.
 * <p>
 * Two grids are in play:
 * <ul>
 *   <li>the <em>dungeon grid</em> ({@link #DUNGEON_SPACING}) decides where dungeons are, and reproduces the
 *       {@code minecraft:random_spread} placement shape the dungeon used before sharding, salt included;
 *       the spacing was raised after sharding landed (see {@link #DUNGEON_SPACING}), so a seed now sites
 *       fewer dungeons than it did before;</li>
 *   <li>the <em>shard grid</em> ({@link #SHARD_SPACING}) decides which chunks may carry a start, and is what
 *       {@code data/duality/worldgen/structure_set/warden_depths.json} now spreads on. Its
 *       {@code separation} is one less than its {@code spacing}, which leaves
 *       {@code RandomSpreadStructurePlacement} a single offset to roll and pins every candidate chunk to an
 *       exact multiple of {@link #SHARD_SPACING}.</li>
 * </ul>
 * Pure arithmetic and a seeded {@link RandomSource}; nothing here touches the world, so it is safe on
 * worldgen worker threads and testable without a server.
 */
public final class WardenDepthsSiting {

    /**
     * Chunks either side of a generating chunk that vanilla scans for structure starts.
     * <p>
     * Hard-coded as {@code 8} in {@code ChunkGenerator.createReferences} and not configurable, so it is the
     * budget every shard has to live inside.
     */
    public static final int REFERENCE_RADIUS = 8;

    /**
     * Spacing of the chunk grid shards sit on, and the {@code spacing} of the structure set.
     * <p>
     * Has to be small enough that some multiple of it always lies in the window a room can be reached from.
     * A room spanning {@code s} chunks can be carried by any chunk in a window {@code 18 - s} wide, so the
     * grid must be no coarser than that for the largest room in the dungeon — the 131-block boss chamber,
     * which straddles at most 10 chunks and therefore leaves a window of 8. Eight consecutive chunks always
     * hold exactly one multiple of 8, so it fits — with nothing to spare: a room one chunk wider would put
     * a multiple out of reach and fall to the fallback in {@link #gridNode}.
     * {@code WardenDepthsShardingTest} holds the reach that follows from this.
     */
    public static final int SHARD_SPACING = 8;

    /** {@code separation} of the structure set. One below {@link #SHARD_SPACING}, which pins shards to the grid. */
    public static final int SHARD_SEPARATION = SHARD_SPACING - 1;

    /**
     * Spacing of the grid dungeons are sited on.
     * <p>
     * Rarity lever for the dungeon, and the only one: the structure set's own spacing is the shard grid
     * (see below) and cannot be used for this. Raised from {@code 80} — woodland-mansion rarity, one
     * dungeon per 6400 chunks, roughly 61 in a 10,000 x 10,000 explored area — to {@code 128}, one per
     * 16,384 chunks, roughly 24 in the same area. That is a 2.56x reduction, bought against the fact
     * that a dungeon is a large commitment: ~19 reward chests behind full combat clears, paying per
     * dungeon at (measured over a 2000-seed layout sweep) ~62% for a rare-table fragment, ~31% for a
     * rare-table core and ~17% for each of the three boss artifacts. The per-dungeon rates are
     * unchanged — the reduction is in how often the whole package is on offer.
     */
    public static final int DUNGEON_SPACING = 128;

    /**
     * Separation of the dungeon grid. The pre-sharding placement value scaled by the same 1.6x as the
     * spacing, keeping the offset-within-cell spread at 50 chunks and the grid's shape unchanged.
     */
    public static final int DUNGEON_SEPARATION = 48;

    /**
     * Salt of the dungeon grid. The pre-sharding placement value, so a seed sites its (now fewer) dungeons
     * on the same grid geometry it always did.
     */
    public static final int DUNGEON_SALT = 1042318;

    /**
     * How far from its dungeon's chunk a shard may be, used to decide which dungeons to test a candidate
     * chunk against.
     * <p>
     * Deliberately loose. Too wide only costs a couple of extra planning passes per candidate chunk; too
     * narrow would silently strand the far end of a dungeon, which is the bug this class exists to fix.
     * {@code WardenDepthsShardingTest} asserts real layouts stay well inside these bounds.
     */
    private static final int REACH_WEST = 32;
    private static final int REACH_EAST = 32;
    private static final int REACH_NORTH = 32;
    private static final int REACH_SOUTH = 64;

    private WardenDepthsSiting() {
    }

    /**
     * Whether {@code chunk} is on the shard grid.
     * <p>
     * A cheap first rejection for the vast majority of chunks. Nothing depends on it for correctness — rooms
     * are only ever assigned to grid chunks, so an off-grid chunk would find no rooms anyway — but it keeps
     * the common case off the planner even if the structure set is overridden with a different spread.
     */
    public static boolean isShardChunk(ChunkPos chunk) {
        return Math.floorMod(chunk.x, SHARD_SPACING) == 0 && Math.floorMod(chunk.z, SHARD_SPACING) == 0;
    }

    /**
     * The chunk the dungeon of the given dungeon-grid cell is anchored in.
     * <p>
     * Reproduces {@code RandomSpreadStructurePlacement.getPotentialStructureChunk} for a linear spread with
     * {@link #DUNGEON_SPACING}, {@link #DUNGEON_SEPARATION} and {@link #DUNGEON_SALT}: the seeding is
     * {@code WorldgenRandom.setLargeFeatureWithSalt}'s, and {@code RandomSource.create} is the same legacy
     * generator that reads it, so the chunk this returns is the chunk vanilla's own placement would pick.
     */
    public static ChunkPos dungeonChunk(long levelSeed, int cellX, int cellZ) {
        RandomSource random = RandomSource.create(
                (long) cellX * 341873128712L + (long) cellZ * 132897987541L + levelSeed + DUNGEON_SALT);

        int spread = DUNGEON_SPACING - DUNGEON_SEPARATION;
        int offsetX = random.nextInt(spread);
        int offsetZ = random.nextInt(spread);

        return new ChunkPos(cellX * DUNGEON_SPACING + offsetX, cellZ * DUNGEON_SPACING + offsetZ);
    }

    /**
     * Seed the dungeon anchored in {@code dungeonChunk} is planned from.
     * <p>
     * Every shard of one dungeon has to plan the same layout, so the seed cannot come from the chunk the
     * shard happens to sit in — it is derived from the dungeon's own chunk instead. The mixing is
     * {@code WorldgenRandom.setLargeFeatureSeed}'s.
     * <p>
     * Recorded on every piece, so the whole dungeon can be replanned at runtime from any one of its rooms.
     */
    public static long layoutSeed(long levelSeed, ChunkPos dungeonChunk) {
        RandomSource random = RandomSource.create(levelSeed);
        long mixX = random.nextLong();
        long mixZ = random.nextLong();
        return (long) dungeonChunk.x * mixX ^ (long) dungeonChunk.z * mixZ ^ levelSeed;
    }

    /**
     * The shard that must carry {@code room}: the grid chunk from which vanilla's reference scan reaches
     * every chunk the room occupies.
     * <p>
     * A pure function of the room's own bounds, so every shard of a dungeon agrees on the assignment without
     * having to know what the others decided. That is what makes each room generate exactly once.
     */
    public static ChunkPos shardFor(BoundingBox room) {
        return new ChunkPos(
                gridNode(room.minX() >> 4, room.maxX() >> 4),
                gridNode(room.minZ() >> 4, room.maxZ() >> 4));
    }

    /**
     * The grid coordinate that reaches every chunk in {@code [min, max]} with the most room to spare.
     * <p>
     * Any coordinate from {@code max - REFERENCE_RADIUS} to {@code min + REFERENCE_RADIUS} reaches the whole
     * span; the most central grid multiple inside that window is picked so pieces sit as far as possible from
     * the edge of their shard's reach. Ties go to the lower coordinate, keeping the choice deterministic.
     * <p>
     * The window is {@code 17 - (max - min)} wide and so always holds a multiple of {@link #SHARD_SPACING}
     * for every room the planner emits. The fallback below is unreachable for the current room set — it
     * exists so that a room type grown past that limit degrades to a merely misplaced piece rather than
     * failing chunk generation, and {@code WardenDepthsShardingTest} fails if one ever does.
     */
    private static int gridNode(int min, int max) {
        int lowest = max - REFERENCE_RADIUS;
        int highest = min + REFERENCE_RADIUS;

        int first = Math.floorDiv(lowest + SHARD_SPACING - 1, SHARD_SPACING) * SHARD_SPACING;
        if (first > highest) {
            int centre = Math.floorDiv(min + max, 2);
            return Math.round((float) centre / SHARD_SPACING) * SHARD_SPACING;
        }

        int best = first;
        int bestReach = Integer.MAX_VALUE;
        for (int candidate = first; candidate <= highest; candidate += SHARD_SPACING) {
            int reach = Math.max(Math.abs(min - candidate), Math.abs(max - candidate));
            if (reach < bestReach) {
                best = candidate;
                bestReach = reach;
            }
        }
        return best;
    }

    /**
     * Chunks of the dungeons that could have a shard at {@code shard}, in a fixed order.
     * <p>
     * A dungeon is longer than it is wide and can run out of its own grid cell, so the cells around the one
     * {@code shard} falls in are considered too. Callers settle ownership exactly by planning each candidate
     * and asking whether any of its rooms actually map to {@code shard}; this only narrows the field.
     */
    public static List<ChunkPos> dungeonsReaching(long levelSeed, ChunkPos shard) {
        int minCellX = Math.floorDiv(shard.x - REACH_EAST, DUNGEON_SPACING);
        int maxCellX = Math.floorDiv(shard.x + REACH_WEST, DUNGEON_SPACING);
        int minCellZ = Math.floorDiv(shard.z - REACH_SOUTH, DUNGEON_SPACING);
        int maxCellZ = Math.floorDiv(shard.z + REACH_NORTH, DUNGEON_SPACING);

        List<ChunkPos> found = new ArrayList<>(4);
        for (int cellX = minCellX; cellX <= maxCellX; cellX++) {
            for (int cellZ = minCellZ; cellZ <= maxCellZ; cellZ++) {
                ChunkPos dungeon = dungeonChunk(levelSeed, cellX, cellZ);
                if (reaches(dungeon, shard)) {
                    found.add(dungeon);
                }
            }
        }
        return found;
    }

    /** Whether {@code shard} is close enough to {@code dungeon} to be one of its shards. */
    private static boolean reaches(ChunkPos dungeon, ChunkPos shard) {
        return shard.x >= dungeon.x - REACH_WEST && shard.x <= dungeon.x + REACH_EAST
                && shard.z >= dungeon.z - REACH_NORTH && shard.z <= dungeon.z + REACH_SOUTH;
    }

    /** Widest offset from its dungeon's chunk that {@link #dungeonsReaching} will look for a shard. */
    static int reachSouth() {
        return REACH_SOUTH;
    }

    /** Widest offset from its dungeon's chunk that {@link #dungeonsReaching} will look for a shard, sideways. */
    static int reachSideways() {
        return Math.min(REACH_WEST, REACH_EAST);
    }

    /** Widest offset from its dungeon's chunk that {@link #dungeonsReaching} will look for a shard, northwards. */
    static int reachNorth() {
        return REACH_NORTH;
    }
}
