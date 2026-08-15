package com.ember.duality.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Root structure of the Warden Depths dungeon and the single entry point for its generation.
 * <p>
 * This class decides <em>where</em> the dungeon anchors underground and hands off to
 * {@link WardenDepthsGenerator} for <em>what</em> gets built. The layout is rolled eagerly from the
 * chunk generator's per-structure random source, so the dungeon is fully determined by the world
 * seed and the chunk it starts in.
 */
public class WardenDepthsStructure extends Structure {

    public static final Codec<WardenDepthsStructure> CODEC = simpleCodec(WardenDepthsStructure::new);

    /** Central toggle to temporarily disable natural Warden Depths world generation while preserving content & debug commands. */
    public static final boolean WARDEN_DEPTHS_WORLDGEN_ENABLED = false;

    /** Clearance left below the boss floor, so the deepest room does not sit on the world floor. */
    private static final int FLOOR_CLEARANCE = 6;

    /** Size of the window the entrance floor is rolled in, measured up from its lowest legal value. */
    private static final int DEPTH_WINDOW = 40;

    public WardenDepthsStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!WARDEN_DEPTHS_WORLDGEN_ENABLED) {
            return Optional.empty(); // Natural world generation safely disabled
        }

        BlockPos anchor = findAnchor(context);
        WardenDepthsLayout layout = WardenDepthsGenerator.plan(context.random(), anchor);

        return Optional.of(new GenerationStub(anchor, builder -> WardenDepthsGenerator.assemble(builder, layout)));
    }

    /**
     * Picks the entrance floor of the dungeon inside the target chunk. The window starts high enough that
     * the full descent to the boss floor stays inside the world, and is clamped to the build height so
     * dimensions with a different floor stay valid.
     */
    private static BlockPos findAnchor(GenerationContext context) {
        ChunkPos chunkPos = context.chunkPos();
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();

        int surfaceY = context.chunkGenerator().getFirstOccupiedHeight(
                minX, minZ,
                net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(),
                context.randomState()
        );

        // Clamp to ensure the structure sits at surface and deep descent remains inside world bounds
        int minLegalY = context.heightAccessor().getMinBuildHeight() + WardenDepthTier.totalDescent() + FLOOR_CLEARANCE;
        int y = Math.max(minLegalY, Math.min(surfaceY, context.heightAccessor().getMaxBuildHeight() - 30));

        return new BlockPos(minX, y, minZ);
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.WARDEN_DEPTHS.get();
    }
}
