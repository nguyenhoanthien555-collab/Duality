package com.ember.duality.element.ai.loader;

import net.minecraft.resources.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nonnull;

/**
 * Validator verifying JSON AI behavior profile DTO fields prior to instantiation.
 */
public final class BehaviorProfileValidator {

    private static final Logger LOGGER = LogManager.getLogger();

    private BehaviorProfileValidator() {}

    public static boolean validate(@Nonnull ResourceLocation profileId, BehaviorProfileJson json) {
        if (profileId == null || json == null) {
            LOGGER.warn("BehaviorProfile validation failed: Null ID or JSON DTO");
            return false;
        }
        return true;
    }
}
