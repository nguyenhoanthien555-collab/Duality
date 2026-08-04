package com.ember.duality.element.vision.loader;

import com.google.gson.annotations.SerializedName;
import java.util.Map;

/**
 * JSON DTO for deserializing Vision Skill Bindings from data/namespace/duality/vision_bindings/*.json.
 */
public record VisionBindingJson(
        @SerializedName("vision_id") String visionId,
        @SerializedName("element_id") String elementId,
        Map<String, String> slots
) {}
