package com.ember.duality.worldgen.spire;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import static com.ember.duality.worldgen.spire.CelestialSpireLayout.*;

/**
 * Handcrafted, pure coordinate-deterministic Gothic interior furnishings, themed wings,
 * secret bell-tower caches, suspended Crossing Armillary, Grand Pipe Organ, Sanctuary Triforium
 * gallery, and the post-boss <b>Apse Reliquary Vault</b> (which reveals the <b>Equinox Forge</b>
 * only after defeating Solariel).
 *
 * <p>Zero chunk-seeded RNG &rarr; zero border seams. Zero ticking filler entities (hoppers/item
 * frames/armor stands) &rarr; keeps Cathedral FPS high.</p>
 */
final class CelestialCathedralInterior {

    private static final BlockState QUARTZ = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    private static final BlockState QUARTZ_BLOCK = Blocks.QUARTZ_BLOCK.defaultBlockState();
    private static final BlockState PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState();
    private static final BlockState CHISELED = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
    private static final BlockState GOLD = Blocks.GOLD_BLOCK.defaultBlockState();
    private static final BlockState GILDED = Blocks.GILDED_BLACKSTONE.defaultBlockState();
    private static final BlockState GLOWSTONE = Blocks.GLOWSTONE.defaultBlockState();
    private static final BlockState LANTERN_SEA = Blocks.SEA_LANTERN.defaultBlockState();
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();
    private static final BlockState HUNG_LANTERN = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    private static final BlockState CHAIN = Blocks.CHAIN.defaultBlockState();
    private static final BlockState END_ROD = Blocks.END_ROD.defaultBlockState();
    private static final BlockState DARK_PLANKS = Blocks.DARK_OAK_PLANKS.defaultBlockState();
    private static final BlockState DARK_LOG = Blocks.DARK_OAK_LOG.defaultBlockState();
    private static final BlockState DARK_FENCE = Blocks.DARK_OAK_FENCE.defaultBlockState();
    private static final BlockState CRIMSON_CARPET = Blocks.RED_CARPET.defaultBlockState();
    private static final BlockState PURPLE_CARPET = Blocks.PURPLE_CARPET.defaultBlockState();
    private static final BlockState GOLD_CARPET = Blocks.YELLOW_CARPET.defaultBlockState();
    private static final BlockState BOOKSHELF = Blocks.BOOKSHELF.defaultBlockState();
    private static final BlockState CHISELED_BOOKSHELF = Blocks.CHISELED_BOOKSHELF.defaultBlockState();
    private static final BlockState LECTERN = Blocks.LECTERN.defaultBlockState();
    private static final BlockState ENCHANTING = Blocks.ENCHANTING_TABLE.defaultBlockState();
    private static final BlockState COPPER = Blocks.WAXED_COPPER_BLOCK.defaultBlockState();
    private static final BlockState IRON_BARS = Blocks.IRON_BARS.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState GLASS_GOLD = Blocks.YELLOW_STAINED_GLASS.defaultBlockState();
    private static final BlockState GLASS_SKY = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
    private static final BlockState GLASS_WHITE = Blocks.WHITE_STAINED_GLASS.defaultBlockState();
    private static final BlockState CHERRY_LEAVES = Blocks.CHERRY_LEAVES.defaultBlockState();
    private static final BlockState AZALEA_LEAVES = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState();
    private static final BlockState GRASS = Blocks.MOSS_BLOCK.defaultBlockState();
    private static final BlockState QUARTZ_SLAB = Blocks.QUARTZ_SLAB.defaultBlockState();
    private static final BlockState DARK_SLAB = Blocks.DARK_OAK_SLAB.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private CelestialCathedralInterior() {}

    static void buildAll(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        buildTerraceProps(level, box, cx, cz);
        buildBellTowerStairsAndSecrets(level, box, cx, cz);
        buildNarthexFurnishings(level, box, cx, cz);
        buildNavePewsAndChapels(level, box, cx, cz);
        buildArmillaryCrossing(level, box, cx, cz + 12);
        buildWestLibrary(level, box, cx, cz);
        buildEastSkyGarden(level, box, cx, cz);
        buildChoirOrganAndStalls(level, box, cx, cz);
        buildSanctuaryGalleryAndThrone(level, box, cx, cz + SANCTUM_CENTER_Z);
        buildApseReliquaryVault(level, box, cx, cz);
    }

