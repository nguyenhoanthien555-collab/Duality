package com.ember.duality.element.skill.loader;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * Data Transfer Object (DTO) for deserializing skill definitions from JSON datapack files.
 */
public record SkillJson(
        String id,
        @SerializedName("display_name") String displayName,
        String description,
        @SerializedName("element_id") String elementId,
        @SerializedName("cooldown_ticks") Integer cooldownTicks,
        @SerializedName("cast_time_ticks") Integer castTimeTicks,
        @SerializedName("mana_cost") Double manaCost,
        @SerializedName("stamina_cost") Double staminaCost,
        Double range,
        Double radius,
        @SerializedName("base_damage") Double baseDamage,
        @SerializedName("is_projectile") Boolean isProjectile,
        @SerializedName("is_instant") Boolean isInstant,
        @SerializedName("friendly_fire") Boolean friendlyFire,
        Boolean interruptible,
        @SerializedName("animation_id") String animationId,
        @SerializedName("sound_id") String soundId,
        @SerializedName("particle_id") String particleId,
        String target,
        List<EffectJson> effects,
        List<String> tags,
        FieldJson field
) {}
