package com.ember.duality.element.environment;

import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The environment as a ramp, not a switch.
 *
 * <p>Sections B1 and C of the combat pass ask for five elements with an ambient presence, applied to every
 * living entity, at an intensity earned by how long the exposure has lasted and unwound when it ends. The
 * rules that carry that are all here, in {@link EnvironmentalElementResolver} and
 * {@link EnvironmentalExposureTracker}, and all pure — the split exists so that the parts a player would
 * <em>feel</em> going wrong can be asserted without launching the game. Only
 * {@code EnvironmentalElementHandler.read} touches Minecraft, and it decides nothing.
 *
 * <p>The failures being guarded against, concretely: a swimmer getting four Water applications a scan
 * because four water conditions are true at once; wading from deep to shallow restarting the ladder;
 * standing in lava for a minute taking a minute to cool down after stepping out; a thunderstorm putting a
 * Lightning aura on every entity outdoors; and the environment handing out the four auras that are supposed
 * to come from bosses and casting.
 */
class EnvironmentalElementSystemTest {

    private static final UUID ENTITY = UUID.nameUUIDFromBytes("environmental-test-entity".getBytes());
    private static final int TICKS_PER_LEVEL = 40;

    @BeforeEach
    void isolate() {
        EnvironmentalExposureTracker.clearAll();
    }

    private static EnvironmentalReading swimmerInTheRain() {
        return new EnvironmentalReading(
                false, false, true, true, true, true, false, false, false);
    }

    // ═══════════════════════════════════════════
    // ONE AURA PER ELEMENT, STRONGEST SOURCE WINS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("A swimmer satisfies four Water conditions and still gets exactly one Water aura")
    void severalConditionsForOneElementCollapseToTheStrongest() {
        EnvironmentalReading reading = swimmerInTheRain();

        assertEquals(4, reading.activeConditions().size(),
                "the reading itself keeps every condition — narrowing is the resolver's job, because the "
                        + "tracker needs to know a swimmer is also standing in water");

        Map<ResourceLocation, EnvironmentalCondition> dominant =
                EnvironmentalElementResolver.dominantConditions(reading);

        assertEquals(1, dominant.size(),
                "four applications for one aura would each overwrite the last's source, and the intensity "
                        + "would land on whichever happened to be applied last");
        assertSame(EnvironmentalCondition.SUBMERGED, dominant.get(ElementIds.WATER),
                "submerged has the highest ceiling of the Water conditions, so it is what applies");
    }

    @Test
    @DisplayName("Different elements are independent — burning in the rain carries both auras")
    void differentElementsBothApply() {
        EnvironmentalReading burningInRain = new EnvironmentalReading(
                false, true, false, false, false, true, false, false, false);

        Map<ResourceLocation, EnvironmentalCondition> dominant =
                EnvironmentalElementResolver.dominantConditions(burningInRain);

        assertEquals(2, dominant.size());
        assertSame(EnvironmentalCondition.BURNING, dominant.get(ElementIds.FIRE));
        assertSame(EnvironmentalCondition.RAIN, dominant.get(ElementIds.WATER));
    }

    @Test
    @DisplayName("Lava outranks merely burning")
    void lavaOutranksBurning() {
        EnvironmentalReading inLavaAndOnFire = new EnvironmentalReading(
                true, true, false, false, false, false, false, false, false);

        assertSame(EnvironmentalCondition.LAVA,
                EnvironmentalElementResolver.dominantConditions(inLavaAndOnFire).get(ElementIds.FIRE),
                "standing in lava must reach FIRE V; if burning won the tie it would cap at III");
    }

    @Test
    @DisplayName("An equal-ceiling tie resolves the same way every time")
    void tiesAreDeterministic() {
        EnvironmentalReading wading = new EnvironmentalReading(
                false, false, false, true, true, false, false, false, false);

        for (int i = 0; i < 5; i++) {
            assertSame(EnvironmentalCondition.SWIMMING,
                    EnvironmentalElementResolver.dominantConditions(wading).get(ElementIds.WATER),
                    "swimming and standing in water share a ceiling; the earlier-declared one must win "
                            + "consistently, or the aura's attributed source flickers between scans");
        }
    }

