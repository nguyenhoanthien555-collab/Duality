package com.ember.duality.element.ai.skill.loader;

import com.google.gson.annotations.SerializedName;

/**
 * DTO for deserializing Skill AI profiles from JSON datapack files under data/namespace/duality/skill_ai.
 */
public record SkillAiJson(
        String id,
        @SerializedName("attack_weight") Double attackWeight,
        @SerializedName("heal_weight") Double healWeight,
        @SerializedName("buff_weight") Double buffWeight,
        @SerializedName("debuff_weight") Double debuffWeight,
        @SerializedName("escape_weight") Double escapeWeight,
        @SerializedName("combo_weight") Double comboWeight,
        @SerializedName("ultimate_weight") Double ultimateWeight,
        @SerializedName("preferred_element") String preferredElement,
        @SerializedName("preferred_range") Double preferredRange,
        @SerializedName("retreat_hp") Double retreatHp,
        Double aggression,
        Double randomness
) {}
