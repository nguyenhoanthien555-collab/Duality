package com.ember.duality.element.skill.loader;

import com.google.gson.annotations.SerializedName;

/**
 * Data Transfer Object (DTO) for parsing individual skill effects from skill JSON files.
 */
public record EffectJson(
        String type,
        Double value,
        String element,
        Integer duration,
        Integer intensity,
        String particle,
        String sound,
        String status,
        Integer count,
        Float volume,
        Float pitch
) {}
