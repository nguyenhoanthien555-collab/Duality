package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.forge.EquinoxForgeBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** BlockEntity registry for Duality (introduced in v4.0.0). */
public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Duality.MOD_ID);

    public static final RegistryObject<BlockEntityType<EquinoxForgeBlockEntity>> EQUINOX_FORGE =
            BLOCK_ENTITIES.register("equinox_forge",
                    () -> BlockEntityType.Builder.of(
                            EquinoxForgeBlockEntity::new, ModBlocks.EQUINOX_FORGE.get()).build(null));

    private ModBlockEntities() {}

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }
}
