package com.ember.duality.integration;

import com.ember.duality.Duality;
import com.ember.duality.integration.alexscaves.AlexsCavesIntegration;
import com.ember.duality.integration.api.IntegrationRegistry;
import com.ember.duality.integration.api.IntegrationValidator;
import com.ember.duality.integration.blueskies.BlueSkiesIntegration;
import com.ember.duality.integration.cataclysm.CataclysmIntegration;
import com.ember.duality.integration.vanilla.VanillaIntegration;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Registers all integration providers in deterministic order at mod startup, then validates once.
 * Each optional provider self-checks ModList.isLoaded() — absent mods are skipped cleanly.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class IntegrationBootstrap {

    private IntegrationBootstrap() {}

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // Vanilla 1.20.1 baseline content
            new VanillaIntegration().registerContent();
            // Optional integrations (self-gated behind isLoaded())
            new CataclysmIntegration().registerContent();
            new AlexsCavesIntegration().registerContent();
            new BlueSkiesIntegration().registerContent();

            IntegrationValidator.validateAll();

            Duality.LOGGER.info("IntegrationBootstrap: {} providers loaded, {} failed",
                    IntegrationRegistry.getLoadedProviders().size(),
                    IntegrationRegistry.getFailedMods().size());
        });
    }
}
