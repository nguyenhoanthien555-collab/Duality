package com.ember.duality.element.vision;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable mapping linking a Vision element/item to specific skill slots (0: Skill1/Z, 1: Skill2/X, 2: Skill3/C, 3: Skill4/V, 4: Ultimate/R).
 */
public record VisionSkillBinding(
        @Nonnull ResourceLocation visionId,
        @Nonnull ResourceLocation elementId,
        @Nonnull Map<Integer, ResourceLocation> slotSkills
) {
    public VisionSkillBinding {
        Objects.requireNonNull(visionId, "Vision ID cannot be null");
        Objects.requireNonNull(elementId, "Element ID cannot be null");
        slotSkills = slotSkills == null ? Collections.emptyMap() : Collections.unmodifiableMap(slotSkills);
    }

    @Nullable
    public ResourceLocation getSkillForSlot(int slot) {
        return slotSkills.get(slot);
    }
}
