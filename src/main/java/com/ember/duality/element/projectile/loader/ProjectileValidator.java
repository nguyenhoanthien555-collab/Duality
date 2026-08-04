package com.ember.duality.element.projectile.loader;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;

/**
 * Validator verifying sanity of deserialized projectile JSON files.
 */
public final class ProjectileValidator {

    private ProjectileValidator() {}

    public static boolean validate(ProjectileJson json, ResourceLocation fileId) {
        if (json == null) {
            Duality.LOGGER.error("Projectile JSON is null: {}", fileId);
            return false;
        }
        if (json.id() == null || json.id().isBlank()) {
            Duality.LOGGER.error("Missing required 'id' field in projectile JSON: {}", fileId);
            return false;
        }
        return true;
    }
}
