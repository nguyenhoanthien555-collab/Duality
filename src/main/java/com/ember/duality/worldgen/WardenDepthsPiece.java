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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.EnumSet;

/**
 * Builds handcrafted-quality medieval fortress and deep subterranean containment complex rooms
 * into the world. Safe for asynchronous worldgen threads, fully deterministic from world seed.
 */
public class WardenDepthsPiece extends StructurePiece {

    private static final String TAG_ROOM_TYPE = "RoomType";
    private static final String TAG_TIER = "Tier";
    private static final String TAG_DOORWAYS = "Doorways";
    private static final String TAG_EXIT = "Exit";

    // Palette Definitions
    private static final BlockState STONE_BRICKS = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState CRACKED_STONE_BRICKS = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
    private static final BlockState MOSSY_STONE_BRICKS = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
    private static final BlockState COBBLESTONE = Blocks.COBBLESTONE.defaultBlockState();
    private static final BlockState DEEPSLATE_BRICKS = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
    private static final BlockState DEEPSLATE_TILES = Blocks.DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState POLISHED_DEEPSLATE = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState REINFORCED_DEEPSLATE = Blocks.REINFORCED_DEEPSLATE.defaultBlockState();
    private static final BlockState SCULK = Blocks.SCULK.defaultBlockState();
    private static final BlockState SCULK_CATALYST = Blocks.SCULK_CATALYST.defaultBlockState();
    private static final BlockState SCULK_SENSOR = Blocks.SCULK_SENSOR.defaultBlockState();
    private static final BlockState SCULK_VEIN = Blocks.SCULK_VEIN.defaultBlockState();
    private static final BlockState DARK_OAK_PLANKS = Blocks.DARK_OAK_PLANKS.defaultBlockState();
    private static final BlockState SPRUCE_LOG = Blocks.SPRUCE_LOG.defaultBlockState();
    private static final BlockState SPRUCE_PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState();
    private static final BlockState SPRUCE_SLAB = Blocks.SPRUCE_SLAB.defaultBlockState();
    private static final BlockState BOOKSHELF = Blocks.BOOKSHELF.defaultBlockState();
    private static final BlockState IRON_BARS = Blocks.IRON_BARS.defaultBlockState();
    private static final BlockState CHAIN = Blocks.CHAIN.defaultBlockState();
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();
    private static final BlockState SOUL_LANTERN = Blocks.SOUL_LANTERN.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState LAVA = Blocks.LAVA.defaultBlockState();
    private static final BlockState SPAWNER = Blocks.SPAWNER.defaultBlockState();
    private static final BlockState CHEST = Blocks.CHEST.defaultBlockState();
    private static final BlockState BARREL = Blocks.BARREL.defaultBlockState();
    private static final BlockState COBWEB = Blocks.COBWEB.defaultBlockState();
    private static final BlockState TINTED_GLASS = Blocks.TINTED_GLASS.defaultBlockState();
    private static final BlockState REDSTONE_LAMP = Blocks.REDSTONE_LAMP.defaultBlockState();
    private static final BlockState INTERIOR = Blocks.CAVE_AIR.defaultBlockState();

    private static final int DOOR_HALF_WIDTH = 1;
    private static final int DOOR_HEIGHT = 3;
    private static final int CHEST_INSET = 2;
    private static final int ARENA_PAD_RADIUS = 3;

    private final WardenRoomType roomType;
    private final WardenDepthTier tier;
    private final EnumSet<Direction> doorways;
    private final Direction exit;

    public WardenDepthsPiece(int genDepth, WardenDepthsLayout.Room room) {
        super(ModStructurePieces.WARDEN_DEPTHS_ROOM.get(), genDepth, room.bounds());
        this.setOrientation(Direction.NORTH);
        this.roomType = room.type();
        this.tier = room.tier();
        this.exit = room.exit();
        this.doorways = EnumSet.noneOf(Direction.class);
        this.doorways.addAll(room.doorways());
    }

