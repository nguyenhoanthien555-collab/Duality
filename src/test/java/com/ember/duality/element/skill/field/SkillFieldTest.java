package com.ember.duality.element.skill.field;

import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillBuilder;
import com.ember.duality.element.skill.effect.DamageEffect;
import com.ember.duality.element.skill.effect.SkillEffect;
import com.ember.duality.element.skill.effect.SkillEffectPipeline;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sustained-pressure stage of a multi-stage spell, checked where it can be checked without a server.
 *
 * <p>A field's dangerous properties are all arithmetic: what a datapack typo is clamped to, how many
 * times it pulses, and — the one that would be visible in play as doubled damage — whether it pulses on
 * the same tick as the release that created it. That last one is the reason this test exists at all, and
 * it is assertable because pulse timing is derived from the start tick rather than stored in a cursor.
 *
 * <p>Same package as the manager on purpose: {@code ActiveField.isPulseTick} is package-private, and it
 * is the timing rule itself rather than an implementation detail of the tick sweep.
 */
class SkillFieldTest {

    private static SkillEffectPipeline pipeline(SkillEffect... effects) {
        return new SkillEffectPipeline(List.of(effects));
    }

    private static SkillField field(int duration, int interval, double radius) {
        return new SkillField(duration, interval, radius, pipeline(new DamageEffect(4.0)));
    }

    /** A skill that exists only to carry a field, built without a level, a caster or a registry. */
    private static ElementSkill skillWith(SkillField field) {
        return new ElementSkillBuilder(new ResourceLocation("duality", "test_field_skill"))
                .elementId(ElementIds.FIRE)
                .castTimeTicks(60)
                .radius(9.0)
                .field(field)
                .build();
    }

    @Test
    @DisplayName("A field never pulses on the tick it was created, so a release cannot be counted twice")
    void aFieldDoesNotPulseOnTheReleaseTick() {
        ElementSkill skill = skillWith(field(160, 20, 7.0));
        long start = 1_000L;
        SkillFieldManager.ActiveField active =
                new SkillFieldManager.ActiveField(null, null, skill, null, null, start, start + 160);

        assertFalse(active.isPulseTick(start),
                "The release pipeline already hit everything in this radius on tick zero");
        assertTrue(active.isPulseTick(start + 20), "The first pulse must land one interval after the release");
        assertFalse(active.isPulseTick(start + 19), "A pulse landed off its own interval");
        assertFalse(active.isPulseTick(start + 21), "A pulse landed off its own interval");
        assertTrue(active.isPulseTick(start + 40), "The second pulse never arrives");
        assertTrue(active.isPulseTick(start + 160), "The final pulse never arrives");
        assertFalse(active.isPulseTick(start - 20), "A field pulsed before it was created");
    }

    @Test
    @DisplayName("Pulse count matches the ticks a field actually pulses on, counting the release as pulse zero")
    void pulseCountMatchesTheTicksThatPulse() {
        for (int interval : new int[]{5, 10, 15, 20}) {
            SkillField def = field(160, interval, 7.0);
            ElementSkill skill = skillWith(def);
            SkillFieldManager.ActiveField active =
                    new SkillFieldManager.ActiveField(null, null, skill, null, null, 0L, def.durationTicks());

            int pulses = 0;
            for (long now = 0; now <= def.durationTicks(); now++) {
                if (active.isPulseTick(now)) pulses++;
            }
            assertEquals(def.pulseCount(), pulses,
                    "pulseCount() disagrees with the ticks that pulse at interval " + interval);
        }
    }

    @Test
    @DisplayName("A datapack typo is clamped, not trusted: no zero interval, no eternal field, no infinite radius")
    void authoredValuesAreClamped() {
        SkillField zeroInterval = field(100, 0, 5.0);
        assertEquals(SkillField.MIN_INTERVAL_TICKS, zeroInterval.intervalTicks(),
                "A zero interval would pulse every tick on the server tick thread");

        SkillField negative = field(-50, -5, -3.0);
        assertTrue(negative.durationTicks() >= 1, "A field must last at least a tick");
        assertEquals(SkillField.MIN_INTERVAL_TICKS, negative.intervalTicks(), "A negative interval survived");
        assertTrue(negative.radius() > 0.0, "A negative radius survived");

        SkillField huge = field(999_999, 20, 999.0);
        assertEquals(SkillField.MAX_DURATION_TICKS, huge.durationTicks(), "A field outlived the ceiling");
        assertEquals(SkillField.MAX_RADIUS, huge.radius(), "A field grew past the anchor's own ceiling");

        assertThrows(NullPointerException.class, () -> new SkillField(100, 20, 5.0, null),
                "A field with no pipeline must not be constructible");
    }

    @Test
    @DisplayName("An empty field is recognisable as empty, so nothing schedules a pulse that does nothing")
    void anEmptyFieldIsRecognisable() {
        SkillField empty = new SkillField(100, 20, 5.0, pipeline());
        assertTrue(empty.isEmpty(), "A field with no effects is not empty");
        assertFalse(field(100, 20, 5.0).isEmpty(), "A field with a damage pulse reads as empty");
    }

    @Test
    @DisplayName("A skill without a field carries none, so a field can only exist where one was authored")
    void aSkillWithoutAFieldHasNone() {
        ElementSkill plain = new ElementSkillBuilder(new ResourceLocation("duality", "test_plain_skill"))
                .elementId(ElementIds.FIRE)
                .build();
        assertFalse(plain.hasField(), "A skill invented a field it never declared");
        assertNull(plain.getField(), "hasField() and getField() disagree");
    }

    @Test
    @DisplayName("The manager starts and ends empty, so a test or a reload cannot leave fields ticking")
    void theManagerIsClearable() {
        SkillFieldManager.clearAll();
        assertEquals(0, SkillFieldManager.activeFieldCount(), "Fields survived a clear");
    }
}
