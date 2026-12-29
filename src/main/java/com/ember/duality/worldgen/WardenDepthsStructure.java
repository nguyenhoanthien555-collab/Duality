package com.ember.duality.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Root structure of the Warden Depths dungeon and the single entry point for its generation.
 * <p>
 * This class decides <em>where</em> the dungeon anchors and hands off to {@link WardenDepthsGenerator}
 * for <em>what</em> gets built. The layout is rolled eagerly from a seed derived from the dungeon's own
 * chunk, so the dungeon is fully determined by the world seed and where it sits.
 * <p>
 * One dungeon is registered as several structure starts, not one. A start can only build inside a
 * 17x17-chunk window around itself and the dungeon is nearly twice that long, so a single start physically
 * cannot reach its own far end — {@link WardenDepthsSiting} explains the mechanism and holds the
 * arithmetic. What that means here is that {@link #findGenerationPoint} is asked about a <em>shard</em>
 * chunk and answers on behalf of whichever dungeon has rooms to build from it, which is not usually the
 * dungeon that chunk anchors:
 * <ul>
 *   <li>the chunk offered by the structure set is a candidate shard, so the dungeons around it are the
 *       ones considered, found on {@link WardenDepthsSiting}'s own dungeon grid;</li>
 *   <li>every gate below — distance from spawn, biome, the anchor — is decided from the <em>dungeon's</em>
 *       chunk rather than the shard's, so all shards of a dungeon reach the same verdict. A gate that
 *       varied per shard would let part of a dungeon generate and the rest not;</li>
 *   <li>the stub is anchored at the dungeon, so vanilla's biome check at the stub position also asks the
 *       same question of every shard.</li>
 * </ul>
 */
public class WardenDepthsStructure extends Structure {

    public static final Codec<WardenDepthsStructure> CODEC = simpleCodec(WardenDepthsStructure::new);

    /** Central toggle to temporarily disable natural Warden Depths world generation while preserving content & debug commands. */
    public static final boolean WARDEN_DEPTHS_WORLDGEN_ENABLED = true;

    /**
     * Offsets from the dungeon anchor, as {@code {x, z}} pairs, that the castle's terrain is sampled at.
     * <p>
     * Nine points across the cathedral's own 45x45 footprint, and four out in the wider castle - west wing,
     * east wing, courtyard, gatehouse. The cathedral's samples outnumber the rest because the cathedral is
     * what has to sit on the ground; the outer four are there so a site that slopes across the whole castle
     * pulls the floor with it instead of being ignored.
     * <p>
     * Offsets from the <em>dungeon's</em> chunk, so every shard samples the same thirteen columns and reaches
     * the same floor. A shard that anchored the dungeon a block higher than its neighbours would tear the
     * dungeon in half at the seam.
     */
    private static final int[][] CASTLE_SAMPLES = {
            {2, 2}, {22, 2}, {42, 2},
            {2, 22}, {22, 22}, {42, 22},
            {2, 42}, {22, 42}, {42, 42},
            {-22, 22}, {66, 22}, {22, -22}, {22, -56},
    };

    /** Chunks from world origin a dungeon must be to generate, so no dungeon lands on top of spawn. */
    private static final int SPAWN_EXCLUSION_CHUNKS = 1000 / 16;

    /** Southern spine sample offsets from {@code minZ} covering the corridor and 131x131 final chamber. */
    private static final int[] SPINE_SAMPLE_OFFSETS_Z = {100, 200, 300, 390, 450};
    /** Minimum solid rock/ground blocks required above the underground corridor and boss chamber roofs. */
    private static final int MIN_OVERBURDEN = 4;

    /**
     * Height the ownership probe plans at.
     * <p>
     * Any value works. The planner offsets every room's Y from the anchor and compares rooms only against
     * each other, so which shard owns which room is independent of the anchor's height — meaning ownership
     * can be settled before the world is sampled at all, and the heightmap is only touched for the shard
     * that turns out to have something to build. {@code WardenDepthsShardingTest} holds that independence.
     */
    private static final int PROBE_Y = 0;

    public WardenDepthsStructure(StructureSettings settings) {
        super(settings);
    }


    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!WARDEN_DEPTHS_WORLDGEN_ENABLED) {
            return Optional.empty();
        }

        ChunkPos shard = context.chunkPos();
        if (!WardenDepthsSiting.isShardChunk(shard)) {
            return Optional.empty();
        }

        for (ChunkPos dungeonChunk : WardenDepthsSiting.dungeonsReaching(context.seed(), shard)) {
            long distSq = (long) dungeonChunk.x * dungeonChunk.x + (long) dungeonChunk.z * dungeonChunk.z;
            if (distSq < (long) SPAWN_EXCLUSION_CHUNKS * SPAWN_EXCLUSION_CHUNKS) {
                continue;
            }

            long layoutSeed = WardenDepthsSiting.layoutSeed(context.seed(), dungeonChunk);

            // Free of the world, so the great majority of candidates are rejected without sampling terrain.
            WardenDepthsLayout probe = WardenDepthsGenerator.plan(layoutSeed,
                    new BlockPos(dungeonChunk.getMinBlockX(), PROBE_Y, dungeonChunk.getMinBlockZ()));
            if (!WardenDepthsGenerator.hasRoomsFor(probe, shard)) {
                continue;
            }

            BlockPos anchor = findAnchor(context, dungeonChunk);
            if (anchor == null) {
                continue;
            }
            WardenDepthsLayout layout = WardenDepthsGenerator.plan(layoutSeed, anchor);

            return Optional.of(new GenerationStub(anchor,
                    builder -> WardenDepthsGenerator.assemble(builder, layout, shard)));
        }

        return Optional.empty();
    }


    /**
     * Picks the floor the castle stands on: the median of thirteen terrain samples across its footprint.
     * <p>
     * The median rather than one corner. A 133x113 castle anchored off a single column at its north-west
     * corner ended up with the cathedral's far side tens of blocks out on any slope - the gatehouse hanging in
     * the air on a downhill site, the wings swallowed on an uphill one. The median also shrugs off the two
     * cases a mean would not: one column down a ravine, and one column up a spire.
     * <p>
     * The castle is not levelled onto this floor by force. {@code terrain_adaptation: beard_box} carves the
     * terrain out of every room's bounding box and raises ground to meet its underside, and each surface room
     * lays its own foundation down to the rock it finds, so the residual slope is absorbed rather than
     * flattened into a plateau.
     * <p>
     * Clamped below so the full descent to the boss floor stays inside the world, and above so the towers stay
     * inside the build height.
     */
    private static BlockPos findAnchor(GenerationContext context, ChunkPos dungeonChunk) {
        int minX = dungeonChunk.getMinBlockX();
        int minZ = dungeonChunk.getMinBlockZ();

        int[] samples = new int[CASTLE_SAMPLES.length];
        for (int i = 0; i < CASTLE_SAMPLES.length; i++) {
            samples[i] = context.chunkGenerator().getFirstOccupiedHeight(
                    minX + CASTLE_SAMPLES[i][0], minZ + CASTLE_SAMPLES[i][1],
                    Heightmap.Types.OCEAN_FLOOR_WG,
                    context.heightAccessor(),
                    context.randomState()
            );
        }
        java.util.Arrays.sort(samples);
        int surfaceY = samples[samples.length / 2];

        int minLegalY = WardenDepthTier.lowestLegalFloor(context.heightAccessor().getMinBuildHeight());
        int maxLegalY = WardenDepthTier.highestLegalFloor(context.heightAccessor().getMaxBuildHeight());
        int y = Math.max(minLegalY, Math.min(surfaceY, maxLegalY));

        // Deterministic spine height check across all shards: reject sites where the corridor or
        // final boss chamber roof would breach the terrain surface along the 452-block southern spine.
        int corridorRoof = y - WardenDepthTier.SURFACE_DROP + WardenRoomType.CORRIDOR_SEGMENT.height() - 1;
        int chamberRoof = y - WardenDepthTier.totalDescent() + WardenRoomType.FINAL_BOSS_CHAMBER.height() - 1;
        int spineCentreX = minX + 22;
        for (int dz : SPINE_SAMPLE_OFFSETS_Z) {
            int sampleZ = minZ + dz;
            int minRequired = (dz >= 350 ? chamberRoof : corridorRoof) + MIN_OVERBURDEN;
            if (context.chunkGenerator().getFirstOccupiedHeight(
                    spineCentreX, sampleZ,
                    Heightmap.Types.OCEAN_FLOOR_WG,
                    context.heightAccessor(),
                    context.randomState()) < minRequired) {
                return null;
            }
            if (dz >= 350) {
                for (int dx : new int[]{-20, 64}) {
                    if (context.chunkGenerator().getFirstOccupiedHeight(
                            minX + dx, sampleZ,
                            Heightmap.Types.OCEAN_FLOOR_WG,
                            context.heightAccessor(),
                            context.randomState()) < minRequired) {
                        return null;
                    }
                }
            }
        }

        return new BlockPos(minX, y, minZ);
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.WARDEN_DEPTHS.get();
    }
}
