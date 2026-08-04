package com.ember.duality.element.ai.skill.loader;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;

/**
 * Validator verifying Skill AI JSON profiles.
 */
public final class SkillAiValidator {

    private SkillAiValidator() {}

    public static boolean validate(SkillAiJson json, ResourceLocation fileId) {
        if (json == null) {
            Duality.LOGGER.error("Skill AI JSON is null: {}", fileId);
            return false;
        }
        if (json.id() == null || json.id().isBlank()) {
            Duality.LOGGER.error("Missing required 'id' in Skill AI JSON: {}", fileId);
            return false;
        }
        return true;
    }
}
