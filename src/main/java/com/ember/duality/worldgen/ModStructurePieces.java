package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for Duality structure piece types.
 * <p>
 * A piece type is the deserializer used to rebuild a saved piece, so every piece class placed by
 * {@link WardenDepthsGenerator} needs an entry here.
 */
public class ModStructurePieces {

    private static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, Duality.MOD_ID);

    public static final RegistryObject<StructurePieceType> WARDEN_DEPTHS_ROOM =
            STRUCTURE_PIECES.register("warden_depths_room",
                    () -> (StructurePieceType.ContextlessType) WardenDepthsPiece::new);

    public static final RegistryObject<StructurePieceType> CELESTIAL_SPIRE_PIECE =
            STRUCTURE_PIECES.register("celestial_spire_piece",
                    () -> (StructurePieceType.ContextlessType) com.ember.duality.worldgen.spire.CelestialSpirePiece::new);

    public static final RegistryObject<StructurePieceType> OVERWORLD_SHRINE_PIECE =
            STRUCTURE_PIECES.register("overworld_shrine_piece",
                    () -> (StructurePieceType.ContextlessType) com.ember.duality.worldgen.shrine.OverworldShrinePiece::new);

    public static void register(IEventBus eventBus) {
        STRUCTURE_PIECES.register(eventBus);
    }
}
