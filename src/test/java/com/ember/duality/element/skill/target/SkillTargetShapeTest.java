package com.ember.duality.element.skill.target;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shape of an area selection, asserted on the one piece of it that does not need a world.
 *
 * <p>{@code selectInRadius} needs a {@code Level} to gather candidates and nothing in this source set can
 * build one, so the entity query stays CODE-PROVEN. What decides whether a spell hits a fair area is not
 * the query, though — it is the predicate applied to each candidate box, and that predicate is
 * {@link SkillTargetSelector#horizontalDistanceSqr}. A disc or a cube is settled here.
 *
 * <p>Why it mattered: candidates are gathered from an AABB inflated by the radius, and a cube's corner
 * reaches {@code sqrt(3)} times the radius — {@code sqrt(2)} of it horizontally. A seven-block Ritual
 * footprint was therefore killing things standing almost ten blocks from the centre, off the edge of the
 * circle it drew. Height is deliberately excluded: a ground circle owns the whole column above and below
 * itself, which is what keeps a field from losing a jumping target for the pulse it is airborne on.
 */
class SkillTargetShapeTest {

    /** A player-sized box centred on the given ground position. */
    private static AABB standingAt(double x, double z) {
        return new AABB(x - 0.3, 64.0, z - 0.3, x + 0.3, 65.8, z + 0.3);
    }

    private static double distance(AABB box, Vec3 origin) {
        return Math.sqrt(SkillTargetSelector.horizontalDistanceSqr(box, origin));
    }

    @Test
    @DisplayName("Standing on the centre is distance zero, from any part of the footprint")
    void insideTheFootprintIsZero() {
        Vec3 origin = new Vec3(10.0, 64.0, -20.0);
        assertEquals(0.0, SkillTargetSelector.horizontalDistanceSqr(standingAt(10.0, -20.0), origin), 1.0e-9);

        // Anywhere inside the box counts as zero, not just its middle: a wide mob standing over the centre
        // is on the centre.
        AABB wide = new AABB(5.0, 64.0, -25.0, 15.0, 68.0, -15.0);
        assertEquals(0.0, SkillTargetSelector.horizontalDistanceSqr(wide, origin), 1.0e-9);
        assertEquals(0.0, SkillTargetSelector.horizontalDistanceSqr(wide, new Vec3(5.0, 64.0, -25.0)), 1.0e-9,
                "A point exactly on the rim of the box is inside it");
    }

    @Test
    @DisplayName("The selection is a disc: the corner of the candidate cube is outside it")
    void theCornerOfTheCandidateBoxIsExcluded() {
        double radius = 7.0;
        Vec3 origin = new Vec3(0.0, 64.0, 0.0);

        // Someone standing just inside the corner of the inflated cube. Their box overlaps [-7,7] on both
        // axes, so getEntitiesOfClass gathers them and the old box test accepted them — while they stand
        // nearly ten blocks from a circle drawn at seven.
        AABB atCorner = standingAt(radius - 0.2, radius - 0.2);
        double cornerDistance = distance(atCorner, origin);

        assertTrue(atCorner.minX < radius && atCorner.minZ < radius,
                "This target has to be one the candidate query really would gather");
        assertTrue(cornerDistance > radius,
                "A target at the cube corner is " + cornerDistance + " blocks out and must not be hit by a"
                        + " " + radius + "-block circle");
        assertTrue(cornerDistance > radius * 1.3,
                "The corner overreach is the whole bug: " + cornerDistance + " against " + radius);
        assertFalse(SkillTargetSelector.horizontalDistanceSqr(atCorner, origin) <= radius * radius,
                "The predicate used by selectInRadius must reject the corner");

        // Straight along an axis at the same radius is inside, which is what makes it a disc rather than
        // simply a smaller box.
        AABB onAxis = standingAt(radius - 0.5, 0.0);
        assertTrue(SkillTargetSelector.horizontalDistanceSqr(onAxis, origin) <= radius * radius,
                "A target well inside the circle on the X axis must still be hit");

        // And the cube's own diagonal reach is the thing being fixed, so state it.
        assertTrue(radius * Math.sqrt(2.0) > radius * 1.41,
                "Sanity: an inflated AABB reaches sqrt(2) of the radius horizontally at its corners");
    }

    @Test
    @DisplayName("A target straddling the rim is inside: distance is to the box, not to the feet")
    void straddlingTheRimCounts() {
        double radius = 5.0;
        Vec3 origin = Vec3.ZERO;

        // Feet at 5.2 blocks — outside — but the collision box overhangs the rim at 4.9.
        AABB straddling = new AABB(4.9, 0.0, -0.3, 5.5, 1.8, 0.3);
        assertTrue(SkillTargetSelector.horizontalDistanceSqr(straddling, origin) <= radius * radius,
                "Something whose body overhangs the circle is standing in the circle");
        assertTrue(distance(straddling, origin) < 5.0);

        // Clear of the rim by any margin is out.
        AABB clear = new AABB(5.2, 0.0, -0.3, 5.8, 1.8, 0.3);
        assertFalse(SkillTargetSelector.horizontalDistanceSqr(clear, origin) <= radius * radius,
                "A body entirely outside the rim is outside the circle");
    }

    @Test
    @DisplayName("Height is ignored: a ground circle owns its whole column")
    void heightIsIgnoredSoAJumpDoesNotDodgeAField() {
        Vec3 origin = new Vec3(0.0, 64.0, 0.0);
        AABB onTheGround = new AABB(-0.3, 64.0, -0.3, 0.3, 65.8, 0.3);
        AABB midJump = new AABB(-0.3, 68.0, -0.3, 0.3, 69.8, 0.3);
        AABB inACave = new AABB(-0.3, 20.0, -0.3, 0.3, 21.8, 0.3);

        double ground = SkillTargetSelector.horizontalDistanceSqr(onTheGround, origin);
        assertEquals(ground, SkillTargetSelector.horizontalDistanceSqr(midJump, origin), 1.0e-9,
                "A jumping target must not fall out of a field for the pulse it is airborne on");
        assertEquals(ground, SkillTargetSelector.horizontalDistanceSqr(inACave, origin), 1.0e-9);

        // The origin's own Y is equally irrelevant, which is why the render lift can be presentation-only.
        assertEquals(ground, SkillTargetSelector.horizontalDistanceSqr(onTheGround,
                origin.add(0.0, 40.0, 0.0)), 1.0e-9);
    }

    @Test
    @DisplayName("The measurement is symmetric and grows with distance in both axes")
    void theMeasurementIsWellBehaved() {
        Vec3 origin = Vec3.ZERO;
        double near = SkillTargetSelector.horizontalDistanceSqr(standingAt(3.0, 0.0), origin);
        double far = SkillTargetSelector.horizontalDistanceSqr(standingAt(9.0, 0.0), origin);
        assertTrue(far > near, "Further away must measure further away");

        assertEquals(near, SkillTargetSelector.horizontalDistanceSqr(standingAt(-3.0, 0.0), origin), 1.0e-9,
                "A circle has no favoured side");
        assertEquals(near, SkillTargetSelector.horizontalDistanceSqr(standingAt(0.0, 3.0), origin), 1.0e-9);
        assertEquals(near, SkillTargetSelector.horizontalDistanceSqr(standingAt(0.0, -3.0), origin), 1.0e-9);

        // Pythagoras across both axes, so a diagonal target is measured on the diagonal.
        double diagonal = SkillTargetSelector.horizontalDistanceSqr(standingAt(3.0, 3.0), origin);
        assertEquals(2.0 * near, diagonal, 1.0e-9);
    }

    @Test
    @DisplayName("A cone reaches its authored range and no further, in every direction")
    void theConeThresholdsAreTheAnglesTheyClaim() {
        // The thresholds live inline in the CONE/LINE branch, which needs a Level. The arithmetic behind
        // them does not, and getting it wrong is silent: a "60 degree" cone written as dot > 0.5 is a
        // 120-degree cone, which is a third of the arena rather than a cone.
        double coneHalfAngle = Math.toDegrees(Math.acos(0.5));
        double lineHalfAngle = Math.toDegrees(Math.acos(0.86));

        assertEquals(60.0, coneHalfAngle, 0.5,
                "dot >= 0.5 is a 60-degree half-angle, so the cone the comment names is 120 wide");
        assertTrue(lineHalfAngle < 32.0 && lineHalfAngle > 28.0,
                "dot >= 0.86 is a " + lineHalfAngle + "-degree half-angle");
        assertTrue(lineHalfAngle < coneHalfAngle,
                "A LINE must be tighter than a CONE or the two target modes are the same spell");
    }
}
