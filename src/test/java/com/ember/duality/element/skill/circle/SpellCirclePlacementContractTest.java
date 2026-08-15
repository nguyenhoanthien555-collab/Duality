package com.ember.duality.element.skill.circle;

import com.ember.duality.element.skill.ElementSkill;
import com.ember.duality.element.skill.ElementSkillRegistry;
import com.ember.duality.element.skill.field.SkillField;
import com.ember.duality.element.skill.loader.ShippedSkills;
import com.ember.duality.element.skill.target.TargetMode;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a circle is placed, and how big it is allowed to be — the two questions §3 and §4 of the polish
 * pass turn on.
 *
 * <p>The placement half is provable without a world because the plane is a pure function of the authored
 * target mode, and the plane is what {@code ElementSkillExecutor} and {@code ElementSkillCastManager}
 * branch on when they decide whether a release flourish, its chord and its impact packet belong at the
 * anchor or at the caster's chest. So "every Ritual sounds and flashes where it was drawn" reduces to
 * "every Ritual is AREA, and AREA is a ground plane", which is asserted here. The {@code playSound} and
 * {@code getEntitiesOfClass} calls themselves stay CODE-PROVEN — nothing in this suite builds a Level.
 *
 * <p>The size half is the drawn-equals-hit contract. {@code SkillTargetSelector} reads the AREA radius off
 * the anchor, and the anchor clamps what a datapack asked for, so the drawn footprint and the damaged
 * footprint are the same number by construction. That only helps a player if the clamp is a no-op for
 * every skill actually shipped, which is what the last test checks: a Ritual authored at radius 20 would
 * draw 16 and hit 16 while its tooltip and its designer believed 20.
 *
 * @see SpellCircleAnchorTest for the anchor's NBT round trip, its clamp and its render lift
 */
class SpellCirclePlacementContractTest {

    private static final List<String> RITUALS = List.of(
            "infernal_ritual", "tidal_ritual", "verdant_ritual", "storm_ritual", "frost_ritual",
            "seismic_ritual", "tempest_ritual", "solar_ritual", "abyssal_ritual");

    private static final List<String> SIGILS = List.of(
            "infernal_sigil", "tidal_sigil", "verdant_sigil", "storm_sigil", "frost_sigil",
            "seismic_sigil", "tempest_sigil", "solar_sigil", "abyssal_sigil");

    @BeforeAll
    static void loadShippedSkills() {
        assertEquals(ShippedSkills.loadAll(), ElementSkillRegistry.getAll().size());
    }

    @AfterAll
    static void clearRegistry() {
        ElementSkillRegistry.clear();
    }

    private static ElementSkill skill(String name) {
        ElementSkill skill = ElementSkillRegistry.get(new ResourceLocation("duality", name));
        assertNotNull(skill, name + " did not load");
        return skill;
    }

    @Test
    @DisplayName("The plane is a function of the target mode, and every mode has an answer")
    void planeFollowsTheTargetMode() {
        assertEquals(7, TargetMode.values().length,
                "A new target mode has to be given a plane deliberately, not inherit the upright default"
                        + " by accident — decide where its circle belongs and extend this test");

        assertEquals(SpellCirclePlane.GROUND_AIM, SpellCirclePlane.forTargetMode(TargetMode.AREA),
                "An area skill promises a footprint, so its circle is painted on that footprint");
        assertEquals(SpellCirclePlane.GROUND_CASTER, SpellCirclePlane.forTargetMode(TargetMode.SELF));
        for (TargetMode mode : EnumSet.of(TargetMode.SINGLE, TargetMode.PROJECTILE, TargetMode.NEAREST,
                TargetMode.CONE, TargetMode.LINE)) {
            assertEquals(SpellCirclePlane.VERTICAL_AIM, SpellCirclePlane.forTargetMode(mode),
                    mode + " aims through a plane in front of the caster rather than at a patch of ground");
        }
        assertEquals(SpellCirclePlane.VERTICAL_AIM, SpellCirclePlane.forTargetMode(null),
                "An unknown mode must still draw something the caster can see");

        Set<SpellCirclePlane> ground = EnumSet.noneOf(SpellCirclePlane.class);
        for (SpellCirclePlane plane : SpellCirclePlane.values()) {
            if (plane.isGround()) ground.add(plane);
            assertEquals(plane, SpellCirclePlane.byIndex(plane.ordinal()),
                    "Planes travel to the client as an ordinal, so the decode must be exact");
        }
        assertEquals(EnumSet.of(SpellCirclePlane.GROUND_AIM, SpellCirclePlane.GROUND_CASTER), ground,
                "isGround decides where a release lands; only the two flat planes may claim a place");

        assertEquals(SpellCirclePlane.VERTICAL_AIM, SpellCirclePlane.byIndex(-1),
                "A hostile packet must not index out of the enum");
        assertEquals(SpellCirclePlane.VERTICAL_AIM, SpellCirclePlane.byIndex(99));
    }

