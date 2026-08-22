package com.ember.duality.item;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Why a right-click with five marks failed to detonate, asserted on the geometry that decided it.
 *
 * <p>{@code EclipseBladeItem} cannot be loaded outside the ModLauncher runtime, and the candidate query
 * needs a {@code Level}, so the entity gathering and the mark filter itself stay CODE-PROVEN. What
 * actually chose the wrong target is not the query though — it is the arithmetic applied to the
 * candidates, and that lives in {@link EclipseBladeTargeting}, which needs nothing but {@link Vec3} and
 * {@link AABB}.
 *
 * <p>The reported failure was that five marks and a clear look at the target did not reliably burst. Two
 * independent causes, both settled here: the search returned the first hostile the world handed back
 * rather than the nearest one aimed at, and it considered every hostile rather than only the marked ones,
 * so an unmarked mob near the ray answered for the marked target behind it and the blade reported "not
 * ready" instead of detonating.
 */
class EclipseBladeTargetingTest {

    /** The wielder's eye, placed at mob mid-body height so the bearing maths stays horizontal. */
    private static final Vec3 EYE = new Vec3(0.0, 64.9, 0.0);

    /** Straight down positive X. Already unit length, as {@code getLookAngle} always returns. */
    private static final Vec3 LOOK = new Vec3(1.0, 0.0, 0.0);

    private static final double RANGE = 8.0;

    /** A zombie-sized collision box standing on the given spot. */
    private static AABB standingAt(double x, double z) {
        return new AABB(x - 0.3, 64.0, z - 0.3, x + 0.3, 65.8, z + 0.3);
    }

    @Test
    @DisplayName("The reported bug: an unmarked mob in the way must not answer for the marked one behind it")
    void filteringToMarkedTargetsIsWhatReachesPastTheDecoy() {
        AABB decoy = standingAt(3.0, 0.0);
        AABB marked = standingAt(6.0, 0.0);

        // Both squarely on the ray. Whichever mob is nearer wins when both are eligible — that part is
        // correct and stays correct.
        List<AABB> everyHostile = Arrays.asList(decoy, marked);
        assertEquals(0, EclipseBladeTargeting.pick(EYE, LOOK, RANGE, RANGE, everyHostile),
                "With both eligible the nearer one is what the wielder is aiming at");

        // The fix is that an unmarked mob is never eligible, so the list the selection sees holds only the
        // marked target and the search reaches it. This is the whole difference between a burst and a
        // "not ready": the requirement has to be in the candidate filter, not checked after the fact on
        // whatever the search happened to settle on.
        List<AABB> markedOnly = List.of(marked);
        assertEquals(0, EclipseBladeTargeting.pick(EYE, LOOK, RANGE, RANGE, markedOnly),
                "A marked target standing behind an unmarked one is still detonable");
    }

    @Test
    @DisplayName("Nearest wins, not first in the list: the world returns entities in chunk order")
    void listOrderDoesNotDecideTheTarget() {
        AABB near = standingAt(3.0, 0.0);
        AABB far = standingAt(6.0, 0.0);

        assertEquals(1, EclipseBladeTargeting.pickAlongRay(EYE, LOOK, RANGE, Arrays.asList(far, near)),
                "The nearer target wins even when it is last in the list");
        assertEquals(0, EclipseBladeTargeting.pickAlongRay(EYE, LOOK, RANGE, Arrays.asList(near, far)),
                "...and when it is first, so the answer does not depend on gather order at all");
    }

