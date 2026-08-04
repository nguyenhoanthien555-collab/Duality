package com.ember.duality.api.element;

import net.minecraft.resources.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nonnull;

/**
 * Defensive validator for API registrations and version checks.
 * Prevents game crashes by logging descriptive warning messages.
 */
public final class ApiValidator {

    private static final Logger LOGGER = LogManager.getLogger();

    private ApiValidator() {}

    public static boolean validateProviderRegistration(@Nonnull ResourceLocation providerId, Object provider) {
        if (providerId == null) {
            LOGGER.warn("API registration failed: Provider ID cannot be null");
            return false;
        }
        if (provider == null) {
            LOGGER.warn("API registration failed for {}: Provider object cannot be null", providerId);
            return false;
        }
        if (providerId.getNamespace().isEmpty() || providerId.getPath().isEmpty()) {
            LOGGER.warn("API registration failed: Invalid ResourceLocation namespace or path '{}'", providerId);
            return false;
        }
        return true;
    }

    public static boolean validateVersionCompatibility(@Nonnull ElementApiVersion targetVersion) {
        if (targetVersion == null) {
            LOGGER.warn("API version validation failed: Target version is null");
            return false;
        }
        boolean compatible = ElementApiVersion.CURRENT.isCompatible(targetVersion);
        if (!compatible) {
            LOGGER.warn("API Version mismatch! Current API version: {}, Target version: {}", ElementApiVersion.CURRENT, targetVersion);
        }
        return compatible;
    }
}