    @Test
    @DisplayName("Nothing happening produces nothing")
    void inertReadingProducesNothing() {
        EnvironmentalReading none = EnvironmentalReading.none();

        assertTrue(none.isInert());
        assertTrue(EnvironmentalElementResolver.dominantConditions(none).isEmpty());
        assertTrue(EnvironmentalElementResolver.plan(none, e -> 0, TICKS_PER_LEVEL).isEmpty());
    }

    // ═══════════════════════════════════════════
    // WHICH ELEMENTS THE WORLD MAY IMPOSE
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Only Fire, Water, Ice, Lightning and Nature have an ambient presence")
    void fourElementsHaveNoAmbientSource() {
        Set<ResourceLocation> environmental = Set.of(
                ElementIds.FIRE, ElementIds.WATER, ElementIds.ICE,
                ElementIds.LIGHTNING, ElementIds.NATURE);

        for (EnvironmentalCondition condition : EnvironmentalCondition.values()) {
            assertTrue(environmental.contains(condition.element()),
                    condition + " applies " + condition.element() + ", which section B1 excludes. "
                            + "Wind, Light, Darkness and Earth must have no ambient source: Light and "
                            + "Darkness are boss-gated, Wind is a catalyst rather than a place, and an "
                            + "ambient Earth would make the Two-Aura Limit fire from standing still.");
        }
    }

    @Test
    @DisplayName("No condition can drive an element as high as a spell can")
    void ceilingsStayBelowTheRegisteredMaximum() {
        for (EnvironmentalCondition condition : EnvironmentalCondition.values()) {
            assertTrue(condition.maxIntensity() > 0, condition + " must be able to do something");
            assertTrue(condition.maxIntensity() < 10,
                    condition + " reaches " + condition.maxIntensity() + ", the elements' registered "
                            + "maxIntensity. Casting — and especially a Masterwork Charm's cast — has to "
                            + "remain the strongest way to put an element on something.");
        }
    }

    @Test
    @DisplayName("A lightning strike is an event, so no scan of the surroundings can produce one")
    void lightningIsNeverProducedByAScan() {
        boolean[] flags = new boolean[9];
        for (int i = 0; i < flags.length; i++) {
            java.util.Arrays.fill(flags, false);
            flags[i] = true;
            EnvironmentalReading reading = new EnvironmentalReading(
                    flags[0], flags[1], flags[2], flags[3], flags[4], flags[5], flags[6], flags[7], flags[8]);

            assertFalse(reading.activeConditions().contains(EnvironmentalCondition.LIGHTNING_STRIKE),
                    "ambient thunderstorm exposure would put a Lightning aura on every entity outdoors at "
                            + "once, which floods the reaction matrix and is not what being struck means");
        }

        // It still has to exist, because the strike event raises it directly.
        assertSame(ElementIds.LIGHTNING, EnvironmentalCondition.LIGHTNING_STRIKE.element());
    }

    @Test
    @DisplayName("Every condition names its own source, so an aura can be attributed")
    void sourcesAreDistinctAndNamespaced() {
        Set<ResourceLocation> seen = new java.util.HashSet<>();
        for (EnvironmentalCondition condition : EnvironmentalCondition.values()) {
            ResourceLocation id = condition.sourceId();
            assertNotNull(id);
            assertEquals("duality", id.getNamespace());
            assertTrue(id.getPath().startsWith("environment/"),
                    condition + " must be identifiable as environmental from its source id alone: " + id);
            assertTrue(seen.add(id), "two conditions share the source id " + id);
            assertNotNull(condition.descriptionKey());
        }
    }

