package com.ember.duality.integration;

import com.ember.duality.Duality;
import com.ember.duality.integration.alexscaves.AlexsCavesIntegration;
import com.ember.duality.integration.api.IntegrationRegistry;
import com.ember.duality.integration.blueskies.BlueSkiesIntegration;
import com.ember.duality.integration.cataclysm.CataclysmIntegration;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Auto-registers all integration providers at mod startup.
 * Each provider self-checks ModList.isLoaded() — absent mods are silently skipped.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class IntegrationBootstrap {

    private IntegrationBootstrap() {}

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        // Cataclysm — 7 bosses
        new CataclysmIntegration().registerContent();
        // Alex's Caves — 5 biomes
        new AlexsCavesIntegration().registerContent();
        // Blue Skies — 3 bosses + 2 dimensions
        new BlueSkiesIntegration().registerContent();

        Duality.LOGGER.info("IntegrationBootstrap: {} providers loaded, {} failed",
                IntegrationRegistry.getLoadedProviders().size(),
                IntegrationRegistry.getFailedMods().size());
    }
}
