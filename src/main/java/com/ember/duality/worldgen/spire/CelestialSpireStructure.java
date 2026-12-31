package com.ember.duality.worldgen.spire;

import com.ember.duality.registry.DualityConfig;
import com.ember.duality.worldgen.ModStructures;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/** Flying Gothic sky cathedral counterpart to Warden Depths, generating at Y=175..200. */
public class CelestialSpireStructure extends Structure {

    public static final Codec<CelestialSpireStructure> CODEC = simpleCodec(CelestialSpireStructure::new);
    private static final int SPAWN_EXCLUSION_CHUNKS = 32; // >= 512m from world origin

    public CelestialSpireStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!DualityConfig.celestialSpireEnabled()) {
            return Optional.empty();
        }
        ChunkPos cp = context.chunkPos();
        if (Math.hypot(cp.x, cp.z) < SPAWN_EXCLUSION_CHUNKS) {
            return Optional.empty();
        }
        BlockPos center = new BlockPos(cp.getMiddleBlockX(), CelestialSpireLayout.SANCTUM_Y, cp.getMiddleBlockZ());
        return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new CelestialSpirePiece(center))));
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.CELESTIAL_SPIRE.get();
    }
}