    // ---- 0. South Sky Terrace welcome statues, baptismal font & starter supply chest ----
    private static void buildTerraceProps(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        // Welcome marble-gold guardian plinths flanking the south approach
        for (int side : new int[]{-1, 1}) {
            int sx = cx + side * 7;
            int sz = cz + NARTHEX_Z_MAX + 5;
            set(level, box, sx, y0 + 1, sz, CHISELED);
            set(level, box, sx, y0 + 2, sz, PILLAR);
            set(level, box, sx, y0 + 3, sz, PILLAR);
            set(level, box, sx, y0 + 4, sz, GOLD);
            set(level, box, sx, y0 + 5, sz, END_ROD);
            set(level, box, sx - side, y0 + 3, sz, QUARTZ_SLAB);
        }
        // Central welcome lectern + water basin directly off-axis
        set(level, box, cx - 5, y0 + 1, cz + NARTHEX_Z_MAX + 3, LECTERN);
        // Subtle glowing welcome font
        set(level, box, cx + 5, y0 + 1, cz + NARTHEX_Z_MAX + 3, Blocks.WATER_CAULDRON.defaultBlockState());
        // Starter supply chest on the outer South Terrace (no combat mobs here)
        placeChest(level, box, cx - 8, y0 + 1, cz + NARTHEX_Z_MAX + 3, Direction.EAST,
                CelestialSpireBossController.CHEST_COMMON, cx, cz);
    }

