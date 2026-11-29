package com.ember.duality.element.skill.field;

import com.ember.duality.element.skill.effect.SkillEffectPipeline;

import javax.annotation.Nonnull;
import java.util.Objects;

/**
 * A lingering area a skill leaves behind, pulsing its own effects on its own schedule.
 *
 * <p>The one thing the existing skill schema could not express. Every authored effect resolved in the
 * single instant a skill executed, so a multi-stage spell — initial hit, sustained pressure, final
 * consequence — had no representation at all, and the only ways to fake one were nine hardcoded
 * mini-engines or a per-skill entity. This is the smaller answer: a duration, an interval, a radius, and
 * an ordinary {@link SkillEffectPipeline}. Anything the effect vocabulary can already do at release, a
 * field can do repeatedly.
 *
 * <p>Generic on purpose. Nothing here knows what a Ritual is; a field is a property any skill may
 * declare, which is what keeps this from being Ritual-specific architecture. The pulse pipeline is a
 * normal pipeline, so damage still routes through the damage effect, elements still route through
 * {@code APPLY_ELEMENT} into {@code ElementManager}, and reactions are still resolved by the existing
 * reaction rules — a field cannot become a second combat path because it owns no combat code.
 *
 * <p>A field's own effects cannot declare a field of their own: the nested value lives on
 * {@code ElementSkill}, not on an effect, so recursion is structurally impossible rather than merely
 * guarded against.
 */
public record SkillField(
        int durationTicks,
        int intervalTicks,
        double radius,
        @Nonnull SkillEffectPipeline pipeline
) {

    /** Longest field the schema will honour, in ticks. A minute of standing pressure is already extreme. */
    public static final int MAX_DURATION_TICKS = 1200;
    /** Fastest pulse the schema will honour, in ticks. Below this a field becomes a damage-per-tick tap. */
    public static final int MIN_INTERVAL_TICKS = 5;
    /** Widest field the schema will honour, matching the spell circle anchor's own ceiling. */
    public static final double MAX_RADIUS = 16.0;

    public SkillField {
        Objects.requireNonNull(pipeline, "Field pipeline cannot be null");
        // Clamped in the constructor rather than trusted from JSON: a datapack typo that produced a
        // zero interval would otherwise pulse every tick forever on the server tick thread.
        durationTicks = Math.max(1, Math.min(MAX_DURATION_TICKS, durationTicks));
        intervalTicks = Math.max(MIN_INTERVAL_TICKS, intervalTicks);
        radius = Math.max(0.5, Math.min(MAX_RADIUS, radius));
    }

    /**
     * How many times this field will pulse.
     *
     * <p>The release itself is pulse zero and is executed by the ordinary skill pipeline, so a field's
     * first pulse lands one interval later. Counting that way is what keeps a field from double-hitting
     * everything it covers on the tick it is created.
     */
    public int pulseCount() {
        return durationTicks / intervalTicks;
    }

    /** True when this field has anything to do — an empty pipeline is a field that would pulse nothing. */
    public boolean isEmpty() {
        return pipeline.getEffects().isEmpty();
    }
}
