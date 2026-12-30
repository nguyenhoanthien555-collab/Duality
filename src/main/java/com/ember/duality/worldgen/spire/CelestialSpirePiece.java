package com.ember.duality.worldgen.spire;

import com.ember.duality.entity.mob.AstralAcolyteEntity;
import com.ember.duality.entity.mob.ElementalWispEntity;
import com.ember.duality.entity.mob.SolarSentinelEntity;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.worldgen.ModStructurePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Generates the floating golden-marble <b>Celestial Spire</b> (4 vertical tiers, Y=166..208)
 * with open central ascent shafts (Base → Courtyard → Cloister), a south bridge sky-pad updraft
 * past the Sanctum rim (no solid ceiling blocks or mid-boss levitation hazards), and a real
 * powered golden Beacon Rematch Altar on the open-air circular <b>Sanctum of the Arbiter</b> (R=26b).
 */
public class CelestialSpirePiece extends StructurePiece {

    public static final int SOUTH_PAD_OFFSET_Z = CelestialSpireLayout.SANCTUM_RADIUS + 2; // +28

    private static final ResourceLocation CHEST_COMMON = new ResourceLocation("duality", "chests/celestial_spire/common");
    private static final ResourceLocation CHEST_RARE = new ResourceLocation("duality", "chests/celestial_spire/rare");
    private static final ResourceLocation CHEST_BOSS = new ResourceLocation("duality", "chests/celestial_spire/boss");

    private final BlockPos center;

    public CelestialSpirePiece(BlockPos center) {
        super(ModStructurePieces.CELESTIAL_SPIRE_PIECE.get(), 0,
                new BoundingBox(
                        center.getX() - CelestialSpireLayout.SANCTUM_RADIUS - 6,
                        CelestialSpireLayout.BASE_ISLAND_Y - 4,
                        center.getZ() - CelestialSpireLayout.SANCTUM_RADIUS - 6,
                        center.getX() + CelestialSpireLayout.SANCTUM_RADIUS + 6,
                        CelestialSpireLayout.SANCTUM_Y + 24,
                        center.getZ() + SOUTH_PAD_OFFSET_Z + 6));
        this.center = center;
    }

    public CelestialSpirePiece(CompoundTag tag) {
        super(ModStructurePieces.CELESTIAL_SPIRE_PIECE.get(), tag);
        this.center = new BlockPos(tag.getInt("CX"), tag.getInt("CY"), tag.getInt("CZ"));
    }

