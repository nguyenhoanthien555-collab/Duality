package com.ember.duality.element.skill.loader;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * DTO for the optional {@code "field"} block on a skill: the area it leaves behind after it resolves.
 *
 * <p>Reuses {@link EffectJson} for its pulse effects, so a field is authored in exactly the vocabulary
 * a release is authored in and no second effect schema exists. There is deliberately no nested
 * {@code field} key here — a field cannot spawn a field.
 */
public record FieldJson(
        @SerializedName("duration_ticks") Integer durationTicks,
        @SerializedName("interval_ticks") Integer intervalTicks,
        Double radius,
        List<EffectJson> effects
) {}
