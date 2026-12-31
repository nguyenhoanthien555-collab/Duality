package com.ember.duality.worldgen.spire;

import com.ember.duality.dawnseraph.SolarPylonEntity;
import com.ember.duality.entity.mob.AstralAcolyteEntity;
import com.ember.duality.entity.mob.ElementalWispEntity;
import com.ember.duality.entity.mob.SolarSentinelEntity;
import com.ember.duality.entity.mob.UmbralStalkerEntity;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.worldgen.ModStructurePieces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import static com.ember.duality.worldgen.spire.CelestialSpireLayout.*;

/**
 * Builds the monumental flying cruciform Gothic <b>Celestial Cathedral</b>, applying the
 * architectural techniques of {@code WardenDepthsPiece}:
 * <ul>
 *   <li>Pure coordinate-deterministic placement (zero chunk-seeded RNG &rarr; zero border seams!).</li>
 *   <li>Sculpted inverted floating quartz-calcite sky island keel studded with gold veins &amp; lanterns.</li>
 *   <li>Grand South Entry Terrace, Twin 44-block Gothic Bell Towers w/ cross finials, &amp; 11-block Rose Window.</li>
 *   <li>Vaulted High Nave w/ side aisles, fluted arcades, inverted-stair arch haunches, flying buttresses,
 *       pitched quartz-stair roofs, lancet stained-glass windows, chandeliers, and wall sconces.</li>
 *   <li>West &amp; East Transept Wings w/ gabled roofs &amp; rose windows + 56-block Crossing Lantern Spire.</li>
 *   <li>Circular 56-block Amphitheater Boss Sanctuary w/ inlaid astrolabe floor, 12 colonnade piers,
 *       radial rib-arch dome w/ open sky oculus, massive Apse Rose Window, and raised Solariel Throne Dais.</li>
 * </ul>
 */
public class CelestialSpirePiece extends StructurePiece {

    public static final int SOUTH_PAD_OFFSET_Z = NARTHEX_Z_MAX;

    private static final ResourceLocation CHEST_COMMON = new ResourceLocation("duality", "chests/celestial_spire/common");
    private static final ResourceLocation CHEST_RARE = new ResourceLocation("duality", "chests/celestial_spire/rare");
    private static final ResourceLocation CHEST_BOSS = new ResourceLocation("duality", "chests/celestial_spire/boss");

    // Palette
    private static final BlockState QUARTZ = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    private static final BlockState QUARTZ_BLOCK = Blocks.QUARTZ_BLOCK.defaultBlockState();
    private static final BlockState PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState();
    private static final BlockState CHISELED = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
    private static final BlockState QUARTZ_SLAB = Blocks.QUARTZ_SLAB.defaultBlockState();
    private static final BlockState CALCITE = Blocks.CALCITE.defaultBlockState();
    private static final BlockState DIORITE = Blocks.POLISHED_DIORITE.defaultBlockState();
    private static final BlockState GOLD = Blocks.GOLD_BLOCK.defaultBlockState();
    private static final BlockState RAW_GOLD = Blocks.RAW_GOLD_BLOCK.defaultBlockState();
    private static final BlockState GILDED = Blocks.GILDED_BLACKSTONE.defaultBlockState();
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState LANTERN = Blocks.SEA_LANTERN.defaultBlockState();
    private static final BlockState GLOWSTONE = Blocks.GLOWSTONE.defaultBlockState();
    private static final BlockState GLOW_LANTERN = Blocks.LANTERN.defaultBlockState();
    private static final BlockState HUNG_LANTERN = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    private static final BlockState CHAIN = Blocks.CHAIN.defaultBlockState();
    private static final BlockState END_ROD = Blocks.END_ROD.defaultBlockState();
    private static final BlockState BELL = Blocks.BELL.defaultBlockState();
    private static final BlockState GLASS_GOLD = Blocks.YELLOW_STAINED_GLASS.defaultBlockState();
    private static final BlockState GLASS_ORANGE = Blocks.ORANGE_STAINED_GLASS.defaultBlockState();
    private static final BlockState GLASS_SKY = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
    private static final BlockState GLASS_WHITE = Blocks.WHITE_STAINED_GLASS.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final BlockPos center;