    // ---- 1. Twin Bell Towers: navigable spiral stairs + secret belfry caches (no combat mobs) ----
    private static void buildBellTowerStairsAndSecrets(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        for (int side : new int[]{-1, 1}) {
            int tx = cx + side * 14;
            int tz = cz + NARTHEX_Z_MAX - 8;
            // Carve ground-floor arched entry from Narthex into each bell tower
            for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 4; y++) {
                set(level, box, cx + side * 11, y, tz, AIR);
                set(level, box, cx + side * 10, y, tz, AIR);
                set(level, box, tx - side * 4, y, tz, AIR);
                set(level, box, tx - side * 3, y, tz, AIR);
            }
            // Spiral staircase climbing from FLOOR_Y + 1 up to the Belfry floor (FLOOR_Y + 22)
            int[][] ring = {
                {-2, -2}, {-1, -2}, {0, -2}, {1, -2}, {2, -2},
                {2, -1}, {2, 0}, {2, 1}, {2, 2},
                {1, 2}, {0, 2}, {-1, 2}, {-2, 2},
                {-2, 1}, {-2, 0}, {-2, -1}
            };
            // Clear shaft interior cleanly & add central support pillar
            for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 22; y++) {
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        set(level, box, tx + dx, y, tz + dz, (dx == 0 && dz == 0) ? PILLAR : AIR);
                    }
                }
                int idx = (y - FLOOR_Y) % ring.length;
                int sx = ring[idx][0], sz = ring[idx][1];
                int nx = ring[(idx + 1) % ring.length][0], nz = ring[(idx + 1) % ring.length][1];
                set(level, box, tx + sx, y, tz + sz, QUARTZ);
                set(level, box, tx + nx, y, tz + nz, QUARTZ_SLAB);
            }
            // Second pass: stairwell lighting so clear loop never erases lanterns!
            for (int y = FLOOR_Y + 4; y <= FLOOR_Y + 20; y += 4) {
                int idx = (y - FLOOR_Y) % ring.length;
                int sx = ring[idx][0], sz = ring[idx][1];
                setSoftLight(level, box, tx + sx, y + 2, tz + sz, 11);
            }
            // Solid floor slab at Belfry level with safe single-tile exit cutout + iron-bar guard rim
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    set(level, box, tx + dx, FLOOR_Y + 22, tz + dz, QUARTZ);
                }
            }
            set(level, box, tx + 2, FLOOR_Y + 22, tz, AIR);
            set(level, box, tx + 2, FLOOR_Y + 21, tz + 1, QUARTZ);
            set(level, box, tx + 1, FLOOR_Y + 23, tz, Blocks.IRON_BARS.defaultBlockState());
            set(level, box, tx + 2, FLOOR_Y + 23, tz - 1, Blocks.IRON_BARS.defaultBlockState());
            // Secret Belfry Relic Chest & marker pedestal (never overlaps!)
            set(level, box, tx - side * 2, FLOOR_Y + 23, tz - 2, GOLD);
            set(level, box, tx - side * 2, FLOOR_Y + 24, tz - 2, END_ROD);
            placeChest(level, box, tx + side * 2, FLOOR_Y + 23, tz - 2,
                    Direction.SOUTH,
                    CelestialSpireBossController.CHEST_RARE, cx, cz);
            if (side > 0) {
                // East Astronomer's cache extras
                set(level, box, tx - 1, FLOOR_Y + 23, tz + 2, LECTERN);
                set(level, box, tx, FLOOR_Y + 23, tz + 2, Blocks.COPPER_BLOCK.defaultBlockState());
                set(level, box, tx, FLOOR_Y + 24, tz + 2, Blocks.LIGHTNING_ROD.defaultBlockState());
            } else {
                // West Belfry reliquary shelf
                set(level, box, tx - 1, FLOOR_Y + 23, tz + 2, BOOKSHELF);
                set(level, box, tx, FLOOR_Y + 23, tz + 2, CHISELED_BOOKSHELF);
            }
            setSoftLight(level, box, tx, FLOOR_Y + 25, tz, 11);
        }
    }

    // ---- 1B. Narthex interior furnishings ----
    private static void buildNarthexFurnishings(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        for (int side : new int[]{-1, 1}) {
            // Tall gilded candelabra flanking the entry aisle
            int lx = cx + side * 6;
            for (int lz : new int[]{cz + 58, cz + 68}) {
                set(level, box, lx, y0 + 1, lz, GOLD);
                set(level, box, lx, y0 + 2, lz, IRON_BARS);
                set(level, box, lx, y0 + 3, lz, IRON_BARS);
                set(level, box, lx, y0 + 4, lz, END_ROD);
                set(level, box, lx + side, y0 + 3, lz, LANTERN);
            }
            // Side planters with golden-pink blossoms
            set(level, box, cx + side * 9, y0 + 1, cz + 61, CHISELED);
            set(level, box, cx + side * 9, y0 + 2, cz + 61, AZALEA_LEAVES);
            set(level, box, cx + side * 9, y0 + 1, cz + 67, CHISELED);
            set(level, box, cx + side * 9, y0 + 2, cz + 67, CHERRY_LEAVES);
        }
    }

    // ---- 2. Nave of Radiance: Warm Dark-Oak Pews, Candelabras & 4 Arched Side Chapels ----
    private static void buildNavePewsAndChapels(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        // 4 neat rows of cathedral pews on each side of the wide central combat aisle (keeps dx=-3..+3 completely open!)
        int[] pewZs = {cz + 33, cz + 37, cz + 42, cz + 47};
        for (int side : new int[]{-1, 1}) {
            for (int pz : pewZs) {
                for (int d = 4; d <= 6; d++) {
                    set(level, box, cx + side * d, y0 + 1, pz, darkStair(Direction.SOUTH, Half.BOTTOM));
                }
                // Gilded pew armrest + warm crimson runner
                set(level, box, cx + side * 7, y0 + 1, pz, DARK_PLANKS);
                set(level, box, cx + side * 4, y0 + 1, pz + 1, CRIMSON_CARPET);
                set(level, box, cx + side * 5, y0 + 1, pz + 1, CRIMSON_CARPET);
            }
            // Tall candelabras at aisle bays
            for (int czl : new int[]{cz + 31, cz + 45}) {
                int bx = cx + side * 7;
                set(level, box, bx, y0 + 1, czl, CHISELED);
                set(level, box, bx, y0 + 2, czl, IRON_BARS);
                set(level, box, bx, y0 + 3, czl, IRON_BARS);
                set(level, box, bx, y0 + 4, czl, LANTERN);
                set(level, box, bx, y0 + 5, czl, END_ROD);
            }
            // Side Chapels in the outer aisles (dx = ±10..±14) — framed by subtle alcoves!
            // North Chapel (cz + 32): Holy Font / Duality Altar
            int nx = cx + side * 12;
            set(level, box, nx, y0 + 1, cz + 32, side < 0 ? Blocks.WATER_CAULDRON.defaultBlockState() : CHISELED);
            set(level, box, nx, y0 + 2, cz + 32, side < 0 ? AIR : END_ROD);
            set(level, box, nx + side, y0 + 1, cz + 30, BOOKSHELF);
            set(level, box, nx + side, y0 + 2, cz + 30, BOOKSHELF);
            set(level, box, nx + side, y0 + 1, cz + 34, GOLD);
            set(level, box, nx + side, y0 + 2, cz + 34, LANTERN);
            // South Chapel (cz + 46): Study Lectern & gilded reliquary stand (reward chests appear on room clear!)
            set(level, box, nx, y0 + 1, cz + 46, LECTERN);
            set(level, box, nx + side, y0 + 1, cz + 48, BOOKSHELF);
            set(level, box, nx + side, y0 + 2, cz + 48, CHISELED_BOOKSHELF);
            set(level, box, nx + side, y0 + 1, cz + 44, CHISELED);
            set(level, box, nx + side, y0 + 2, cz + 44, AZALEA_LEAVES);
            setSoftLight(level, box, nx, y0 + 3, cz + 40, 10);
            setSoftLight(level, box, cx + side * 13, y0 + 3, cz + 51, 10);
        }
    }

    // ---- 3. Astral Cloister Crossing: Mirror Reflection Pool & Suspended Armillary Sphere ----
    private static void buildArmillaryCrossing(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        // Shallow glowing mirror reflection ring around central dais (r = 5.5..7.5)
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz);
                if (d >= 5.2 && d <= 7.2 && Math.abs(dx) > 2 && Math.abs(dz) > 2) {
                    set(level, box, cx + dx, y0 - 1, cz + dz, LANTERN_SEA);
                    set(level, box, cx + dx, y0, cz + dz, WATER);
                }
            }
        }
        // Suspended glowing golden Armillary Sphere (y = FLOOR_Y + 9..17) right below the crossing skylight spire!
        int sy = y0 + 11;
        for (int a = -5; a <= 5; a++) {
            for (int b = -5; b <= 5; b++) {
                double d = Math.hypot(a, b);
                if (d >= 4.4 && d <= 5.4) {
                    set(level, box, cx + a, sy + b, cz, GOLD);
                    set(level, box, cx, sy + b, cz + a, GLASS_SKY);
                    set(level, box, cx + a, sy, cz + b, (Math.abs(a) == 5 || Math.abs(b) == 5) ? LANTERN_SEA : GOLD);
                }
            }
        }
        set(level, box, cx, sy, cz, GLOWSTONE);
        set(level, box, cx, sy + 1, cz, END_ROD);
        set(level, box, cx, sy - 1, cz, END_ROD);
        // Anchor Armillary Sphere firmly to Crossing ceiling with central vertical chain (zero floating!)
        for (int cy = sy + 6; cy <= y0 + CLOISTER_H; cy++) {
            set(level, box, cx, cy, cz, CHAIN);
        }
        // 4 corner Reliquary Display Pillars framing the crossing
        for (int sx : new int[]{-11, 11}) {
            for (int sz : new int[]{-9, 9}) {
                set(level, box, cx + sx, y0 + 1, cz + sz, CHISELED);
                set(level, box, cx + sx, y0 + 2, cz + sz, GOLD);
                set(level, box, cx + sx, y0 + 3, cz + sz, GLASS_GOLD);
                set(level, box, cx + sx, y0 + 4, cz + sz, LANTERN);
                set(level, box, cx + sx, y0 + 5, cz + sz, END_ROD);
            }
        }
        setSoftLight(level, box, cx, y0 + 5, cz, 11);
    }

    // ---- 4A. West Wing: Sanctuary Library (2-story bookshelves + full Lv.30 Enchanting Table!) ----
    private static void buildWestLibrary(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        int lx = cx - 26; // center of West Transept (cx-36 .. cx-16)
        int lz = cz + 12;
        // Warm dark-oak floor inlay inside library
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                if (Math.abs(dx) >= 7 || Math.abs(dz) >= 7) {
                    set(level, box, lx + dx, y0, lz + dz, DARK_PLANKS);
                } else if (Math.abs(dz) > 2 && Math.abs(dx) > 2) {
                    set(level, box, lx + dx, y0 + 1, lz + dz, PURPLE_CARPET);
                }
            }
        }
        // Full Lv.30 Enchanting Table ring right at the center of the West Library
        set(level, box, lx, y0, lz, GLOWSTONE);
        set(level, box, lx, y0 + 1, lz, ENCHANTING);
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
                if (dz == 2 && Math.abs(dx) <= 1) continue; // open doorway facing South
                if (dx == 2 && Math.abs(dz) <= 1) continue; // open doorway facing East toward Crossing
                set(level, box, lx + dx, y0 + 1, lz + dz, BOOKSHELF);
                set(level, box, lx + dx, y0 + 2, lz + dz, BOOKSHELF); // 20 real bookshelves => full Lv.30 enchanting!
            }
        }
        // Towering 2-story wall bookcases along North, South, and West walls
        for (int dz : new int[]{-9, 9}) {
            for (int dx = -8; dx <= 8; dx++) {
                if (Math.abs(dx) <= 1) continue; // keep arched windows peeking through
                for (int h = 1; h <= 6; h++) {
                    set(level, box, lx + dx, y0 + h, lz + dz, h == 4 ? DARK_SLAB : BOOKSHELF);
                }
            }
        }
        // Upper mezzanine wooden balcony along West end wall (fence anchored on edge + ladder access!)
        for (int dz = -8; dz <= 8; dz++) {
            set(level, box, lx - 7, y0 + 5, lz + dz, DARK_PLANKS);
            set(level, box, lx - 6, y0 + 5, lz + dz, DARK_PLANKS);
            if (dz != 7) {
                set(level, box, lx - 6, y0 + 6, lz + dz, DARK_FENCE);
            }
        }
        // Climbable ladder connecting ground floor (y0+1) to mezzanine balcony (y0+5)
        for (int ly = y0 + 1; ly <= y0 + 5; ly++) {
            set(level, box, lx - 5, ly, lz + 7, Blocks.LADDER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.EAST));
        }
        // Study lecterns + warm hanging chandelier anchored straight to ceiling (y0+17)!
        set(level, box, lx + 5, y0 + 1, lz - 5, LECTERN);
        set(level, box, lx + 5, y0 + 1, lz + 5, LECTERN);
        for (int sy = y0 + 17; sy >= y0 + 9; sy--) {
            set(level, box, lx, sy, lz, sy == y0 + 9 ? HUNG_LANTERN : CHAIN);
        }
        setSoftLight(level, box, lx, y0 + 4, lz, 11);
        setSoftLight(level, box, lx - 5, y0 + 7, lz, 10);
        setSoftLight(level, box, lx - 7, y0 + 3, lz - 7, 10);
        setSoftLight(level, box, lx - 7, y0 + 3, lz + 7, 10);
        setSoftLight(level, box, lx + 7, y0 + 3, lz - 7, 10);
        setSoftLight(level, box, lx + 7, y0 + 3, lz + 7, 10);
    }

    // ---- 4B. East Wing: Hanging Sky Garden (NO Equinox Forge here — unlocked in post-boss Vault!) ----
    private static void buildEastSkyGarden(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        int gx = cx + 26; // center of East Transept (cx+16 .. cx+36)
        int gz = cz + 12;
        // Lush mossy garden terrace + golden stepping stones
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= 7.8 && Math.abs(dz) > 2) {
                    set(level, box, gx + dx, y0, gz + dz, (dx * dz) % 5 == 0 ? GLOWSTONE : GRASS);
                    if (Math.abs(dx) >= 3 && (dx + dz) % 4 == 0) {
                        set(level, box, gx + dx, y0 + 1, gz + dz,
                                ((dx * 3 + dz) & 4) == 0 ? Blocks.PINK_TULIP.defaultBlockState() : Blocks.DANDELION.defaultBlockState());
                    }
                }
            }
        }
        // Central celestial fountain pool
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.hypot(dx, dz);
                if (d <= 3.1) {
                    set(level, box, gx + dx, y0, gz + dz, d >= 2.2 ? QUARTZ : WATER);
                    if (d < 2.2) set(level, box, gx + dx, y0 - 1, gz + dz, LANTERN_SEA);
                }
            }
        }
        set(level, box, gx, y0 + 1, gz, PILLAR);
        set(level, box, gx, y0 + 2, gz, GOLD);
        set(level, box, gx, y0 + 3, gz, WATER);
        set(level, box, gx, y0 + 4, gz, LANTERN_SEA);
        // Twin sculpted celestial cherry & flowering azalea trees framing the fountain
        for (int side : new int[]{-1, 1}) {
            int tx = gx + side * 5;
            int tz = gz + side * 5;
            for (int h = 1; h <= 5; h++) {
                set(level, box, tx, y0 + h, tz, DARK_LOG);
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dy = 4; dy <= 7; dy++) {
                        double d = Math.hypot(Math.hypot(dx, dz), (dy - 5.2) * 1.3);
                        if (d <= 2.6) {
                            set(level, box, tx + dx, y0 + dy, tz + dz,
                                    (side > 0 ? CHERRY_LEAVES : AZALEA_LEAVES));
                        }
                    }
                }
            }
            set(level, box, tx + 2, y0 + 3, tz, HUNG_LANTERN);
            set(level, box, tx - 2, y0 + 3, tz, HUNG_LANTERN);
        }
        // Contained recessed glow-channel basin along East garden waterfall wall (zero floor flooding!)
        for (int dz = -3; dz <= 3; dz++) {
            if (Math.abs(dz) == 3) {
                set(level, box, gx + 9, y0, gz + dz, QUARTZ);
                set(level, box, gx + 8, y0, gz + dz, QUARTZ);
            } else {
                set(level, box, gx + 9, y0 - 1, gz + dz, LANTERN_SEA);
                set(level, box, gx + 9, y0, gz + dz, WATER);
                set(level, box, gx + 8, y0, gz + dz, QUARTZ);
                if (dz % 2 == 0) {
                    set(level, box, gx + 9, y0 + 2, gz + dz, LANTERN_SEA);
                }
            }
        }
        setSoftLight(level, box, gx, y0 + 5, gz, 11);
        setSoftLight(level, box, gx - 7, y0 + 3, gz - 7, 10);
        setSoftLight(level, box, gx - 7, y0 + 3, gz + 7, 10);
    }

    // ---- 5. Choir of Dawn: Grand Golden Pipe Organ & Choir Stalls ----
    private static void buildChoirOrganAndStalls(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y;
        // Twin soaring 14-block Golden Pipe Organ towers flanking Gate III on the North wall!
        int orgZ = cz + CHOIR_Z_MIN + 2;
        for (int side : new int[]{-1, 1}) {
            int baseX = cx + side * 11;
            // Console base & keyboard ledge
            for (int dx = -3; dx <= 3; dx++) {
                set(level, box, baseX + dx, y0 + 1, orgZ, DARK_PLANKS);
                set(level, box, baseX + dx, y0 + 2, orgZ, GOLD);
                set(level, box, baseX + dx, y0 + 3, orgZ, CHISELED);
                set(level, box, baseX + dx, y0 + 2, orgZ + 1, darkStair(Direction.NORTH, Half.BOTTOM));
                // Towering graduated organ pipes (capped cleanly below side-aisle roof y0+9 so zero roof clipping!)
                int pipeH = (Math.abs(baseX + dx - cx) >= 9)
                        ? Math.max(1, 3 - Math.abs(dx))
                        : 12 - Math.abs(dx) * 2;
                for (int y = y0 + 4; y <= y0 + 4 + pipeH; y++) {
                    set(level, box, baseX + dx, y, orgZ, (Math.abs(dx) % 2 == 0) ? GOLD : COPPER);
                }
                if (y0 + 5 + pipeH <= y0 + 8 || Math.abs(baseX + dx - cx) < 9) {
                    set(level, box, baseX + dx, y0 + 5 + pipeH, orgZ, END_ROD);
                }
            }
            // Tiered Choir Stalls running along outer West/East walls (keeps central 18b arena wide open!)
            for (int sz = cz - 24; sz <= cz - 8; sz++) {
                set(level, box, cx + side * 14, y0 + 1, sz, darkStair(side < 0 ? Direction.WEST : Direction.EAST, Half.BOTTOM));
                set(level, box, cx + side * 15, y0 + 1, sz, DARK_PLANKS);
                set(level, box, cx + side * 15, y0 + 2, sz, darkStair(side < 0 ? Direction.WEST : Direction.EAST, Half.BOTTOM));
                if ((sz - (cz - 24)) % 5 == 0 && sz != cz - 16) {
                    set(level, box, cx + side * 13, y0 + 1, sz, GOLD_CARPET);
                    set(level, box, cx + side * 12, y0 + 1, sz, LECTERN);
                }
            }
            // Elevated altar sconces flanking the Choir Solar Pylon pedestals + outer corner soft lighting
            set(level, box, cx + side * 10, y0 + 1, cz - 12, CHISELED);
            set(level, box, cx + side * 10, y0 + 2, cz - 12, END_ROD);
            setSoftLight(level, box, cx + side * 14, y0 + 3, cz - 27, 10);
            setSoftLight(level, box, cx + side * 14, y0 + 3, cz - 5, 10);
        }
        setSoftLight(level, box, cx, y0 + 6, cz - 16, 11);
    }

    // ---- 6. Grand Sanctuary Arena: Upper Triforium Gallery, Pillar Candelabras & Royal Throne Backing ----
    private static void buildSanctuaryGalleryAndThrone(WorldGenLevel level, BoundingBox box, int cx, int scz) {
        int y0 = FLOOR_Y;
        int r = SANCTUM_RADIUS;
        int galY = y0 + 13;
        // Upper circular Triforium Gallery balcony hugging inner perimeter (r-3 .. r-1) — zero interference w/ ground combat!
        for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
                double dist = Math.hypot(dx, dz);
                if (dist >= r - 3.2 && dist <= r - 0.9) {
                    // Leave clean headroom directly over south entry and behind north apse rose window
                    if (dz > r - 6 && Math.abs(dx) <= 6) continue;
                    if (dz < -r + 5 && Math.abs(dx) <= 8) continue;
                    set(level, box, cx + dx, galY, scz + dz, dist >= r - 1.5 ? GOLD : QUARTZ);
                    if (dist <= r - 2.3) {
                        set(level, box, cx + dx, galY + 1, scz + dz, IRON_BARS);
                    }
                    if (((dx + dz) & 7) == 0) {
                        setSoftLight(level, box, cx + dx, galY + 2, scz + dz, 10);
                    }
                }
            }
        }
        // 12 tall royal wall sconces mounted flush against the 12 colonnade piers (outside combat path)
        for (int i = 0; i < 12; i++) {
            double ang = i * (Math.PI * 2.0 / 12.0);
            int px = cx + (int) Math.round(Math.cos(ang) * (r - 2));
            int pz = scz + (int) Math.round(Math.sin(ang) * (r - 2));
            if (pz > scz + r - 5 && Math.abs(px - cx) <= 6) continue;
            if (pz < scz - r + 4 && Math.abs(px - cx) <= 5) continue;
            set(level, box, px, y0 + 5, pz, GOLD);
            set(level, box, px, y0 + 6, pz, LANTERN);
            set(level, box, px, y0 + 7, pz, END_ROD);
        }
        // Royal crimson velvet drapes & twin angel wing statues behind Solariel's Throne Dais
        for (int side : new int[]{-1, 1}) {
            int sx = cx + side * 6;
            for (int y = y0 + 3; y <= y0 + 11; y++) {
                set(level, box, sx, y, scz - 25, PILLAR);
                if (y >= y0 + 6 && y <= y0 + 10) {
                    set(level, box, sx + side * (y - y0 - 5) / 2, y, scz - 25, GLASS_WHITE);
                }
            }
            for (int y = y0 + 3; y <= y0 + 9; y++) {
                set(level, box, cx + side * 4, y, scz - 26, Blocks.RED_WOOL.defaultBlockState());
            }
        }
        // Runner leading from dais edge to sealed Apse Vault door
        for (int dz = -27; dz <= -14; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                set(level, box, cx + dx, y0 + (dz <= -20 ? 3 : (dz <= -17 ? 2 : 1)), scz + dz, CRIMSON_CARPET);
            }
        }
    }

    // ---- 7. Apse Reliquary Vault (HIDDEN behind sealed golden-glass gate until Solariel is slain!) ----
    private static void buildApseReliquaryVault(WorldGenLevel level, BoundingBox box, int cx, int cz) {
        int y0 = FLOOR_Y + 2; // matches raised throne dais floor
        int vTop = y0 + VAULT_H;
        // Carve clean 7x6 approach archway through curved Sanctum shell at dz = VAULT_GATE_Z + 1 (-86)
        for (int dx = -3; dx <= 3; dx++) {
            set(level, box, cx + dx, y0 - 1, cz + VAULT_GATE_Z + 1, GILDED);
            set(level, box, cx + dx, y0, cz + VAULT_GATE_Z + 1, GOLD);
            for (int y = y0 + 1; y <= y0 + 6; y++) {
                set(level, box, cx + dx, y, cz + VAULT_GATE_Z + 1, AIR);
            }
        }
        // Under-support keel beneath vault
        for (int dz = VAULT_Z_MIN; dz <= VAULT_Z_MAX; dz++) {
            for (int dx = -VAULT_HALF_W; dx <= VAULT_HALF_W; dx++) {
                set(level, box, cx + dx, y0 - 1, cz + dz, GLOWSTONE);
                set(level, box, cx + dx, y0 - 2, cz + dz, GILDED);
                set(level, box, cx + dx, y0 - 3, cz + dz, QUARTZ_BLOCK);
                // Vault floor
                boolean goldTrim = Math.abs(dx) <= 2 || Math.abs(dx) == VAULT_HALF_W - 1 || dz == VAULT_Z_MIN + 1;
                set(level, box, cx + dx, y0, cz + dz, goldTrim ? GOLD : QUARTZ);
                boolean wall = (Math.abs(dx) == VAULT_HALF_W || dz == VAULT_Z_MIN || dz == VAULT_Z_MAX);
                for (int y = y0 + 1; y < vTop; y++) {
                    if (wall) {
                        boolean sealedDoor = (dz == VAULT_Z_MAX && Math.abs(dx) <= 3 && y <= y0 + 6);
                        boolean win = (dz == VAULT_Z_MIN && Math.abs(dx) <= 2 && y >= y0 + 3 && y <= vTop - 3);
                        set(level, box, cx + dx, y, cz + dz,
                                sealedDoor ? GLASS_GOLD
                                : (win ? GLASS_SKY
                                : (y == y0 + 1 || y == vTop - 1 ? GOLD : (Math.abs(dx) == VAULT_HALF_W ? PILLAR : QUARTZ))));
                    } else {
                        set(level, box, cx + dx, y, cz + dz, AIR);
                    }
                }
                set(level, box, cx + dx, vTop, cz + dz, Math.hypot(dx, dz - VAULT_CENTER_Z) <= 4 ? GLASS_GOLD : QUARTZ);
            }
        }
        // Decorative gilded plinths ready for Equinox Forge (center) & 3 Boss/Rare chests (spawned on Solariel defeat!)
        set(level, box, cx, y0, cz + VAULT_CENTER_Z, GLOWSTONE);
        for (int side : new int[]{-1, 1}) {
            set(level, box, cx + side * 6, y0 + 1, cz + VAULT_CENTER_Z - 3, CHISELED);
            set(level, box, cx + side * 6, y0 + 2, cz + VAULT_CENTER_Z - 3, END_ROD);
            set(level, box, cx + side * 6, y0 + 1, cz + VAULT_CENTER_Z + 3, CHISELED);
            set(level, box, cx + side * 6, y0 + 2, cz + VAULT_CENTER_Z + 3, LANTERN);
        }
        setSoftLight(level, box, cx, y0 + 4, cz + VAULT_CENTER_Z, 11);
        setSoftLight(level, box, cx, y0 + 8, cz + VAULT_CENTER_Z, 11);
    }

    private static BlockState darkStair(Direction facing, Half half) {
        return Blocks.DARK_OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, facing)
                .setValue(StairBlock.HALF, half);
    }

    private static void placeChest(WorldGenLevel level, BoundingBox box, int x, int y, int z,
                                   Direction facing, ResourceLocation lootTable, int cx, int cz) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!box.isInside(pos)) return;
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2);
        if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity be) {
            long seed = (x * 73428767L) ^ (z * 912931L) ^ (cx * 31L + cz);
            be.setLootTable(lootTable, seed);
        }
    }

    private static void setSoftLight(WorldGenLevel level, BoundingBox box, int x, int y, int z, int lightLevel) {
        BlockPos pos = new BlockPos(x, y, z);
        if (box.isInside(pos) && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lightLevel), 2);
        }
    }

    private static void set(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        if (box.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }
}
