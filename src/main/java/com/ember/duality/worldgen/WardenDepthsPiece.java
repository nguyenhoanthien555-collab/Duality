package com.ember.duality.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.EnumSet;

/**
 * Builds one room of a Warden Depths dungeon into the world.
 * <p>
 * Every room is authored in its own local coordinates: {@code y = 0} is the floor slab, so the surface a
 * player stands on is {@code y = 1}, and {@code x}/{@code z} run from {@code 0} at the bounding box minimum.
 * {@link #getWorldZ} is overridden so local {@code z} maps straight onto the world rather than through
 * vanilla's Z-mirrored NORTH mapping. A NORTH-oriented piece leaves {@code mirror} and {@code rotation} at
 * {@code NONE}, so a directional block state - a stair, a furnace - is placed exactly as it is written here.
 * <p>
 * <strong>Nothing here may use the {@link RandomSource} handed to {@link #postProcess}.</strong> That source is
 * seeded per chunk, and a room wider than sixteen blocks is built by several {@code postProcess} calls, so
 * anything rolled from it comes out different either side of a chunk border. Variation comes from
 * {@link #decorRandom()}, seeded from the room's own corner, and from {@link #speckle} which hashes a world
 * position - both give the same answer to every chunk that asks.
 */
public class WardenDepthsPiece extends StructurePiece {

    private static final String TAG_ROOM_TYPE = "RoomType";
    private static final String TAG_TIER = "Tier";
    private static final String TAG_DOORWAYS = "Doorways";
    private static final String TAG_EXIT = "Exit";
    private static final String TAG_ANCHOR_X = "AnchorX";
    private static final String TAG_ANCHOR_Y = "AnchorY";
    private static final String TAG_ANCHOR_Z = "AnchorZ";
    private static final String TAG_LAYOUT_SEED = "LayoutSeed";

    // Surface masonry.
    private static final BlockState STONE_BRICKS = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState CRACKED_STONE_BRICKS = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
    private static final BlockState MOSSY_STONE_BRICKS = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
    private static final BlockState CHISELED_STONE_BRICKS = Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
    private static final BlockState STONE_BRICK_SLAB = Blocks.STONE_BRICK_SLAB.defaultBlockState();
    private static final BlockState COBBLESTONE = Blocks.COBBLESTONE.defaultBlockState();
    private static final BlockState MOSSY_COBBLESTONE = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
    private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();

    // Underground masonry.
    private static final BlockState DEEPSLATE_BRICKS = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
    private static final BlockState CRACKED_DEEPSLATE_BRICKS = Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
    private static final BlockState DEEPSLATE_TILES = Blocks.DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState CRACKED_DEEPSLATE_TILES = Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState POLISHED_DEEPSLATE = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState CHISELED_DEEPSLATE = Blocks.CHISELED_DEEPSLATE.defaultBlockState();
    private static final BlockState COBBLED_DEEPSLATE = Blocks.COBBLED_DEEPSLATE.defaultBlockState();

    // Raw rock. Only the cavern is faced in these: everywhere else underground is dressed masonry, which is
    // what makes the one unbuilt room read as a hole the dungeon broke into rather than a room it dug.
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState DRIPSTONE = Blocks.DRIPSTONE_BLOCK.defaultBlockState();

    private static final BlockState DEEPSLATE_BRICK_SLAB = Blocks.DEEPSLATE_BRICK_SLAB.defaultBlockState();
    private static final BlockState POLISHED_DEEPSLATE_SLAB = Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState();
    private static final BlockState DEEPSLATE_BRICK_WALL = Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState();
    private static final BlockState REINFORCED_DEEPSLATE = Blocks.REINFORCED_DEEPSLATE.defaultBlockState();

    // Sculk.
    private static final BlockState SCULK = Blocks.SCULK.defaultBlockState();
    private static final BlockState SCULK_CATALYST = Blocks.SCULK_CATALYST.defaultBlockState();
    private static final BlockState SCULK_SENSOR = Blocks.SCULK_SENSOR.defaultBlockState();

    // Timber and glass.
    private static final BlockState SPRUCE_PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState();
    private static final BlockState SPRUCE_LOG = Blocks.SPRUCE_LOG.defaultBlockState();
    private static final BlockState STRIPPED_SPRUCE_WOOD = Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState();
    private static final BlockState DARK_OAK_PLANKS = Blocks.DARK_OAK_PLANKS.defaultBlockState();
    private static final BlockState BOOKSHELF = Blocks.BOOKSHELF.defaultBlockState();
    /**
     * Balustrade for every raised floor in the dungeon.
     * <p>
     * A fence rather than a wall because {@code StructurePiece.SHAPE_CHECK_BLOCKS} lists the fences and not
     * the walls: a fence gets its shape validated after placement and joins up with its neighbours, while a
     * row of wall blocks placed the way this class places blocks stays a row of disconnected posts. It is also
     * a real barrier - one and a half blocks of collision, so a gallery edge cannot be walked off.
     */
    private static final BlockState SPRUCE_FENCE = Blocks.SPRUCE_FENCE.defaultBlockState();
    private static final BlockState TINTED_GLASS = Blocks.TINTED_GLASS.defaultBlockState();
    private static final BlockState GRAY_GLASS = Blocks.GRAY_STAINED_GLASS.defaultBlockState();
    private static final BlockState BROWN_GLASS = Blocks.BROWN_STAINED_GLASS.defaultBlockState();
    private static final BlockState ORANGE_GLASS = Blocks.ORANGE_STAINED_GLASS.defaultBlockState();
    private static final BlockState RED_GLASS = Blocks.RED_STAINED_GLASS.defaultBlockState();

    // Fittings.
    private static final BlockState AIR = Blocks.CAVE_AIR.defaultBlockState();
    private static final BlockState INTERIOR = Blocks.CAVE_AIR.defaultBlockState();
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();
    private static final BlockState SOUL_LANTERN = Blocks.SOUL_LANTERN.defaultBlockState();
    private static final BlockState HUNG_LANTERN = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    private static final BlockState HUNG_SOUL_LANTERN = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    private static final BlockState TORCH = Blocks.TORCH.defaultBlockState();
    private static final BlockState SOUL_TORCH = Blocks.SOUL_TORCH.defaultBlockState();
    private static final BlockState CHAIN = Blocks.CHAIN.defaultBlockState();
    private static final BlockState IRON_BARS = Blocks.IRON_BARS.defaultBlockState();
    private static final BlockState COBWEB = Blocks.COBWEB.defaultBlockState();
    private static final BlockState LAVA = Blocks.LAVA.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState BARREL = Blocks.BARREL.defaultBlockState();
    private static final BlockState CRAFTING_TABLE = Blocks.CRAFTING_TABLE.defaultBlockState();
    private static final BlockState SMITHING_TABLE = Blocks.SMITHING_TABLE.defaultBlockState();
    private static final BlockState CARTOGRAPHY_TABLE = Blocks.CARTOGRAPHY_TABLE.defaultBlockState();
    private static final BlockState WATER_CAULDRON = Blocks.WATER_CAULDRON.defaultBlockState();
    private static final BlockState HAY_BLOCK = Blocks.HAY_BLOCK.defaultBlockState();
    private static final BlockState OAK_LOG = Blocks.OAK_LOG.defaultBlockState();
    private static final BlockState OAK_LEAVES = Blocks.OAK_LEAVES.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState GRASS_BLOCK = Blocks.GRASS_BLOCK.defaultBlockState();

    /**
     * Half-width and height of a plain doorway, so an opening is {@code 2 * half + 1} wide.
     * <p>
     * Five by five. Three by three was a crawl-space: a player at the head of a pack of Rare mobs could not
     * back out of a side room without getting stuck in the frame, and the arch had no room for a lintel.
     */
    private static final int DOOR_HALF_WIDTH = 2;
    private static final int DOOR_HEIGHT = 5;

    /** Width of the corridor's own opening, and of every archway on the processional route. */
    private static final int SPINE_WIDTH = WardenRoomType.CORRIDOR_SEGMENT.cross() - 2;

    /** Height of an archway - the corridor's full interior, so the spine reads as one continuous tunnel. */
    private static final int SPINE_HEIGHT = WardenRoomType.CORRIDOR_SEGMENT.height() - 2;

    /** How far a surface room will chase the ground down before giving up and letting terrain adaptation finish. */
    private static final int FOUNDATION_MAX_DEPTH = 24;

    /** Mixing constant for {@link #decorRandom}, the golden-ratio odd multiplier used by SplitMix64. */
    private static final long DECOR_MIX = 0x9E3779B97F4A7C15L;

    private WardenRoomType roomType;
    private WardenDepthTier tier;
    private final EnumSet<Direction> doorways = EnumSet.noneOf(Direction.class);
    private Direction exit;
    private BlockPos dungeonAnchor;
    private long layoutSeed;

    public WardenDepthsPiece(int genDepth, WardenDepthsLayout.Room room, BlockPos dungeonAnchor, long layoutSeed) {
        super(ModStructurePieces.WARDEN_DEPTHS_ROOM.get(), genDepth, room.bounds());
        this.roomType = room.type();
        this.tier = room.tier();
        this.doorways.addAll(room.doorways());
        this.exit = room.exit();
        this.dungeonAnchor = dungeonAnchor;
        this.layoutSeed = layoutSeed;
        this.setOrientation(Direction.NORTH);
    }

    public WardenDepthsPiece(CompoundTag tag) {
        super(ModStructurePieces.WARDEN_DEPTHS_ROOM.get(), tag);
        this.roomType = WardenRoomType.byName(tag.getString(TAG_ROOM_TYPE));
        this.tier = WardenDepthTier.byName(tag.getString(TAG_TIER));
        ListTag doorwayTags = tag.getList(TAG_DOORWAYS, Tag.TAG_STRING);
        for (int i = 0; i < doorwayTags.size(); i++) {
            Direction dir = Direction.byName(doorwayTags.getString(i));
            if (dir != null) {
                this.doorways.add(dir);
            }
        }
        this.exit = tag.contains(TAG_EXIT) ? Direction.byName(tag.getString(TAG_EXIT)) : null;
        this.dungeonAnchor = new BlockPos(tag.getInt(TAG_ANCHOR_X), tag.getInt(TAG_ANCHOR_Y), tag.getInt(TAG_ANCHOR_Z));
        this.layoutSeed = tag.getLong(TAG_LAYOUT_SEED);
        this.setOrientation(Direction.NORTH);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString(TAG_ROOM_TYPE, this.roomType.getSerializedName());
        tag.putString(TAG_TIER, this.tier.getSerializedName());
        ListTag doorwayTags = new ListTag();
        for (Direction dir : this.doorways) {
            doorwayTags.add(StringTag.valueOf(dir.getName()));
        }
        tag.put(TAG_DOORWAYS, doorwayTags);
        if (this.exit != null) {
            tag.putString(TAG_EXIT, this.exit.getName());
        }
        tag.putInt(TAG_ANCHOR_X, this.dungeonAnchor.getX());
        tag.putInt(TAG_ANCHOR_Y, this.dungeonAnchor.getY());
        tag.putInt(TAG_ANCHOR_Z, this.dungeonAnchor.getZ());
        tag.putLong(TAG_LAYOUT_SEED, this.layoutSeed);
    }

    public WardenRoomType roomType() {
        return this.roomType;
    }

    public WardenDepthTier tier() {
        return this.tier;
    }

    public Direction exit() {
        return this.exit;
    }

    public BlockPos dungeonAnchor() {
        return this.dungeonAnchor;
    }

    public long layoutSeed() {
        return this.layoutSeed;
    }

    /**
     * The whole dungeon this room belongs to, replanned from the two values the piece saves.
     * <p>
     * A piece cannot see its siblings: they belong to other {@link net.minecraft.world.level.levelgen.structure.StructureStart}s
     * spread across the dungeon's shards, and only the rooms of its own shard are loaded alongside it.
     * {@link WardenDepthsGenerator#plan} is a pure function of {@code (seed, anchor)}, so replanning is exact
     * rather than approximate - it returns the same layout the pieces were built from.
     */
    public WardenDepthsLayout dungeonLayout() {
        return WardenDepthsGenerator.plan(this.layoutSeed, this.dungeonAnchor);
    }

    /**
     * The room on the other side of {@code side}, or {@code null} if this room's neighbour cannot be found.
     * <p>
     * Found by geometry rather than by an index, because the piece does not store one: the room whose bounds
     * touch this room's face on {@code side}, straddle the doorway's world-space centre line, and overlap it
     * in Y. Strict containment of the centre line is what distinguishes the room the doorway actually leads
     * to from a room that merely brushes the same wall - two side rooms on neighbouring corridor segments
     * both touch the segment's east face, and only one of them is on the doorway.
     */
    private WardenDepthsLayout.Room neighbourAcross(Direction side, int crossCentre) {
        boolean alongZ = side == Direction.EAST || side == Direction.WEST;
        for (WardenDepthsLayout.Room room : this.dungeonLayout().rooms()) {
            BoundingBox other = room.bounds();
            if (other.equals(this.boundingBox)) {
                continue;
            }
            boolean touching = switch (side) {
                case EAST -> other.minX() == this.boundingBox.maxX();
                case WEST -> other.maxX() == this.boundingBox.minX();
                case SOUTH -> other.minZ() == this.boundingBox.maxZ();
                case NORTH -> other.maxZ() == this.boundingBox.minZ();
                default -> false;
            };
            if (!touching) {
                continue;
            }
            int nearEdge = alongZ ? other.minZ() : other.minX();
            int farEdge = alongZ ? other.maxZ() : other.maxX();
            if (crossCentre <= nearEdge || crossCentre >= farEdge) {
                continue;
            }
            if (other.maxY() <= this.boundingBox.minY() || other.minY() >= this.boundingBox.maxY()) {
                continue;
            }
            return room;
        }
        return null;
    }

    /**
     * Maps local {@code z} straight onto the world instead of through vanilla's NORTH mapping.
     * <p>
     * A NORTH-oriented piece normally has its Z axis reversed, which would make every room here read
     * back-to-front against the coordinates it was authored in - the altar at the cathedral's north end
     * instead of behind it, the stairwell descending the wrong way. Rooms are laid out as plain offsets from
     * the bounding box minimum, so the mapping is made plain to match. NORTH is also the one orientation
     * vanilla leaves un-mirrored and un-rotated, so nothing has to be done about directional block states.
     */
    @Override
    protected int getWorldZ(int x, int z) {
        return this.boundingBox.minZ() + z;
    }

    /** Whether the room stands on the surface, and so is built in stone rather than deepslate. */
    private boolean isSurfaceType() {
        return this.tier == WardenDepthTier.ENTRANCE;
    }

    /**
     * A source seeded from the room's own corner.
     * <p>
     * The source {@link #postProcess} is handed is seeded per chunk, so a room spanning a chunk border would
     * decorate its two halves differently. This one is a function of where the room is, so every chunk that
     * builds part of the room rolls the same sequence - and two rooms of the same type in the same dungeon
     * still differ from each other.
     */
    private RandomSource decorRandom() {
        long corner = (long) this.boundingBox.minX() * 341873128712L
                + (long) this.boundingBox.minZ() * 132897987541L
                + this.boundingBox.minY();
        return RandomSource.create(corner * DECOR_MIX ^ this.layoutSeed);
    }