    public CelestialSpirePiece(BlockPos center) {
        super(ModStructurePieces.CELESTIAL_SPIRE_PIECE.get(), 0,
                new BoundingBox(
                        center.getX() - TRANSEPT_HALF_W - 6,
                        BASE_ISLAND_Y - 4,
                        center.getZ() + VAULT_Z_MIN - 4,
                        center.getX() + TRANSEPT_HALF_W + 6,
                        MAX_PROTECTION_Y + 4,
                        center.getZ() + NARTHEX_Z_MAX + 12));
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

        // 1. Sculpted inverted floating sky island keel beneath the whole cathedral
        buildFloatingIsland(level, box, cx, cz);

        // 2. Monumental South Terrace, Portal & Twin 44-block Gothic Bell Towers
        buildSouthTerraceAndTowers(level, box, cx, cz);

        // 3. Vaulted High Nave of Radiance (aisles, arcades, flying buttresses, pitched roof)
        buildGothicNave(level, box, cx, cz, NAVE_Z_MIN, NAVE_Z_MAX, NAVE_HALF_W, NAVE_H, 8);

        // 4. Astral Cloister + Cruciform West/East Transepts + 56-block Crossing Lantern Spire
        buildCloisterAndTransepts(level, box, cx, cz);
        buildCrossingSpire(level, box, cx, cz + 12);

        // 5. Choir of Dawn (steeped gold organ piers, twin Solar Pylon shrines, pitched roof)
        buildGothicNave(level, box, cx, cz, CHOIR_Z_MIN, CHOIR_Z_MAX, CHOIR_HALF_W, CHOIR_H, 9);
        buildChoirShrines(level, box, cx, cz);

        // 6. Grand 56-block Circular Amphitheater Boss Sanctuary + Open Oculus Dome + Raised Throne Dais
        buildGrandSanctuaryArena(level, box, cx, cz + SANCTUM_CENTER_Z);

        // 7. Arched Golden Doorways & Sealed Progressive Combat Gates
        carveArchway(level, box, cx, cz + NARTHEX_Z_MIN, 4, 8);
        buildSealedGate(level, box, cx, cz + GATE1_Z, 4, 8);
        buildSealedGate(level, box, cx, cz + GATE2_Z, 4, 8);
        buildSealedGate(level, box, cx, cz + GATE3_Z, 5, 9);

        // 8. Rich handcrafted interior, themed wings, secret bell-tower caches & hidden Apse Reliquary Vault!
        CelestialCathedralInterior.buildAll(level, box, cx, cz);
        // (All combat-room chests & the Equinox Forge Vault unlock dynamically when each chamber/boss is cleared!)

        // 9. Guardians (spawn deterministically inside each chamber once the chunk owning their pos generates)
        spawnGuard(level, box, cx - 5, FLOOR_Y + 1, cz + 38, 0);
        spawnGuard(level, box, cx + 5, FLOOR_Y + 1, cz + 38, 0);
        spawnGuard(level, box, cx - 4, FLOOR_Y + 2, cz + 32, 2);
        spawnGuard(level, box, cx + 4, FLOOR_Y + 2, cz + 32, 2);

        spawnGuard(level, box, cx - 8, FLOOR_Y + 1, cz + 12, 1);
        spawnGuard(level, box, cx + 8, FLOOR_Y + 1, cz + 12, 1);
        spawnGuard(level, box, cx - 5, FLOOR_Y + 1, cz + 18, 3);
        spawnGuard(level, box, cx + 5, FLOOR_Y + 1, cz + 18, 3);

        spawnPylon(level, box, cx - 10, FLOOR_Y + 1, cz - 16);
        spawnPylon(level, box, cx + 10, FLOOR_Y + 1, cz - 16);
        spawnGuard(level, box, cx - 4, FLOOR_Y + 1, cz - 12, 0);
        spawnGuard(level, box, cx + 4, FLOOR_Y + 1, cz - 12, 0);
        spawnGuard(level, box, cx, FLOOR_Y + 1, cz - 22, 1);
    }

    // ---- 1. Sculpted Inverted Floating Sky Island Keel ----
    private void buildFloatingIsland(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        // Under-hull keel beneath Nave/Cloister/Choir/Bell Towers/South Terrace
        for (int dz = CHOIR_Z_MIN; dz <= NARTHEX_Z_MAX + 8; dz++) {
            int maxW = (dz >= TRANSEPT_Z_MIN && dz <= TRANSEPT_Z_MAX) ? TRANSEPT_HALF_W
                    : (dz >= NARTHEX_Z_MIN ? 19
                    : (dz < CLOISTER_Z_MIN ? 21 : 19));
            for (int dx = -maxW; dx <= maxW; dx++) {
                float edge = Math.abs(dx) / (float) Math.max(1, maxW);
                int h = (int) ((1.0f - edge * edge) * 10.0f) + (int) (noise2(cx + dx, cz + dz) * 3.5f);
                for (int d = 1; d <= h; d++) {
                    int y = FLOOR_Y - d;
                    if (y < BASE_ISLAND_Y) break;
                    BlockState bs = d == 1 ? GILDED
                            : (d <= 3 ? QUARTZ_BLOCK
                            : (noise3(cx + dx, y, cz + dz) > 0.86f ? RAW_GOLD
                            : (noise3(cx + dx, y, cz + dz) > 0.45f ? CALCITE : DIORITE)));
                    set(level, box, cx + dx, y, cz + dz, bs);
                }
            }
        }
        // Tapered keel beneath Apse Reliquary Vault (dz = VAULT_Z_MIN..VAULT_Z_MAX)
        for (int dz = VAULT_Z_MIN; dz <= VAULT_Z_MAX; dz++) {
            for (int dx = -VAULT_HALF_W - 1; dx <= VAULT_HALF_W + 1; dx++) {
                float edge = Math.abs(dx) / (float) (VAULT_HALF_W + 1);
                int h = Math.max(3, (int) ((1.0f - edge * edge) * 9.0f));
                for (int d = 1; d <= h; d++) {
                    int y = FLOOR_Y - d;
                    if (y < BASE_ISLAND_Y) break;
                    set(level, box, cx + dx, y, cz + dz, d <= 2 ? QUARTZ_BLOCK : CALCITE);
                }
            }
        }
        // Monumental tapered spire keel beneath the Circular Boss Sanctuary
        int scz = cz + SANCTUM_CENTER_Z;
        int sr = SANCTUM_RADIUS + 2;
        for (int dz = -sr; dz <= sr; dz++) {
            for (int dx = -sr; dx <= sr; dx++) {
                double dist = Math.hypot(dx, dz) / sr;
                if (dist > 1.0) continue;
                int depth = (int) ((1.0 - dist * dist) * 23.0) + (int) (noise2(cx + dx, scz + dz) * 4.0f);
                for (int d = 1; d <= depth; d++) {
                    int y = FLOOR_Y - d;
                    if (y < BASE_ISLAND_Y) break;
                    BlockState bs = d == 1 ? GILDED
                            : (d == depth && dist < 0.14 ? LANTERN
                            : (noise3(cx + dx, y, scz + dz) > 0.88f ? GOLD
                            : (d <= 4 ? QUARTZ_BLOCK : (noise3(cx + dx, y, scz + dz) > 0.42f ? CALCITE : DIORITE))));
                    set(level, box, cx + dx, y, scz + dz, bs);
                }
            }
        }
    }

