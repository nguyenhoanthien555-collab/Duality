package com.ember.duality.integration.api;

import com.ember.duality.Duality;
import com.ember.duality.world.WorldContentProfile;
import net.minecraftforge.fml.ModList;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry for IntegrationProviders.
 * Automatically detects mod presence and self-disables providers for missing mods.
 */
public final class IntegrationRegistry {

    private static final Map<String, IntegrationProvider> providers = new ConcurrentHashMap<>();
    private static final Set<String> failedMods = ConcurrentHashMap.newKeySet();

    private IntegrationRegistry() {}

    /** Register a provider. Auto-skips if already registered. */
    public static void register(IntegrationProvider provider) {
        String modId = provider.modId();
        if (providers.containsKey(modId)) {
            Duality.LOGGER.warn("IntegrationRegistry: duplicate provider for '{}' — skipped", modId);
            return;
        }
        if (!provider.isLoaded()) {
            Duality.LOGGER.info("IntegrationRegistry: '{}' not loaded — provider disabled", modId);
            return;
        }
        try {
            providers.put(modId, provider);
            Duality.LOGGER.info("IntegrationRegistry: '{}' integrated ({} profiles)",
                    modId, WorldContentProfile.class.getSimpleName());
        } catch (Exception e) {
            failedMods.add(modId);
            Duality.LOGGER.error("IntegrationRegistry: '{}' failed to integrate: {}", modId, e.getMessage());
        }
    }

    /** Unregister a provider by mod ID. */
    public static void unregister(String modId) {
        providers.remove(modId);
        failedMods.remove(modId);
    }

    public static IntegrationProvider getProvider(String modId) { return providers.get(modId); }

    public static Collection<IntegrationProvider> getBossProviders() {
        return providers.values().stream()
                .filter(p -> !p.getBossProfiles().isEmpty()).toList();
    }

    public static Collection<IntegrationProvider> getLoadedProviders() {
        return Collections.unmodifiableCollection(providers.values());
    }

    public static Collection<String> getFailedMods() {
        return Collections.unmodifiableCollection(failedMods);
    }

    public static boolean isIntegrated(String modId) { return providers.containsKey(modId); }
}
