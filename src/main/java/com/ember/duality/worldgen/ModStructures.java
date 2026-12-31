package com.ember.duality.worldgen;

import com.ember.duality.Duality;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for Duality structure types.
 * <p>
 * A {@link StructureType} only binds a structure class to its codec; the structure instance itself
 * (biomes, generation step, terrain adaptation) lives in {@code data/duality/worldgen/structure/},
 * and its placement in {@code data/duality/worldgen/structure_set/}.
 */
public class ModStructures {

    private static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, Duality.MOD_ID);

    public static final RegistryObject<StructureType<WardenDepthsStructure>> WARDEN_DEPTHS =
            STRUCTURE_TYPES.register("warden_depths", () -> () -> WardenDepthsStructure.CODEC);

    /**
     * Key of the Warden Depths structure instance defined in {@code data/duality/worldgen/structure/}.
     * <p>
     * Lets runtime code ask the level's structure manager which Warden Depths piece a position falls in,
     * rather than keeping a second record of where the dungeon's rooms are.
     */
    public static final ResourceKey<Structure> WARDEN_DEPTHS_KEY =
            ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(Duality.MOD_ID, "warden_depths"));

    public static final RegistryObject<StructureType<com.ember.duality.worldgen.spire.CelestialSpireStructure>> CELESTIAL_SPIRE =
            STRUCTURE_TYPES.register("celestial_spire", () -> () -> com.ember.duality.worldgen.spire.CelestialSpireStructure.CODEC);

    public static final ResourceKey<Structure> CELESTIAL_SPIRE_KEY =
            ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(Duality.MOD_ID, "celestial_spire"));

    public static final RegistryObject<StructureType<com.ember.duality.worldgen.shrine.OverworldShrineStructure>> SUNLIT_OBELISK =
            STRUCTURE_TYPES.register("sunlit_obelisk",
                    () -> () -> com.ember.duality.worldgen.shrine.OverworldShrineStructure.SUNLIT_CODEC);

    public static final ResourceKey<Structure> SUNLIT_OBELISK_KEY =
            ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(Duality.MOD_ID, "sunlit_obelisk"));

    public static final RegistryObject<StructureType<com.ember.duality.worldgen.shrine.OverworldShrineStructure>> UMBRAL_CAIRN =
            STRUCTURE_TYPES.register("umbral_cairn",
                    () -> () -> com.ember.duality.worldgen.shrine.OverworldShrineStructure.UMBRAL_CODEC);

    public static final ResourceKey<Structure> UMBRAL_CAIRN_KEY =
            ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(Duality.MOD_ID, "umbral_cairn"));

    public static final RegistryObject<StructureType<com.ember.duality.worldgen.shrine.OverworldShrineStructure>> EQUINOX_WAYSHRINE =
            STRUCTURE_TYPES.register("equinox_wayshrine",
                    () -> () -> com.ember.duality.worldgen.shrine.OverworldShrineStructure.EQUINOX_CODEC);

    public static final ResourceKey<Structure> EQUINOX_WAYSHRINE_KEY =
            ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(Duality.MOD_ID, "equinox_wayshrine"));

    public static void register(IEventBus eventBus) {
        STRUCTURE_TYPES.register(eventBus);
    }
}
