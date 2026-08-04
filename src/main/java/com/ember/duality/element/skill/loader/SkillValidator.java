package com.ember.duality.element.skill.loader;

import com.ember.duality.Duality;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Validates deserialized {@link SkillJson} DTOs before registering into {@link com.ember.duality.element.skill.ElementSkillRegistry}.
 */
public final class SkillValidator {

    private SkillValidator() {}

    public static boolean validate(@Nullable SkillJson dto, @Nullable ResourceLocation fileId) {
        if (dto == null) {
            Duality.LOGGER.error("Skill JSON file '{}' is null or empty.", fileId);
            return false;
        }

        if (dto.id() == null || dto.id().isBlank()) {
            Duality.LOGGER.error("Skill JSON in file '{}' missing required 'id' field.", fileId);
            return false;
        }

        if (dto.elementId() == null || dto.elementId().isBlank()) {
            Duality.LOGGER.error("Skill '{}' missing required 'element_id' field.", dto.id());
            return false;
        }

        return true;
    }
}
