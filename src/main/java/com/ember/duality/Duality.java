package com.ember.duality;

import com.ember.duality.capability.PlayerDualityData;
import com.ember.duality.element.ElementalMonsterCapability;
import com.ember.duality.loot.ModLootModifiers;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.DualityConfig;
import com.ember.duality.registry.ModBlockEntities;
import com.ember.duality.registry.ModBlocks;
import com.ember.duality.registry.ModCreativeTab;
import com.ember.duality.registry.ModEntities;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModMobEffects;
import com.ember.duality.registry.ModRecipeSerializers;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.worldgen.ModStructurePieces;
import com.ember.duality.worldgen.ModStructures;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(Duality.MOD_ID)
public class Duality {

    public static final String MOD_ID = "duality";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Duality() {

        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModBlocks.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModItems.register(modEventBus);
        ModMobEffects.register(modEventBus);
        ModRecipeSerializers.register(modEventBus);
        ModSounds.register(modEventBus);
        ModEntities.register(modEventBus);
        ModStructures.register(modEventBus);
        ModStructurePieces.register(modEventBus);
        ModLootModifiers.register(modEventBus);
        ModCreativeTab.register(modEventBus);
        ModNetwork.register();
        DualityConfig.register();
        modEventBus.addListener(this::registerCapabilities);

        LOGGER.info("================================");
        LOGGER.info("Duality has been loaded!");
        LOGGER.info("================================");
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.register(PlayerDualityData.class);
        event.register(ElementalMonsterCapability.class);
    }
}