    public WardenDepthsPiece(CompoundTag tag) {
        super(ModStructurePieces.WARDEN_DEPTHS_ROOM.get(), tag);
        this.setOrientation(Direction.NORTH);
        this.roomType = WardenRoomType.byName(tag.getString(TAG_ROOM_TYPE));
        this.tier = WardenDepthTier.byName(tag.getString(TAG_TIER));
        this.exit = tag.contains(TAG_EXIT, Tag.TAG_STRING) ? Direction.byName(tag.getString(TAG_EXIT)) : null;
        this.doorways = EnumSet.noneOf(Direction.class);

        ListTag saved = tag.getList(TAG_DOORWAYS, Tag.TAG_STRING);
        for (int i = 0; i < saved.size(); i++) {
            Direction direction = Direction.byName(saved.getString(i));
            if (direction != null) {
                this.doorways.add(direction);
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString(TAG_ROOM_TYPE, this.roomType.getSerializedName());
        tag.putString(TAG_TIER, this.tier.getSerializedName());

        if (this.exit != null) {
            tag.putString(TAG_EXIT, this.exit.getName());
        }

        ListTag saved = new ListTag();
        for (Direction direction : this.doorways) {
            saved.add(StringTag.valueOf(direction.getName()));
        }
        tag.put(TAG_DOORWAYS, saved);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                           RandomSource random, BoundingBox chunkBounds, ChunkPos chunkPos, BlockPos anchor) {
        int maxX = this.boundingBox.getXSpan() - 1;
        int maxY = this.boundingBox.getYSpan() - 1;
        int maxZ = this.boundingBox.getZSpan() - 1;

        BlockState wallBlock = isSurfaceType() ? STONE_BRICKS : DEEPSLATE_BRICKS;

        // Outer shell
        this.generateBox(level, chunkBounds, 0, 0, 0, maxX, maxY, maxZ, wallBlock, INTERIOR, false);

        // Room specific architecture
        switch (this.roomType) {
            case START, SURFACE_KEEP -> buildSurfaceKeep(level, chunkBounds, random, maxX, maxY, maxZ);
            case SURFACE_WEST_WING -> buildWestWing(level, chunkBounds, random, maxX, maxY, maxZ);
            case SURFACE_EAST_WING -> buildEastWing(level, chunkBounds, random, maxX, maxY, maxZ);
            case SURFACE_TOWER -> buildTower(level, chunkBounds, random, maxX, maxY, maxZ);
            case SURFACE_GATEHOUSE -> buildGatehouse(level, chunkBounds, maxX, maxY, maxZ);
            case SURFACE_COURTYARD -> buildCourtyard(level, chunkBounds, random, maxX, maxY, maxZ);
            case BASEMENT_HALL -> buildBasementHall(level, chunkBounds, random, maxX, maxY, maxZ);
            case CRYPT_HALL -> buildCryptHall(level, chunkBounds, random, maxX, maxY, maxZ);
            case FORTRESS_HALL -> buildFortressHall(level, chunkBounds, random, maxX, maxY, maxZ);
            case CAVERN_CHASM -> buildCavernChasm(level, chunkBounds, random, maxX, maxY, maxZ);
            case WARDEN_COMPLEX -> buildWardenComplex(level, chunkBounds, random, maxX, maxY, maxZ);
            case BOSS, ABYSSAL_ARENA -> buildAbyssalArena(level, chunkBounds, maxX, maxY, maxZ);
            case DESCENT -> buildRamp(level, chunkBounds, maxX, maxZ);
            default -> decorateDefaultRoom(level, chunkBounds, random, maxX, maxZ);
        }

        // Carve doorways
        for (Direction doorway : this.doorways) {
            carveDoorway(level, chunkBounds, doorway, maxX, maxZ, doorwayBase(doorway));
        }

        // Place rewards
        placeReward(level, chunkBounds, maxX, maxZ);
    }

    public WardenRoomType roomType() {
        return this.roomType;
    }

    public WardenDepthTier tier() {
        return this.tier;
    }

    private boolean isSurfaceType() {
        return this.tier == WardenDepthTier.ENTRANCE ||
               this.roomType == WardenRoomType.START ||
               this.roomType == WardenRoomType.SURFACE_KEEP ||
               this.roomType == WardenRoomType.SURFACE_WEST_WING ||
               this.roomType == WardenRoomType.SURFACE_EAST_WING ||
               this.roomType == WardenRoomType.SURFACE_TOWER ||
               this.roomType == WardenRoomType.SURFACE_GATEHOUSE ||
               this.roomType == WardenRoomType.SURFACE_COURTYARD;
    }

    private void buildSurfaceKeep(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Floor foundation
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, COBBLESTONE, COBBLESTONE, false);
        
        int cx = maxX / 2;
        int cz = maxZ / 2;

        // Ground Floor: Great Hall Pillars
        for (int py = 1; py < maxY; py++) {
            this.placeBlock(level, POLISHED_DEEPSLATE, cx - 4, py, cz - 4, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, cx + 4, py, cz - 4, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, cx - 4, py, cz + 4, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, cx + 4, py, cz + 4, chunkBounds);
        }

        // Long Great Hall Dining Table & Benches
        for (int tx = cx - 3; tx <= cx + 3; tx++) {
            this.placeBlock(level, SPRUCE_SLAB, tx, 1, cz, chunkBounds);
            this.placeBlock(level, SPRUCE_PLANKS, tx, 1, cz - 1, chunkBounds);
            this.placeBlock(level, SPRUCE_PLANKS, tx, 1, cz + 1, chunkBounds);
        }

        // Great Hall Fireplace at Head
        this.generateBox(level, chunkBounds, cx - 2, 1, maxZ - 2, cx + 2, 4, maxZ - 1, MOSSY_STONE_BRICKS, Blocks.CAMPFIRE.defaultBlockState(), false);
        this.placeBlock(level, CHAIN, cx, maxY - 1, cz, chunkBounds);
        this.placeBlock(level, LANTERN, cx, maxY - 2, cz, chunkBounds);

        // Second Floor: War Room & Library Balcony
        if (maxY >= 10) {
            for (int x = 2; x < maxX - 1; x++) {
                this.placeBlock(level, DARK_OAK_PLANKS, x, 5, 2, chunkBounds);
                this.placeBlock(level, DARK_OAK_PLANKS, x, 5, maxZ - 2, chunkBounds);
                this.placeBlock(level, BOOKSHELF, x, 6, 1, chunkBounds);
                this.placeBlock(level, BOOKSHELF, x, 6, maxZ - 1, chunkBounds);
            }
        }

        // Roof Battlements & Crenellations
        for (int x = 0; x <= maxX; x += 2) {
            this.placeBlock(level, STONE_BRICKS, x, maxY + 1, 0, chunkBounds);
            this.placeBlock(level, STONE_BRICKS, x, maxY + 1, maxZ, chunkBounds);
        }
        for (int z = 0; z <= maxZ; z += 2) {
            this.placeBlock(level, STONE_BRICKS, 0, maxY + 1, z, chunkBounds);
            this.placeBlock(level, STONE_BRICKS, maxX, maxY + 1, z, chunkBounds);
        }
    }

    private void buildWestWing(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Military Wing: Barracks & Smithing Forge
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, STONE_BRICKS, STONE_BRICKS, false);
        
        // Smithing Forge Section
        for (int x = 2; x < maxX - 2; x += 3) {
            this.placeBlock(level, Blocks.SMITHING_TABLE.defaultBlockState(), x, 1, 2, chunkBounds);
            this.placeBlock(level, Blocks.ANVIL.defaultBlockState(), x + 1, 1, 2, chunkBounds);
            this.placeBlock(level, Blocks.BLAST_FURNACE.defaultBlockState(), x, 1, 1, chunkBounds);
        }

        // Barracks Beds & Storage Lockers
        for (int z = 3; z < maxZ - 2; z += 2) {
            this.placeBlock(level, Blocks.WHITE_BED.defaultBlockState(), 2, 1, z, chunkBounds);
            this.placeBlock(level, CHEST, 3, 1, z, chunkBounds);
            this.placeBlock(level, BARREL, 4, 1, z, chunkBounds);
        }

        // Target Practice Area
        this.placeBlock(level, Blocks.TARGET.defaultBlockState(), maxX - 2, 1, maxZ / 2, chunkBounds);
        this.placeBlock(level, Blocks.HAY_BLOCK.defaultBlockState(), maxX - 2, 1, maxZ / 2 - 1, chunkBounds);
        this.placeBlock(level, Blocks.HAY_BLOCK.defaultBlockState(), maxX - 2, 1, maxZ / 2 + 1, chunkBounds);
    }