    public CelestialSpirePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
        this(tag);
    }

    public BlockPos getCenter() {
        return center;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
        tag.putInt("CX", center.getX());
        tag.putInt("CY", center.getY());
        tag.putInt("CZ", center.getZ());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        int cx = center.getX();
        int cz = center.getZ();

        BlockState quartz = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState pillar = Blocks.QUARTZ_PILLAR.defaultBlockState();
        BlockState chiseled = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState gilded = Blocks.GILDED_BLACKSTONE.defaultBlockState();
        BlockState lantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState glass = Blocks.YELLOW_STAINED_GLASS.defaultBlockState();
        BlockState slab = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState();

        // Tier 1: Base Updraft Island (Y=166)
        buildDisc(level, box, cx, CelestialSpireLayout.BASE_ISLAND_Y, cz, CelestialSpireLayout.BASE_RADIUS, quartz, gold, gilded);
        setSafe(level, box, cx, CelestialSpireLayout.BASE_ISLAND_Y, cz, lantern);
        setSafe(level, box, cx + 1, CelestialSpireLayout.BASE_ISLAND_Y, cz, glass);
        setSafe(level, box, cx - 1, CelestialSpireLayout.BASE_ISLAND_Y, cz, glass);
        setSafe(level, box, cx, CelestialSpireLayout.BASE_ISLAND_Y, cz + 1, glass);
        setSafe(level, box, cx, CelestialSpireLayout.BASE_ISLAND_Y, cz - 1, glass);

        // Tier 2: Outer Courtyard (Y=176, open central shaft r=5 for effortless vertical ascent)
        buildRing(level, box, cx, CelestialSpireLayout.COURTYARD_Y, cz, 5, CelestialSpireLayout.COURTYARD_RADIUS, quartz, gold, chiseled);
        buildPillars(level, box, cx, CelestialSpireLayout.COURTYARD_Y + 1, cz, 11, 4, 6, pillar, lantern);
        placeChest(level, box, cx + 9, CelestialSpireLayout.COURTYARD_Y + 1, cz, CHEST_COMMON, random);
        spawnGuard(level, box, cx - 8, CelestialSpireLayout.COURTYARD_Y + 1, cz + 5, 0);
        spawnGuard(level, box, cx + 8, CelestialSpireLayout.COURTYARD_Y + 1, cz - 5, 0);

        // Tier 3: Armillary Cloister (Y=192, open central shaft r=6)
        buildRing(level, box, cx, CelestialSpireLayout.CLOISTER_Y, cz, 6, CelestialSpireLayout.CLOISTER_RADIUS, quartz, gold, glass);
        buildPillars(level, box, cx, CelestialSpireLayout.CLOISTER_Y + 1, cz, 15, 6, 7, pillar, gold);
        placeChest(level, box, cx, CelestialSpireLayout.CLOISTER_Y + 1, cz - 13, CHEST_RARE, random);
        spawnGuard(level, box, cx - 11, CelestialSpireLayout.CLOISTER_Y + 1, cz, 1);
        spawnGuard(level, box, cx + 11, CelestialSpireLayout.CLOISTER_Y + 1, cz, 2);

        // South bridge from Cloister to exterior sky-pad (outside Sanctum R=26 so ascent has open sky!)
        for (int dz = CelestialSpireLayout.CLOISTER_RADIUS - 1; dz <= SOUTH_PAD_OFFSET_Z; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                setSafe(level, box, cx + dx, CelestialSpireLayout.CLOISTER_Y, cz + dz,
                        Math.abs(dx) == 2 ? gold : quartz);
            }
        }
        buildDisc(level, box, cx, CelestialSpireLayout.CLOISTER_Y, cz + SOUTH_PAD_OFFSET_Z, 4, quartz, gold, gilded);
        setSafe(level, box, cx, CelestialSpireLayout.CLOISTER_Y, cz + SOUTH_PAD_OFFSET_Z, lantern);

        // Tier 4: Sanctum of the Arbiter (Y=208, solid open-air R=26b arena + south entry bridge)
        buildDisc(level, box, cx, CelestialSpireLayout.SANCTUM_Y, cz, CelestialSpireLayout.SANCTUM_RADIUS, quartz, gold, gilded);
        for (int dx = -CelestialSpireLayout.SANCTUM_RADIUS; dx <= CelestialSpireLayout.SANCTUM_RADIUS; dx++) {
            for (int dz = -CelestialSpireLayout.SANCTUM_RADIUS; dz <= CelestialSpireLayout.SANCTUM_RADIUS; dz++) {
                double d = Math.hypot(dx, dz);
                if (d >= CelestialSpireLayout.SANCTUM_RADIUS - 1.2 && d <= CelestialSpireLayout.SANCTUM_RADIUS + 0.1) {
                    if (!(Math.abs(dx) <= 2 && dz > 0)) { // Leave south entry opening clear
                        setSafe(level, box, cx + dx, CelestialSpireLayout.SANCTUM_Y + 1, cz + dz, slab);
                    }
                }
            }
        }
        // 8 soaring golden pillars framing the sky arena
        buildPillars(level, box, cx, CelestialSpireLayout.SANCTUM_Y + 1, cz, 23, 8, 10, pillar, lantern);

        // Powered 3x3 Gold Pyramid under central Rematch Beacon Altar (emits a skyward golden beam!)
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                setSafe(level, box, cx + dx, CelestialSpireLayout.SANCTUM_Y - 1, cz + dz, gold);
            }
        }
        setSafe(level, box, cx, CelestialSpireLayout.SANCTUM_Y, cz, Blocks.BEACON.defaultBlockState());
        placeChest(level, box, cx, CelestialSpireLayout.SANCTUM_Y + 1, cz - 20, CHEST_BOSS, random);
    }

    private void buildDisc(WorldGenLevel level, BoundingBox box, int cx, int y, int cz, int r,
                           BlockState fill, BlockState rim, BlockState under) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > r + 0.25) continue;
                setSafe(level, box, cx + dx, y, cz + dz, d >= r - 1.2 ? rim : fill);
                if (d <= r - 2.0) setSafe(level, box, cx + dx, y - 1, cz + dz, under);
                if (d <= r * 0.55) setSafe(level, box, cx + dx, y - 2, cz + dz, under);
            }
        }
    }

    private void buildRing(WorldGenLevel level, BoundingBox box, int cx, int y, int cz, int innerR, int outerR,
                           BlockState fill, BlockState rim, BlockState window) {
        for (int dx = -outerR; dx <= outerR; dx++) {
            for (int dz = -outerR; dz <= outerR; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < innerR || d > outerR + 0.25) continue;
                BlockState s = (d >= outerR - 1.1 || d <= innerR + 1.0)
                        ? rim : ((Math.abs(dx) <= 1 || Math.abs(dz) <= 1) ? window : fill);
                setSafe(level, box, cx + dx, y, cz + dz, s);
                setSafe(level, box, cx + dx, y - 1, cz + dz, fill);
            }
        }
    }

    private void buildPillars(WorldGenLevel level, BoundingBox box, int cx, int y, int cz,
                              int radius, int count, int height, BlockState shaft, BlockState cap) {
        for (int i = 0; i < count; i++) {
            double ang = i * Math.PI * 2.0 / count;
            int px = cx + (int) Math.round(Math.cos(ang) * radius);
            int pz = cz + (int) Math.round(Math.sin(ang) * radius);
            for (int h = 0; h < height; h++) {
                setSafe(level, box, px, y + h, pz, shaft);
            }
            setSafe(level, box, px, y + height, pz, cap);
        }
    }

    private void placeChest(WorldGenLevel level, BoundingBox box, int x, int y, int z,
                            ResourceLocation lootTable, RandomSource random) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!box.isInside(pos)) return;
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
        if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity be) {
            be.setLootTable(lootTable, random.nextLong());
        }
    }

    private void spawnGuard(WorldGenLevel level, BoundingBox box, int x, int y, int z, int kind) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!box.isInside(pos)) return;
        if (kind == 0) {
            SolarSentinelEntity e = ModEntities.SOLAR_SENTINEL.get().create(level.getLevel());
            if (e != null) {
                e.moveTo(x + 0.5, y, z + 0.5, 0, 0);
                e.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
                e.setPersistenceRequired();
                level.addFreshEntity(e);
            }
        } else if (kind == 1) {
            AstralAcolyteEntity e = ModEntities.ASTRAL_ACOLYTE.get().create(level.getLevel());
            if (e != null) {
                e.moveTo(x + 0.5, y, z + 0.5, 0, 0);
                e.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
                e.setPersistenceRequired();
                level.addFreshEntity(e);
            }
        } else {
            ElementalWispEntity e = ModEntities.ELEMENTAL_WISP.get().create(level.getLevel());
            if (e != null) {
                e.moveTo(x + 0.5, y + 1.5, z + 0.5, 0, 0);
                e.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
                e.setVariant(ElementalWispEntity.VARIANT_WIND);
                e.setPersistenceRequired();
                level.addFreshEntity(e);
            }
        }
    }

    private void setSafe(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (box.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }
}