    // ═══════════════════════════════════════════
    // THE LADDER
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Any exposure at all is level one — touching lava is FIRE I, not FIRE 0")
    void firstContactEarnsLevelOne() {
        assertEquals(1, EnvironmentalExposureTracker.intensityFor(0, TICKS_PER_LEVEL, 5));
        assertEquals(1, EnvironmentalExposureTracker.intensityFor(1, TICKS_PER_LEVEL, 5));
        assertEquals(1, EnvironmentalExposureTracker.intensityFor(TICKS_PER_LEVEL - 1, TICKS_PER_LEVEL, 5));
    }

    @Test
    @DisplayName("Each further interval of exposure buys one level, up to the condition's ceiling")
    void exposureClimbsOneLevelPerInterval() {
        assertEquals(2, EnvironmentalExposureTracker.intensityFor(TICKS_PER_LEVEL, TICKS_PER_LEVEL, 5));
        assertEquals(3, EnvironmentalExposureTracker.intensityFor(2 * TICKS_PER_LEVEL, TICKS_PER_LEVEL, 5));
        assertEquals(5, EnvironmentalExposureTracker.intensityFor(4 * TICKS_PER_LEVEL, TICKS_PER_LEVEL, 5));

        assertEquals(5, EnvironmentalExposureTracker.intensityFor(99 * TICKS_PER_LEVEL, TICKS_PER_LEVEL, 5),
                "lava reaches FIRE V and stops");
        assertEquals(3, EnvironmentalExposureTracker.intensityFor(99 * TICKS_PER_LEVEL, TICKS_PER_LEVEL, 3),
                "the same exposure under a lower ceiling stops lower");
    }

    @Test
    @DisplayName("A zero ceiling earns nothing, and a zero interval cannot divide by zero")
    void theLadderSurvivesDegenerateConfiguration() {
        assertEquals(0, EnvironmentalExposureTracker.intensityFor(500, TICKS_PER_LEVEL, 0));
        assertEquals(0, EnvironmentalExposureTracker.intensityFor(500, TICKS_PER_LEVEL, -1));
        assertEquals(5, EnvironmentalExposureTracker.intensityFor(500, 0, 5),
                "a zero interval is treated as one tick per level, not as a crash");
        assertEquals(1, EnvironmentalExposureTracker.intensityFor(-500, TICKS_PER_LEVEL, 5));
    }

    @Test
    @DisplayName("The ladder and its inverse agree, so stepping down a level lands on that level")
    void exposureForIntensityInvertsTheLadder() {
        for (int intensity = 1; intensity <= 5; intensity++) {
            int exposure = EnvironmentalExposureTracker.exposureForIntensity(intensity, TICKS_PER_LEVEL);
            assertEquals(intensity, EnvironmentalExposureTracker.intensityFor(exposure, TICKS_PER_LEVEL, 5),
                    "the counter is what the ladder reads from; decay lowers the counter to the bottom of "
                            + "the target level, so the two must round-trip");
        }
        assertEquals(0, EnvironmentalExposureTracker.exposureForIntensity(1, TICKS_PER_LEVEL));
        assertEquals(0, EnvironmentalExposureTracker.exposureForIntensity(0, TICKS_PER_LEVEL),
                "a floor of level one means level zero needs no exposure");
    }

    // ═══════════════════════════════════════════
    // ACCUMULATION AND DECAY
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Exposure accumulates scan by scan and the aura climbs with it")
    void continuousExposureRampsTheAura() {
        int cap = EnvironmentalElementResolver.exposureCap(EnvironmentalCondition.LAVA, TICKS_PER_LEVEL);
        int scan = 10;

        assertEquals(1, planIntensity(EnvironmentalCondition.LAVA, 0));

        // Four levels' worth of continuous contact, ten ticks at a time.
        for (int elapsed = 0; elapsed < 4 * TICKS_PER_LEVEL; elapsed += scan) {
            EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.FIRE, scan, cap);
        }

