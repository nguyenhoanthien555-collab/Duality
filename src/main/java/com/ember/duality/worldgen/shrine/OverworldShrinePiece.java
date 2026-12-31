package com.ember.duality.worldgen.shrine;

import com.ember.duality.entity.mob.SolarSentinelEntity;
import com.ember.duality.entity.mob.UmbralStalkerEntity;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.worldgen.ModStructurePieces;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Procedural coordinate-deterministic builder for all three Overworld Mini-Boss Shrines:
 * Sunlit Obelisk, Umbral Cairn, and Equinox Wayshrine.
 */
public class OverworldShrinePiece extends StructurePiece {

    public static final String NBT_SHRINE_BOSS = "duality_shrine_boss";

    private static final int HALF_EXTENT = 8;
    private static final int HEIGHT_EXTENT = 16;

    private final BlockPos origin;
    private final OverworldShrineType shrineType;

    public OverworldShrinePiece(BlockPos origin, OverworldShrineType shrineType) {
        super(ModStructurePieces.OVERWORLD_SHRINE_PIECE.get(), 0,
                new BoundingBox(
                        origin.getX() - HALF_EXTENT,
                        origin.getY() - 5,
                        origin.getZ() - HALF_EXTENT,
                        origin.getX() + HALF_EXTENT,
                        origin.getY() + HEIGHT_EXTENT,
                        origin.getZ() + HALF_EXTENT));
        this.origin = origin;
        this.shrineType = shrineType;
    }

    public OverworldShrinePiece(CompoundTag tag) {
        super(ModStructurePieces.OVERWORLD_SHRINE_PIECE.get(), tag);
        this.origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
        OverworldShrineType parsed = OverworldShrineType.fromId(tag.getString("ShrineType"));
        this.shrineType = parsed != null ? parsed : OverworldShrineType.SUNLIT_OBELISK;
    }

