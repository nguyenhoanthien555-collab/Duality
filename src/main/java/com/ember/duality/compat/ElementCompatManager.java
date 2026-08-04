package com.ember.duality.compat;

import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manager detecting optional third-party mod integrations at startup and safely initializing compatibility modules.
 */
public final class ElementCompatManager {

    private static final Logger LOGGER = LogManager.getLogger();
    private static final List<CompatProvider> PROVIDERS = new ArrayList<>();

    private ElementCompatManager() {}

    public static void init() {
        registerBuiltInCompat("curios", "Curios API");
        registerBuiltInCompat("jade", "Jade HUD");
        registerBuiltInCompat("theoneprobe", "The One Probe");
        registerBuiltInCompat("jei", "Just Enough Items");

        for (CompatProvider provider : PROVIDERS) {
            if (provider.isLoaded()) {
                try {
                    LOGGER.info("Initializing compatibility module for optional mod: {}", provider.getModId());
                    provider.init();
                } catch (Exception e) {
                    LOGGER.error("Failed to initialize compatibility module for mod: {}", provider.getModId(), e);
                }
            } else {
                LOGGER.debug("Optional mod {} not detected. Skipping compatibility module.", provider.getModId());
            }
        }
    }

    public static void registerCompat(CompatProvider provider) {
        if (provider != null && !PROVIDERS.contains(provider)) {
            PROVIDERS.add(provider);
        }
    }

    private static void registerBuiltInCompat(String modId, String name) {
        registerCompat(new CompatProvider() {
            @Override
            public String getModId() {
                return modId;
            }

            @Override
            public void init() {
                LOGGER.info("Duality Elemental System registered integration with {}", name);
            }
        });
    }

    public static List<CompatProvider> getProviders() {
        return Collections.unmodifiableList(PROVIDERS);
    }
}