    // ---- 2. Grand South Terrace, Facade Rose Window & Twin 44-block Gothic Bell Towers ----
    private void buildSouthTerraceAndTowers(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        // Flaring entry sky terrace south of Narthex (dz = 72..80)
        for (int dz = NARTHEX_Z_MAX; dz <= NARTHEX_Z_MAX + 8; dz++) {
            int hw = dz <= NARTHEX_Z_MAX + 4 ? 14 : 10;
            for (int dx = -hw; dx <= hw; dx++) {
                set(level, box, cx + dx, y0, cz + dz, Math.abs(dx) <= 3 ? GLASS_GOLD : (Math.abs(dx) == hw ? GOLD : QUARTZ));
                set(level, box, cx + dx, y0 - 1, cz + dz, Math.abs(dx) <= 3 ? GLOWSTONE : GILDED);
                if (Math.abs(dx) == hw
                        || (dz == NARTHEX_Z_MAX && Math.abs(dx) >= 11)
                        || (dz == NARTHEX_Z_MAX + 4 && Math.abs(dx) >= 10)
                        || (dz == NARTHEX_Z_MAX + 8 && Math.abs(dx) > 4)) {
                    set(level, box, cx + dx, y0 + 1, cz + dz, CHISELED);
                    if ((dx + dz) % 4 == 0) {
                        set(level, box, cx + dx, y0 + 2, cz + dz, LANTERN);
                        set(level, box, cx + dx, y0 + 3, cz + dz, GOLD);
                    }
                }
            }
        }
        // Narthex enclosure with pitched gable facade
        for (int dz = NARTHEX_Z_MIN; dz <= NARTHEX_Z_MAX; dz++) {
            boolean end = (dz == NARTHEX_Z_MAX || dz == NARTHEX_Z_MIN);
            for (int dx = -NARTHEX_HALF_W; dx <= NARTHEX_HALF_W; dx++) {
                set(level, box, cx + dx, y0, cz + dz, Math.abs(dx) <= 3 ? GLASS_GOLD : (Math.abs(dx) == 4 ? GOLD : QUARTZ));
                set(level, box, cx + dx, y0 - 1, cz + dz, Math.abs(dx) <= 3 ? GLOWSTONE : GILDED);
                if (Math.abs(dx) == NARTHEX_HALF_W || end) {
                    for (int y = y0 + 1; y < y0 + NARTHEX_H; y++) {
                        boolean portal = (dz == NARTHEX_Z_MAX || dz == NARTHEX_Z_MIN) && Math.abs(dx) <= 4 && y <= y0 + 8;
                        if (portal) {
                            set(level, box, cx + dx, y, cz + dz, AIR);
                        } else {
                            boolean trim = Math.abs(dx) == NARTHEX_HALF_W || y == y0 + 1 || y == y0 + NARTHEX_H - 1;
                            set(level, box, cx + dx, y, cz + dz, trim ? PILLAR : QUARTZ);
                        }
                    }
                } else {
                    for (int y = y0 + 1; y < y0 + NARTHEX_H; y++) {
                        set(level, box, cx + dx, y, cz + dz, AIR);
                    }
                }
                set(level, box, cx + dx, y0 + NARTHEX_H, cz + dz, QUARTZ);
            }
        }
        // Pitched gable front + colossal 11-block South Rose Window above main entrance!
        for (int step = 0; step <= NARTHEX_HALF_W; step++) {
            int y = y0 + NARTHEX_H + step;
            for (int dz = NARTHEX_Z_MIN; dz <= NARTHEX_Z_MAX; dz++) {
                set(level, box, cx - NARTHEX_HALF_W + step, y, cz + dz, stair(Direction.EAST, Half.BOTTOM));
                set(level, box, cx + NARTHEX_HALF_W - step, y, cz + dz, stair(Direction.WEST, Half.BOTTOM));
                if (step > 0 && (dz == NARTHEX_Z_MAX || dz == NARTHEX_Z_MIN)) {
                    for (int fillX = -NARTHEX_HALF_W + step + 1; fillX <= NARTHEX_HALF_W - step - 1; fillX++) {
                        set(level, box, cx + fillX, y, cz + dz, QUARTZ);
                    }
                }
            }
            if (step == NARTHEX_HALF_W) {
                for (int dz = NARTHEX_Z_MIN; dz <= NARTHEX_Z_MAX; dz++) {
                    set(level, box, cx, y + 1, cz + dz, GOLD);
                }
            }
        }
        // Cross finial over main gable peak
        buildGoldCrossFinial(level, box, cx, y0 + NARTHEX_H + NARTHEX_HALF_W + 2, cz + NARTHEX_Z_MAX);
        // Glowing Rose Window framed above the portal
        buildRoseWindowZ(level, box, cx, y0 + 14, cz + NARTHEX_Z_MAX, 5);
        // Twin entry beacon braziers flanking portal
        for (int side : new int[]{-5, 5}) {
            set(level, box, cx + side, y0 + 1, cz + NARTHEX_Z_MAX + 2, GOLD);
            set(level, box, cx + side, y0 + 2, cz + NARTHEX_Z_MAX + 2, LANTERN);
            set(level, box, cx + side, y0 + 3, cz + NARTHEX_Z_MAX + 2, END_ROD);
        }

        // Twin soaring 44-block Gothic Bell Towers (West & East of Narthex)
        for (int side : new int[]{-1, 1}) {
            int tx = cx + side * 14;
            int tz = cz + NARTHEX_Z_MAX - 8;
            buildBellTower(level, box, tx, tz);
        }
    }