    /**
     * A stable pseudo-random value for a world position, used to speckle masonry.
     * <p>
     * Hashed rather than rolled: weathering has to come out the same in every chunk that paints part of a
     * wall, and a position hash needs no state carried across {@code postProcess} calls to do it.
     */
    private static int speckle(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h ^ (h >>> 16)) & 0x7FFFFFFF;
    }

    /** A stair block whose raised half - the direction it is walked up - faces {@code ascendingTowards}. */
    private static BlockState stair(Block block, Direction ascendingTowards) {
        return block.defaultBlockState().setValue(StairBlock.FACING, ascendingTowards);
    }

    /** An upside-down stair, used for the haunches of an arch and for corbelled ceilings. */
    private static BlockState soffit(Block block, Direction ascendingTowards) {
        return block.defaultBlockState()
                .setValue(StairBlock.FACING, ascendingTowards)
                .setValue(StairBlock.HALF, Half.TOP);
    }

    /** A horizontally-facing block - a furnace, an anvil, a lectern - turned to face {@code facing}. */
    private static BlockState turned(Block block, Direction facing) {
        return block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing);
    }

    /**
     * Builds the part of this room that falls inside {@code chunkBounds}.
     * <p>
     * Called once per chunk the room spans, so every step has to be idempotent and independent of which chunk
     * is being built. The order is fixed: shell, then whatever the room type puts inside it, then the doorways
     * - carved last so a decoration can never end up standing in one - then the safe room's supply cache.
     */
    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBounds, ChunkPos chunkPos, BlockPos pos) {
        int maxX = this.boundingBox.getXSpan() - 1;
        int maxY = this.boundingBox.getYSpan() - 1;
        int maxZ = this.boundingBox.getZSpan() - 1;

        BlockState shell = isSurfaceType() ? STONE_BRICKS : DEEPSLATE_BRICKS;
        this.generateBox(level, chunkBounds, 0, 0, 0, maxX, maxY, maxZ, shell, INTERIOR, false);
        weatherShell(level, chunkBounds, maxX, maxY, maxZ);

        if (isSurfaceType()) {
            buildFoundation(level, chunkBounds, maxX, maxZ);
        }

        switch (this.roomType) {
            case CATHEDRAL -> buildCathedral(level, chunkBounds, maxX, maxY, maxZ);
            case WEST_WING -> buildBarracksWing(level, chunkBounds, maxX, maxY, maxZ);
            case EAST_WING -> buildLibraryWing(level, chunkBounds, maxX, maxY, maxZ);
            case COURTYARD -> buildCourtyard(level, chunkBounds, maxX, maxY, maxZ);
            case GATEHOUSE -> buildGatehouse(level, chunkBounds, maxX, maxY, maxZ);
            case TOWER -> buildTower(level, chunkBounds, maxX, maxY, maxZ);
            case DESCENT -> buildDescent(level, chunkBounds, maxX, maxY, maxZ);
            case CORRIDOR_SEGMENT -> buildCorridorSegment(level, chunkBounds, maxX, maxY, maxZ);
            case COMBAT_ROOM -> buildDrillHall(level, chunkBounds, maxX, maxY, maxZ);
            case CRYPT -> buildCrypt(level, chunkBounds, maxX, maxY, maxZ);
            case FORGE -> buildForge(level, chunkBounds, maxX, maxY, maxZ);
            case CAVERN -> buildCavern(level, chunkBounds, maxX, maxY, maxZ);
            case FORTRESS_HALL -> buildFortressHall(level, chunkBounds, maxX, maxY, maxZ);
            case WARDEN_COMPLEX -> buildWardenComplex(level, chunkBounds, maxX, maxY, maxZ);
            case SAFE_ROOM -> buildSafeRoom(level, chunkBounds, maxX, maxY, maxZ);
            case FINAL_GATE -> buildFinalGate(level, chunkBounds, maxX, maxY, maxZ);
            case FINAL_BOSS_CHAMBER -> buildAbyssalArena(level, chunkBounds, maxX, maxY, maxZ);
        }

        for (Direction doorway : this.doorways) {
            carveDoorway(level, chunkBounds, doorway, maxX, maxZ, doorwayBase(doorway));
        }

        placeSupplyCache(level, chunkBounds, maxX);
    }

    /**
     * Ages the masonry: cracked and mossy blocks speckled through the shell.
     * <p>
     * Driven by {@link #speckle} rather than by a random source, so the same wall comes out identical whichever
     * chunk paints it. Only the shell is touched - the rooms lay their own floors and features over the top.
     */
    private void weatherShell(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        boolean surface = isSurfaceType();
        BlockState cracked = surface ? CRACKED_STONE_BRICKS : CRACKED_DEEPSLATE_BRICKS;
        BlockState mossy = surface ? MOSSY_STONE_BRICKS : CRACKED_DEEPSLATE_TILES;
        for (int y = 0; y <= maxY; y++) {
            boolean capY = y == 0 || y == maxY;
            for (int x = 0; x <= maxX; x++) {
                boolean capX = x == 0 || x == maxX;
                for (int z = 0; z <= maxZ; z++) {
                    if (!capY && !capX && z != 0 && z != maxZ) {
                        continue;
                    }
                    int roll = speckle(this.getWorldX(x, z), this.getWorldY(y), this.getWorldZ(x, z)) % 23;
                    if (roll == 0) {
                        this.placeBlock(level, cracked, x, y, z, chunkBounds);
                    } else if (roll == 1) {
                        this.placeBlock(level, mossy, x, y, z, chunkBounds);
                    }
                }
            }
        }
    }

    /**
     * Fills the gap between a surface room's floor and the ground under it.
     * <p>
     * {@code beard_box} raises terrain to meet the underside of a piece's bounding box, but on a slope it does
     * not always reach, and a room whose floor slab is the only thing between the player and open air reads as
     * a stage flat. Each column is walked down to the ground it finds - capped, because the point is to close
     * the gap, not to build a plinth down a ravine - with the perimeter in brick and the inside in rubble, so
     * the skirt looks like footings rather than a solid block of stone.
     */
    private void buildFoundation(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxZ) {
        int floor = this.boundingBox.minY();
        for (int x = 0; x <= maxX; x++) {
            for (int z = 0; z <= maxZ; z++) {
                int worldX = this.getWorldX(x, z);
                int worldZ = this.getWorldZ(x, z);
                if (!chunkBounds.isInside(new BlockPos(worldX, floor, worldZ))) {
                    continue;
                }
                int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, worldX, worldZ);
                int depth = Math.min(floor - ground, FOUNDATION_MAX_DEPTH);
                boolean edge = x == 0 || x == maxX || z == 0 || z == maxZ;
                for (int y = -1; y >= -depth; y--) {
                    this.placeBlock(level, edge ? STONE_BRICKS : COBBLESTONE, x, y, z, chunkBounds);
                }
            }
        }
    }

    /**
     * Fills a box of local cells solid.
     * <p>
     * Corners are sorted first. {@code generateBox} walks each axis upward and silently does nothing if a
     * maximum is below its minimum, so a helper that builds the same fitting in two mirrored directions - a
     * recess opening north on one wall and south on the other - would quietly place half of itself.
     */
    private void fill(WorldGenLevel level, BoundingBox chunkBounds,
                      int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        this.generateBox(level, chunkBounds,
                Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1),
                Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1), state, state, false);
    }

    /** Empties a box of local cells. Corners are sorted, as in {@link #fill}. */
    private void clear(WorldGenLevel level, BoundingBox chunkBounds,
                       int x0, int y0, int z0, int x1, int y1, int z1) {
        this.generateBox(level, chunkBounds,
                Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1),
                Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1), AIR, AIR, false);
    }

    /** One block, named for how it reads at the call site. */
    private void put(WorldGenLevel level, BoundingBox chunkBounds, int x, int y, int z, BlockState state) {
        this.placeBlock(level, state, x, y, z, chunkBounds);
    }

    /** A light on a bracket - one block corbelled out of the masonry with a lantern standing on it. */
    private void sconce(WorldGenLevel level, BoundingBox chunkBounds, int x, int y, int z,
                        BlockState bracket, BlockState light) {
        this.placeBlock(level, bracket, x, y, z, chunkBounds);
        this.placeBlock(level, light, x, y + 1, z, chunkBounds);
    }

    /** A lamp on a chain, hung from the ceiling at {@code from} down to {@code to}. */
    private void chandelier(WorldGenLevel level, BoundingBox chunkBounds, int x, int z,
                            int from, int to, BlockState light) {
        for (int y = from; y > to; y--) {
            this.placeBlock(level, CHAIN, x, y, z, chunkBounds);
        }
        this.placeBlock(level, light, x, to, z, chunkBounds);
    }

    /** A rectangular pier, laid out by its own footprint so an arcade can be walked along one axis. */
    private void pier(WorldGenLevel level, BoundingBox chunkBounds, int x0, int z0, int x1, int z1,
                      int from, int to, BlockState shaft, BlockState capital) {
        fill(level, chunkBounds, x0, from, z0, x1, to - 1, z1, shaft);
        fill(level, chunkBounds, x0, to, z0, x1, to, z1, capital);
    }

    /** West arcade line of the cathedral - the boundary between the nave and the west aisle. */
    private static final int NAVE_WEST = 10;

    /** East arcade line of the cathedral. */
    private static final int NAVE_EAST = 34;

    /** Z range and top Y where WEST_WING / EAST_WING abut the cathedral's outer walls (x = 0 and x = maxX). */
    private static final int WING_ABUT_MIN_Z = 10;
    private static final int WING_ABUT_MAX_Z = 34;
    private static final int WING_ABUT_MAX_Y = 19;

    /** Bay centres of the cathedral's arcades, in local {@code z}. Six bays, evenly pitched. */
    private static final int[] CATHEDRAL_BAYS = {5, 11, 17, 23, 29, 35};

    /**
     * Builds the grand cathedral: a real church section rather than a decorated hall.
     * <p>
     * North to south the player crosses the threshold from the courtyard, walks the nave between two arcades,
     * and arrives at a raised altar with the sealed arch to the depths directly behind it - so the way onward
     * is visible from the door and unreachable until the boss falls. Across the section: two aisles fourteen
     * blocks high under their own roofs, the arcades and their architrave, and the nave open above them to a
     * ribbed ceiling twenty-eight blocks up.
     * <p>
     * The middle of the nave is left completely empty. It is the boss arena, and {@code WardenDepthsBossController}
     * spawns a Legendary boss on the floor at the room's centre; a pillar, a pew or a chandelier chain in that
     * column would put the fight inside the furniture.
     */
    private void buildCathedral(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;
        int ceiling = maxY - 1;
        int arcadeTop = 14;
        int aisleRoof = 15;

        // Floor: a dark processional nave between paler aisles, the arcade lines picked out underfoot.
        fill(level, chunkBounds, 1, 0, 1, inX, 0, inZ, STONE_BRICKS);
        fill(level, chunkBounds, NAVE_WEST, 0, 1, NAVE_EAST, 0, inZ, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, 21, 0, 1, 23, 0, inZ, DEEPSLATE_TILES);

        // Arcades: six piers a side, capitals, and a continuous architrave carrying the aisle roofs.
        for (int arcade : new int[]{NAVE_WEST, NAVE_EAST}) {
            for (int bay : CATHEDRAL_BAYS) {
                pier(level, chunkBounds, arcade, bay - 1, arcade, bay + 1, 1, arcadeTop - 1,
                        STONE_BRICKS, CHISELED_STONE_BRICKS);
            }
            fill(level, chunkBounds, arcade, arcadeTop, 1, arcade, arcadeTop, inZ, STONE_BRICKS);
            // Arch haunches, so each bay opening is a corbelled arch instead of a rectangular hole.
            for (int bay : CATHEDRAL_BAYS) {
                put(level, chunkBounds, arcade, arcadeTop - 1, bay - 2, soffit(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
                put(level, chunkBounds, arcade, arcadeTop - 1, bay + 2, soffit(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
            }
        }

        // Aisle roofs and their parapets. Above them the nave opens out to the full width of the room.
        fill(level, chunkBounds, 1, aisleRoof, 1, NAVE_WEST, aisleRoof, inZ, STONE_BRICKS);
        fill(level, chunkBounds, NAVE_EAST, aisleRoof, 1, inX, aisleRoof, inZ, STONE_BRICKS);
        fill(level, chunkBounds, NAVE_WEST, aisleRoof + 1, 1, NAVE_WEST, aisleRoof + 1, inZ, STONE_BRICK_SLAB);
        fill(level, chunkBounds, NAVE_EAST, aisleRoof + 1, 1, NAVE_EAST, aisleRoof + 1, inZ, STONE_BRICK_SLAB);

        // Windows: lancets in the aisles, clerestory lights above the aisle roofs, a rose over the door.
        // Omit exterior cutouts along x = 0 and x = maxX where WEST_WING / EAST_WING abut (z = 10..34, y <= 19)
        // so shard build order never decides whether the wing walls stay sealed.
        for (int bay : CATHEDRAL_BAYS) {
            boolean abutsWing = bay + 1 >= WING_ABUT_MIN_Z && bay - 1 <= WING_ABUT_MAX_Z;
            if (!abutsWing) {
                lancet(level, chunkBounds, 0, 5, bay, BROWN_GLASS, GRAY_GLASS);
                lancet(level, chunkBounds, maxX, 5, bay, BROWN_GLASS, GRAY_GLASS);
            }
            int clerestorySill = abutsWing ? WING_ABUT_MAX_Y + 1 : 18;
            fill(level, chunkBounds, 0, clerestorySill, bay - 1, 0, 23, bay + 1, GRAY_GLASS);
            fill(level, chunkBounds, maxX, clerestorySill, bay - 1, maxX, 23, bay + 1, GRAY_GLASS);
        }
        roseWindow(level, chunkBounds, 22, 21, 0);

        // Ribbed ceiling over the nave.
        for (int bay : CATHEDRAL_BAYS) {
            fill(level, chunkBounds, 1, ceiling, bay, inX, ceiling, bay, CHISELED_STONE_BRICKS);
            put(level, chunkBounds, 1, ceiling - 1, bay, soffit(Blocks.STONE_BRICK_STAIRS, Direction.WEST));
            put(level, chunkBounds, inX, ceiling - 1, bay, soffit(Blocks.STONE_BRICK_STAIRS, Direction.EAST));
        }

        buildAltar(level, chunkBounds, inX, inZ, ceiling);

        // Lighting: three lamps down the nave and a sconce on alternate piers. Everything else stays dark.
        for (int bay : new int[]{CATHEDRAL_BAYS[1], CATHEDRAL_BAYS[3], CATHEDRAL_BAYS[5]}) {
            chandelier(level, chunkBounds, 22, bay, ceiling - 1, 19, HUNG_LANTERN);
            sconce(level, chunkBounds, NAVE_WEST + 1, 5, bay, STONE_BRICKS, LANTERN);
            sconce(level, chunkBounds, NAVE_EAST - 1, 5, bay, STONE_BRICKS, LANTERN);
        }
    }

    /**
     * A tall window in one wall plane, with a stone surround and a coloured margin.
     * <p>
     * {@code plane} is the local {@code x} of the wall it is cut into, so the same call serves both aisles.
     */
    private void lancet(WorldGenLevel level, BoundingBox chunkBounds, int plane, int sill, int z,
                        BlockState margin, BlockState glass) {
        fill(level, chunkBounds, plane, sill, z - 1, plane, sill + 5, z + 1, margin);
        fill(level, chunkBounds, plane, sill + 1, z, plane, sill + 4, z, glass);
    }

    /**
     * The rose window over the cathedral's threshold, drawn as a disc in the north wall.
     * <p>
     * Coloured by distance from the centre so it reads as tracery rather than as a square of glass, and cut
     * into the wall plane at {@code z} rather than built proud of it, so nothing leaves the bounding box.
     */
    private void roseWindow(WorldGenLevel level, BoundingBox chunkBounds, int cx, int cy, int z) {
        int radius = 6;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                int distSq = dx * dx + dy * dy;
                if (distSq > radius * radius) {
                    continue;
                }
                BlockState pane = distSq <= 2 ? ORANGE_GLASS
                        : distSq <= 12 ? RED_GLASS
                        : distSq <= 26 ? BROWN_GLASS
                        : CHISELED_STONE_BRICKS;
                put(level, chunkBounds, cx + dx, cy + dy, z, pane);
            }
        }
    }

    /**
     * The altar at the cathedral's south end, raised on a dais with the sealed arch behind it.
     * <p>
     * Kept back from the wall so the two blocks in front of the arch stay flat: the arch is the way to the
     * depths and a player has to be able to walk straight through it the moment the boss falls.
     */
    private void buildAltar(WorldGenLevel level, BoundingBox chunkBounds, int inX, int inZ, int ceiling) {
        fill(level, chunkBounds, 16, 1, 37, 28, 1, 41, POLISHED_DEEPSLATE);
        for (int x = 16; x <= 28; x++) {
            put(level, chunkBounds, x, 1, 36, stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
        }
        fill(level, chunkBounds, 20, 2, 39, 24, 2, 40, CHISELED_STONE_BRICKS);
        fill(level, chunkBounds, 20, 3, 39, 24, 3, 40, STONE_BRICK_SLAB);
        put(level, chunkBounds, 19, 2, 39, TORCH);
        put(level, chunkBounds, 25, 2, 39, TORCH);
        chandelier(level, chunkBounds, 22, 39, ceiling - 1, 8, HUNG_SOUL_LANTERN);
    }

    /**
     * The west wing: the garrison that held the castle, on two floors.
     * <p>
     * Timber-framed over stone, with a mezzanine down the east half reached by a real staircase, so the wing
     * has an inside a player can climb rather than one tall empty box. Its fittings are grouped by what they
     * were for - a smithy in one corner, an armoury against the spine, sleeping quarters upstairs - rather
     * than laid out as a row of one workstation after another.
     */
    private void buildBarracksWing(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;

        fill(level, chunkBounds, 1, 0, 1, inX, 0, inZ, STONE_BRICKS);
        fill(level, chunkBounds, 1, 0, 11, inX, 0, 13, GRAVEL);

        // Timber frame: three bays of posts either side of the walkway, tied together at the head.
        for (int post : new int[]{12, 26, 38}) {
            fill(level, chunkBounds, post, 1, 4, post, 5, 4, SPRUCE_LOG);
            fill(level, chunkBounds, post, 1, 20, post, 5, 20, SPRUCE_LOG);
            fill(level, chunkBounds, post, 6, 4, post, 6, 20, DARK_OAK_PLANKS);
        }
        fill(level, chunkBounds, 12, 6, 4, 38, 6, 4, DARK_OAK_PLANKS);
        fill(level, chunkBounds, 12, 6, 20, 38, 6, 20, DARK_OAK_PLANKS);

        // Mezzanine over the east half, and the flight that reaches it.
        fill(level, chunkBounds, 24, 7, 1, inX, 7, inZ, DARK_OAK_PLANKS);
        for (int x = 17; x <= 23; x++) {
            fill(level, chunkBounds, x, x - 16, 18, x, x - 16, 20, stair(Blocks.SPRUCE_STAIRS, Direction.EAST));
            if (x > 17) {
                fill(level, chunkBounds, x, 1, 18, x, x - 17, 20, SPRUCE_PLANKS);
            }
        }

        // Sleeping quarters upstairs: two bunk alcoves, not a dormitory row.
        for (int z : new int[]{3, 18}) {
            placeBed(level, chunkBounds, 27, 8, z, Direction.EAST);
            placeBed(level, chunkBounds, 27, 8, z + 2, Direction.EAST);
            put(level, chunkBounds, 30, 8, z + 1, BARREL);
            put(level, chunkBounds, 26, 8, z + 1, HAY_BLOCK);
        }

        // Smithy in the north-west corner: one of each tool, arranged around a bench.
        put(level, chunkBounds, 2, 1, 3, turned(Blocks.BLAST_FURNACE, Direction.EAST));
        put(level, chunkBounds, 2, 1, 5, turned(Blocks.BLAST_FURNACE, Direction.EAST));
        put(level, chunkBounds, 4, 1, 4, turned(Blocks.ANVIL, Direction.EAST));
        put(level, chunkBounds, 5, 1, 6, SMITHING_TABLE);
        put(level, chunkBounds, 2, 1, 7, WATER_CAULDRON);
        fill(level, chunkBounds, 6, 1, 3, 7, 1, 4, DARK_OAK_PLANKS);
        sconce(level, chunkBounds, 1, 3, 4, STONE_BRICKS, LANTERN);

        // Armoury: two weapon racks against the wall the cathedral is through.
        for (int z : new int[]{6, 18}) {
            fill(level, chunkBounds, inX, 1, z, inX, 2, z + 1, IRON_BARS);
            sconce(level, chunkBounds, inX, 3, z + 3, STONE_BRICKS, LANTERN);
        }

        // Mess: stores and a bench, kept out of the walkway and out of both doorways.
        put(level, chunkBounds, 33, 1, 4, BARREL);
        put(level, chunkBounds, 34, 1, 4, BARREL);
        put(level, chunkBounds, 33, 2, 4, BARREL);
        put(level, chunkBounds, 36, 1, 6, CRAFTING_TABLE);
        fill(level, chunkBounds, 33, 1, 19, 35, 1, 20, DARK_OAK_PLANKS);

        // Slit windows high in both long walls, and lamps hung from the timber frame. The north wall carries
        // none between x15 and x29: the watch tower stands against that stretch, so those columns are shared
        // with its own wall and whichever piece was built last would decide what they are made of.
        for (int x : new int[]{6, 34, 41}) {
            fill(level, chunkBounds, x, 12, 0, x, 15, 0, BROWN_GLASS);
        }
        for (int x : new int[]{8, 20, 32, 42}) {
            fill(level, chunkBounds, x, 12, maxZ, x, 15, maxZ, BROWN_GLASS);
        }
        chandelier(level, chunkBounds, 12, 12, 5, 4, HUNG_LANTERN);
        chandelier(level, chunkBounds, 38, 12, 5, 4, HUNG_LANTERN);
    }

    /**
     * A bed as two blocks rather than one.
     * <p>
     * Placed facing east or west on purpose. A single default bed block renders as a headless stump, and the
     * head has to sit one step along the bed's own facing for the pair to read as one bed.
     */
    private void placeBed(WorldGenLevel level, BoundingBox chunkBounds, int x, int y, int z, Direction facing) {
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, facing);
        put(level, chunkBounds, x, y, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
        put(level, chunkBounds, x + facing.getStepX(), y, z + facing.getStepZ(),
                bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    /** Where the library's reading recesses sit. Clear of x18..26, which the tower's doorway comes through. */
    private static final int[] LIBRARY_ALCOVES = {4, 12, 30};

    /**
     * The east wing: the castle's library, on two levels around an open central aisle.
     * <p>
     * Its shelving is set back into six recesses rather than run along the walls, and galleries cover only the
     * two side bays, so the aisle a player walks in along stays full height and the room is read from below
     * before it is climbed. The far end is a small chapel where the sculk has already come through the floor -
     * the first sight of what is underneath the castle, above ground and before the descent.
     */
    private void buildLibraryWing(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;

        fill(level, chunkBounds, 1, 0, 1, inX, 0, inZ, STONE_BRICKS);
        fill(level, chunkBounds, 1, 0, 11, inX, 0, 13, DARK_OAK_PLANKS);

        for (int x : LIBRARY_ALCOVES) {
            readingAlcove(level, chunkBounds, x, 1, Direction.SOUTH);
            readingAlcove(level, chunkBounds, x, inZ, Direction.NORTH);
        }

        // Galleries over the two side bays. The aisle between them is left open to the ceiling, so the
        // doorway from the cathedral opens into the full height of the room. Balustrades stand on the
        // gallery's own outermost floor blocks - a fence hung out over the void would have nothing under it.
        fill(level, chunkBounds, 1, 6, 1, 21, 6, 8, DARK_OAK_PLANKS);
        fill(level, chunkBounds, 1, 6, 16, 21, 6, inZ, DARK_OAK_PLANKS);
        fill(level, chunkBounds, 1, 7, 8, 21, 7, 8, SPRUCE_FENCE);
        fill(level, chunkBounds, 1, 7, 16, 21, 7, 16, SPRUCE_FENCE);
        fill(level, chunkBounds, 21, 7, 1, 21, 7, 8, SPRUCE_FENCE);
        fill(level, chunkBounds, 21, 7, 16, 21, 7, 18, SPRUCE_FENCE);

        // Walkable bridge at y = 6 linking south gallery (z = 16) to north gallery (z = 8).
        fill(level, chunkBounds, 17, 6, 9, 20, 6, 15, DARK_OAK_PLANKS);
        fill(level, chunkBounds, 17, 6, 9, 17, 6, 15, STONE_BRICKS);
        fill(level, chunkBounds, 20, 6, 9, 20, 6, 15, STONE_BRICKS);
        fill(level, chunkBounds, 17, 7, 9, 17, 7, 15, SPRUCE_FENCE);
        fill(level, chunkBounds, 20, 7, 9, 20, 7, 15, SPRUCE_FENCE);
        clear(level, chunkBounds, 18, 7, 8, 19, 7, 8);
        clear(level, chunkBounds, 18, 7, 16, 19, 7, 16);

        // The flight up, against the south wall: six treads climbing west onto the south gallery.
        for (int x = 27; x >= 22; x--) {
            int tread = 28 - x;
            fill(level, chunkBounds, x, tread, 19, x, tread, 21, stair(Blocks.SPRUCE_STAIRS, Direction.WEST));
            if (tread > 1) {
                fill(level, chunkBounds, x, 1, 19, x, tread - 1, 21, SPRUCE_PLANKS);
            }
        }

        // Upstairs: shelving down the gallery's outer edge, in blocks of six with gaps between.
        for (int x = 3; x <= 18; x += 6) {
            fill(level, chunkBounds, x, 7, 1, x + 2, 8, 1, BOOKSHELF);
            fill(level, chunkBounds, x, 7, inZ, x + 2, 8, inZ, BOOKSHELF);
        }
        put(level, chunkBounds, 10, 7, 3, turned(Blocks.LECTERN, Direction.SOUTH));
        put(level, chunkBounds, 10, 7, 21, turned(Blocks.LECTERN, Direction.NORTH));
        put(level, chunkBounds, 16, 7, 20, CARTOGRAPHY_TABLE);

        // The chapel at the far end, behind a screen of columns, with the sculk already through its floor.
        fill(level, chunkBounds, 34, 1, 1, 34, 9, 8, STONE_BRICKS);
        fill(level, chunkBounds, 34, 1, 16, 34, 9, inZ, STONE_BRICKS);
        fill(level, chunkBounds, 34, 9, 9, 34, 9, 15, CHISELED_STONE_BRICKS);
        put(level, chunkBounds, 34, 8, 9, soffit(Blocks.STONE_BRICK_STAIRS, Direction.EAST));
        put(level, chunkBounds, 34, 8, 15, soffit(Blocks.STONE_BRICK_STAIRS, Direction.EAST));

        fill(level, chunkBounds, 37, 1, 10, 41, 1, 14, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, 38, 2, 11, 40, 2, 13, CHISELED_DEEPSLATE);
        put(level, chunkBounds, 39, 3, 12, SCULK_CATALYST);
        for (int x = 36; x <= 42; x++) {
            for (int z = 9; z <= 15; z++) {
                if (speckle(x, 1, z) % 5 == 0) {
                    put(level, chunkBounds, x, 1, z, SCULK);
                }
            }
        }
        fill(level, chunkBounds, maxX, 4, 11, maxX, 8, 13, RED_GLASS);
        sconce(level, chunkBounds, 36, 3, 10, STONE_BRICKS, SOUL_LANTERN);
        sconce(level, chunkBounds, 36, 3, 14, STONE_BRICKS, SOUL_LANTERN);

        // Windows high in the long walls, above the galleries, and lamps over the open aisle. As in the west
        // wing, the tower's stretch of the north wall is left alone - those columns belong to both pieces.
        for (int x : new int[]{6, 34, 40}) {
            fill(level, chunkBounds, x, 12, 0, x, 15, 0, BROWN_GLASS);
        }
        for (int x : new int[]{8, 20, 30, 40}) {
            fill(level, chunkBounds, x, 12, maxZ, x, 15, maxZ, BROWN_GLASS);
        }
        chandelier(level, chunkBounds, 12, 12, maxY - 1, 12, HUNG_LANTERN);
        chandelier(level, chunkBounds, 28, 12, maxY - 1, 12, HUNG_LANTERN);
    }

    /**
     * One reading recess: two spur walls out from the wall, shelving across the back, a lectern facing out.
     * <p>
     * {@code inward} is the way the recess opens, so one call serves both long walls; {@link #fill} sorts its
     * corners, which is what lets the same arithmetic run in either direction.
     */
    private void readingAlcove(WorldGenLevel level, BoundingBox chunkBounds, int x, int zBack, Direction inward) {
        int step = inward.getStepZ();
        int zMid = zBack + step;
        int zMouth = zBack + step * 2;

        fill(level, chunkBounds, x - 2, 1, zBack, x - 2, 4, zMouth, STONE_BRICKS);
        fill(level, chunkBounds, x + 2, 1, zBack, x + 2, 4, zMouth, STONE_BRICKS);
        fill(level, chunkBounds, x - 2, 5, zBack, x + 2, 5, zMouth, CHISELED_STONE_BRICKS);

        fill(level, chunkBounds, x - 1, 1, zBack, x + 1, 2, zBack, BOOKSHELF);
        put(level, chunkBounds, x - 1, 3, zBack, BOOKSHELF);
        put(level, chunkBounds, x + 1, 3, zBack, BOOKSHELF);
        put(level, chunkBounds, x, 1, zMid, turned(Blocks.LECTERN, inward));
        sconce(level, chunkBounds, x, 3, zBack, STONE_BRICKS, LANTERN);
    }

    /** Half-width of the processional way, either side of the courtyard's centre line. */
    private static final int PROCESSION_HALF_WIDTH = 6;

    /**
     * The courtyard: open to the sky, between the gatehouse and the cathedral's west front.
     * <p>
     * The one room of the castle with no roof, which is what makes the cathedral read as a building approached
     * rather than a box entered. Its own east and west sides are curtain wall with a rampart along the top;
     * north and south it is closed by the gatehouse and the cathedral themselves.
     * <p>
     * Only the <em>interior</em> and the two curtain-wall faces are ever cleared. The north and south faces are
     * shared world columns with the gatehouse's and cathedral's own walls, and the two pieces either side of a
     * shared plane are not guaranteed to be built in a fixed order - clearing one of those would punch a hole in
     * a neighbour's wall on whichever seeds happened to build this piece last.
     */
    private void buildCourtyard(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;
        int centre = maxX / 2;

        // Open the sky over the courtyard, and take the curtain walls down to rampart height.
        clear(level, chunkBounds, 1, 13, 1, inX, maxY, inZ);
        clear(level, chunkBounds, 0, 15, 1, 0, maxY, inZ);
        clear(level, chunkBounds, maxX, 15, 1, maxX, maxY, inZ);

        // Lawn, and the processional way from the gate to the cathedral doors. Neither reaches the two shared
        // planes: the gatehouse paves its own side of the north seam, and both would be writing the same
        // world columns with no fixed order between them.
        fill(level, chunkBounds, 1, 0, 1, inX, 0, inZ, GRASS_BLOCK);
        fill(level, chunkBounds, centre - PROCESSION_HALF_WIDTH, 0, 1,
                centre + PROCESSION_HALF_WIDTH, 0, inZ, STONE_BRICKS);

        // Rampart along each curtain wall, and the ramp up to it at the cathedral end.
        for (int wall : new int[]{0, maxX}) {
            int inner = wall == 0 ? 1 : maxX - 3;
            fill(level, chunkBounds, inner, 12, 1, inner + 2, 12, 29, STONE_BRICKS);
            for (int z = 30; z <= 41; z++) {
                int tread = 42 - z;
                fill(level, chunkBounds, inner, tread, z, inner + 2, tread, z,
                        stair(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
                if (tread > 1) {
                    fill(level, chunkBounds, inner, 1, z, inner + 2, tread - 1, z, COBBLESTONE);
                }
            }
            // Crenellations: the wall top is already solid, so the gaps are what gets cut.
            for (int z = 2; z <= inZ; z += 2) {
                clear(level, chunkBounds, wall, 13, z, wall, 14, z);
            }
            fill(level, chunkBounds, inner + (wall == 0 ? 2 : 0), 13, 1,
                    inner + (wall == 0 ? 2 : 0), 13, 29, SPRUCE_FENCE);
        }

        // Four trees, off the processional way and clear of the ramparts.
        for (int x : new int[]{8, 36}) {
            for (int z : new int[]{9, 35}) {
                courtyardTree(level, chunkBounds, x, z);
            }
        }

        // A well, and a stack of siege stores against the west lawn.
        fill(level, chunkBounds, 10, 0, 21, 12, 0, 23, COBBLESTONE);
        put(level, chunkBounds, 11, 0, 22, WATER);
        put(level, chunkBounds, 10, 1, 21, COBBLESTONE);
        put(level, chunkBounds, 12, 1, 21, COBBLESTONE);
        put(level, chunkBounds, 10, 1, 23, COBBLESTONE);
        put(level, chunkBounds, 12, 1, 23, COBBLESTONE);
        fill(level, chunkBounds, 10, 2, 21, 12, 2, 23, STONE_BRICK_SLAB);
        put(level, chunkBounds, 33, 1, 21, BARREL);
        put(level, chunkBounds, 34, 1, 21, BARREL);
        put(level, chunkBounds, 33, 2, 21, BARREL);
        put(level, chunkBounds, 34, 1, 22, HAY_BLOCK);

        // Lamp posts down the processional way, and braziers on the rampart walk.
        for (int z : new int[]{8, 22, 36}) {
            for (int x : new int[]{centre - PROCESSION_HALF_WIDTH - 1, centre + PROCESSION_HALF_WIDTH + 1}) {
                fill(level, chunkBounds, x, 1, z, x, 3, z, CHISELED_STONE_BRICKS);
                put(level, chunkBounds, x, 4, z, LANTERN);
            }
        }
        for (int z : new int[]{6, 20, 27}) {
            put(level, chunkBounds, 2, 13, z, LANTERN);
            put(level, chunkBounds, maxX - 2, 13, z, LANTERN);
        }
    }

    /**
     * One courtyard tree: an oak trunk with a canopy in two tiers.
     * <p>
     * Built rather than grown - a sapling would need a random tick that never comes during world generation,
     * and a feature placed here would not be inside the piece's bounding box that protects it.
     */
    private void courtyardTree(WorldGenLevel level, BoundingBox chunkBounds, int x, int z) {
        put(level, chunkBounds, x, 0, z, DIRT);
        fill(level, chunkBounds, x, 1, z, x, 5, z, OAK_LOG);
        fill(level, chunkBounds, x - 2, 4, z - 2, x + 2, 5, z + 2, OAK_LEAVES);
        fill(level, chunkBounds, x - 1, 6, z - 1, x + 1, 6, z + 1, OAK_LEAVES);
        put(level, chunkBounds, x, 7, z, OAK_LEAVES);
        // The canopy is laid across the trunk's own column, so the trunk is put back through it.
        fill(level, chunkBounds, x, 1, z, x, 5, z, OAK_LOG);
    }

    /**
     * The gatehouse: the way in, and the first thing seen of the castle.
     * <p>
     * Its passage runs clean through - the outer arch is cut in this piece's own north face, because nothing
     * attaches there for {@link #carveDoorway} to open, and the gate has to be enterable from the field. The
     * portcullis is <em>up</em>, held in the head of the arch: a gatehouse whose own passage is barred is a wall
     * with a decoration on it, and this is the only entrance the dungeon has.
     * <p>
     * Above the passage are a guard floor and a watch deck, connected by a real stair and a ladder, so the
     * silhouette has something behind it.
     */
    private void buildGatehouse(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;
        int half = SPINE_WIDTH / 2;
        int centre = maxX / 2;
        int gateWest = centre - half;
        int gateEast = centre + half;

        // The passage, cut through both faces. The south end is the seam the courtyard opens from its side too;
        // nothing else is written into either shared plane, so the two pieces cannot disagree about it.
        clear(level, chunkBounds, gateWest, 1, 0, gateEast, SPINE_HEIGHT, maxZ);
        fill(level, chunkBounds, gateWest, 0, 1, gateEast, 0, inZ, COBBLESTONE);
        for (int z = 1; z <= inZ; z++) {
            put(level, chunkBounds, gateWest, SPINE_HEIGHT, z, soffit(Blocks.STONE_BRICK_STAIRS, Direction.EAST));
            put(level, chunkBounds, gateEast, SPINE_HEIGHT, z, soffit(Blocks.STONE_BRICK_STAIRS, Direction.WEST));
        }

        // The portcullis, raised into the arch head rather than dropped across the road.
        fill(level, chunkBounds, gateWest + 1, SPINE_HEIGHT - 1, 3, gateEast - 1, SPINE_HEIGHT, 3, IRON_BARS);

        // Guard floor over the passage, with a stairwell up through the west chamber.
        fill(level, chunkBounds, 1, 9, 1, inX, 9, inZ, STONE_BRICKS);
        clear(level, chunkBounds, 2, 9, 2, 4, 9, 9);
        for (int z = 2; z <= 10; z++) {
            fill(level, chunkBounds, 2, z - 1, z, 4, z - 1, z, stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
            if (z > 2) {
                fill(level, chunkBounds, 2, 1, z, 4, z - 2, z, COBBLESTONE);
            }
        }

        // Murder holes: barred, so they read as what they are instead of being a hole in a dark floor.
        for (int x : new int[]{gateWest + 2, gateEast - 2}) {
            for (int z : new int[]{8, 16}) {
                put(level, chunkBounds, x, 9, z, IRON_BARS);
            }
        }

        // Arrow loops, and the watch deck above the gate chamber. The ladder's own column is left out of the
        // upper loops - a ladder hung on iron bars has no sturdy face behind it and breaks when the shape of
        // the block it was placed against is validated.
        for (int z : new int[]{4, 12, 20}) {
            fill(level, chunkBounds, 0, 3, z, 0, 4, z, IRON_BARS);
            fill(level, chunkBounds, maxX, 3, z, maxX, 4, z, IRON_BARS);
            fill(level, chunkBounds, 0, 12, z, 0, 13, z, IRON_BARS);
            fill(level, chunkBounds, maxX, 12, z, maxX, 13, z, IRON_BARS);
        }
        for (int x : new int[]{4, 20}) {
            fill(level, chunkBounds, x, 3, 0, x, 4, 0, IRON_BARS);
        }
        for (int x : new int[]{4, 12, 20}) {
            fill(level, chunkBounds, x, 12, 0, x, 13, 0, IRON_BARS);
        }

        fill(level, chunkBounds, 1, 21, 1, inX, 21, inZ, STONE_BRICKS);
        clear(level, chunkBounds, 1, 22, 1, inX, maxY, inZ);
        clear(level, chunkBounds, 0, maxY, 0, maxX, maxY, maxZ);
        put(level, chunkBounds, 1, 21, 18, AIR);
        for (int y = 10; y <= 21; y++) {
            put(level, chunkBounds, 1, y, 18, turned(Blocks.LADDER, Direction.EAST));
        }
        for (int x = 2; x <= inX; x += 2) {
            clear(level, chunkBounds, x, 22, 0, x, 23, 0);
            clear(level, chunkBounds, x, 22, maxZ, x, 23, maxZ);
        }
        for (int z = 2; z <= inZ; z += 2) {
            clear(level, chunkBounds, 0, 22, z, 0, 23, z);
            clear(level, chunkBounds, maxX, 22, z, maxX, 23, z);
        }

        // Lighting: the arch, both guard chambers, and the deck.
        sconce(level, chunkBounds, gateWest - 1, 3, 8, CHISELED_STONE_BRICKS, LANTERN);
        sconce(level, chunkBounds, gateEast + 1, 3, 16, CHISELED_STONE_BRICKS, LANTERN);
        put(level, chunkBounds, 3, 10, 14, LANTERN);
        put(level, chunkBounds, 21, 10, 6, LANTERN);
        put(level, chunkBounds, 6, 22, 6, LANTERN);
        put(level, chunkBounds, 18, 22, 18, LANTERN);
        put(level, chunkBounds, 21, 10, 18, BARREL);
        put(level, chunkBounds, 21, 10, 17, BARREL);
        put(level, chunkBounds, 3, 10, 3, CRAFTING_TABLE);
    }

    /**
     * Height of the tower's watch deck, and so the number of treads its stair has to climb.
     * <p>
     * The stair is one circuit of a ring inset two blocks from the wall, minus the seven cells in front of the
     * door, which is thirty-three cells - so the deck lands at thirty-three and the spire takes the rest of the
     * tower's height. Rise and circumference are the same number here; the stair cannot be lengthened or the
     * deck raised independently of each other.
     */
    private static final int TOWER_DECK = 33;

    /**
     * A watch tower: one spiral stair, climbable end to end, under a spire.
     * <p>
     * The tower used to be a solid block of masonry with a lamp on top, which from the outside is the same
     * silhouette and from the inside is nothing. Now the newel is solid and the stair is cut into the ring
     * around it: every tread is three wide, carried on masonry all the way down, so there is no shaft to fall
     * down and no tread without a floor under it. The seven cells in front of the door are left flat as a
     * landing - the circuit starts beside them and finishes above them.
     */
    private void buildTower(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;

        // Newel, deck, and the open air above it.
        fill(level, chunkBounds, 4, 1, 4, 10, TOWER_DECK - 1, 10, STONE_BRICKS);
        fill(level, chunkBounds, 1, TOWER_DECK, 1, inX, TOWER_DECK, inZ, STONE_BRICKS);
        clear(level, chunkBounds, 1, TOWER_DECK + 1, 1, inX, maxY, inZ);

        // The spire, tapering out of the newel.
        fill(level, chunkBounds, 4, TOWER_DECK + 1, 4, 10, TOWER_DECK + 5, 10, STONE_BRICKS);
        fill(level, chunkBounds, 5, TOWER_DECK + 6, 5, 9, TOWER_DECK + 8, 9, CHISELED_STONE_BRICKS);
        fill(level, chunkBounds, 6, TOWER_DECK + 9, 6, 8, TOWER_DECK + 9, 8, STONE_BRICK_SLAB);
        put(level, chunkBounds, 7, TOWER_DECK + 9, 7, CHISELED_STONE_BRICKS);

        // One circuit of the ring, a block of rise per cell. Written last so that where two runs meet at a
        // corner the higher turn is the one left exposed.
        int step = 0;
        for (int x = 11; x <= 12; x++) {
            spiralTread(level, chunkBounds, x, 12, step++, Direction.EAST);
        }
        for (int z = 11; z >= 2; z--) {
            spiralTread(level, chunkBounds, 12, z, step++, Direction.NORTH);
        }
        for (int x = 11; x >= 2; x--) {
            spiralTread(level, chunkBounds, x, 2, step++, Direction.WEST);
        }
        for (int z = 3; z <= 12; z++) {
            spiralTread(level, chunkBounds, 2, z, step++, Direction.SOUTH);
        }

        // Carve stairwell headroom opening in TOWER_DECK above steps 29-31 and the south-west landing,
        // and place step 32 cleanly at (3, 13) so it never overwrites steps 30-31.
        clear(level, chunkBounds, 1, TOWER_DECK, 10, 3, TOWER_DECK, 12);
        clear(level, chunkBounds, 1, TOWER_DECK, 13, 2, TOWER_DECK, 13);
        fill(level, chunkBounds, 1, 1, 13, 2, TOWER_DECK - 1, 13, STONE_BRICKS);
        fill(level, chunkBounds, 3, 1, 13, 3, TOWER_DECK - 1, 13, STONE_BRICKS);
        put(level, chunkBounds, 3, TOWER_DECK, 13, stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST));

        // Battlements on the deck, and arrow slits up the three outer faces. The fourth face is shared with the
        // wing below the tower's twentieth course, so nothing is cut into it there.
        for (int x = 2; x <= inX; x += 2) {
            clear(level, chunkBounds, x, TOWER_DECK + 1, 0, x, TOWER_DECK + 2, 0);
            clear(level, chunkBounds, x, TOWER_DECK + 1, maxZ, x, TOWER_DECK + 2, maxZ);
        }
        for (int z = 2; z <= inZ; z += 2) {
            clear(level, chunkBounds, 0, TOWER_DECK + 1, z, 0, TOWER_DECK + 2, z);
            clear(level, chunkBounds, maxX, TOWER_DECK + 1, z, maxX, TOWER_DECK + 2, z);
        }
        clear(level, chunkBounds, 0, TOWER_DECK + 3, 0, 0, maxY, maxZ);
        clear(level, chunkBounds, maxX, TOWER_DECK + 3, 0, maxX, maxY, maxZ);
        clear(level, chunkBounds, 0, TOWER_DECK + 3, 0, maxX, maxY, 0);
        clear(level, chunkBounds, 0, TOWER_DECK + 3, maxZ, maxX, maxY, maxZ);

        for (int y = 8; y < TOWER_DECK; y += 8) {
            fill(level, chunkBounds, 0, y, 6, 0, y + 1, 8, IRON_BARS);
            fill(level, chunkBounds, maxX, y, 6, maxX, y + 1, 8, IRON_BARS);
            fill(level, chunkBounds, 6, y, 0, 8, y + 1, 0, IRON_BARS);
        }

        put(level, chunkBounds, 7, TOWER_DECK + 1, 3, LANTERN);
        put(level, chunkBounds, 7, TOWER_DECK + 1, 11, LANTERN);
    }

    /**
     * One tread of the tower stair: three blocks across, on masonry down to the floor.
     * <p>
     * {@code travel} is the way the stair climbs, which is also what a stair block's {@code FACING} means, so
     * the same value orients the block and picks the axis the tread is widened along.
     */
    private void spiralTread(WorldGenLevel level, BoundingBox chunkBounds, int x, int z, int step, Direction travel) {
        int y = 1 + step;
        boolean alongZ = travel == Direction.EAST || travel == Direction.WEST;
        int x0 = alongZ ? x : x - 1;
        int x1 = alongZ ? x : x + 1;
        int z0 = alongZ ? z - 1 : z;
        int z1 = alongZ ? z + 1 : z;

        if (y > 1) {
            fill(level, chunkBounds, x0, 1, z0, x1, y - 1, z1, STONE_BRICKS);
        }
        fill(level, chunkBounds, x0, y, z0, x1, y, z1, stair(Blocks.STONE_BRICK_STAIRS, travel));
        // Every sixth tread gives up its outer cell to a lamp post. A lantern set straight onto a stair has no
        // full face under it, and would drop the first time anything updated that block.
        if (step % 6 == 0) {
            put(level, chunkBounds, x0, y, z0, STONE_BRICKS);
            put(level, chunkBounds, x0, y + 1, z0, LANTERN);
        }
    }

    /** Local y of the stairwell's top landing, level with the castle floor the cathedral's arch comes through. */
    private static final int DESCENT_LANDING_A = WardenDepthTier.SURFACE_DROP;

    /** Local y of the middle landing, at the south end of the shaft. */
    private static final int DESCENT_LANDING_B = 24;

    /** Local y of the lower landing, back at the north end. */
    private static final int DESCENT_LANDING_C = 12;

    /** First cell of the shaft a flight of stairs runs through, and the last. Twelve treads, twelve of rise. */
    private static final int DESCENT_FLIGHT_FROM = 4;
    private static final int DESCENT_FLIGHT_TO = 15;

    /** Local x of the wall dividing the shaft into the two halves the flights alternate between. */
    private static final int DESCENT_SPINE_X = 7;

    /**
     * Re-faces the shell's four walls between two local heights, weathering them as it goes.
     * <p>
     * The stairwell is the one room standing in two worlds: its top dozen courses are a turret above ground
     * and everything below is buried. Facing the buried part in deepslate is also what makes the seam with the
     * first corridor segment agree - the corridor writes deepslate into that shared plane from its own side,
     * and two pieces either side of a shared plane have no defined build order, so the only safe seam is one
     * where both write the same block. Same rolls, same world coordinates as {@link #weatherShell}.
     */
    private void reskin(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxZ, int yFrom, int yTo,
                        BlockState base, BlockState cracked, BlockState mossy) {
        for (int y = yFrom; y <= yTo; y++) {
            for (int x = 0; x <= maxX; x++) {
                for (int z = 0; z <= maxZ; z++) {
                    if (x != 0 && x != maxX && z != 0 && z != maxZ) {
                        continue;
                    }
                    int roll = speckle(this.getWorldX(x, z), this.getWorldY(y), this.getWorldZ(x, z)) % 23;
                    this.placeBlock(level, roll == 0 ? cracked : roll == 1 ? mossy : base, x, y, z, chunkBounds);
                }
            }
        }
    }
    /**
     * The stairwell behind the cathedral, and the whole of the dungeon's descent to the underground.
     * <p>
     * Three switchback flights of twelve treads walk the {@link WardenDepthTier#SURFACE_DROP} down, alternating
     * halves of the shaft: south down the west half, north down the east half, south down the west half again.
     * An odd number of flights is what leaves the foot of the stair at the south end, where the corridor
     * attaches - two flights would have ended it back under the door it started at.
     * <p>
     * The arithmetic is walkable in both directions, which is the point of the room. A stair block at cell
     * {@code y} stands a full block on its uphill half and half a block on its downhill half, so treads at
     * consecutive cells step half a block at a time, and a landing floor whose top is level with the last
     * tread's downhill half joins it flush. Written out: landing A's floor at {@code y=36} tops out at 37, its
     * first tread is the block at {@code y=36} whose uphill (north) half also tops out at 37, the twelfth tread
     * at {@code y=25} tops out at 25.5 downhill, and landing B's floor at {@code y=24} tops out at 25. Twice
     * more lands the walking surface at 1 - exactly 36 below where it started, which is why {@code SURFACE_DROP}
     * is 36 and cannot be changed here alone.
     * <p>
     * The shaft's full clearance is reserved by the piece's own bounding box: the layout hangs a 15x25x48 box
     * {@code SURFACE_DROP} below the castle floor and {@code collides} rejects anything whose interior meets it,
     * so nothing else in the dungeon can generate inside the stair.
     */
    private void buildDescent(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;

        reskin(level, chunkBounds, maxX, maxZ, 0, DESCENT_LANDING_A - 1,
                DEEPSLATE_BRICKS, CRACKED_DEEPSLATE_BRICKS, CRACKED_DEEPSLATE_TILES);
        fill(level, chunkBounds, 1, 0, 1, inX, 0, inZ, DEEPSLATE_TILES);

        // Three landing floors. The fourth is the shell's own, laid just above.
        fill(level, chunkBounds, 1, DESCENT_LANDING_A, 1, inX, DESCENT_LANDING_A, inZ, STONE_BRICKS);
        clear(level, chunkBounds, 1, DESCENT_LANDING_A, DESCENT_FLIGHT_FROM,
                DESCENT_SPINE_X - 1, DESCENT_LANDING_A, DESCENT_FLIGHT_TO);
        fill(level, chunkBounds, 1, DESCENT_LANDING_B, 16, inX, DESCENT_LANDING_B, inZ, DEEPSLATE_BRICKS);
        fill(level, chunkBounds, 1, DESCENT_LANDING_C, 1, inX, DESCENT_LANDING_C, 3, DEEPSLATE_BRICKS);

        // The wall between the shaft's halves, two courses proud of the top floor so the east side is a walled
        // gallery instead of a ledge over the flight below it.
        fill(level, chunkBounds, DESCENT_SPINE_X, 1, DESCENT_FLIGHT_FROM,
                DESCENT_SPINE_X, DESCENT_LANDING_A + 2, DESCENT_FLIGHT_TO, STONE_BRICKS);
        fill(level, chunkBounds, DESCENT_SPINE_X, 1, DESCENT_FLIGHT_FROM,
                DESCENT_SPINE_X, DESCENT_LANDING_A - 1, DESCENT_FLIGHT_TO, DEEPSLATE_BRICKS);

        // The slot's south lip. Iron bars rather than wall blocks: bars are shape-checked after placement so
        // they join into a rail, and two courses of them are not stepped over by accident.
        fill(level, chunkBounds, 1, DESCENT_LANDING_A + 1, DESCENT_FLIGHT_TO + 1,
                DESCENT_SPINE_X - 1, DESCENT_LANDING_A + 2, DESCENT_FLIGHT_TO + 1, IRON_BARS);

        // The three flights, one cell of the shaft at a time. The middle one runs the other way down the other
        // half, so the two on the west half are twenty-four blocks apart and never meet.
        for (int z = DESCENT_FLIGHT_FROM; z <= DESCENT_FLIGHT_TO; z++) {
            descentTread(level, chunkBounds, 1, DESCENT_SPINE_X - 1, z,
                    DESCENT_LANDING_A + DESCENT_FLIGHT_FROM - z, Direction.NORTH);
            descentTread(level, chunkBounds, DESCENT_SPINE_X + 1, inX, z,
                    DESCENT_LANDING_B + z - DESCENT_FLIGHT_TO, Direction.SOUTH);
            descentTread(level, chunkBounds, 1, DESCENT_SPINE_X - 1, z,
                    DESCENT_LANDING_C + DESCENT_FLIGHT_FROM - z, Direction.NORTH);
        }

        // Seven lights for thirty-six blocks of descent: one bracket on each landing, and one lamp at the
        // middle of each flight standing on the tread's outermost cell, which is given up to a full block
        // because a lantern set on a stair has no face under it to hold it.
        sconce(level, chunkBounds, inX, DESCENT_LANDING_A + 2, 4, STONE_BRICKS, LANTERN);
        sconce(level, chunkBounds, inX, DESCENT_LANDING_B + 2, 20, DEEPSLATE_BRICKS, SOUL_LANTERN);
        sconce(level, chunkBounds, 1, DESCENT_LANDING_C + 2, 2, DEEPSLATE_BRICKS, SOUL_LANTERN);
        sconce(level, chunkBounds, inX, 2, 20, DEEPSLATE_BRICKS, SOUL_LANTERN);
        descentLamp(level, chunkBounds, 1, DESCENT_LANDING_A + DESCENT_FLIGHT_FROM - 10, 10);
        descentLamp(level, chunkBounds, inX, DESCENT_LANDING_B + 10 - DESCENT_FLIGHT_TO, 10);
        descentLamp(level, chunkBounds, 1, DESCENT_LANDING_C + DESCENT_FLIGHT_FROM - 10, 10);

        // Roof and parapet, the dozen courses of this room that stand above ground. The north face keeps its
        // merlons solid: above the castle floor that plane is shared with the cathedral's own south wall, and a
        // crenellation gap cut into it would be a hole in the cathedral.
        fill(level, chunkBounds, 1, maxY - 2, 1, inX, maxY - 2, inZ, STONE_BRICKS);
        clear(level, chunkBounds, 1, maxY - 1, 1, inX, maxY, inZ);
        for (int x = 1; x <= inX; x += 2) {
            clear(level, chunkBounds, x, maxY - 1, maxZ, x, maxY, maxZ);
        }
        for (int z = 1; z <= inZ; z += 2) {
            clear(level, chunkBounds, 0, maxY - 1, z, 0, maxY, z);
            clear(level, chunkBounds, maxX, maxY - 1, z, maxX, maxY, z);
        }

        // The seal across the head of the stair, in the stairwell's own interior rather than in the plane it
        // shares with the cathedral. Placed from the one box the boss controller also clears.
        BoundingBox seal = descentSeal(this.boundingBox);
        fill(level, chunkBounds,
                seal.minX() - this.boundingBox.minX(),
                seal.minY() - this.boundingBox.minY(),
                seal.minZ() - this.boundingBox.minZ(),
                seal.maxX() - this.boundingBox.minX(),
                seal.maxY() - this.boundingBox.minY(),
                seal.maxZ() - this.boundingBox.minZ(),
                REINFORCED_DEEPSLATE);
    }

    /**
     * One tread of a stairwell flight, spanning a half of the shaft, with the course of masonry that carries it.
     * <p>
     * {@code ascending} is the direction the stair climbs, which is the opposite of the way the flight is
     * walked: a run descending to the south is written facing north. Stone brick above the castle floor and
     * deepslate below, so the change of material happens where the stair passes out of the castle and into
     * the rock rather than at an arbitrary course.
     */
    private void descentTread(WorldGenLevel level, BoundingBox chunkBounds,
                              int x0, int x1, int z, int y, Direction ascending) {
        boolean buried = y < DESCENT_LANDING_A;
        fill(level, chunkBounds, x0, y, z, x1, y, z,
                stair(buried ? Blocks.DEEPSLATE_BRICK_STAIRS : Blocks.STONE_BRICK_STAIRS, ascending));
        fill(level, chunkBounds, x0, y - 1, z, x1, y - 1, z, buried ? DEEPSLATE_BRICKS : STONE_BRICKS);
    }

    /** Trades a tread's outermost cell for a lamp post. See {@link #descentTread} for the material rule. */
    private void descentLamp(WorldGenLevel level, BoundingBox chunkBounds, int x, int y, int z) {
        boolean buried = y < DESCENT_LANDING_A;
        put(level, chunkBounds, x, y, z, buried ? DEEPSLATE_BRICKS : STONE_BRICKS);
        put(level, chunkBounds, x, y + 1, z, buried ? SOUL_LANTERN : LANTERN);
    }

    /**
     * The block of reinforced deepslate that seals the stairwell until the surface boss falls, in world space.
     * <p>
     * The single source of truth for both the builder that places it and
     * {@code WardenDepthsBossController.openDescentGate} that clears it. Two copies of this arithmetic would
     * eventually disagree, and the failure mode is a wall of unbreakable blocks across the only route into the
     * dungeon - the seal has to be removed by exactly the volume that placed it.
     * <p>
     * It sits inside the stairwell, one and two blocks in from the arch, spanning the arch's full width and
     * height. Never the shared plane itself: that plane is carved open from the cathedral's side and the
     * stairwell's side alike, so nothing about the seal depends on which piece generated first.
     */
    public static BoundingBox descentSeal(BoundingBox descentBox) {
        int floor = descentBox.minY() + WardenDepthTier.SURFACE_DROP;
        return new BoundingBox(
                descentBox.minX() + 1, floor + 1, descentBox.minZ() + 1,
                descentBox.maxX() - 1, floor + SPINE_HEIGHT, descentBox.minZ() + 2);
    }
    /** Local z of the two ribbed bays in a corridor segment. Clear of the side-room doorways at z10..14. */
    private static final int CORRIDOR_RIB_NORTH = 6;
    private static final int CORRIDOR_RIB_SOUTH = 18;

    /**
     * One segment of the underground spine: floor, two ribbed bays, and on half of them, light.
     * <p>
     * Ten of these in a row are the dungeon's long straight corridor, so what matters is the rhythm across the
     * join rather than what any one segment looks like. Segments are pitched twenty-four apart and the ribs sit
     * at local 6 and 18, which puts a rib every twelve blocks the whole length of the spine, unbroken by the
     * seams. Lighting deliberately does not keep that beat: only every other segment carries brackets, so the
     * corridor has stretches the player crosses in the dark instead of a lantern at every fourth block.
     */
    private void buildCorridorSegment(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;
        int centre = maxX / 2;

        fill(level, chunkBounds, 1, 0, 1, inX, 0, inZ, DEEPSLATE_TILES);
        fill(level, chunkBounds, centre - 1, 0, 1, centre + 1, 0, inZ, POLISHED_DEEPSLATE);

        // Grit worn into the floor either side of the runner. From the position hash, not from a random source:
        // postProcess runs once per chunk with a different source each time and a segment crosses chunk borders,
        // so anything rolled here would change halfway along the floor.
        for (int x = 1; x <= inX; x++) {
            if (x >= centre - 1 && x <= centre + 1) {
                continue;
            }
            for (int z = 1; z <= inZ; z++) {
                int roll = speckle(this.getWorldX(x, z), this.getWorldY(0), this.getWorldZ(x, z)) % 19;
                if (roll == 0) {
                    put(level, chunkBounds, x, 0, z, COBBLED_DEEPSLATE);
                } else if (roll == 1) {
                    put(level, chunkBounds, x, 0, z, CRACKED_DEEPSLATE_TILES);
                }
            }
        }

        // A ribbed bay: a pilaster up each wall, a corbel leaning inward off it, and a beam across the ceiling.
        for (int z : new int[]{CORRIDOR_RIB_NORTH, CORRIDOR_RIB_SOUTH}) {
            fill(level, chunkBounds, 1, 1, z, 1, maxY - 2, z, POLISHED_DEEPSLATE);
            fill(level, chunkBounds, inX, 1, z, inX, maxY - 2, z, POLISHED_DEEPSLATE);
            put(level, chunkBounds, 2, maxY - 2, z, soffit(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.WEST));
            put(level, chunkBounds, inX - 1, maxY - 2, z, soffit(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.EAST));
            fill(level, chunkBounds, 1, maxY - 1, z, inX, maxY - 1, z, CHISELED_DEEPSLATE);
        }

        // One lamp hung in the middle of every segment; brackets on alternate ones. The parity is read off the
        // segment's own place on the spine - the pitch is {@code maxZ - 1}, because neighbours share a wall - so
        // every shard that plans this dungeon lights the same segments.
        chandelier(level, chunkBounds, centre, maxZ / 2, maxY - 1, maxY - 4, HUNG_SOUL_LANTERN);
        if ((Math.floorDiv(this.boundingBox.minZ(), maxZ - 1) & 1) == 0) {
            for (int z : new int[]{3, inZ - 2}) {
                sconce(level, chunkBounds, 1, 4, z, POLISHED_DEEPSLATE, SOUL_LANTERN);
                sconce(level, chunkBounds, inX, 4, z, POLISHED_DEEPSLATE, SOUL_LANTERN);
            }
        }
    }
    /**
     * Local x of the cell a given depth in from the wall a side room is entered through.
     * <p>
     * Side rooms hang off both sides of the spine and the planner gives them the same box either way, so the
     * doorway is at {@code x = 0} for a room east of the corridor and at {@code x = maxX} for one west of it.
     * Laying a side room out by depth from its own door is what lets one builder serve both hands without a
     * mirrored copy of its arithmetic - and is why {@link #fill} sorts its corners.
     */
    private int xAt(int maxX, int depth) {
        return this.doorways.contains(Direction.WEST) ? depth : maxX - depth;
    }

    /**
     * The drill hall: a sunken fighting floor with terraced seating round three sides.
     * <p>
     * Structure carries the room, not the palette. The floor the fight happens on is the lowest thing in it and
     * the widest clear span, the seating steps up twice against the walls, and the four piers stand at the
     * corners of the pit rather than in it, so a nine-by-eleven middle is left completely clear for the
     * encounter. The band in front of the door stays at floor level: a terrace across the threshold would put a
     * block-high step in the mouth of a five-wide doorway.
     */
    private void buildDrillHall(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int deep = maxX - 1;
        int inZ = maxZ - 1;
        int zc = maxZ / 2;

        fill(level, chunkBounds, xAt(maxX, 1), 0, 1, xAt(maxX, deep), 0, inZ, DEEPSLATE_TILES);

        fill(level, chunkBounds, xAt(maxX, 4), 1, 1, xAt(maxX, deep), 1, 3, DEEPSLATE_BRICKS);
        fill(level, chunkBounds, xAt(maxX, 4), 1, inZ - 2, xAt(maxX, deep), 1, inZ, DEEPSLATE_BRICKS);
        fill(level, chunkBounds, xAt(maxX, deep - 2), 1, 4, xAt(maxX, deep), 1, inZ - 3, DEEPSLATE_BRICKS);
        fill(level, chunkBounds, xAt(maxX, 4), 2, 1, xAt(maxX, deep), 2, 2, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, xAt(maxX, 4), 2, inZ - 1, xAt(maxX, deep), 2, inZ, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, xAt(maxX, deep - 1), 2, 3, xAt(maxX, deep), 2, inZ - 2, POLISHED_DEEPSLATE);

        // A step up onto each side terrace, so the edge of the pit is not a jump the whole way along.
        for (int d = 11; d <= 13; d++) {
            put(level, chunkBounds, xAt(maxX, d), 1, 4, stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH));
            put(level, chunkBounds, xAt(maxX, d), 1, inZ - 3, stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH));
        }

        for (int d : new int[]{7, 16}) {
            for (int z : new int[]{6, inZ - 6}) {
                pier(level, chunkBounds, xAt(maxX, d), z, xAt(maxX, d + 1), z + 1,
                        1, maxY - 3, POLISHED_DEEPSLATE, CHISELED_DEEPSLATE);
            }
            fill(level, chunkBounds, xAt(maxX, d), maxY - 2, 1, xAt(maxX, d + 1), maxY - 2, inZ, DEEPSLATE_BRICKS);
        }

        // Training pells, and two lamps hung clear of them down the middle of the pit.
        for (int d : new int[]{4, 19}) {
            for (int z : new int[]{6, inZ - 5}) {
                fill(level, chunkBounds, xAt(maxX, d), 1, z, xAt(maxX, d), 2, z, OAK_LOG);
                put(level, chunkBounds, xAt(maxX, d), 3, z, HAY_BLOCK);
            }
        }
        chandelier(level, chunkBounds, xAt(maxX, 9), zc, maxY - 1, maxY - 4, HUNG_SOUL_LANTERN);
        chandelier(level, chunkBounds, xAt(maxX, 14), zc, maxY - 1, maxY - 4, HUNG_SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, deep), 4, 6, POLISHED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, deep), 4, inZ - 5, POLISHED_DEEPSLATE, SOUL_LANTERN);
    }
    /** Depths of the piers that divide the crypt's burial shelves into bays. Five bays between six piers. */
    private static final int[] CRYPT_PIERS = {2, 6, 10, 14, 18, 22};

    /**
     * The crypt: a columbarium of stacked burial loculi down both long walls, and one tomb that matters.
     * <p>
     * The walls are the structure here. Six piers a side carry two tiers of shelving, and the five bays between
     * them are left open as recesses with a bier at the bottom of each - so the room is read by walking between
     * two walls of graves rather than across an empty floor with tombstones on it. The one occupied sarcophagus
     * is deliberately off the room's centre line and at the far end, so the space the player enters is not the
     * space the room is about.
     */
    private void buildCrypt(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int deep = maxX - 1;
        int inZ = maxZ - 1;

        fill(level, chunkBounds, xAt(maxX, 1), 0, 1, xAt(maxX, deep), 0, inZ, POLISHED_DEEPSLATE);

        for (int near : new int[]{1, inZ - 1}) {
            int far = near == 1 ? 2 : inZ;
            for (int pier : CRYPT_PIERS) {
                fill(level, chunkBounds, xAt(maxX, pier), 1, near, xAt(maxX, pier), 8, far, POLISHED_DEEPSLATE);
            }
            for (int bay = 0; bay < CRYPT_PIERS.length - 1; bay++) {
                int from = CRYPT_PIERS[bay] + 1;
                int to = CRYPT_PIERS[bay + 1] - 1;
                // Lower bier, upper shelf, and the lintel that closes the bay off below the ceiling.
                fill(level, chunkBounds, xAt(maxX, from), 1, near, xAt(maxX, to), 1, far, CHISELED_DEEPSLATE);
                fill(level, chunkBounds, xAt(maxX, from), 4, near, xAt(maxX, to), 4, far, DEEPSLATE_BRICK_SLAB);
                fill(level, chunkBounds, xAt(maxX, from), 5, near, xAt(maxX, to), 5, far, CHISELED_DEEPSLATE);
                fill(level, chunkBounds, xAt(maxX, from), 8, near, xAt(maxX, to), 8, far, DEEPSLATE_BRICKS);
                clear(level, chunkBounds, xAt(maxX, from), 2, near, xAt(maxX, to), 3, far);
                clear(level, chunkBounds, xAt(maxX, from), 6, near, xAt(maxX, to), 7, far);
            }
        }

        // The one tomb the room is about: a dais at the far end, set off the centre line so the space the player
        // walks into is not the space the room is built around.
        fill(level, chunkBounds, xAt(maxX, deep - 6), 1, 4, xAt(maxX, deep - 1), 1, 12, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, xAt(maxX, deep - 4), 2, 7, xAt(maxX, deep - 2), 2, 9, CHISELED_DEEPSLATE);
        fill(level, chunkBounds, xAt(maxX, deep - 4), 3, 7, xAt(maxX, deep - 2), 3, 9, DEEPSLATE_BRICK_SLAB);
        put(level, chunkBounds, xAt(maxX, deep - 6), 2, 4, SOUL_TORCH);
        put(level, chunkBounds, xAt(maxX, deep - 6), 2, 12, SOUL_TORCH);

        // Cobwebs, and only inside the loculi: one across the walking floor is an obstruction, not decoration.
        // Depths congruent to 2 modulo 4 are the piers, which are masonry and must stay whole.
        for (int d = 3; d <= deep - 2; d++) {
            if (d % 4 == 2) {
                continue;
            }
            int x = xAt(maxX, d);
            for (int z : new int[]{1, 2, inZ - 1, inZ}) {
                for (int y : new int[]{2, 6}) {
                    if (speckle(this.getWorldX(x, z), this.getWorldY(y), this.getWorldZ(x, z)) % 9 == 0) {
                        put(level, chunkBounds, x, y, z, COBWEB);
                    }
                }
            }
        }

        for (int i = 1; i < CRYPT_PIERS.length; i += 2) {
            put(level, chunkBounds, xAt(maxX, CRYPT_PIERS[i]), 9, 1, SOUL_LANTERN);
            put(level, chunkBounds, xAt(maxX, CRYPT_PIERS[i]), 9, inZ, SOUL_LANTERN);
        }
    }
    /**
     * The forge: three work bays in a row, divided by arcades rather than by a change of floor colour.
     * <p>
     * Smelting nearest the door, the anvils in the middle, stores at the back - the room is legible from the
     * doorway because the structure changes three times along its length. The crucible is the one place in the
     * dungeon with lava in it and it is kerbed on every side at walking height: the pool sits a block below the
     * floor the player stands on, so it lights and vents the bay without being something to fall into.
     */
    private void buildForge(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int deep = maxX - 1;
        int inZ = maxZ - 1;
        int zc = maxZ / 2;

        fill(level, chunkBounds, xAt(maxX, 1), 0, 1, xAt(maxX, deep), 0, inZ, DEEPSLATE_BRICKS);

        // Two arcades across the room, each a pair of two-by-two piers with an arch sprung between them.
        for (int d : new int[]{8, 17}) {
            for (int z : new int[]{4, inZ - 5}) {
                pier(level, chunkBounds, xAt(maxX, d), z, xAt(maxX, d + 1), z + 1,
                        1, maxY - 5, POLISHED_DEEPSLATE, CHISELED_DEEPSLATE);
            }
            fill(level, chunkBounds, xAt(maxX, d), maxY - 4, 6, xAt(maxX, d + 1), maxY - 4, inZ - 6,
                    DEEPSLATE_BRICKS);
            fill(level, chunkBounds, xAt(maxX, d), maxY - 5, 6, xAt(maxX, d + 1), maxY - 5, 6,
                    soffit(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH));
            fill(level, chunkBounds, xAt(maxX, d), maxY - 5, inZ - 6, xAt(maxX, d + 1), maxY - 5, inZ - 6,
                    soffit(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH));
        }

        // Smelting bay. The crucible's pool is walled by its own kerb on all four sides and floored by the room's
        // own floor, so it has nowhere to flow: the one cell of lava in the dungeon cannot drain into a cave
        // under the room, and the kerb stands two blocks proud so nothing walks or paths into it either.
        // Smelting bay pushed deeper (depth 4..8) so the 5-wide doorway (depth 1..3) is completely clear.
        fill(level, chunkBounds, xAt(maxX, 4), 1, zc - 3, xAt(maxX, 8), 2, zc + 3, CHISELED_DEEPSLATE);
        clear(level, chunkBounds, xAt(maxX, 5), 1, zc - 2, xAt(maxX, 7), 2, zc + 2);
        fill(level, chunkBounds, xAt(maxX, 5), 1, zc - 2, xAt(maxX, 7), 1, zc + 2, LAVA);

        Direction outward = this.doorways.contains(Direction.WEST) ? Direction.WEST : Direction.EAST;
        put(level, chunkBounds, xAt(maxX, 2), 1, zc - 5, turned(Blocks.BLAST_FURNACE, outward));
        put(level, chunkBounds, xAt(maxX, 2), 1, zc + 5, turned(Blocks.BLAST_FURNACE, outward));
        put(level, chunkBounds, xAt(maxX, 4), 1, zc - 6, WATER_CAULDRON);

        // Anvil bay: a plinth in the middle of the room with the anvils set along it, so the work happens on the
        // room's centre line and the walkways stay clear either side.
        fill(level, chunkBounds, xAt(maxX, 11), 1, zc - 3, xAt(maxX, 15), 1, zc + 3, POLISHED_DEEPSLATE);
        put(level, chunkBounds, xAt(maxX, 12), 2, zc - 2, turned(Blocks.ANVIL, outward));
        put(level, chunkBounds, xAt(maxX, 13), 2, zc, turned(Blocks.ANVIL, outward));
        put(level, chunkBounds, xAt(maxX, 14), 2, zc + 2, turned(Blocks.ANVIL, outward));
        put(level, chunkBounds, xAt(maxX, 12), 2, zc + 3, SMITHING_TABLE);
        put(level, chunkBounds, xAt(maxX, 15), 2, zc - 3, CRAFTING_TABLE);

        // Stores at the back: barrels racked two high against the end wall, clear of the middle so the far wall
        // can still be walked along.
        for (int z = 3; z <= inZ - 2; z++) {
            if (z >= zc - 2 && z <= zc + 2) {
                continue;
            }
            fill(level, chunkBounds, xAt(maxX, deep), 1, z, xAt(maxX, deep), 2, z, BARREL);
        }
        fill(level, chunkBounds, xAt(maxX, deep - 1), 1, zc - 1, xAt(maxX, deep - 1), 2, zc + 1, IRON_BARS);

        chandelier(level, chunkBounds, xAt(maxX, 13), zc, maxY - 1, maxY - 5, HUNG_LANTERN);
        chandelier(level, chunkBounds, xAt(maxX, 21), zc, maxY - 1, maxY - 5, HUNG_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 1), 4, 2, POLISHED_DEEPSLATE, LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 1), 4, inZ - 1, POLISHED_DEEPSLATE, LANTERN);
    }
    /** Depths the cavern's rockfall climbs between. Ten treads, one cell of rise each. */
    private static final int CAVERN_RAMP_FROM = 5;
    private static final int CAVERN_RAMP_TO = 14;

    /**
     * Height of the bridge deck, derived from the rockfall rather than written down.
     * <p>
     * The last tread's raised half tops out here, so deriving it is what guarantees the slope meets the deck
     * flush instead of a block short - lengthening the rockfall raises the bridge with it.
     */
    private static final int CAVERN_DECK_Y = CAVERN_RAMP_TO - CAVERN_RAMP_FROM + 1;

    /** Depth the deck reaches before its broken end. Short of the far wall, so the bridge visibly stops. */
    private static final int CAVERN_DECK_TO = 26;

    /**
     * The cavern: a natural void the corridor broke into, with the ruin of an older bridge still crossing it.
     * <p>
     * The one room in the dungeon that is not built. Its faces are re-dressed in raw rock and roughened above
     * head height, so it reads as rock rather than as a room with a different palette on the walls - the point
     * of §15 is that the rooms differ in structure, and here the structure is that there is none.
     * <p>
     * What it does have is a second storey. A rockfall banked against the north wall climbs to the deck of a
     * collapsed masonry bridge, which gives the fight a level to retreat to and a line of sight down onto the
     * floor; the bridge's far end is gone, so the deck is a perch rather than a route. Every walkable edge up
     * there is kerbed and railed - a cavern is allowed to look dangerous, but the drop is closed off, because a
     * ten-block fall that the geometry invites is a defect and not a hazard.
     * <p>
     * The depth-0 plane is left exactly as the shell and {@link #weatherShell} wrote it: that is the plane this
     * room shares with the corridor, and the corridor writes brick into it from the other side.
     */
    private void buildCavern(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inZ = maxZ - 1;

        // Re-face every surface the room owns. The far wall is included; the door wall is not.
        for (int y = 0; y <= maxY; y++) {
            for (int d = 1; d <= maxX; d++) {
                int x = xAt(maxX, d);
                for (int z = 0; z <= maxZ; z++) {
                    if (y != 0 && y != maxY && z != 0 && z != maxZ && d != maxX) {
                        continue;
                    }
                    put(level, chunkBounds, x, y, z, cavernFace(x, y, z));
                }
            }
        }

        // Roughen the rock inward, one block at a time. Kept above head height so nothing narrows the floor,
        // and kept off the north wall until above the bridge's headroom, because the bridge is banked against it.
        for (int d = 3; d <= maxX - 1; d++) {
            int x = xAt(maxX, d);
            for (int y = 8; y <= maxY - 1; y++) {
                if (speckle(this.getWorldX(x, inZ), this.getWorldY(y), this.getWorldZ(x, inZ)) % 5 == 0) {
                    put(level, chunkBounds, x, y, inZ, cavernRock(x, y, inZ));
                }
                if (y >= 14 && speckle(this.getWorldX(x, 1), this.getWorldY(y), this.getWorldZ(x, 1)) % 5 == 0) {
                    put(level, chunkBounds, x, y, 1, cavernRock(x, y, 1));
                }
            }
        }

        // Three natural columns, floor to roof, flared at both ends. Placed off the door's sight line so the
        // room opens up on entry, and clear of the north wall so the rockfall has it to itself.
        cavernColumn(level, chunkBounds, maxX, maxY, 7, 17);
        cavernColumn(level, chunkBounds, maxX, maxY, 21, 16);
        cavernColumn(level, chunkBounds, maxX, maxY, 15, 6);

        // The rockfall. Each tread's cell is one higher than the last, so the halves of consecutive stairs are
        // half a block apart and the whole slope is walked rather than jumped: the last tread at depth 14 tops
        // out at 11, which is the deck's walking surface. Two blocks wide, banked solid underneath, with a kerb
        // and a rail on the open side.
        Direction deeper = this.doorways.contains(Direction.WEST) ? Direction.EAST : Direction.WEST;
        for (int d = CAVERN_RAMP_FROM; d <= CAVERN_RAMP_TO; d++) {
            int x = xAt(maxX, d);
            int y = d - CAVERN_RAMP_FROM + 1;
            fill(level, chunkBounds, x, y, 1, x, y, 2, stair(Blocks.COBBLED_DEEPSLATE_STAIRS, deeper));
            fill(level, chunkBounds, x, 0, 1, x, y - 1, 2, COBBLED_DEEPSLATE);
            fill(level, chunkBounds, x, 0, 3, x, y, 3, COBBLED_DEEPSLATE);
            put(level, chunkBounds, x, y + 1, 3, IRON_BARS);
        }

        // The bridge deck, carrying on from the top of the rockfall at the same level. Corbelled along its open
        // edge so it has an underside worth looking at from the floor, and railed along the same edge above.
        for (int d = CAVERN_RAMP_TO + 1; d <= CAVERN_DECK_TO; d++) {
            int x = xAt(maxX, d);
            fill(level, chunkBounds, x, CAVERN_DECK_Y, 1, x, CAVERN_DECK_Y, 3, DEEPSLATE_BRICKS);
            put(level, chunkBounds, x, CAVERN_DECK_Y - 1, 3, soffit(Blocks.COBBLED_DEEPSLATE_STAIRS, Direction.NORTH));
            put(level, chunkBounds, x, CAVERN_DECK_Y + 1, 3, IRON_BARS);
        }

        // Where it broke. Rail across the broken bridge end (d = CAVERN_DECK_TO, z = 1..2) to close off the drop.
        fill(level, chunkBounds, xAt(maxX, CAVERN_DECK_TO), CAVERN_DECK_Y + 1, 1,
                xAt(maxX, CAVERN_DECK_TO), CAVERN_DECK_Y + 1, 2, IRON_BARS);
        put(level, chunkBounds, xAt(maxX, CAVERN_DECK_TO + 1), CAVERN_DECK_Y, 1, CRACKED_DEEPSLATE_BRICKS);
        fill(level, chunkBounds, xAt(maxX, CAVERN_DECK_TO + 1), 1, 1,
                xAt(maxX, CAVERN_DECK_TO + 2), 1, 3, CRACKED_DEEPSLATE_BRICKS);
        put(level, chunkBounds, xAt(maxX, CAVERN_DECK_TO + 2), 2, 2, CRACKED_DEEPSLATE_BRICKS);

        // Sculk creeping across the far end of the floor, ragged at its edges. Flat, and laid into the floor
        // course rather than on top of it, so it changes what the room looks like and not how it is walked.
        // A catalyst and nothing else: a shrieker in a room the encounter system garrisons would call a warden
        // into a fight the dungeon already scripted.
        for (int d = maxX - 7; d <= maxX - 1; d++) {
            int x = xAt(maxX, d);
            for (int z = 7; z <= inZ - 2; z++) {
                if (speckle(this.getWorldX(x, z), this.getWorldY(0), this.getWorldZ(x, z)) % 7 < 4) {
                    put(level, chunkBounds, x, 0, z, SCULK);
                }
            }
        }
        put(level, chunkBounds, xAt(maxX, maxX - 4), 1, maxZ / 2, SCULK_CATALYST);

        // Stalactites. Short, sparse, and never long enough to reach into the headroom of the deck below them.
        for (int d = 2; d <= maxX - 1; d++) {
            int x = xAt(maxX, d);
            for (int z = 1; z <= inZ; z++) {
                int roll = speckle(this.getWorldX(x, z), this.getWorldY(maxY), this.getWorldZ(x, z)) % 37;
                if (roll < 3) {
                    fill(level, chunkBounds, x, maxY - 1 - roll, z, x, maxY - 1, z, DRIPSTONE);
                }
            }
        }

        chandelier(level, chunkBounds, xAt(maxX, 4), maxZ / 2, maxY - 1, maxY - 7, HUNG_SOUL_LANTERN);
        put(level, chunkBounds, xAt(maxX, 20), CAVERN_DECK_Y - 1, 2, HUNG_SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, maxX - 1), 3, 6, COBBLED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, maxX - 1), 3, inZ - 5, COBBLED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 8), 4, inZ, COBBLED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 20), 4, inZ, COBBLED_DEEPSLATE, SOUL_LANTERN);
    }

    /** One cell of cave wall, mixed from a position hash so every chunk paints the same rock. */
    private BlockState cavernRock(int x, int y, int z) {
        int roll = speckle(this.getWorldX(x, z), this.getWorldY(y), this.getWorldZ(x, z)) % 16;
        if (roll < 8) {
            return COBBLED_DEEPSLATE;
        }
        if (roll < 12) {
            return DEEPSLATE;
        }
        return roll < 15 ? DRIPSTONE : SCULK;
    }

    /**
     * The same cave rock, for the planes the room shares with the terrain, minus the one block vanilla is
     * still allowed to replace after the room is built.
     * <p>
     * Plain deepslate is in {@code #minecraft:stone_ore_replaceables}, and the ore, dirt, gravel, andesite,
     * granite and diorite blobs of {@code GenerationStep.Decoration#UNDERGROUND_ORES} run after this
     * structure's {@code surface_structures} step. They therefore overwrite a quarter of what the re-facing
     * loop writes, and on the roof plane that is a hole: a gravel blob falls the first time anything updates
     * it, and the water table sitting on the roof pours down the shaft it leaves. The other three rocks in
     * the palette are in no such tag, so what they write is what survives. The roughening inside the room
     * still uses all four, because a blob that eats a cell one step inside the wall changes nothing.
     */
    private BlockState cavernFace(int x, int y, int z) {
        BlockState rock = cavernRock(x, y, z);
        return rock.is(Blocks.DEEPSLATE) ? COBBLED_DEEPSLATE : rock;
    }

    /**
     * A column of rock joining the cavern's floor to its roof, flared at both ends.
     * <p>
     * Two cells square through the middle and four at the flares, so it reads as a stalagmite and a stalactite
     * that met rather than as a pillar somebody built. Takes a depth rather than a local x, so the same column
     * lands in the same part of the room whichever side of the corridor the cavern hangs off.
     */
    private void cavernColumn(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int d, int z) {
        int flareA = xAt(maxX, d - 1);
        int flareB = xAt(maxX, d + 2);
        int shaftA = xAt(maxX, d);
        int shaftB = xAt(maxX, d + 1);
        fill(level, chunkBounds, flareA, 0, z - 1, flareB, 3, z + 2, COBBLED_DEEPSLATE);
        fill(level, chunkBounds, shaftA, 4, z, shaftB, maxY - 4, z + 1, DRIPSTONE);
        fill(level, chunkBounds, flareA, maxY - 3, z - 1, flareB, maxY, z + 2, COBBLED_DEEPSLATE);
    }

    /** Depth the fortress hall's firing step begins at, and how many courses it stands above the floor. */
    private static final int FORTRESS_STEP_FROM = 23;
    private static final int FORTRESS_STEP_Y = 3;

    /** Nearest z of the three-wide stair up onto the step, centred on a 23-wide room. */
    private static final int FORTRESS_STAIR_Z = 10;

    /**
     * The fortress hall: a garrison hall down the middle, and a firing step across the far end.
     * <p>
     * Where the drill hall terraces its sides and the forge divides itself into bays, this room is one open nave
     * with the fight funnelled up it. Four bays of paired piers carry a beam apiece, so the hall is read by its
     * roof rather than by its floor, and the far quarter is raised three courses into a battlemented step that
     * archers hold and the player has to climb - the room's difficulty is in its shape, which is the point of
     * making rooms differ structurally rather than by palette.
     * <p>
     * Nothing touches the depth-0 plane: that is the wall shared with the corridor.
     */
    private void buildFortressHall(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int deep = maxX - 1;
        int inZ = maxZ - 1;

        fill(level, chunkBounds, xAt(maxX, 1), 0, 1, xAt(maxX, deep), 0, inZ, DEEPSLATE_TILES);
        fill(level, chunkBounds, xAt(maxX, 1), 0, 9, xAt(maxX, FORTRESS_STEP_FROM - 1), 0, 13, POLISHED_DEEPSLATE);

        // Four bays of paired piers, each carrying its own transverse beam with the arch sprung inboard of the
        // capitals. The beam stops one course short of the ceiling so the roof reads as coffered.
        for (int d : new int[]{4, 8, 12, 16}) {
            for (int z : new int[]{5, 16}) {
                pier(level, chunkBounds, xAt(maxX, d), z, xAt(maxX, d + 1), z + 1,
                        1, maxY - 3, POLISHED_DEEPSLATE, CHISELED_DEEPSLATE);
            }
            fill(level, chunkBounds, xAt(maxX, d), maxY - 2, 7, xAt(maxX, d + 1), maxY - 2, 15,
                    DEEPSLATE_BRICKS);
            fill(level, chunkBounds, xAt(maxX, d), maxY - 3, 7, xAt(maxX, d + 1), maxY - 3, 7,
                    soffit(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH));
            fill(level, chunkBounds, xAt(maxX, d), maxY - 3, 15, xAt(maxX, d + 1), maxY - 3, 15,
                    soffit(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH));
        }

        // The firing step: the far quarter of the room raised three courses, crenellated along its front edge so
        // what holds it can shoot through the gaps and the player cannot simply walk up to it.
        fill(level, chunkBounds, xAt(maxX, FORTRESS_STEP_FROM), 1, 1, xAt(maxX, deep), FORTRESS_STEP_Y, inZ,
                DEEPSLATE_BRICKS);
        for (int z = 1; z <= inZ; z += 2) {
            if (z >= FORTRESS_STAIR_Z && z <= FORTRESS_STAIR_Z + 2) {
                continue;
            }
            fill(level, chunkBounds, xAt(maxX, FORTRESS_STEP_FROM), FORTRESS_STEP_Y + 1, z,
                    xAt(maxX, FORTRESS_STEP_FROM), FORTRESS_STEP_Y + 2, z, CHISELED_DEEPSLATE);
        }

        // The one way up, in the middle of the crenellation where the merlons are left out. Three treads, half a
        // block of rise apiece, landing flush on the step.
        Direction deeper = this.doorways.contains(Direction.WEST) ? Direction.EAST : Direction.WEST;
        for (int y = 1; y <= FORTRESS_STEP_Y; y++) {
            int d = FORTRESS_STEP_FROM - 1 - FORTRESS_STEP_Y + y;
            // Solid under the tread first, then the tread. The other order would have the bank of the lowest
            // step - whose fill spans nothing - sorted into the floor course and paved over its own stair.
            if (y > 1) {
                fill(level, chunkBounds, xAt(maxX, d), 1, FORTRESS_STAIR_Z,
                        xAt(maxX, d), y - 1, FORTRESS_STAIR_Z + 2, DEEPSLATE_BRICKS);
            }
            fill(level, chunkBounds, xAt(maxX, d), y, FORTRESS_STAIR_Z, xAt(maxX, d), y, FORTRESS_STAIR_Z + 2,
                    stair(Blocks.DEEPSLATE_BRICK_STAIRS, deeper));
        }

        // Armoury, in the side aisles either side of the stair: stores against one wall, racks against the other.
        for (int d = FORTRESS_STEP_FROM - 4; d <= FORTRESS_STEP_FROM - 1; d++) {
            fill(level, chunkBounds, xAt(maxX, d), 1, 1, xAt(maxX, d), 2, 1, BARREL);
            put(level, chunkBounds, xAt(maxX, d), 1, inZ, POLISHED_DEEPSLATE_SLAB);
            fill(level, chunkBounds, xAt(maxX, d), 2, inZ, xAt(maxX, d), 3, inZ, IRON_BARS);
        }
        put(level, chunkBounds, xAt(maxX, FORTRESS_STEP_FROM - 4), 1, 2, WATER_CAULDRON);

        chandelier(level, chunkBounds, xAt(maxX, 6), maxZ / 2, maxY - 1, maxY - 4, HUNG_SOUL_LANTERN);
        chandelier(level, chunkBounds, xAt(maxX, 14), maxZ / 2, maxY - 1, maxY - 4, HUNG_SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, deep), FORTRESS_STEP_Y + 1, 4, CHISELED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, deep), FORTRESS_STEP_Y + 1, inZ - 3, CHISELED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 2), 4, 1, POLISHED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 2), 4, inZ, POLISHED_DEEPSLATE, SOUL_LANTERN);
    }

    /** Geometry of one containment cell: how deep it runs, the z of its glazed front, and its roof course. */
    private static final int WARDEN_CELL_DEPTH = 5;
    private static final int WARDEN_CELL_FRONT = 6;
    private static final int WARDEN_CELL_Y = 5;

    /** Depths the three cells begin at. Six apart, so consecutive cells share a dividing wall. */
    private static final int[] WARDEN_CELLS = {2, 8, 14};

    /** Depth of the gallery's landing, and the deepest tread of the stair down off it. */
    private static final int WARDEN_LANDING = 20;
    private static final int WARDEN_STAIR_TO = 25;

    /**
     * The warden complex: three containment cells with a gallery over them, and the floor going to sculk.
     * <p>
     * The room is two rooms stacked. Along one wall the cells are roofed at head height and their roof is the
     * observation gallery, reached from a stair at the far end, so the player can fight from above or below and
     * the mobs in the open half can be looked down on. Every cell's front is glazed and every cell's doorway is
     * left open: a cell that cannot be walked into is a cell whose contents may as well not exist, and this room
     * is the one that most invites putting something behind glass and forgetting to leave a way in.
     * <p>
     * The gallery and its stair are railed the whole way round. Six blocks is far enough to hurt, and a walkway
     * the room's own architecture invites the player onto has no business being a trapdoor.
     */
    private void buildWardenComplex(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int deep = maxX - 1;
        int inZ = maxZ - 1;

        fill(level, chunkBounds, xAt(maxX, 1), 0, 1, xAt(maxX, deep), 0, inZ, DEEPSLATE_TILES);

        for (int d0 : WARDEN_CELLS) {
            containmentCell(level, chunkBounds, maxX, d0);
        }

        // The gallery: the cells' own roof, carried past the last divider to a landing, and railed along the
        // open edge. The bars at the landing's far corner are what turn the walkway towards its stair instead
        // of letting it run off the end.
        fill(level, chunkBounds, xAt(maxX, WARDEN_LANDING - 1), WARDEN_CELL_Y, 1,
                xAt(maxX, WARDEN_LANDING), WARDEN_CELL_Y, WARDEN_CELL_FRONT, DEEPSLATE_BRICKS);
        for (int d = 1; d <= WARDEN_LANDING; d++) {
            put(level, chunkBounds, xAt(maxX, d), WARDEN_CELL_Y + 1, WARDEN_CELL_FRONT, IRON_BARS);
        }
        fill(level, chunkBounds, xAt(maxX, WARDEN_LANDING), WARDEN_CELL_Y + 1, WARDEN_CELL_FRONT - 2,
                xAt(maxX, WARDEN_LANDING), WARDEN_CELL_Y + 1, WARDEN_CELL_FRONT - 1, IRON_BARS);

        // The stair down off the landing, flanked by a kerb and railed above it. Its top tread's raised half tops
        // out level with the landing and its bottom tread's low half is half a block above the floor, so the
        // whole run is walked in half-block steps at both ends.
        Direction shallower = this.doorways.contains(Direction.WEST) ? Direction.WEST : Direction.EAST;
        for (int d = WARDEN_LANDING + 1; d <= WARDEN_STAIR_TO; d++) {
            int x = xAt(maxX, d);
            int y = WARDEN_STAIR_TO + 1 - d;
            if (y > 1) {
                fill(level, chunkBounds, x, 1, 1, x, y - 1, 3, DEEPSLATE_BRICKS);
            }
            fill(level, chunkBounds, x, y, 1, x, y, 3, stair(Blocks.DEEPSLATE_BRICK_STAIRS, shallower));
            // Keep z = 4 open at the stair foot (d = 22..25) so Survival players can walk onto tread
            // d = 25 (y = 1) and climb to the observation gallery without breaking blocks.
            if (d < 22) {
                fill(level, chunkBounds, x, 1, 4, x, y, 4, DEEPSLATE_BRICKS);
                put(level, chunkBounds, x, y + 1, 4, IRON_BARS);
            }
        }

        // Monoliths, of three different heights and on no grid. The room's masonry is all right angles and its
        // sculk is all edges, so the reinforced blocks are the one thing in it that looks placed rather than
        // built - and they are the only thing in the dungeon the player cannot cut through.
        fill(level, chunkBounds, xAt(maxX, 5), 1, 14, xAt(maxX, 6), 8, 15, REINFORCED_DEEPSLATE);
        fill(level, chunkBounds, xAt(maxX, 12), 1, 17, xAt(maxX, 13), 12, 18, REINFORCED_DEEPSLATE);
        fill(level, chunkBounds, xAt(maxX, 19), 1, 10, xAt(maxX, 20), 6, 11, REINFORCED_DEEPSLATE);

        // Sculk across the open half, laid into the floor course so it is flat underfoot, with a catalyst and two
        // sensors. No shrieker: the room is garrisoned by the encounter system, and a summon the dungeon did not
        // script would arrive in the middle of a fight it was not balanced against.
        for (int d = 6; d <= WARDEN_LANDING - 1; d++) {
            int x = xAt(maxX, d);
            for (int z = 8; z <= inZ - 1; z++) {
                if (speckle(this.getWorldX(x, z), this.getWorldY(0), this.getWorldZ(x, z)) % 7 < 4) {
                    put(level, chunkBounds, x, 0, z, SCULK);
                }
            }
        }
        put(level, chunkBounds, xAt(maxX, 13), 1, 12, SCULK_CATALYST);
        put(level, chunkBounds, xAt(maxX, 9), 1, 10, SCULK_SENSOR);
        put(level, chunkBounds, xAt(maxX, 16), 1, 15, SCULK_SENSOR);

        chandelier(level, chunkBounds, xAt(maxX, 12), 13, maxY - 1, maxY - 5, HUNG_SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 6), 4, inZ, POLISHED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 18), 4, inZ, POLISHED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 5), WARDEN_CELL_Y + 1, 1, POLISHED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, xAt(maxX, 15), WARDEN_CELL_Y + 1, 1, POLISHED_DEEPSLATE, SOUL_LANTERN);
    }

    /**
     * One containment cell of the warden complex, with its front glazed and its doorway left open.
     * <p>
     * The opening is cut after the glass goes in rather than by skipping cells while filling, so the front is one
     * unbroken plane with a hole in it and the hole cannot drift out of the wall it belongs to. The roof is the
     * cell's own ceiling and the gallery's deck at once, which is why it is a solid course rather than a slab.
     */
    private void containmentCell(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int d0) {
        int front = xAt(maxX, d0);
        int back = xAt(maxX, d0 + WARDEN_CELL_DEPTH - 1);

        fill(level, chunkBounds, xAt(maxX, d0 - 1), 1, 1, xAt(maxX, d0 - 1), WARDEN_CELL_Y, WARDEN_CELL_FRONT,
                POLISHED_DEEPSLATE);
        fill(level, chunkBounds, xAt(maxX, d0 + WARDEN_CELL_DEPTH), 1, 1,
                xAt(maxX, d0 + WARDEN_CELL_DEPTH), WARDEN_CELL_Y, WARDEN_CELL_FRONT, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, front, WARDEN_CELL_Y, 1, back, WARDEN_CELL_Y, WARDEN_CELL_FRONT, DEEPSLATE_BRICKS);

        fill(level, chunkBounds, front, 1, WARDEN_CELL_FRONT, back, WARDEN_CELL_Y - 1, WARDEN_CELL_FRONT,
                TINTED_GLASS);
        clear(level, chunkBounds, xAt(maxX, d0 + 1), 1, WARDEN_CELL_FRONT, xAt(maxX, d0 + 2), 3,
                WARDEN_CELL_FRONT);

        fill(level, chunkBounds, front, 0, 1, back, 0, WARDEN_CELL_FRONT - 1, SCULK);
        fill(level, chunkBounds, xAt(maxX, d0 + 3), WARDEN_CELL_Y - 2, 3,
                xAt(maxX, d0 + 3), WARDEN_CELL_Y - 1, 3, CHAIN);
        put(level, chunkBounds, xAt(maxX, d0 + 1), WARDEN_CELL_Y - 1, 4, HUNG_SOUL_LANTERN);
    }

    /**
     * The safe room: the one room underground that is lit, boarded out and empty.
     * <p>
     * Everything about it is chosen to be readable from the doorway before the player commits to walking in -
     * planks instead of deepslate, four lanterns instead of one, beds, and no encounter. It is deliberately the
     * only room in the dungeon that is not a fight, which is why {@code isCombatRoom} excludes it and why
     * nothing here spawns, seals or counts.
     * <p>
     * Its supply cache is the only chest the dungeon generates. Room rewards are paid at runtime when a room is
     * cleared, so a chest that exists before the fight has to be provisions rather than a prize.
     */
    private void buildSafeRoom(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int deep = maxX - 1;
        int inZ = maxZ - 1;

        fill(level, chunkBounds, xAt(maxX, 1), 0, 1, xAt(maxX, deep), 0, inZ, SPRUCE_PLANKS);
        fill(level, chunkBounds, xAt(maxX, 1), maxY, 1, xAt(maxX, deep), maxY, inZ, SPRUCE_PLANKS);

        // Boarding round the three walls the room owns. The door wall is left in deepslate: it is shared with
        // the corridor, and it is also the last stone the player sees before the room turns to wood.
        for (int d = 1; d <= maxX; d++) {
            int x = xAt(maxX, d);
            fill(level, chunkBounds, x, 1, 0, x, 3, 0, STRIPPED_SPRUCE_WOOD);
            fill(level, chunkBounds, x, 1, maxZ, x, 3, maxZ, STRIPPED_SPRUCE_WOOD);
        }
        fill(level, chunkBounds, xAt(maxX, maxX), 1, 0, xAt(maxX, maxX), 3, maxZ, STRIPPED_SPRUCE_WOOD);

        // Posts in the corners and beams across the ceiling, so the room reads as shored up rather than dressed.
        for (int z : new int[]{1, inZ}) {
            fill(level, chunkBounds, xAt(maxX, 1), 1, z, xAt(maxX, 1), maxY - 1, z, SPRUCE_LOG);
            fill(level, chunkBounds, xAt(maxX, deep), 1, z, xAt(maxX, deep), maxY - 1, z, SPRUCE_LOG);
        }
        for (int d : new int[]{5, 10, 15}) {
            fill(level, chunkBounds, xAt(maxX, d), maxY - 1, 1, xAt(maxX, d), maxY - 1, inZ,
                    STRIPPED_SPRUCE_WOOD);
        }

        // Four beds with their heads to the far wall, leaving the middle of that wall as a way through to it.
        Direction deeper = this.doorways.contains(Direction.WEST) ? Direction.EAST : Direction.WEST;
        for (int z : new int[]{3, 6, 12, 15}) {
            placeBed(level, chunkBounds, xAt(maxX, deep - 1), 1, z, deeper);
        }

        // Stores along the near wall, where they are the first thing in reach of the door.
        fill(level, chunkBounds, xAt(maxX, 2), 1, 1, xAt(maxX, 3), 1, 1, BARREL);
        put(level, chunkBounds, xAt(maxX, 4), 1, 1, CRAFTING_TABLE);
        put(level, chunkBounds, xAt(maxX, 5), 1, 1, WATER_CAULDRON);
        put(level, chunkBounds, xAt(maxX, 4), 1, inZ, CARTOGRAPHY_TABLE);

        // A lamp on a post in the middle, and four hung from the boards. Bright, and bright on purpose: the room
        // is meant to be recognisable as safe from the corridor without the player having to test it.
        fill(level, chunkBounds, xAt(maxX, 10), 1, 9, xAt(maxX, 10), 2, 9, SPRUCE_LOG);
        put(level, chunkBounds, xAt(maxX, 10), 3, 9, LANTERN);
        put(level, chunkBounds, xAt(maxX, 3), maxY - 1, 5, HUNG_LANTERN);
        put(level, chunkBounds, xAt(maxX, 8), maxY - 1, 13, HUNG_LANTERN);
        put(level, chunkBounds, xAt(maxX, 13), maxY - 1, 5, HUNG_LANTERN);
        put(level, chunkBounds, xAt(maxX, 18), maxY - 1, 13, HUNG_LANTERN);
    }

    /** Local z of the two faces of the Final Gate's seal. Three courses thick, in the middle of the room. */
    private static final int FINAL_GATE_DOOR_FROM = 6;
    private static final int FINAL_GATE_DOOR_TO = 8;

    /**
     * The Final Gate: an antechamber, a sealed wall of reinforced deepslate, and a vestibule beyond it.
     * <p>
     * The seal fills the room's whole cross-section rather than just the archway, so there is nothing to squeeze
     * past and no question about whether the way on is open. It sits three courses inside the room in both
     * directions, which keeps it clear of the two planes this room shares with its neighbours - a progression
     * seal written into a shared plane would be at the mercy of which structure start ran last.
     * <p>
     * Its extent comes from {@link #finalGateDoor}, the same method the boss controller opens it by, so the
     * blocks that get placed and the blocks that get removed cannot drift apart.
     */
    private void buildFinalGate(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;

        fill(level, chunkBounds, 1, 0, 1, inX, 0, inZ, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, 6, 0, 1, 18, 0, inZ, DEEPSLATE_TILES);

        BoundingBox door = finalGateDoor(this.boundingBox);
        fill(level, chunkBounds,
                door.minX() - this.boundingBox.minX(), door.minY() - this.boundingBox.minY(),
                door.minZ() - this.boundingBox.minZ(),
                door.maxX() - this.boundingBox.minX(), door.maxY() - this.boundingBox.minY(),
                door.maxZ() - this.boundingBox.minZ(), REINFORCED_DEEPSLATE);

        // The frame, in relief on the face of the seal: pilasters into the corners the passage does not use, a
        // lintel across the top, and braziers where a door this size would have them.
        for (int x : new int[]{1, maxX - 3}) {
            fill(level, chunkBounds, x, 1, FINAL_GATE_DOOR_FROM - 1, x + 2, maxY - 3,
                    FINAL_GATE_DOOR_FROM - 1, POLISHED_DEEPSLATE);
            fill(level, chunkBounds, x, maxY - 2, FINAL_GATE_DOOR_FROM - 1, x + 2, maxY - 2,
                    FINAL_GATE_DOOR_FROM - 1, CHISELED_DEEPSLATE);
        }
        fill(level, chunkBounds, 1, maxY - 1, FINAL_GATE_DOOR_FROM - 1, inX, maxY - 1,
                FINAL_GATE_DOOR_FROM - 1, CHISELED_DEEPSLATE);
        sconce(level, chunkBounds, 4, 4, FINAL_GATE_DOOR_FROM - 1, CHISELED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, maxX - 4, 4, FINAL_GATE_DOOR_FROM - 1, CHISELED_DEEPSLATE, SOUL_LANTERN);

        // Sculk creeping out from under the seal. The arena below is where it comes from, so it thins with
        // distance from the door rather than being scattered evenly.
        for (int z = 1; z <= FINAL_GATE_DOOR_FROM - 1; z++) {
            int reach = FINAL_GATE_DOOR_FROM - z;
            for (int x = 1; x <= inX; x++) {
                if (speckle(this.getWorldX(x, z), this.getWorldY(0), this.getWorldZ(x, z)) % 8 < reach) {
                    put(level, chunkBounds, x, 0, z, SCULK);
                }
            }
        }

        // The vestibule on the far side, and the two walls of the antechamber.
        sconce(level, chunkBounds, 1, 4, 3, CHISELED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, inX, 4, 3, CHISELED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, 1, 4, FINAL_GATE_DOOR_TO + 3, CHISELED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, inX, 4, FINAL_GATE_DOOR_TO + 3, CHISELED_DEEPSLATE, SOUL_LANTERN);
        chandelier(level, chunkBounds, maxX / 2, 3, maxY - 1, maxY - 5, HUNG_SOUL_LANTERN);
        chandelier(level, chunkBounds, maxX / 2, FINAL_GATE_DOOR_TO + 3, maxY - 1, maxY - 5, HUNG_SOUL_LANTERN);
    }

    /**
     * The volume the Final Gate's seal occupies, in world coordinates, given the gate room's own bounding box.
     * <p>
     * Public because opening the gate is a progression event and happens far from worldgen:
     * {@code WardenDepthsCombatTracker} clears exactly this box when the last combat room falls. Derived from
     * the room's box rather than stored, so a saved dungeon and a freshly planned one agree.
     */
    public static BoundingBox finalGateDoor(BoundingBox gateBox) {
        return new BoundingBox(
                gateBox.minX() + 1, gateBox.minY() + 1, gateBox.minZ() + FINAL_GATE_DOOR_FROM,
                gateBox.maxX() - 1, gateBox.maxY() - 1, gateBox.minZ() + FINAL_GATE_DOOR_TO);
    }

    /** Local y of the balcony deck. Equal to the drop, so the deck meets the gate's threshold exactly. */
    private static final int ARENA_BALCONY_Y = WardenDepthTier.ARENA_DROP;
    /** Last local z of the balcony deck. The ceremonial stair starts on the next row. */
    private static final int ARENA_BALCONY_TO = 8;
    private static final int ARENA_STAIR_WEST = 53;
    private static final int ARENA_STAIR_EAST = 77;
    private static final int ARENA_DAIS_FROM = 122;
    private static final int ARENA_DAIS_TO = 127;
    /** Local y the reward stands on: the dais is solid through y = ARENA_DAIS_Y - 1. */
    private static final int ARENA_DAIS_Y = 3;
    /** Local x/z of the arena's centre, and of the boss. */
    private static final int ARENA_CENTRE = 65;

    /**
     * The final chamber: a hundred and thirty blocks square, entered from a balcony thirty blocks up, with a
     * ceremonial stair down to the arena floor and the reward dais at the far end.
     * <p>
     * Everything the room adds is at its edges. The fight needs an unobstructed floor - a godlike boss in a
     * pillared hall is a boss fought through pillars - so the four piers stand outside the fighting ring, the
     * stair's mass is packed into the north end, and the centre is left as bare floor with nothing on it but
     * inlay. The two rings in the floor are decoration that cannot be tripped over: they are laid in the floor
     * course, flush with everything around them.
     * <p>
     * The balcony hangs over solid masonry rather than over air, and every walkable edge thirty blocks up is
     * kerbed and railed. The player arrives here at the end of a long dungeon; the architecture may not be what
     * kills them.
     */
    private void buildAbyssalArena(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int inX = maxX - 1;
        int inZ = maxZ - 1;

        fill(level, chunkBounds, 1, 0, 1, inX, 0, inZ, DEEPSLATE_TILES);

        // Two rings around the boss, laid in the floor course.
        for (int x = ARENA_CENTRE - 22; x <= ARENA_CENTRE + 22; x++) {
            for (int z = ARENA_CENTRE - 22; z <= ARENA_CENTRE + 22; z++) {
                int dx = x - ARENA_CENTRE;
                int dz = z - ARENA_CENTRE;
                int r2 = dx * dx + dz * dz;
                if ((r2 >= 324 && r2 <= 400) || (r2 >= 64 && r2 <= 81)) {
                    put(level, chunkBounds, x, 0, z, POLISHED_DEEPSLATE);
                }
            }
        }

        // Sculk, kept to the outer ring. It is what the chamber is infested with, not what it is floored in.
        // The clean square scales with the room: it keeps the same share of the floor it held at 101 wide.
        for (int x = 1; x <= inX; x++) {
            for (int z = 1; z <= inZ; z++) {
                if (Math.abs(x - ARENA_CENTRE) <= 45 && Math.abs(z - ARENA_CENTRE) <= 45) {
                    continue;
                }
                if (speckle(this.getWorldX(x, z), this.getWorldY(0), this.getWorldZ(x, z)) % 9 < 3) {
                    put(level, chunkBounds, x, 0, z, SCULK);
                }
            }
        }

        int westRail = ARENA_STAIR_WEST - 1;
        int eastRail = ARENA_STAIR_EAST + 1;

        // The balcony, on solid masonry. Nothing thirty blocks above the floor is cantilevered over air, and
        // its two open edges get a kerb the player stands beside and bars above that.
        fill(level, chunkBounds, westRail, 1, 1, eastRail, ARENA_BALCONY_Y - 1, ARENA_BALCONY_TO,
                DEEPSLATE_BRICKS);
        fill(level, chunkBounds, westRail, ARENA_BALCONY_Y, 1, eastRail, ARENA_BALCONY_Y, ARENA_BALCONY_TO,
                DEEPSLATE_TILES);
        for (int x : new int[]{westRail, eastRail}) {
            fill(level, chunkBounds, x, ARENA_BALCONY_Y + 1, 1, x, ARENA_BALCONY_Y + 1, ARENA_BALCONY_TO,
                    POLISHED_DEEPSLATE);
            fill(level, chunkBounds, x, ARENA_BALCONY_Y + 2, 1, x, ARENA_BALCONY_Y + 2, ARENA_BALCONY_TO,
                    IRON_BARS);
        }
        sconce(level, chunkBounds, westRail + 1, ARENA_BALCONY_Y + 1, 2, CHISELED_DEEPSLATE, SOUL_LANTERN);
        sconce(level, chunkBounds, eastRail - 1, ARENA_BALCONY_Y + 1, 2, CHISELED_DEEPSLATE, SOUL_LANTERN);

        // The ceremonial stair. One tread per row, each a cell lower than the last, so the flight steps half a
        // block at a time and is walkable in both directions; the bottom tread's cell is the floor's own
        // walking course, so it lands flush. Solid under each tread before the tread, never after.
        // The ceremonial stair starts at k = 0 flush with the balcony deck so there is no 1-block step drop.
        for (int k = 0; k < ARENA_BALCONY_Y; k++) {
            int y = ARENA_BALCONY_Y - k;
            int z = ARENA_BALCONY_TO + k;
            if (y > 1) {
                fill(level, chunkBounds, ARENA_STAIR_WEST, 1, z, ARENA_STAIR_EAST, y - 1, z, DEEPSLATE_BRICKS);
            }
            fill(level, chunkBounds, ARENA_STAIR_WEST, y, z, ARENA_STAIR_EAST, y, z,
                    stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.NORTH));
            if (k > 0) {
                for (int x : new int[]{westRail, eastRail}) {
                    fill(level, chunkBounds, x, 1, z, x, y, z, DEEPSLATE_BRICKS);
                    put(level, chunkBounds, x, y + 1, z, IRON_BARS);
                }
                if (k % 6 == 0) {
                    sconce(level, chunkBounds, westRail, y + 2, z, CHISELED_DEEPSLATE, SOUL_LANTERN);
                    sconce(level, chunkBounds, eastRail, y + 2, z, CHISELED_DEEPSLATE, SOUL_LANTERN);
                }
            }
        }

        // Four piers, all four outside the fighting ring, each the same distance from the arena's centre
        // they stood at before the chamber was widened.
        arenaPillar(level, chunkBounds, maxY, 29, 65);
        arenaPillar(level, chunkBounds, maxY, 29, 91);
        arenaPillar(level, chunkBounds, maxY, 97, 65);
        arenaPillar(level, chunkBounds, maxY, 97, 91);

        // Wall brackets, and chains carrying light down out of a ceiling forty-eight blocks up. The run
        // stops three short of the corner, so it stretches with the room instead of bunching at one end.
        for (int t = 12; t <= inZ - 3; t += 12) {
            sconce(level, chunkBounds, 1, 5, t, CHISELED_DEEPSLATE, SOUL_LANTERN);
            sconce(level, chunkBounds, inX, 5, t, CHISELED_DEEPSLATE, SOUL_LANTERN);
            sconce(level, chunkBounds, t, 5, inZ, CHISELED_DEEPSLATE, SOUL_LANTERN);
        }
        chandelier(level, chunkBounds, 45, 60, maxY - 1, maxY - 12, HUNG_SOUL_LANTERN);
        chandelier(level, chunkBounds, 85, 60, maxY - 1, maxY - 12, HUNG_SOUL_LANTERN);
        chandelier(level, chunkBounds, 45, 95, maxY - 1, maxY - 12, HUNG_SOUL_LANTERN);
        chandelier(level, chunkBounds, 85, 95, maxY - 1, maxY - 12, HUNG_SOUL_LANTERN);

        // The dais, and the two treads up onto it. The reward stands on top of it at runtime, once the boss is
        // down: see finalRewardPos, which is the one place that position is written.
        fill(level, chunkBounds, ARENA_CENTRE - 6, 1, ARENA_DAIS_FROM, ARENA_CENTRE + 6, ARENA_DAIS_Y - 1,
                ARENA_DAIS_TO, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, ARENA_CENTRE - 4, 1, ARENA_DAIS_FROM - 2, ARENA_CENTRE + 4, 1,
                ARENA_DAIS_FROM - 2, stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH));
        fill(level, chunkBounds, ARENA_CENTRE - 4, 1, ARENA_DAIS_FROM - 1, ARENA_CENTRE + 4, 1,
                ARENA_DAIS_FROM - 1, DEEPSLATE_BRICKS);
        fill(level, chunkBounds, ARENA_CENTRE - 4, 2, ARENA_DAIS_FROM - 1, ARENA_CENTRE + 4, 2,
                ARENA_DAIS_FROM - 1, stair(Blocks.DEEPSLATE_BRICK_STAIRS, Direction.SOUTH));
        fill(level, chunkBounds, ARENA_CENTRE - 6, ARENA_DAIS_Y, ARENA_DAIS_TO, ARENA_CENTRE + 6,
                ARENA_DAIS_Y + 6, ARENA_DAIS_TO, CHISELED_DEEPSLATE);
        fill(level, chunkBounds, ARENA_CENTRE - 2, ARENA_DAIS_Y + 1, ARENA_DAIS_TO, ARENA_CENTRE + 2,
                ARENA_DAIS_Y + 4, ARENA_DAIS_TO, REINFORCED_DEEPSLATE);
        for (int x : new int[]{ARENA_CENTRE - 6, ARENA_CENTRE + 6}) {
            put(level, chunkBounds, x, ARENA_DAIS_Y, ARENA_DAIS_FROM, SOUL_LANTERN);
            put(level, chunkBounds, x, ARENA_DAIS_Y, ARENA_DAIS_TO - 1, SOUL_LANTERN);
        }
    }

    /**
     * One of the arena's piers: a five-by-five shaft on a spread base, capped under the ceiling.
     * <p>
     * The base is a course wider than the shaft and carries a lantern at each corner, so a pier reads as
     * something the room was built with rather than a block extruded out of the floor.
     */
    private void arenaPillar(WorldGenLevel level, BoundingBox chunkBounds, int maxY, int x0, int z0) {
        int x1 = x0 + 4;
        int z1 = z0 + 4;
        pier(level, chunkBounds, x0, z0, x1, z1, 1, maxY - 1, POLISHED_DEEPSLATE, CHISELED_DEEPSLATE);
        fill(level, chunkBounds, x0 - 1, 1, z0 - 1, x1 + 1, 2, z1 + 1, POLISHED_DEEPSLATE);
        fill(level, chunkBounds, x0 - 1, maxY - 3, z0 - 1, x1 + 1, maxY - 2, z1 + 1, CHISELED_DEEPSLATE);
        put(level, chunkBounds, x0 - 1, 3, z0 - 1, SOUL_LANTERN);
        put(level, chunkBounds, x1 + 1, 3, z0 - 1, SOUL_LANTERN);
        put(level, chunkBounds, x0 - 1, 3, z1 + 1, SOUL_LANTERN);
        put(level, chunkBounds, x1 + 1, 3, z1 + 1, SOUL_LANTERN);
    }

    /**
     * Where the final boss stands, in world coordinates, given the final chamber's own bounding box.
     * <p>
     * The centre of the arena, on the floor's walking course. Public for the same reason
     * {@link #finalGateDoor} is: the boss is summoned by progression logic, not by worldgen, and the two must
     * mean the same spot. The rings in the floor are laid around it and the piers stand well outside it, so the
     * column above this position is clear.
     */
    public static BlockPos finalBossSpawn(BoundingBox arenaBox) {
        return new BlockPos(arenaBox.minX() + ARENA_CENTRE, arenaBox.minY() + 1, arenaBox.minZ() + ARENA_CENTRE);
    }

    /**
     * Where the final reward is placed once the boss is down, in world coordinates.
     * <p>
     * On top of the dais at the far end of the arena, in front of its reredos: a spot the player has to cross
     * the arena to reach, on a surface that is solid in worldgen and reachable by two treads from the floor.
     */
    public static BlockPos finalRewardPos(BoundingBox arenaBox) {
        return new BlockPos(arenaBox.minX() + ARENA_CENTRE, arenaBox.minY() + ARENA_DAIS_Y,
                arenaBox.minZ() + (ARENA_DAIS_FROM + ARENA_DAIS_TO) / 2);
    }

    /**
     * Cuts the opening this room shares with the room on {@code side}.
     * <p>
     * Purely subtractive, and that is deliberate. The wall being cut is the one plane two rooms own jointly, and
     * they belong to different structure starts, so which of them writes it last is undefined. Both sides carve
     * - if only one did, the other's shell would fill the hole back in half the time - which means both have to
     * arrive at the same opening from their own side. Everything the size is derived from is symmetric: whether
     * both rooms {@link WardenRoomType#opensWide open wide}, and the two rooms' spans. Nothing decorative is
     * ever placed in this plane, because a frame would have to agree block for block across the seam as well.
     * <p>
     * {@code base} is the local height the opening's threshold sits at, which is zero everywhere except the two
     * rooms that hang below the floor they are entered from.
     */
    private void carveDoorway(WorldGenLevel level, BoundingBox chunkBounds, Direction side,
                              int maxX, int maxZ, int base) {
        boolean alongZ = side == Direction.EAST || side == Direction.WEST;
        int worldCentre = alongZ
                ? (this.boundingBox.minZ() + this.boundingBox.maxZ()) / 2
                : (this.boundingBox.minX() + this.boundingBox.maxX()) / 2;

        WardenDepthsLayout.Room neighbour = neighbourAcross(side, worldCentre);
        boolean archway = this.roomType.opensWide()
                && (neighbour == null || neighbour.type().opensWide());

        int half = archway ? SPINE_WIDTH / 2 : DOOR_HALF_WIDTH;
        int height = archway ? SPINE_HEIGHT : DOOR_HEIGHT;
        half = Math.min(half, widest(this.boundingBox, alongZ));
        height = Math.min(height, this.boundingBox.getYSpan() - 2);
        if (neighbour != null) {
            half = Math.min(half, widest(neighbour.bounds(), alongZ));
            height = Math.min(height, neighbour.bounds().getYSpan() - 2);
        }

        int centre = alongZ
                ? worldCentre - this.boundingBox.minZ()
                : worldCentre - this.boundingBox.minX();
        if (alongZ) {
            int x = side == Direction.EAST ? maxX : 0;
            clear(level, chunkBounds, x, base + 1, centre - half, x, base + height, centre + half);
        } else {
            int z = side == Direction.SOUTH ? maxZ : 0;
            clear(level, chunkBounds, centre - half, base + 1, z, centre + half, base + height, z);
        }
    }

    /** Half-width of the widest opening {@code box} can hold: its interior, less a block of jamb each side. */
    private static int widest(BoundingBox box, boolean alongZ) {
        return ((alongZ ? box.getZSpan() : box.getXSpan()) - 1) / 2 - 1;
    }

    /**
     * Local height of the threshold of the doorway on {@code side}.
     * <p>
     * Mirrors the drop {@code WardenDepthsGenerator} hangs those two rooms by, so a room entered from a floor
     * above its own puts its doorway back at the height that floor is at. Getting this wrong does not merely
     * misplace a hole: the two sides of a seam would cut the shared wall at different heights and the wall
     * would end up with whichever hole was written last.
     */
    private int doorwayBase(Direction side) {
        if (this.roomType == WardenRoomType.DESCENT && side == Direction.NORTH) {
            return WardenDepthTier.SURFACE_DROP;
        }
        if (this.roomType == WardenRoomType.FINAL_BOSS_CHAMBER && side == Direction.NORTH) {
            return WardenDepthTier.ARENA_DROP;
        }
        return 0;
    }

    /**
     * The safe room's supply cache - the only chest worldgen places anywhere in the dungeon.
     * <p>
     * Every other chest in the Warden Depths is a reward, and a reward is paid when a room is cleared or a boss
     * falls, so it is placed at runtime and not here. A chest that exists before its fight does is provisions,
     * which is why this one is in the safe room and draws from the common table however deep the safe room
     * happened to be rolled: depth is not something the player has earned yet by walking to it.
     * <p>
     * Seeded from {@link WardenLootTables#rewardRandom}, off the room's own corner, rather than from the source
     * {@code postProcess} was handed. That source differs either side of a chunk border, and the safe room
     * straddles one on most seeds.
     */
    private void placeSupplyCache(WorldGenLevel level, BoundingBox chunkBounds, int maxX) {
        if (this.roomType != WardenRoomType.SAFE_ROOM) {
            return;
        }
        this.createChest(level, chunkBounds, WardenLootTables.rewardRandom(this.boundingBox),
                xAt(maxX, 7), 1, 1, WardenLootTables.COMMON);
    }
}