    @Test
    @DisplayName("Every Ritual is ground-anchored, so its release, its chord and its field share one origin")
    void everyRitualIsGroundAnchored() {
        for (String name : RITUALS) {
            ElementSkill ritual = skill(name);

            assertEquals(TargetMode.AREA, ritual.getTargetMode(),
                    name + " is not an AREA skill, so it would telegraph an upright circle at the caster"
                            + " while its field pulsed somewhere else");
            SpellCirclePlane plane = SpellCirclePlane.forTargetMode(ritual.getTargetMode());
            assertTrue(plane.isGround(),
                    name + " resolves to " + plane + ", which sends its release VFX and SFX to the"
                            + " caster's chest instead of to the circle");

            SkillField field = ritual.getField();
            assertNotNull(field, name + " is a Ritual with no lingering field");
            assertFalse(field.isEmpty(), name + " has a field that pulses nothing");
            assertTrue(field.radius() <= ritual.getRadius(),
                    name + " leaves a field wider than the circle that placed it (" + field.radius()
                            + " against " + ritual.getRadius() + "), so it damages ground it never drew");
        }
    }

    @Test
    @DisplayName("An area Sigil is ground-anchored; an aimed one is a gesture at hand size")
    void sigilPlacementMatchesWhatTheSigilDoes() {
        int grounded = 0;
        for (String name : SIGILS) {
            ElementSkill sigil = skill(name);
            SpellCirclePlane plane = SpellCirclePlane.forTargetMode(sigil.getTargetMode());

            if (sigil.getTargetMode() == TargetMode.AREA) {
                grounded++;
                assertTrue(plane.isGround(), name + " is AREA but does not draw on the ground");
                assertTrue(sigil.getRadius() > 0.0,
                        name + " selects targets in a radius it never authored");
            } else {
                assertEquals(SpellCirclePlane.VERTICAL_AIM, plane,
                        name + " is " + sigil.getTargetMode() + " and must telegraph the caster's gesture");
                assertEquals(0.0, sigil.getRadius(), 1.0e-9,
                        name + " authors an area it cannot use: " + sigil.getTargetMode() + " selects by"
                                + " range and angle, so a radius here is a claim the spell does not keep");
                assertTrue(sigil.getRange() > 0.0, name + " has no reach at all");
            }
        }
        assertTrue(grounded >= 1 && grounded < SIGILS.size(),
                "The Sigil tier is meant to be mixed: some placed on the ground, some aimed. Found "
                        + grounded + " ground Sigils of " + SIGILS.size());
    }

    @Test
    @DisplayName("An upright circle is hand-sized: about fifty degrees of view, not a hundred")
    void uprightCirclesLeaveTheFightVisible() {
        double subtense = 2.0 * Math.toDegrees(Math.atan(
                SpellCircleAnchor.VERTICAL_RADIUS / SpellCircleAnchor.VERTICAL_REACH));

        assertTrue(subtense < 60.0,
                "An upright circle covers " + subtense + " degrees of view. Vanilla's default FOV is 70,"
                        + " so anything approaching that blanks the fight the Sigil is aimed at");
        assertTrue(subtense > 30.0,
                "An upright circle covers only " + subtense + " degrees, which is a decal rather than a"
                        + " tier-two inscription — the brief rules out making these tiny");

        // The geometry this pass replaced, kept as the thing being improved on rather than as a number in
        // a commit message: radius 1.1 held 0.9 blocks from the eye.
        double before = 2.0 * Math.toDegrees(Math.atan(1.1 / 0.9));
        assertTrue(subtense < before * 0.6,
                "The screen-clutter fix must be a real reduction: " + subtense + " against " + before);

        assertTrue(SpellCircleAnchor.VERTICAL_RADIUS < SpellCircleAnchor.MIN_RADIUS,
                "An upright circle telegraphs a gesture and must stay smaller than the smallest footprint"
                        + " a ground circle is allowed to draw, or the two tiers read as the same size");
        assertEquals(SpellCircleAnchor.VERTICAL_RADIUS,
                new SpellCircleAnchor(Vec3.ZERO, 0.0f, 0.0f, SpellCirclePlane.VERTICAL_AIM,
                        SpellCircleAnchor.VERTICAL_RADIUS).radius(), 1.0e-6,
                "The upright radius must survive the anchor's own clamp unchanged");
    }

    @Test
    @DisplayName("No shipped area skill is clamped, so the circle a player sees is the area that is hit")
    void noAreaSkillIsClampedAwayFromWhatItAuthored() {
        int checked = 0;
        for (ElementSkill s : ElementSkillRegistry.getAll()) {
            if (s.getTargetMode() != TargetMode.AREA) continue;
            checked++;
            double authored = s.getRadius();
            String id = s.getId().getPath();

            assertTrue(authored >= SpellCircleAnchor.MIN_RADIUS,
                    id + " authors radius " + authored + ", below the drawable floor of "
                            + SpellCircleAnchor.MIN_RADIUS + ", so its circle would be drawn — and, since"
                            + " targeting reads the anchor, hit — wider than the datapack asked for");
            assertTrue(authored <= SpellCircleAnchor.MAX_RADIUS,
                    id + " authors radius " + authored + " and would be silently clamped to "
                            + SpellCircleAnchor.MAX_RADIUS);
            assertTrue(authored <= SkillField.MAX_RADIUS,
                    id + " authors an area a field could not match, which would split the two footprints");

            assertEquals((float) authored,
                    new SpellCircleAnchor(Vec3.ZERO, 0.0f, 0.0f, SpellCirclePlane.GROUND_AIM,
                            (float) authored).radius(), 1.0e-5,
                    id + " does not survive the anchor clamp, so drawn and hit are two different sizes");
        }
        assertTrue(checked >= 20, "Expected the datapack's area skills to be swept; saw " + checked);
    }
}