    private void buildEastWing(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Academic & Religious Wing: Library & Chapel Altar
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, STONE_BRICKS, STONE_BRICKS, false);
        
        // Multi-level Bookshelf Walls
        for (int z = 2; z < maxZ - 2; z++) {
            this.placeBlock(level, BOOKSHELF, 1, 1, z, chunkBounds);
            this.placeBlock(level, BOOKSHELF, 1, 2, z, chunkBounds);
            this.placeBlock(level, BOOKSHELF, maxX - 1, 1, z, chunkBounds);
            this.placeBlock(level, BOOKSHELF, maxX - 1, 2, z, chunkBounds);
        }

        // Chapel Altar & Lectern
        int cx = maxX / 2;
        this.placeBlock(level, POLISHED_DEEPSLATE, cx, 1, maxZ - 3, chunkBounds);
        this.placeBlock(level, Blocks.LECTERN.defaultBlockState(), cx, 1, maxZ - 4, chunkBounds);
        this.placeBlock(level, SOUL_LANTERN, cx, 2, maxZ - 3, chunkBounds);

        // Ritual Circle with Sculk Vein Inlay
        this.generateBox(level, chunkBounds, cx - 2, 0, 3, cx + 2, 0, 7, POLISHED_DEEPSLATE, SCULK, false);
        this.placeBlock(level, SCULK_VEIN, cx, 1, 5, chunkBounds);
    }

    private void buildTower(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, POLISHED_DEEPSLATE, POLISHED_DEEPSLATE, false);
        
        int cx = maxX / 2;
        int cz = maxZ / 2;

        // Internal Spiral Stairs & Central Support Pillar
        for (int y = 1; y <= maxY; y++) {
            this.placeBlock(level, STONE_BRICKS, cx, y, cz, chunkBounds);
            this.placeBlock(level, IRON_BARS, cx + 1, y, cz, chunkBounds);
        }

        // Watch Deck Signal Lantern
        this.placeBlock(level, CHAIN, cx, maxY + 1, cz, chunkBounds);
        this.placeBlock(level, LANTERN, cx, maxY + 2, cz, chunkBounds);

        // Rooftop Battlements
        for (int x = 0; x <= maxX; x += 2) {
            this.placeBlock(level, CRACKED_STONE_BRICKS, x, maxY + 1, 0, chunkBounds);
            this.placeBlock(level, CRACKED_STONE_BRICKS, x, maxY + 1, maxZ, chunkBounds);
        }
    }

    private void buildGatehouse(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        int cx = maxX / 2;
        // Portcullis & Entrance Arch
        for (int y = 1; y <= 4; y++) {
            for (int z = 1; z < maxZ; z++) {
                this.placeBlock(level, IRON_BARS, cx, y, z, chunkBounds);
            }
        }

        // Upper Guard Platform
        this.generateBox(level, chunkBounds, 1, 5, 1, maxX - 1, 5, maxZ - 1, STONE_BRICKS, STONE_BRICKS, false);
        this.placeBlock(level, CHAIN, cx, 6, maxZ / 2, chunkBounds);
        this.placeBlock(level, LANTERN, cx, 7, maxZ / 2, chunkBounds);
    }

    private void buildCourtyard(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Open Air Courtyard
        this.generateBox(level, chunkBounds, 1, 1, 1, maxX - 1, maxY, maxZ - 1, INTERIOR, INTERIOR, false);
        
        // Cobblestone Paving & Gravel Paths
        for (int x = 1; x < maxX; x++) {
            for (int z = 1; z < maxZ; z++) {
                BlockState floorState = (x % 3 == 0 || z % 3 == 0) ? COBBLESTONE : Blocks.GRAVEL.defaultBlockState();
                this.placeBlock(level, floorState, x, 0, z, chunkBounds);
            }
        }

        // Central Stone Fountain
        int cx = maxX / 2;
        int cz = maxZ / 2;
        this.generateBox(level, chunkBounds, cx - 2, 1, cz - 2, cx + 2, 1, cz + 2, STONE_BRICKS, WATER, false);
        this.placeBlock(level, POLISHED_DEEPSLATE, cx, 2, cz, chunkBounds);
        this.placeBlock(level, LANTERN, cx, 3, cz, chunkBounds);

        // Training Dummies & Storage Carts
        this.placeBlock(level, Blocks.HAY_BLOCK.defaultBlockState(), 3, 1, 3, chunkBounds);
        this.placeBlock(level, Blocks.CARVED_PUMPKIN.defaultBlockState(), 3, 2, 3, chunkBounds);
        this.placeBlock(level, BARREL, maxX - 3, 1, 3, chunkBounds);
    }

    private void buildBasementHall(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Storage Cellars & Wine Vaults
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, DEEPSLATE_BRICKS, DEEPSLATE_BRICKS, false);
        
        // Spruce Log Ceiling Support Beams
        for (int x = 2; x < maxX - 1; x += 4) {
            for (int z = 2; z < maxZ - 1; z += 4) {
                for (int y = 1; y < maxY; y++) {
                    this.placeBlock(level, SPRUCE_LOG, x, y, z, chunkBounds);
                }
            }
        }

        // Barrel Stacks & Food Storage
        this.placeBlock(level, BARREL, 2, 1, 3, chunkBounds);
        this.placeBlock(level, BARREL, 2, 2, 3, chunkBounds);
        this.placeBlock(level, CHEST, 3, 1, 3, chunkBounds);

        // Functional Spawner Cage
        placeSpawnerCage(level, chunkBounds, maxX / 2, 1, maxZ / 2);
    }

    private void buildCryptHall(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Ancient Crypt Tombs & Burial Chambers
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, DEEPSLATE_TILES, DEEPSLATE_TILES, false);
        
        int cx = maxX / 2;
        int cz = maxZ / 2;

        // Polished Deepslate Sarcophagus
        this.generateBox(level, chunkBounds, cx - 2, 1, cz - 1, cx + 2, 1, cz + 1, POLISHED_DEEPSLATE, CHEST, false);
        
        // Cobwebs & Sculk Vein Corruption
        this.placeBlock(level, COBWEB, cx - 3, 1, cz - 2, chunkBounds);
        this.placeBlock(level, COBWEB, cx + 3, 1, cz + 2, chunkBounds);
        this.placeBlock(level, SCULK_VEIN, cx - 3, 1, cz, chunkBounds);
        this.placeBlock(level, SCULK_VEIN, cx + 3, 1, cz, chunkBounds);

        // Hanging Soul Lanterns
        this.placeBlock(level, CHAIN, cx, maxY - 1, cz, chunkBounds);
        this.placeBlock(level, SOUL_LANTERN, cx, maxY - 2, cz, chunkBounds);

        // Functional Spawner Cage
        placeSpawnerCage(level, chunkBounds, cx, 1, cz - 4);
    }

    private void buildFortressHall(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Ancient Underground Fortress Grand Hall
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, DEEPSLATE_TILES, DEEPSLATE_TILES, false);
        
        // Lava Streams Under Iron Grates
        for (int x = 2; x < maxX - 1; x += 3) {
            this.placeBlock(level, LAVA, x, 0, maxZ / 2, chunkBounds);
            this.placeBlock(level, IRON_BARS, x, 1, maxZ / 2, chunkBounds);
        }

        // Vaulted Pillars
        int cx = maxX / 2;
        for (int y = 1; y < maxY; y++) {
            this.placeBlock(level, POLISHED_DEEPSLATE, 3, y, 3, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, maxX - 3, y, 3, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, 3, y, maxZ - 3, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, maxX - 3, y, maxZ - 3, chunkBounds);
        }

        // Functional Spawner Cage
        placeSpawnerCage(level, chunkBounds, cx, 1, maxZ / 2);
    }

    private void buildCavernChasm(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Deep Caverns Void & Chasm
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, SCULK, SCULK, false);
        
        // Stone Fortress Bridge Spanning Across Chasm
        int cz = maxZ / 2;
        for (int x = 0; x <= maxX; x++) {
            this.generateBox(level, chunkBounds, x, 1, cz - 1, x, 1, cz + 1, POLISHED_DEEPSLATE, POLISHED_DEEPSLATE, false);
            this.placeBlock(level, IRON_BARS, x, 2, cz - 1, chunkBounds);
            this.placeBlock(level, IRON_BARS, x, 2, cz + 1, chunkBounds);
        }

        // Hanging Chains from Cavern Roof
        int cx = maxX / 2;
        for (int y = maxY - 1; y >= maxY - 3; y--) {
            this.placeBlock(level, CHAIN, cx, y, cz, chunkBounds);
        }
        this.placeBlock(level, SOUL_LANTERN, cx, maxY - 4, cz, chunkBounds);
    }

    private void buildWardenComplex(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxY, int maxZ) {
        // Warden Containment Complex & Observation Labs
        this.generateBox(level, chunkBounds, 1, 0, 1, maxX - 1, 0, maxZ - 1, REINFORCED_DEEPSLATE, SCULK, false);
        
        int cx = maxX / 2;
        int cz = maxZ / 2;

        // Reinforced Containment Cell with Tinted Glass Observation Window
        this.generateBox(level, chunkBounds, cx - 2, 1, cz - 2, cx + 2, 3, cz + 2, REINFORCED_DEEPSLATE, INTERIOR, false);
        this.placeBlock(level, TINTED_GLASS, cx, 2, cz - 2, chunkBounds);
        this.placeBlock(level, TINTED_GLASS, cx, 2, cz + 2, chunkBounds);

        // Sculk Catalyst & Sensors
        this.placeBlock(level, SCULK_CATALYST, cx, 1, cz, chunkBounds);
        this.placeBlock(level, SCULK_SENSOR, cx, 2, cz, chunkBounds);
        this.placeBlock(level, REDSTONE_LAMP, cx, 3, cz, chunkBounds);
    }

    private void buildAbyssalArena(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxY, int maxZ) {
        // Monumental Abyssal Boss Arena
        int centreX = maxX / 2;
        int centreZ = maxZ / 2;

        // Central Altar Floor Pad & Sculk Rim
        for (int x = 1; x < maxX; x++) {
            for (int z = 1; z < maxZ; z++) {
                boolean pad = Math.abs(x - centreX) <= ARENA_PAD_RADIUS && Math.abs(z - centreZ) <= ARENA_PAD_RADIUS;
                this.placeBlock(level, pad ? REINFORCED_DEEPSLATE : SCULK, x, 0, z, chunkBounds);
            }
        }

        // 4 Massive Corner Pillars
        for (int y = 1; y < maxY; y++) {
            this.placeBlock(level, POLISHED_DEEPSLATE, 4, y, 4, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, maxX - 4, y, 4, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, 4, y, maxZ - 4, chunkBounds);
            this.placeBlock(level, POLISHED_DEEPSLATE, maxX - 4, y, maxZ - 4, chunkBounds);
        }

        // Central Warden Altar & Boss Reward Platform
        this.placeBlock(level, SCULK_CATALYST, centreX, 1, centreZ, chunkBounds);
        this.placeBlock(level, CHAIN, centreX, maxY - 1, centreZ, chunkBounds);
        this.placeBlock(level, SOUL_LANTERN, centreX, maxY - 2, centreZ, chunkBounds);
    }

    private void placeSpawnerCage(WorldGenLevel level, BoundingBox chunkBounds, int x, int y, int z) {
        this.generateBox(level, chunkBounds, x - 1, y, z - 1, x + 1, y + 2, z + 1, IRON_BARS, INTERIOR, false);
        this.placeBlock(level, SPAWNER, x, y + 1, z, chunkBounds);
    }

    private void decorateDefaultRoom(WorldGenLevel level, BoundingBox chunkBounds, RandomSource random, int maxX, int maxZ) {
        int centreX = maxX / 2;
        int centreZ = maxZ / 2;
        BlockState marker = this.roomType == WardenRoomType.COMBAT ? SCULK : POLISHED_DEEPSLATE;

        for (int x = Math.max(1, centreX - 1); x <= Math.min(maxX - 1, centreX + 1); x++) {
            for (int z = Math.max(1, centreZ - 1); z <= Math.min(maxZ - 1, centreZ + 1); z++) {
                this.placeBlock(level, marker, x, 0, z, chunkBounds);
            }
        }
    }

    private void placeReward(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxZ) {
        if (this.roomType != WardenRoomType.COMBAT &&
            this.roomType != WardenRoomType.BOSS &&
            this.roomType != WardenRoomType.ABYSSAL_ARENA &&
            this.roomType != WardenRoomType.WARDEN_COMPLEX &&
            this.roomType != WardenRoomType.CRYPT_HALL &&
            this.roomType != WardenRoomType.SURFACE_EAST_WING &&
            this.roomType != WardenRoomType.BASEMENT_HALL) {
            return;
        }

        ResourceLocation table = WardenLootTables.forTier(this.tier);
        if (table == null) {
            table = WardenLootTables.COMMON;
        }

        RandomSource reward = WardenLootTables.rewardRandom(this.boundingBox);
        int x = reward.nextBoolean() ? CHEST_INSET : maxX - CHEST_INSET;
        int z = reward.nextBoolean() ? CHEST_INSET : maxZ - CHEST_INSET;

        this.createChest(level, chunkBounds, reward, x, 1, z, table);
    }

    private int doorwayBase(Direction side) {
        boolean upperEnd = this.roomType == WardenRoomType.DESCENT && this.exit != null && side == this.exit.getOpposite();
        return upperEnd ? WardenDepthTier.FLOOR_DROP : 0;
    }

    private void buildRamp(WorldGenLevel level, BoundingBox chunkBounds, int maxX, int maxZ) {
        if (this.exit == null) {
            return;
        }

        boolean travelAlongX = this.exit == Direction.EAST || this.exit == Direction.WEST;
        int travelSpan = travelAlongX ? maxX : maxZ;
        int crossSpan = travelAlongX ? maxZ : maxX;

        for (int step = 0; step <= travelSpan; step++) {
            int surface = Math.max(0, WardenDepthTier.FLOOR_DROP - step);
            if (surface == 0) {
                continue;
            }

            int along = switch (this.exit) {
                case EAST, SOUTH -> step;
                default -> travelSpan - step;
            };

            for (int cross = 1; cross < crossSpan; cross++) {
                for (int y = 1; y <= surface; y++) {
                    BlockState stepBlock = isSurfaceType() ? STONE_BRICKS : DEEPSLATE_BRICKS;
                    if (travelAlongX) {
                        this.placeBlock(level, stepBlock, along, y, cross, chunkBounds);
                    } else {
                        this.placeBlock(level, stepBlock, cross, y, along, chunkBounds);
                    }
                }
            }
        }
    }

    private void carveDoorway(WorldGenLevel level, BoundingBox chunkBounds, Direction side,
                               int maxX, int maxZ, int baseY) {
        boolean alongZ = side == Direction.EAST || side == Direction.WEST;
        int span = alongZ ? maxZ : maxX;
        int centre = span / 2;
        int from = Math.max(1, centre - DOOR_HALF_WIDTH);
        int to = Math.min(span - 1, centre + DOOR_HALF_WIDTH);

        for (int y = baseY + 1; y <= baseY + DOOR_HEIGHT; y++) {
            for (int i = from; i <= to; i++) {
                switch (side) {
                    case EAST -> this.placeBlock(level, INTERIOR, maxX, y, i, chunkBounds);
                    case WEST -> this.placeBlock(level, INTERIOR, 0, y, i, chunkBounds);
                    case SOUTH -> this.placeBlock(level, INTERIOR, i, y, maxZ, chunkBounds);
                    case NORTH -> this.placeBlock(level, INTERIOR, i, y, 0, chunkBounds);
                    default -> {}
                }
            }
        }
    }
}