        assertEquals(5, planIntensity(EnvironmentalCondition.LAVA,
                EnvironmentalExposureTracker.get(ENTITY, ElementIds.FIRE)));
    }

    @Test
    @DisplayName("Exposure is capped just past the ceiling, so leaving cools down promptly")
    void exposureIsCappedJustPastTheCeiling() {
        int cap = EnvironmentalElementResolver.exposureCap(EnvironmentalCondition.LAVA, TICKS_PER_LEVEL);

        for (int i = 0; i < 500; i++) {
            EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.FIRE, 10, cap);
        }

        assertEquals(cap, EnvironmentalExposureTracker.get(ENTITY, ElementIds.FIRE),
                "uncapped, an entity living in lava would take proportionally forever to cool down");
        assertTrue(cap <= EnvironmentalExposureTracker.exposureForIntensity(
                        EnvironmentalCondition.LAVA.maxIntensity(), TICKS_PER_LEVEL) + 2 * TICKS_PER_LEVEL,
                "the cap must sit just past the ceiling, not far above it");

        // One decay step below the cap must already be enough to leave the top level.
        int afterOneStep = EnvironmentalExposureTracker.decay(ENTITY, ElementIds.FIRE, TICKS_PER_LEVEL + 1);
        assertTrue(EnvironmentalExposureTracker.intensityFor(
                        afterOneStep, TICKS_PER_LEVEL, EnvironmentalCondition.LAVA.maxIntensity()) < 5,
                "a fully ramped aura must begin dropping on the first interval after exposure ends");
    }

    @Test
    @DisplayName("Decay walks the aura back down level by level rather than dropping it")
    void decayStepsDownGradually() {
        int cap = EnvironmentalElementResolver.exposureCap(EnvironmentalCondition.SUBMERGED, TICKS_PER_LEVEL);
        EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.WATER, 2 * TICKS_PER_LEVEL, cap);
        assertEquals(3, planIntensity(EnvironmentalCondition.SUBMERGED,
                EnvironmentalExposureTracker.get(ENTITY, ElementIds.WATER)));

        int previous = 3;
        int guard = 0;
        while (EnvironmentalExposureTracker.get(ENTITY, ElementIds.WATER) > 0 && guard++ < 100) {
            EnvironmentalExposureTracker.decay(ENTITY, ElementIds.WATER, TICKS_PER_LEVEL);
            int now = planIntensity(EnvironmentalCondition.SUBMERGED,
                    EnvironmentalExposureTracker.get(ENTITY, ElementIds.WATER));
            assertTrue(now <= previous, "decay must never raise an aura: " + previous + " -> " + now);
            assertTrue(previous - now <= 1,
                    "decay must step one level at a time, not collapse: " + previous + " -> " + now);
            previous = now;
        }
        assertTrue(guard < 100, "decay must terminate");
    }

    @Test
    @DisplayName("An emptied counter is forgotten, so a cooled-down entity stops being scanned")
    void emptyCountersAreForgotten() {
        EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.WATER, 30, 1000);
        EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.FIRE, 30, 1000);
        assertTrue(EnvironmentalExposureTracker.isTracked(ENTITY));
        assertEquals(1, EnvironmentalExposureTracker.trackedEntityCount());

        assertEquals(0, EnvironmentalExposureTracker.decay(ENTITY, ElementIds.WATER, 999));
        assertTrue(EnvironmentalExposureTracker.isTracked(ENTITY), "Fire exposure is still outstanding");

        assertEquals(0, EnvironmentalExposureTracker.decay(ENTITY, ElementIds.FIRE, 999));
        assertFalse(EnvironmentalExposureTracker.isTracked(ENTITY),
                "an entity that kept a zeroed entry for every element it ever touched would be scanned forever");
        assertEquals(0, EnvironmentalExposureTracker.trackedEntityCount());
    }

    @Test
    @DisplayName("Wading from deep to shallow lowers the ceiling without restarting the climb")
    void loweringTheCeilingKeepsTheCounter() {
        int cap = EnvironmentalElementResolver.exposureCap(EnvironmentalCondition.SUBMERGED, TICKS_PER_LEVEL);
        EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.WATER, 2 * TICKS_PER_LEVEL, cap);

        int carried = EnvironmentalExposureTracker.get(ENTITY, ElementIds.WATER);
        assertEquals(3, planIntensity(EnvironmentalCondition.SUBMERGED, carried));

        // Same counter, shallower water. Exposure is keyed by element, not by condition, exactly for this.
        assertEquals(2, planIntensity(EnvironmentalCondition.STANDING_IN_WATER, carried),
                "the aura should drop to the shallow ceiling, and no further");
        assertEquals(carried, EnvironmentalExposureTracker.get(ENTITY, ElementIds.WATER),
                "the accumulated climb must survive the change of source");
    }

    @Test
    @DisplayName("Forgetting an entity clears every element it was tracking")
    void forgettingIsComplete() {
        EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.WATER, 50, 1000);
        EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.ICE, 50, 1000);
        assertEquals(2, EnvironmentalExposureTracker.getAll(ENTITY).size());

        EnvironmentalExposureTracker.forget(ENTITY);

        assertFalse(EnvironmentalExposureTracker.isTracked(ENTITY));
        assertTrue(EnvironmentalExposureTracker.getAll(ENTITY).isEmpty());
        assertEquals(0, EnvironmentalExposureTracker.get(ENTITY, ElementIds.WATER));
    }

    @Test
    @DisplayName("Decaying an element nobody is tracking is a no-op, not a crash")
    void decayingUntrackedStateIsHarmless() {
        assertEquals(0, EnvironmentalExposureTracker.decay(ENTITY, ElementIds.FIRE, 40));
        EnvironmentalExposureTracker.accumulate(ENTITY, ElementIds.WATER, 40, 1000);
        assertEquals(0, EnvironmentalExposureTracker.decay(ENTITY, ElementIds.FIRE, 40));
        assertEquals(40, EnvironmentalExposureTracker.get(ENTITY, ElementIds.WATER));
    }

    // ═══════════════════════════════════════════
    // THE PLAN THE HANDLER ACTS ON
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("The plan carries the condition responsible, so the status UI can say why")
    void thePlanIsAttributable() {
        List<EnvironmentalElementResolver.Entry> plan = EnvironmentalElementResolver.plan(
                swimmerInTheRain(), element -> 0, TICKS_PER_LEVEL);

        assertEquals(1, plan.size());
        EnvironmentalElementResolver.Entry entry = plan.get(0);
        assertEquals(ElementIds.WATER, entry.element());
        assertSame(EnvironmentalCondition.SUBMERGED, entry.condition());
        assertEquals(1, entry.intensity());
    }

    @Test
    @DisplayName("The plan never exceeds the responsible condition's ceiling")
    void thePlanRespectsEveryCeiling() {
        EnvironmentalReading everything = new EnvironmentalReading(
                true, true, true, true, true, true, true, true, true);

        List<EnvironmentalElementResolver.Entry> plan = EnvironmentalElementResolver.plan(
                everything, element -> 10_000, TICKS_PER_LEVEL);

        assertEquals(4, plan.size(),
                "Fire, Water, Ice and Nature — Lightning is not observable by a scan");
        for (EnvironmentalElementResolver.Entry entry : plan) {
            assertTrue(entry.intensity() >= 1 && entry.intensity() <= entry.condition().maxIntensity(),
                    entry.element() + " planned at " + entry.intensity()
                            + ", past " + entry.condition() + "'s ceiling of " + entry.condition().maxIntensity());
        }
    }

    /** What the resolver would plan for one condition at a given accumulated exposure. */
    private static int planIntensity(EnvironmentalCondition condition, int exposure) {
        return EnvironmentalExposureTracker.intensityFor(exposure, TICKS_PER_LEVEL, condition.maxIntensity());
    }
}