    public OverworldShrinePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        this(tag);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putInt("OX", origin.getX());
        tag.putInt("OY", origin.getY());
        tag.putInt("OZ", origin.getZ());
        tag.putString("ShrineType", shrineType.structureId());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        switch (shrineType) {
            case SUNLIT_OBELISK -> buildSunlitObelisk(level, box);
            case UMBRAL_CAIRN -> buildUmbralCairn(level, box);
            case EQUINOX_WAYSHRINE -> buildEquinoxWayshrine(level, box);
        }
    }

    private void buildSunlitObelisk(WorldGenLevel level, BoundingBox box) {
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState pillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        BlockState chiseled = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState glow = Blocks.GLOWSTONE.defaultBlockState();
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // Stepped foundation & clear air dome above platform
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                int dist = Math.max(Math.abs(dx), Math.abs(dz));
                for (int d = 1; d <= 4; d++) {
                    set(level, box, ox + dx, oy - d, oz + dz, d == 1 ? quartz : Blocks.CALCITE.defaultBlockState());
                }
                BlockState floor = (dist == 5) ? quartz
                        : (dist == 3 ? gold : (dist <= 1 ? chiseled : quartz));
                set(level, box, ox + dx, oy, oz + dz, floor);
                for (int y = 1; y <= 13; y++) {
                    set(level, box, ox + dx, oy + y, oz + dz, air);
                }
            }
        }
        // Inner stepped dais
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                set(level, box, ox + dx, oy + 1, oz + dz, (Math.abs(dx) == 2 || Math.abs(dz) == 2) ? quartz : gold);
            }
        }
        // Central stepped sunlit obelisk spire
        for (int y = 2; y <= 10; y++) {
            BlockState shaft = (y == 2 || y == 6 || y == 10) ? gold : pillar;
            set(level, box, ox, oy + y, oz, shaft);
            if (y <= 5) {
                set(level, box, ox + 1, oy + y, oz, quartz);
                set(level, box, ox - 1, oy + y, oz, quartz);
                set(level, box, ox, oy + y, oz + 1, quartz);
                set(level, box, ox, oy + y, oz - 1, quartz);
            }
        }
        set(level, box, ox, oy + 11, oz, glow);
        set(level, box, ox, oy + 12, oz, Blocks.END_ROD.defaultBlockState());

        // 4 corner warm lantern braziers
        for (int sx : new int[]{-4, 4}) {
            for (int sz : new int[]{-4, 4}) {
                set(level, box, ox + sx, oy + 1, oz + sz, pillar);
                set(level, box, ox + sx, oy + 2, oz + sz, gold);
                set(level, box, ox + sx, oy + 3, oz + sz, lantern);
            }
        }

        // Loot chest & Sunlit Warden mini-boss
        placeChest(level, box, ox, oy + 2, oz + 2, Direction.SOUTH,
                new ResourceLocation(shrineType.chestLootTable()));
        spawnGuardian(level, box, ox, oy + 1, oz + 4);
    }

    private void buildUmbralCairn(WorldGenLevel level, BoundingBox box) {
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        BlockState deepslate = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState basalt = Blocks.POLISHED_BASALT.defaultBlockState();
        BlockState cryingObsidian = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockState amethyst = Blocks.AMETHYST_BLOCK.defaultBlockState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // Circular stone cairn ring foundation
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > 5.4) continue;
                for (int d = 1; d <= 4; d++) {
                    set(level, box, ox + dx, oy - d, oz + dz, d == 1 ? deepslate : Blocks.COBBLED_DEEPSLATE.defaultBlockState());
                }
                BlockState floor = (dist >= 4.4) ? basalt
                        : (dist <= 1.6 ? amethyst : deepslate);
                set(level, box, ox + dx, oy, oz + dz, floor);
                for (int y = 1; y <= 11; y++) {
                    set(level, box, ox + dx, oy + y, oz + dz, air);
                }
            }
        }

        // Central jagged cairn monolith
        for (int y = 1; y <= 7; y++) {
            set(level, box, ox, oy + y, oz, y % 2 == 0 ? cryingObsidian : basalt);
        }
        set(level, box, ox, oy + 8, oz, amethyst);
        set(level, box, ox + 1, oy + 1, oz, deepslate);
        set(level, box, ox - 1, oy + 1, oz, deepslate);
        set(level, box, ox, oy + 1, oz + 1, deepslate);
        set(level, box, ox, oy + 1, oz - 1, deepslate);

        // 4 soul-lantern obsidian/basalt ring pillars
        for (int sx : new int[]{-3, 3}) {
            for (int sz : new int[]{-3, 3}) {
                for (int y = 1; y <= 4; y++) {
                    set(level, box, ox + sx, oy + y, oz + sz, y == 4 ? cryingObsidian : basalt);
                }
                set(level, box, ox + sx, oy + 5, oz + sz, soulLantern);
            }
        }

        // Loot chest & Umbral Reaver mini-boss
        placeChest(level, box, ox, oy + 1, oz + 2, Direction.SOUTH,
                new ResourceLocation(shrineType.chestLootTable()));
        spawnGuardian(level, box, ox, oy + 1, oz + 4);
    }

    private void buildEquinoxWayshrine(WorldGenLevel level, BoundingBox box) {
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState pillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        BlockState deepslate = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState basalt = Blocks.POLISHED_BASALT.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState amethyst = Blocks.AMETHYST_BLOCK.defaultBlockState();
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        BlockState soulLantern = Blocks.SOUL_LANTERN.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // 13x13 split Light (West, dx < 0) & Dark (East, dx > 0) pavilion floor with central gold meridian
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                for (int d = 1; d <= 4; d++) {
                    set(level, box, ox + dx, oy - d, oz + dz, dx < 0 ? quartz : (dx > 0 ? deepslate : gold));
                }
                BlockState floor = (dx == 0) ? gold
                        : (dx < 0 ? quartz : deepslate);
                set(level, box, ox + dx, oy, oz + dz, floor);
                for (int y = 1; y <= 13; y++) {
                    set(level, box, ox + dx, oy + y, oz + dz, air);
                }
            }
        }

        // Twin arches spanning North-South on West (Light) and East (Dark) flanks
        for (int side : new int[]{-5, 5}) {
            boolean lightSide = side < 0;
            BlockState col = lightSide ? pillar : basalt;
            BlockState trim = lightSide ? gold : amethyst;
            BlockState light = lightSide ? lantern : soulLantern;
            for (int sz : new int[]{-4, 4}) {
                for (int y = 1; y <= 7; y++) {
                    set(level, box, ox + side, oy + y, oz + sz, y == 7 ? trim : col);
                }
                set(level, box, ox + side, oy + 8, oz + sz, light);
            }
            for (int dz = -4; dz <= 4; dz++) {
                int archY = (Math.abs(dz) <= 2) ? 8 : 7;
                set(level, box, ox + side, oy + archY, oz + dz, (dz == 0) ? trim : col);
            }
        }

        // Central balanced altar
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                set(level, box, ox + dx, oy + 1, oz + dz, (dx == 0 && dz == 0) ? gold : (dx < 0 ? quartz : deepslate));
            }
        }
        set(level, box, ox, oy + 2, oz, Blocks.SEA_LANTERN.defaultBlockState());

        // 2 symmetrical loot chests (Light chest West, Dark chest East) + Equinox Arbiter guardian
        ResourceLocation loot = new ResourceLocation(shrineType.chestLootTable());
        placeChest(level, box, ox - 3, oy + 1, oz, Direction.EAST, loot);
        placeChest(level, box, ox + 3, oy + 1, oz, Direction.WEST, loot);
        spawnGuardian(level, box, ox, oy + 1, oz + 4);
    }

    private void spawnGuardian(WorldGenLevel level, BoundingBox box, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!box.isInside(pos)) {
            return;
        }
        Mob mob = switch (shrineType) {
            case SUNLIT_OBELISK, EQUINOX_WAYSHRINE -> ModEntities.SOLAR_SENTINEL.get().create(level.getLevel());
            case UMBRAL_CAIRN -> ModEntities.UMBRAL_STALKER.get().create(level.getLevel());
        };
        if (mob == null) {
            return;
        }
        mob.moveTo(x + 0.5, y, z + 0.5, 0.0F, 0.0F);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);

        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) {
            hp.setBaseValue(shrineType.guardianMaxHealth());
            mob.setHealth((float) shrineType.guardianMaxHealth());
        }
        AttributeInstance atk = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            atk.setBaseValue(shrineType.guardianAttackDamage());
        }
        AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.setBaseValue(shrineType.guardianArmor());
        }

        ChatFormatting nameColor = switch (shrineType) {
            case SUNLIT_OBELISK -> ChatFormatting.GOLD;
            case UMBRAL_CAIRN -> ChatFormatting.DARK_PURPLE;
            case EQUINOX_WAYSHRINE -> ChatFormatting.AQUA;
        };
        mob.setCustomName(Component.literal(shrineType.guardianName()).withStyle(nameColor, ChatFormatting.BOLD));
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
        mob.getPersistentData().putString(NBT_SHRINE_BOSS, shrineType.structureId());
        level.addFreshEntity(mob);
    }

    private void placeChest(WorldGenLevel level, BoundingBox box, int x, int y, int z,
                            Direction facing, ResourceLocation lootTable) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!box.isInside(pos)) {
            return;
        }
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2);
        if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity be) {
            long seed = (x * 341873128712L) ^ (z * 132897987541L) ^ shrineType.ordinal();
            be.setLootTable(lootTable, seed);
        }
    }

    private void set(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (box.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }
}
