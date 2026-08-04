package com.ember.duality.element.vision.loader;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;

/**
 * Validator verifying Vision Binding JSON structure.
 */
public final class VisionBindingValidator {

    private VisionBindingValidator() {}

    public static boolean validate(VisionBindingJson json, ResourceLocation fileId) {
        if (json == null) {
            Duality.LOGGER.error("Vision Binding JSON is null: {}", fileId);
            return false;
        }
        if (json.visionId() == null || json.visionId().isBlank()) {
            Duality.LOGGER.error("Missing 'vision_id' in JSON: {}", fileId);
            return false;
        }
        if (json.elementId() == null || json.elementId().isBlank()) {
            Duality.LOGGER.error("Missing 'element_id' in JSON: {}", fileId);
            return false;
        }
        return true;
    }
}