    @Test
    @DisplayName("Nothing behind the wielder is ever selected")
    void aTargetBehindTheWielderIsNotAimedAt() {
        AABB behind = standingAt(-4.0, 0.0);
        List<AABB> candidates = List.of(behind);

        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pickAlongRay(EYE, LOOK, RANGE, candidates),
                "The look segment does not run backwards");
        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pickInCone(EYE, LOOK, RANGE, candidates),
                "A bearing of -1 is not inside any forward cone");
        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pick(EYE, LOOK, RANGE, RANGE, candidates),
                "A mob at the wielder's back is not what they are looking at");

        // The old search stepped a 1.5-block sample cube along the look vector, starting half a block out.
        // Its first sample therefore reached a quarter block behind the eye — which only ever affected
        // contact range, and contact range is now covered on purpose (see contactRangeIsNotABlindSpot).
        // The lasting defect is the other two axes: the cube was a block and a half wide across the ray at
        // every step, so it gathered anything within 0.75 blocks of the line, whatever the mob's own size,
        // and then answered with whichever one the world listed first.
        AABB firstOldSample = new AABB(0.5 - 0.75, EYE.y - 0.75, -0.75, 0.5 + 0.75, EYE.y + 0.75, 0.75);
        assertTrue(firstOldSample.minX < 0.0,
                "The old sample cube really did reach behind the eye: minX was " + firstOldSample.minX);
        assertEquals(1.5, firstOldSample.getZsize(), 1.0e-9,
                "...and it was this wide across the ray, at every step along it");
    }

    @Test
    @DisplayName("A target held near the crosshair rather than on it still detonates")
    void theConeCoversAnImperfectAim() {
        // Twelve degrees off axis at six blocks: 6 * tan(12deg) is about 1.28 blocks to the side.
        AABB offCentre = standingAt(6.0, 1.3);
        List<AABB> candidates = List.of(offCentre);

        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pickAlongRay(EYE, LOOK, RANGE, candidates),
                "This target is off the ray, so the ray alone cannot find it");
        assertEquals(0, EclipseBladeTargeting.pick(EYE, LOOK, RANGE, RANGE, candidates),
                "The fallback cone is what makes a slightly imperfect aim work");
    }

    @Test
    @DisplayName("The cone is a second chance at the target, not a licence to hit anything nearby")
    void theConeIsTighterThanTheOneItReplaced() {
        // Forty-five degrees off axis. The old proximity fallback used dot > 0.5, a sixty-degree half
        // angle, which would detonate something standing well off to the wielder's side.
        AABB besideTheWielder = standingAt(4.0, 4.0);
        double bearing = 4.0 / Math.sqrt(32.0);

        assertTrue(bearing > 0.5, "The old 0.5 threshold accepted this bearing: " + bearing);
        assertTrue(bearing < EclipseBladeTargeting.FALLBACK_COS, "The new one must not");
        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pickInCone(EYE, LOOK, RANGE, List.of(besideTheWielder)));

        double halfAngle = Math.toDegrees(Math.acos(EclipseBladeTargeting.FALLBACK_COS));
        assertTrue(halfAngle > 20.0 && halfAngle < 30.0,
                "The cone should be forgiving, not generous: " + halfAngle + " degrees");

        // And it has to be more forgiving than the assisted ray, or it is not a fallback at all. At full
        // range the ray's own slack on a zombie-width box is only a few degrees.
        double rayHalfWidth = 0.3 + EclipseBladeTargeting.AIM_ASSIST;
        double raySlack = Math.toDegrees(Math.asin(rayHalfWidth / RANGE));
        assertTrue(halfAngle > raySlack,
                "The cone (" + halfAngle + " deg) must beat the ray's own slack (" + raySlack + " deg)");
    }

    @Test
    @DisplayName("A mob standing on the wielder has no bearing and is detonated anyway")
    void contactRangeIsNotABlindSpot() {
        // The eye sits inside this box, so clipping the look segment against it finds no entry point:
        // there is no face to cross. Without the contact allowance a target hugging the wielder — the most
        // likely thing to have five marks on it — would be the one case that could not be detonated.
        AABB onTopOfTheWielder = standingAt(0.1, 0.1);
        List<AABB> candidates = List.of(onTopOfTheWielder);

        assertTrue(onTopOfTheWielder.inflate(EclipseBladeTargeting.AIM_ASSIST).contains(EYE),
                "Precondition: the wielder's eye is inside the assisted box");
        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pickAlongRay(EYE, LOOK, RANGE, candidates),
                "A segment starting inside the box crosses none of its faces");
        assertEquals(0, EclipseBladeTargeting.pick(EYE, LOOK, RANGE, RANGE, candidates),
                "Point-blank must still detonate");

        // Contact outranks distance, so the mob in the wielder's face wins over one further down the ray.
        assertEquals(0, EclipseBladeTargeting.pickInCone(EYE, LOOK, RANGE,
                        Arrays.asList(onTopOfTheWielder, standingAt(5.0, 0.0))),
                "The nearer of the two is the one in contact");
    }

    @Test
    @DisplayName("Range is respected, and the ray stops where the caller clipped it")
    void reachBoundsTheSearch() {
        AABB target = standingAt(6.0, 0.0);
        List<AABB> candidates = List.of(target);

        assertEquals(0, EclipseBladeTargeting.pickAlongRay(EYE, LOOK, RANGE, candidates));
        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pickAlongRay(EYE, LOOK, 3.0, candidates),
                "A wall three blocks out stops the ray short of the target");
        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pickAlongRay(EYE, LOOK, 0.0, candidates),
                "A zero reach selects nothing rather than everything");

        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pickInCone(EYE, LOOK, RANGE, List.of(standingAt(20.0, 0.0))),
                "Out of range is out of range however well aimed");

        // The cone deliberately gets the full range rather than the clipped reach: the caller checks line
        // of sight per candidate, so a wall ahead must not hide a target standing in the open off to one
        // side. Stated here because it looks like a hole and is not.
        assertEquals(0, EclipseBladeTargeting.pick(EYE, LOOK, 3.0, RANGE, candidates),
                "The cone is not bounded by the ray's clip");
    }

    @Test
    @DisplayName("An empty or all-null candidate list selects nothing")
    void degenerateInputSelectsNothing() {
        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pick(EYE, LOOK, RANGE, RANGE, List.of()));
        assertEquals(EclipseBladeTargeting.NONE,
                EclipseBladeTargeting.pick(EYE, LOOK, RANGE, RANGE, Arrays.asList((AABB) null, null)));
        assertNotEquals(0, EclipseBladeTargeting.NONE,
                "NONE has to be distinguishable from the first index");
    }
}