    private void buildBellTower(WorldGenLevel level, BoundingBox box, int tx, int tz) {
        int r = 4;
        int shaftTop = FLOOR_Y + 30;
        for (int y = FLOOR_Y; y <= shaftTop; y++) {
            boolean band = (y == FLOOR_Y || y == FLOOR_Y + 12 || y == FLOOR_Y + 22 || y == shaftTop);
            boolean belfry = (y >= FLOOR_Y + 23 && y <= shaftTop - 1);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    boolean edge = Math.abs(dx) == r || Math.abs(dz) == r;
                    boolean corner = Math.abs(dx) == r && Math.abs(dz) == r;
                    if (corner) {
                        set(level, box, tx + dx, y, tz + dz, band ? GOLD : PILLAR);
                        // Outer corner buttress ribs on lower half
                        if (y <= FLOOR_Y + 20) {
                            set(level, box, tx + dx + Integer.signum(dx), y, tz + dz, QUARTZ);
                            set(level, box, tx + dx, y, tz + dz + Integer.signum(dz), QUARTZ);
                        }
                    } else if (edge) {
                        if (belfry && Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
                            set(level, box, tx + dx, y, tz + dz, AIR);
                        } else if (belfry && (Math.abs(dx) <= 2 && Math.abs(dz) == r || Math.abs(dz) <= 2 && Math.abs(dx) == r)) {
                            // Guard railing across belfry window sill (y == FLOOR_Y + 23) to prevent 23b drops!
                            set(level, box, tx + dx, y, tz + dz, (y == FLOOR_Y + 23) ? Blocks.IRON_BARS.defaultBlockState() : AIR);
                        } else if (!belfry && ((Math.abs(dx) == 0 && Math.abs(dz) == r) || (Math.abs(dz) == 0 && Math.abs(dx) == r))
                                && y >= FLOOR_Y + 5 && y <= FLOOR_Y + 19) {
                            set(level, box, tx + dx, y, tz + dz, (y % 2 == 0) ? GLASS_GOLD : GLASS_SKY);
                        } else {
                            set(level, box, tx + dx, y, tz + dz, band ? GOLD : QUARTZ);
                        }
                    } else {
                        set(level, box, tx + dx, y, tz + dz, band ? QUARTZ : AIR);
                    }
                }
            }
        }
        // Ceiling-mounted golden bell + grounded belfry lantern atop central pillar (zero floating!)
        set(level, box, tx, shaftTop - 1, tz, GOLD);
        set(level, box, tx, shaftTop - 2, tz, BELL.setValue(net.minecraft.world.level.block.BellBlock.ATTACHMENT,
                net.minecraft.world.level.block.state.properties.BellAttachType.CEILING));
        set(level, box, tx, FLOOR_Y + 22, tz, PILLAR);
        set(level, box, tx, FLOOR_Y + 23, tz, PILLAR);
        set(level, box, tx, FLOOR_Y + 24, tz, LANTERN);

        // Soaring pyramidal Gothic spire roof + gold cross finial
        for (int step = 0; step <= 11; step++) {
            int rad = Math.max(0, 4 - step / 2);
            int y = shaftTop + 1 + step;
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    if (Math.abs(dx) == rad || Math.abs(dz) == rad || rad == 0) {
                        set(level, box, tx + dx, y, tz + dz, (step % 3 == 0 || rad == 0) ? GOLD : QUARTZ_BLOCK);
                    }
                }
            }
        }
        buildGoldCrossFinial(level, box, tx, shaftTop + 13, tz);
    }

    // ---- 3. Vaulted High Nave / Choir (WardenDepthsPiece craftsmanship!) ----
    private void buildGothicNave(WorldGenLevel level, BoundingBox box, int cx, int cz,
                                 int zMin, int zMax, int halfW, int h, int arcadeX) {
        int y0 = FLOOR_Y;
        int aisleRoofY = y0 + 9;
        int ceilingY = y0 + h;

        for (int dz = zMin; dz <= zMax; dz++) {
            int wz = cz + dz;
            boolean zWall = (dz == zMin || dz == zMax);
            boolean bayPier = ((dz - zMin) % 7 == 0);
            for (int dx = -halfW; dx <= halfW; dx++) {
                int wx = cx + dx;
                int adx = Math.abs(dx);
                boolean xWall = (adx == halfW);

                // Floor: golden processional carpet flanked by alabaster & dark inlay borders
                BlockState floorBs = adx <= 2 ? GLASS_GOLD
                        : (adx == 3 || adx == arcadeX || adx == halfW - 1) ? GOLD
                        : (speckle(wx, wz) > 0.85f ? CALCITE : QUARTZ);
                set(level, box, wx, y0, wz, floorBs);
                set(level, box, wx, y0 - 1, wz, floorBs == GLASS_GOLD ? GLOWSTONE : GILDED);
                // Ethereal diffused ceiling/floor glow along nave & aisles (invisible LightBlock, level 10-11)
                if (!zWall && adx == 0 && (dz - zMin) % 5 == 0) {
                    setSoftLight(level, box, wx, y0 + 2, wz, 10);
                    setSoftLight(level, box, wx, ceilingY - 4, wz, 11);
                } else if (!zWall && adx == arcadeX + 3 && (dz - zMin) % 7 == 3) {
                    setSoftLight(level, box, wx, y0 + 3, wz, 9);
                }

                // Side walls & end walls w/ tall lancet stained-glass windows
                if (xWall || zWall) {
                    for (int y = y0 + 1; y < ceilingY; y++) {
                        boolean aisleWin = xWall && !bayPier && y >= y0 + 3 && y <= aisleRoofY - 2;
                        boolean clereWin = xWall && !bayPier && y >= aisleRoofY + 2 && y <= ceilingY - 3;
                        if (aisleWin || clereWin) {
                            set(level, box, wx, y, wz, (y % 2 == 0) ? GLASS_GOLD : GLASS_SKY);
                        } else {
                            BlockState ws = bayPier ? PILLAR : ((y == y0 + 1 || y == aisleRoofY || y == ceilingY - 1) ? GOLD : QUARTZ);
                            set(level, box, wx, y, wz, ws);
                        }
                    }
                } else {
                    for (int y = y0 + 1; y < ceilingY; y++) {
                        set(level, box, wx, y, wz, AIR);
                    }
                }

                // Interior High Arcade Colonnades (corbelled stair arches & anchored sconces!)
                if (!zWall && adx == arcadeX) {
                    if (bayPier) {
                        for (int y = y0 + 1; y <= ceilingY - 1; y++) {
                            set(level, box, wx, y, wz, (y == y0 + 1 || y == aisleRoofY || y == ceilingY - 1) ? CHISELED : PILLAR);
                        }
                        // Wall sconce hung underneath a quartz corbel bracket (zero floating lantern!)
                        if (((dz - zMin) / 7) % 2 == 1) {
                            set(level, box, wx - Integer.signum(dx), y0 + 6, wz,
                                    Blocks.QUARTZ_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                                            net.minecraft.world.level.block.state.properties.SlabType.TOP));
                            set(level, box, wx - Integer.signum(dx), y0 + 5, wz, HUNG_LANTERN);
                        }
                    } else {
                        // Upper arcade architrave & inverted stair arch haunches
                        set(level, box, wx, aisleRoofY, wz, GOLD);
                        set(level, box, wx, aisleRoofY + 1, wz, QUARTZ);
                        int rem = (dz - zMin) % 7;
                        if (rem == 1) set(level, box, wx, aisleRoofY - 1, wz, stair(Direction.NORTH, Half.TOP));
                        if (rem == 6) set(level, box, wx, aisleRoofY - 1, wz, stair(Direction.SOUTH, Half.TOP));
                    }
                }

                // Side aisle flat terrace + parapet + exterior Flying Buttresses on piers!
                if (adx > arcadeX && adx < halfW) {
                    set(level, box, wx, aisleRoofY, wz, QUARTZ);
                }

                // Transverse ceiling vault ribs anchored solidly across full hall width!
                if (bayPier) {
                    set(level, box, wx, ceilingY - 1, wz, GOLD);
                    if (adx == arcadeX - 1) {
                        set(level, box, wx, ceilingY - 2, wz, stair(dx < 0 ? Direction.EAST : Direction.WEST, Half.TOP));
                    }
                }
            }

            // Pitched A-frame Gothic Stair Roof over high nave + filled gable ends + golden ridge crest!
            for (int step = 0; step <= halfW + 1; step++) {
                int y = ceilingY + (step / 2);
                int lx = cx - halfW - 1 + step;
                int rx = cx + halfW + 1 - step;
                if (step == halfW + 1) {
                    set(level, box, cx, y, wz, QUARTZ);
                    set(level, box, cx, y + 1, wz, GOLD);
                    if (bayPier) {
                        set(level, box, cx, y + 2, wz, LANTERN);
                        set(level, box, cx, y + 3, wz, END_ROD);
                    }
                } else {
                    set(level, box, lx, y, wz, (step % 2 == 0) ? stair(Direction.EAST, Half.BOTTOM) : QUARTZ);
                    set(level, box, rx, y, wz, (step % 2 == 0) ? stair(Direction.WEST, Half.BOTTOM) : QUARTZ);
                }
                // Fill gable triangles on both end walls (no sky holes above Nave/Choir!)
                if (zWall && step > 0) {
                    for (int fx = lx + 1; fx < rx; fx++) {
                        set(level, box, fx, y, wz, (Math.abs(fx - cx) <= 2 && y % 2 == 0) ? GLASS_GOLD : QUARTZ);
                    }
                }
            }

            // Exterior Flying Buttresses arching up from outer aisle piers to clerestory!
            if (bayPier && !zWall) {
                for (int side : new int[]{-1, 1}) {
                    int bx = cx + side * (halfW + 3);
                    for (int y = y0; y <= aisleRoofY + 6; y++) {
                        set(level, box, bx, y, wz, y == aisleRoofY + 6 ? GOLD : PILLAR);
                    }
                    set(level, box, bx, aisleRoofY + 7, wz, LANTERN);
                    set(level, box, bx, aisleRoofY + 8, wz, END_ROD);
                    // Diagonal flying arch struts
                    set(level, box, bx - side, aisleRoofY + 4, wz, QUARTZ);
                    set(level, box, bx - side * 2, aisleRoofY + 5, wz, QUARTZ);
                    set(level, box, bx - side, aisleRoofY + 3, wz, stair(side > 0 ? Direction.WEST : Direction.EAST, Half.TOP));
                    set(level, box, bx - side * 2, aisleRoofY + 4, wz, stair(side > 0 ? Direction.WEST : Direction.EAST, Half.TOP));
                }
            }

            // Hanging gilded chandeliers along high nave center
            if (bayPier && !zWall && ((dz - zMin) / 7) % 2 == 1) {
                for (int y = ceilingY - 1; y >= y0 + 11; y--) {
                    set(level, box, cx, y, wz, y == y0 + 11 ? HUNG_LANTERN : CHAIN);
                }
                set(level, box, cx - 1, y0 + 12, wz, END_ROD);
                set(level, box, cx + 1, y0 + 12, wz, END_ROD);
                set(level, box, cx, y0 + 12, wz - 1, END_ROD);
                set(level, box, cx, y0 + 12, wz + 1, END_ROD);
            }
        }
    }

    // ---- 4. Astral Cloister & Cruciform West/East Transepts ----
    private void buildCloisterAndTransepts(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        int cTop = y0 + CLOISTER_H;
        // Central crossing hall
        for (int dz = CLOISTER_Z_MIN; dz <= CLOISTER_Z_MAX; dz++) {
            for (int dx = -CLOISTER_HALF_W; dx <= CLOISTER_HALF_W; dx++) {
                boolean floorGold = Math.abs(dx) <= 2 || (dz >= 10 && dz <= 14);
                set(level, box, cx + dx, y0, cz + dz, floorGold ? GLASS_GOLD : (Math.hypot(dx, dz - 12) < 9 ? GOLD : QUARTZ));
                set(level, box, cx + dx, y0 - 1, cz + dz, floorGold ? GLOWSTONE : GILDED);
                for (int y = y0 + 1; y < cTop; y++) {
                    boolean zWall = (dz == CLOISTER_Z_MIN || dz == CLOISTER_Z_MAX);
                    boolean xWall = Math.abs(dx) == CLOISTER_HALF_W
                            && (dz < TRANSEPT_Z_MIN + 1 || dz > TRANSEPT_Z_MAX - 1 || y >= y0 + TRANSEPT_H);
                    set(level, box, cx + dx, y, cz + dz, (zWall || xWall) ? ((y == y0 + 1 || y == cTop - 1) ? GOLD : QUARTZ) : AIR);
                }
                set(level, box, cx + dx, cTop, cz + dz, Math.hypot(dx, dz - 12) <= 7 ? AIR : QUARTZ);
            }
        }
        // West & East Transept Wings extending out to ±36!
        for (int side : new int[]{-1, 1}) {
            for (int d = CLOISTER_HALF_W; d <= TRANSEPT_HALF_W; d++) {
                int wx = cx + side * d;
                boolean end = (d == TRANSEPT_HALF_W);
                boolean rib = ((d - CLOISTER_HALF_W) % 6 == 0);
                for (int dz = TRANSEPT_Z_MIN; dz <= TRANSEPT_Z_MAX; dz++) {
                    int wz = cz + dz;
                    boolean zWall = (dz == TRANSEPT_Z_MIN || dz == TRANSEPT_Z_MAX);
                    set(level, box, wx, y0, wz, Math.abs(dz - 12) <= 2 ? GLASS_GOLD : (rib ? GOLD : QUARTZ));
                    set(level, box, wx, y0 - 1, wz, Math.abs(dz - 12) <= 2 ? GLOWSTONE : GILDED);
                    for (int y = y0 + 1; y < y0 + TRANSEPT_H; y++) {
                        if (end || zWall) {
                            boolean win = zWall && !rib && y >= y0 + 4 && y <= y0 + TRANSEPT_H - 4;
                            set(level, box, wx, y, wz, win ? ((y % 2 == 0) ? GLASS_GOLD : GLASS_SKY) : (rib ? PILLAR : QUARTZ));
                        } else {
                            set(level, box, wx, y, wz, AIR);
                        }
                    }
                    set(level, box, wx, y0 + TRANSEPT_H, wz, rib ? GOLD : QUARTZ);
                }
                // Pitched East-West gable roof along Transept
                int midZ = (TRANSEPT_Z_MIN + TRANSEPT_Z_MAX) / 2;
                for (int step = 0; step <= 10; step++) {
                    int y = y0 + TRANSEPT_H + step;
                    set(level, box, wx, y, cz + TRANSEPT_Z_MIN + step, stair(Direction.SOUTH, Half.BOTTOM));
                    set(level, box, wx, y, cz + TRANSEPT_Z_MAX - step, stair(Direction.NORTH, Half.BOTTOM));
                    if (end && step > 0) {
                        for (int zf = TRANSEPT_Z_MIN + step + 1; zf < TRANSEPT_Z_MAX - step; zf++) {
                            set(level, box, wx, y, cz + zf, QUARTZ);
                        }
                    }
                    if (step == 10) set(level, box, wx, y + 1, cz + midZ, GOLD);
                }
            }
            // Big stained-glass Rose Window on each Transept end wall + cross finial!
            buildRoseWindowX(level, box, cx + side * TRANSEPT_HALF_W, y0 + 11, cz + 12, 5);
            buildGoldCrossFinial(level, box, cx + side * TRANSEPT_HALF_W, y0 + TRANSEPT_H + 12, cz + 12);
        }
    }

    // ---- 4B. Soaring 56-block Crossing Lantern Spire ----
    private void buildCrossingSpire(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int base = FLOOR_Y + CLOISTER_H;
        // Octagonal lantern tower (base..base+16)
        for (int y = base; y <= base + 14; y++) {
            boolean band = (y == base || y == base + 14);
            for (int dx = -8; dx <= 8; dx++) {
                for (int dz = -8; dz <= 8; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d >= 6.8 && d <= 8.2) {
                        boolean win = !band && y >= base + 2 && y <= base + 12 && (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz));
                        set(level, box, cx + dx, y, cz + dz, win ? GLASS_GOLD : (band ? GOLD : PILLAR));
                    } else if (d < 6.8 && band && y == base + 14) {
                        set(level, box, cx + dx, y, cz + dz, QUARTZ);
                    }
                }
            }
        }
        // Tapered soaring golden spire needle (base+15..base+32)
        for (int s = 0; s <= 18; s++) {
            int rad = Math.max(0, 7 - (s * 7) / 17);
            int y = base + 15 + s;
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dz = -rad; dz <= rad; dz++) {
                    if (Math.hypot(dx, dz) <= rad + 0.3 && (Math.hypot(dx, dz) >= rad - 1.1 || rad <= 1)) {
                        set(level, box, cx + dx, y, cz + dz, (s % 4 == 0 || rad <= 1) ? GOLD : QUARTZ_BLOCK);
                    }
                }
            }
        }
        set(level, box, cx, base + 34, cz, LANTERN);
        buildGoldCrossFinial(level, box, cx, base + 35, cz);
    }

    // ---- 5. Choir Shrines (Pedestals under the 2 Solar Pylons) ----
    private void buildChoirShrines(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        for (int side : new int[]{-10, 10}) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    set(level, box, cx + side + dx, FLOOR_Y, cz - 16 + dz, (Math.abs(dx) == 2 || Math.abs(dz) == 2) ? GOLD : DEEPSLATE);
                }
            }
            set(level, box, cx + side, FLOOR_Y, cz - 16, LANTERN);
        }
    }

    // ---- 6. Grand 56-block Circular Amphitheater Boss Sanctuary Arena! ----
    private void buildGrandSanctuaryArena(WorldGenLevel level, BoundingBox box, int cx, int scz) {
        int y0 = FLOOR_Y;
        int r = SANCTUM_RADIUS;
        int wallTop = y0 + SANCTUM_H;

        for (int dz = -r - 2; dz <= r + 2; dz++) {
            for (int dx = -r - 2; dx <= r + 2; dx++) {
                double dist = Math.hypot(dx, dz);
                if (dist > r + 1.5) continue;
                int wx = cx + dx, wz = scz + dz;

                // Arena floor: pristine combat sightlines with concentric inlaid gold astrolabe rings & 8 compass rays!
                boolean outerRing = dist >= r - 2.2 && dist <= r - 0.8;
                boolean midRing = dist >= 16.5 && dist <= 18.0;
                boolean innerRing = dist >= 7.5 && dist <= 9.0;
                boolean compassRay = (Math.abs(dx) <= 1 || Math.abs(dz) <= 1 || Math.abs(Math.abs(dx) - Math.abs(dz)) <= 1) && dist >= 7.5 && dist <= r - 1;
                BlockState floorBs = (outerRing || midRing || innerRing || compassRay) ? GOLD
                        : (dist <= 7.5 ? (speckle(wx, wz) > 0.6f ? GLASS_GOLD : QUARTZ)
                        : (speckle(wx, wz) > 0.82f ? CALCITE : QUARTZ));
                set(level, box, wx, y0, wz, floorBs);
                set(level, box, wx, y0 - 1, wz, floorBs == GLASS_GOLD ? GLOWSTONE : GILDED);

                // Cylindrical Gothic perimeter colonnade wall + soaring stained-glass lancets
                if (dist >= r - 0.9 && dist <= r + 0.9) {
                    double ang = Math.atan2(dz, dx);
                    double sector = ((ang + Math.PI) / (Math.PI * 2.0)) * 12.0;
                    boolean pier = Math.abs(sector - Math.round(sector)) < 0.14;
                    boolean southEntry = dz > r - 4 && Math.abs(dx) <= 5;
                    for (int y = y0 + 1; y < wallTop; y++) {
                        if (southEntry && y <= y0 + 9) {
                            set(level, box, wx, y, wz, AIR);
                        } else if (pier) {
                            set(level, box, wx, y, wz, (y == y0 + 1 || y == wallTop - 1) ? GOLD : PILLAR);
                        } else if (y >= y0 + 4 && y <= wallTop - 5) {
                            set(level, box, wx, y, wz, (y % 2 == 0) ? GLASS_GOLD : GLASS_SKY);
                        } else {
                            set(level, box, wx, y, wz, (y == y0 + 1 || y == wallTop - 1) ? GOLD : QUARTZ);
                        }
                    }
                    // Exterior pinnacle atop each of the 12 colonnade piers!
                    if (pier) {
                        set(level, box, wx, wallTop, wz, GOLD);
                        set(level, box, wx, wallTop + 1, wz, PILLAR);
                        set(level, box, wx, wallTop + 2, wz, PILLAR);
                        set(level, box, wx, wallTop + 3, wz, LANTERN);
                        set(level, box, wx, wallTop + 4, wz, END_ROD);
                    }
                } else {
                    // Wide open combat air column inside the 56-block sanctuary!
                    for (int y = y0 + 1; y < wallTop; y++) {
                        set(level, box, wx, y, wz, AIR);
                    }
                    // Soft dreamy atmospheric lighting across the circular boss arena floor & dome
                    if ((dx % 9 == 0 && dz % 9 == 0) && dist <= r - 3) {
                        setSoftLight(level, box, wx, y0 + 3, wz, 10);
                    }
                    if ((dx % 12 == 0 && dz % 12 == 0) && dist <= r - 5) {
                        setSoftLight(level, box, wx, wallTop - 4, wz, 11);
                    }
                }

                // Soaring curved Gothic rib dome converging onto a huge 21-block glowing skylight oculus!
                double frac = Math.min(1.0, dist / r);
                int domeY = wallTop + (int) Math.round(Math.sqrt(Math.max(0.0, 1.0 - frac * frac)) * 12.0);
                if (dist <= 10.5) {
                    set(level, box, wx, domeY, wz, dist >= 9.6 ? GOLD : (dist <= 2.5 ? GLASS_WHITE : GLASS_SKY));
                } else if (dist <= r + 0.5) {
                    double ang = Math.atan2(dz, dx);
                    double sector = ((ang + Math.PI) / (Math.PI * 2.0)) * 12.0;
                    boolean rib = Math.abs(sector - Math.round(sector)) < 0.10;
                    set(level, box, wx, domeY, wz, rib ? GOLD : QUARTZ);
                    // Overlap dome collar near wall rim so zero ring gap opens at y = wallTop + 1!
                    if (dist >= r - 1.4 && domeY > wallTop) {
                        set(level, box, wx, domeY - 1, wz, rib ? GOLD : QUARTZ);
                    }
                }
            }
        }

        // Raised North Apse Throne Dais extending flush to Apse Vault wall (dz = -27..-14)
        for (int dz = -27; dz <= -14; dz++) {
            int step = Math.max(0, Math.min(2, (-14 - dz) / 3));
            int dy = y0 + step;
            for (int dx = -10; dx <= 10; dx++) {
                if (Math.hypot(dx, dz) > r) continue;
                for (int fy = y0 + 1; fy <= dy; fy++) {
                    set(level, box, cx + dx, fy, scz + dz, fy == dy && Math.abs(dx) <= 3 ? GOLD : QUARTZ);
                }
            }
        }
        // Beacon altar sits at EXACT (cx, FLOOR_Y, cz + SANCTUM_CENTER_Z) per WardenDepthsLocatorEvents contract!
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                set(level, box, cx + dx, FLOOR_Y - 1, scz + dz, GOLD);
            }
        }
        set(level, box, cx, FLOOR_Y, scz, Blocks.BEACON.defaultBlockState());

        // Twin ceremonial braziers framing the Throne Dais
        for (int side : new int[]{-7, 7}) {
            set(level, box, cx + side, FLOOR_Y + 3, scz - 19, GOLD);
            set(level, box, cx + side, FLOOR_Y + 4, scz - 19, LANTERN);
            set(level, box, cx + side, FLOOR_Y + 5, scz - 19, END_ROD);
        }

        // Apse Rose Window perched cleanly ABOVE the Apse Reliquary Vault roof (vTop = 190)!
        buildRoseWindowZ(level, box, cx, FLOOR_Y + 21, scz - r, 5);
    }

    // ---- Shared Gothic Helpers ----
    private void buildRoseWindowZ(WorldGenLevel level, BoundingBox box, int cx, int cy, int wz, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                double d = Math.hypot(dx, dy);
                if (d > radius + 0.35) continue;
                BlockState pane = d >= radius - 0.65 ? GOLD
                        : (d <= 1.5 ? GLASS_WHITE
                        : (d <= radius * 0.45 ? GLASS_ORANGE
                        : (d <= radius * 0.72 ? GLASS_GOLD : GLASS_SKY)));
                set(level, box, cx + dx, cy + dy, wz, pane);
            }
        }
    }

    private void buildRoseWindowX(WorldGenLevel level, BoundingBox box, int wx, int cy, int cz, int radius) {
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dy = -radius; dy <= radius; dy++) {
                double d = Math.hypot(dz, dy);
                if (d > radius + 0.35) continue;
                BlockState pane = d >= radius - 0.65 ? GOLD
                        : (d <= 1.5 ? GLASS_WHITE
                        : (d <= radius * 0.45 ? GLASS_ORANGE
                        : (d <= radius * 0.72 ? GLASS_GOLD : GLASS_SKY)));
                set(level, box, wx, cy + dy, cz + dz, pane);
            }
        }
    }

    private void buildGoldCrossFinial(WorldGenLevel level, BoundingBox box, int x, int y, int z) {
        for (int i = 0; i < 6; i++) {
            set(level, box, x, y + i, z, i == 5 ? END_ROD : GOLD);
        }
        set(level, box, x - 1, y + 3, z, GOLD);
        set(level, box, x + 1, y + 3, z, GOLD);
        set(level, box, x, y + 3, z - 1, GOLD);
        set(level, box, x, y + 3, z + 1, GOLD);
    }

    private void carveArchway(WorldGenLevel level, BoundingBox box, int cx, int wz, int halfW, int h) {
        for (int dx = -halfW; dx <= halfW; dx++) {
            for (int y = FLOOR_Y + 1; y <= FLOOR_Y + h; y++) {
                if (Math.abs(dx) == halfW && y >= FLOOR_Y + h - 1) continue;
                set(level, box, cx + dx, y, wz, AIR);
            }
        }
    }

    private void buildSealedGate(WorldGenLevel level, BoundingBox box, int cx, int wz, int halfW, int h) {
        for (int dx = -halfW - 1; dx <= halfW + 1; dx++) {
            for (int y = FLOOR_Y + 1; y <= FLOOR_Y + h + 1; y++) {
                boolean border = (Math.abs(dx) == halfW + 1 || y == FLOOR_Y + h + 1);
                set(level, box, cx + dx, y, wz, border ? GOLD : GLASS_GOLD);
            }
        }
    }

    private static BlockState stair(Direction facing, Half half) {
        return Blocks.QUARTZ_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, facing)
                .setValue(StairBlock.HALF, half);
    }

    private static float speckle(int x, int z) {
        long h = x * 341873128712L + z * 132897987541L;
        h ^= (h >>> 33);
        return ((h & 0xFFFF) / 65535.0f);
    }

    private static float noise2(int x, int z) {
        return (float) (0.5 + 0.5 * Math.sin(x * 0.21 + z * 0.17) * Math.cos(z * 0.19 - x * 0.13));
    }

    private static float noise3(int x, int y, int z) {
        long h = x * 341873128712L + y * 132897987541L + z * 42317861L;
        h = (h ^ (h >>> 16)) * 0x45d9f3bL;
        h ^= (h >>> 16);
        return ((h & 0xFFFF) / 65535.0f);
    }

    private void placeChest(WorldGenLevel level, BoundingBox box, int x, int y, int z,
                            Direction facing, ResourceLocation lootTable, int cx, int cz) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!box.isInside(pos)) return;
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2);
        if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity be) {
            long seed = (x * 73428767L) ^ (z * 912931L) ^ (cx * 31L + cz);
            be.setLootTable(lootTable, seed);
        }
    }

    private void spawnPylon(WorldGenLevel level, BoundingBox box, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!box.isInside(pos)) return;
        SolarPylonEntity p = ModEntities.SOLAR_PYLON.get().create(level.getLevel());
        if (p != null) {
            p.moveTo(x + 0.5, y, z + 0.5, 0, 0);
            p.setPersistenceRequired();
            level.addFreshEntity(p);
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
        } else if (kind == 3) {
            UmbralStalkerEntity e = ModEntities.UMBRAL_STALKER.get().create(level.getLevel());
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

    private void setSoftLight(WorldGenLevel level, BoundingBox box, int x, int y, int z, int lightLevel) {
        BlockPos pos = new BlockPos(x, y, z);
        if (box.isInside(pos) && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lightLevel), 2);
        }
    }

    private void set(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (box.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }
}
