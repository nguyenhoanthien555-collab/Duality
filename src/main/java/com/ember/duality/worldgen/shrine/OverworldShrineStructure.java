package com.ember.duality.worldgen.shrine;

import com.ember.duality.worldgen.ModStructures;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Compact Overworld surface shrine structure supporting Sunlit Obelisk, Umbral Cairn, and Equinox Wayshrine.
 */
public class OverworldShrineStructure extends Structure {

    public static final Codec<OverworldShrineStructure> SUNLIT_CODEC =
            simpleCodec(settings -> new OverworldShrineStructure(settings, OverworldShrineType.SUNLIT_OBELISK));
    public static final Codec<OverworldShrineStructure> UMBRAL_CODEC =
            simpleCodec(settings -> new OverworldShrineStructure(settings, OverworldShrineType.UMBRAL_CAIRN));
    public static final Codec<OverworldShrineStructure> EQUINOX_CODEC =
            simpleCodec(settings -> new OverworldShrineStructure(settings, OverworldShrineType.EQUINOX_WAYSHRINE));

    private static final int MIN_SURFACE_Y = 62;
    private static final int MAX_SURFACE_Y = 180;

    private final OverworldShrineType shrineType;

    public OverworldShrineStructure(StructureSettings settings, OverworldShrineType shrineType) {
        super(settings);
        this.shrineType = shrineType;
    }

    public OverworldShrineType getShrineType() {
        return shrineType;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos cp = context.chunkPos();
        int x = cp.getMiddleBlockX();
        int z = cp.getMiddleBlockZ();
        int surfaceY = context.chunkGenerator().getFirstOccupiedHeight(
                x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
        int oceanFloorY = context.chunkGenerator().getFirstOccupiedHeight(
                x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
        if (surfaceY < MIN_SURFACE_Y || surfaceY > MAX_SURFACE_Y || oceanFloorY < surfaceY - 1) {
            return Optional.empty();
        }
        BlockPos origin = new BlockPos(x, surfaceY, z);
        return Optional.of(new GenerationStub(origin,
                builder -> builder.addPiece(new OverworldShrinePiece(origin, shrineType))));
    }

    @Override
    public StructureType<?> type() {
        return switch (shrineType) {
            case SUNLIT_OBELISK -> ModStructures.SUNLIT_OBELISK.get();
            case UMBRAL_CAIRN -> ModStructures.UMBRAL_CAIRN.get();
            case EQUINOX_WAYSHRINE -> ModStructures.EQUINOX_WAYSHRINE.get();
        };
    }
}
