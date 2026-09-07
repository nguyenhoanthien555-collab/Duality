package com.ember.duality.wardendragon;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shape of each of the four attacks, settled here rather than in a game that cannot draw this creature.
 *
 * <p>{@link WardenDragonImpact#apply} needs a {@code Level} to gather candidates and nothing in this source
 * set can build one, so the query stays CODE-PROVEN. What decides whether an attack is fair is not the
 * query, though - it is {@link WardenDragonHitVolume#covers} applied to each candidate box, and every
 * number it applies is a field of {@link WardenDragonAttack}. So the reach, the arc, the height and the
 * vertical extent of all four attacks are decided by this file.
 *
 * <p>ONE OF THESE TESTS FOUND A REAL BUG. {@code BITE} was first authored at 0.85 of the dragon's height -
 * head height, which reads well - with a vertical extent of two blocks. The dragon is eight blocks tall, so
 * that band was 4.8 to 8.8 above the ground and a 1.8-block player standing directly in front of its snout
 * was three blocks below the bottom of it. The bite could not have bitten anybody.
 * {@link #aGroundedPlayerIsInsideEveryVolume} is that bug, kept.
 */
class WardenDragonHitVolumeTest {

    /** {@code ModEntities} registers {@code EntityType.Builder.sized(6.0f, 8.0f)}. Blocker B2 may change it. */
    private static final double BB_WIDTH = 6.0;
    private static final double BB_HEIGHT = 8.0;

    /** The dragon's feet, at a y far from zero so a sign error in the vertical test cannot pass by luck. */
    private static final Vec3 FEET = new Vec3(0.0, 64.0, 0.0);

    /** Yaw 0 looks along +Z. Facing that way, the dragon's left is +X. */
    private static final float FACING_SOUTH = 0.0F;

    /** Mth's sine table resolves to about 1e-4, so axis components are compared no tighter than this. */
    private static final double AXIS_TOLERANCE = 1.0e-3;

    private static AABB standingAt(double x, double z) {
        return standingAt(x, z, 64.0);
    }

    /** A player-sized box: 0.6 wide, 1.8 tall, feet on {@code groundY}. */
    private static AABB standingAt(double x, double z, double groundY) {
        return new AABB(x - 0.3, groundY, z - 0.3, x + 0.3, groundY + 1.8, z + 0.3);
    }

    /** A player {@code distance} away, {@code degreesLeft} round from straight ahead toward the left. */
    private static AABB standingAtAngle(double degreesLeft, double distance) {
        double radians = Math.toRadians(degreesLeft);
        return standingAt(distance * Math.sin(radians), distance * Math.cos(radians));
    }

    private static boolean covers(WardenDragonAttack attack, AABB candidate) {
        Vec3 origin = WardenDragonHitVolume.origin(attack, FEET, BB_HEIGHT);
        Vec3 axis = attack.isRadial() ? null : WardenDragonHitVolume.axis(attack, FACING_SOUTH);
        return WardenDragonHitVolume.covers(attack, origin, axis, BB_WIDTH, candidate);
    }

    @Test
    @DisplayName("Every attack reaches a player standing on the ground in front of the dragon")
    void aGroundedPlayerIsInsideEveryVolume() {
        // The calibration the origin fractions exist for, and the one property a size change in Phase 7
        // must not be allowed to break quietly.
        AABB inFront = standingAt(0.0, BB_WIDTH * 0.5 + 0.5);
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            assertTrue(covers(attack, inFront),
                    attack + " must reach a player standing against its body");
        }
    }

    @Test
    @DisplayName("Something standing inside the dragon is inside every attack it has")
    void thereIsNoBlindSpotUnderneath() {
        // Exercises the branch where there is no direction from the origin to the target at all, which is
        // the one place an arc test has nothing to evaluate.
        AABB onTopOfIt = standingAt(0.0, 0.0);
        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            assertTrue(covers(attack, onTopOfIt),
                    attack + " must not have a hole where the arc has no direction to test");
        }
    }

    @Test
    @DisplayName("The gathering box gathers the corner and the volume rejects it")
    void theCornerOfTheGatheringBoxIsNotInTheCircle() {
        WardenDragonAttack attack = WardenDragonAttack.GROUND_POUND;
        double reach = attack.horizontalReach(BB_WIDTH);
        assertEquals(7.0, reach, 1.0e-9, "Three blocks of body plus four of authored reach");

        AABB atCorner = standingAt(reach - 0.2, reach - 0.2);
        Vec3 origin = WardenDragonHitVolume.origin(attack, FEET, BB_HEIGHT);
        assertTrue(WardenDragonHitVolume.gatheringBox(attack, origin, BB_WIDTH).intersects(atCorner),
                "The broad phase really does gather this candidate, so the filter is what must reject it");
        assertFalse(covers(attack, atCorner),
                "A cube corner reaches sqrt(2) of the reach - nine blocks out of a seven-block slam");
        assertTrue(covers(attack, standingAt(reach - 0.5, 0.0)),
                "The same distance straight along an axis is inside, which is what makes it a circle");
    }

    @Test
    @DisplayName("Only the ground pound has no front")
    void aRadialAttackCannotBeAvoidedByStandingBehindIt() {
        AABB behind = standingAt(0.0, -4.0);
        AABB ahead = standingAt(0.0, 4.0);

        assertTrue(WardenDragonAttack.GROUND_POUND.isRadial(), "The slam is the facing-independent one");
        assertTrue(covers(WardenDragonAttack.GROUND_POUND, behind));

        for (WardenDragonAttack attack : WardenDragonAttack.values()) {
            if (attack.isRadial()) {
                continue;
            }
            assertFalse(covers(attack, behind), attack + " faces forward and must miss what is behind it");
            assertTrue(covers(attack, ahead), attack + " must hit what is in front of it");
        }
    }

    @Test
    @DisplayName("The claw sweep is biased to the dragon's left and the bite is not")
    void theClawFavoursTheSideItSwingsFrom() {
        AABB left = standingAtAngle(90.0, 4.0);
        AABB right = standingAtAngle(-90.0, 4.0);

        assertTrue(covers(WardenDragonAttack.CLAW_L, left), "The left forelimb sweeps to the left");
        assertFalse(covers(WardenDragonAttack.CLAW_L, right), "and not to the right");

        // The bite is symmetric, so it is the axis offset that makes the claw one-sided and not the reach.
        assertEquals(covers(WardenDragonAttack.BITE, left), covers(WardenDragonAttack.BITE, right),
                "A centred cone has no favoured side");
        assertTrue(covers(WardenDragonAttack.BITE, standingAtAngle(45.0, 3.5)));
        assertTrue(covers(WardenDragonAttack.BITE, standingAtAngle(-45.0, 3.5)));
    }

    @Test
    @DisplayName("Each arc is the width its threshold claims, and the four are ordered")
    void theArcThresholdsAreTheAnglesTheyClaim() {
        // A threshold named for the wrong angle is a silent mistake: dot >= 0.5 is a 120-degree cone,
        // not a 60-degree one, and nothing at runtime would ever say so.
        assertEquals(60.0, Math.toDegrees(Math.acos(WardenDragonAttack.BITE.arcDot())), 0.5,
                "dot >= 0.5 is a 60-degree half-angle, so the bite cone is 120 degrees wide");
        assertEquals(90.0, Math.toDegrees(Math.acos(WardenDragonAttack.CLAW_L.arcDot())), 0.5,
                "dot >= 0 is everything in front of the axis: a 180-degree sweep");
        double beam = Math.toDegrees(Math.acos(WardenDragonAttack.SONIC_ROAR.arcDot()));
        assertTrue(beam > 28.0 && beam < 32.0, "dot >= 0.86 is a " + beam + "-degree half-angle");
        assertTrue(beam < 60.0, "The beam must be tighter than the bite or they are the same shape");
        assertEquals(-1.0, WardenDragonAttack.GROUND_POUND.arcDot(), 1.0e-9,
                "The radial sentinel, which is the value isRadial reads");

        // And the threshold is really applied at that angle, not merely stored.
        assertTrue(covers(WardenDragonAttack.BITE, standingAtAngle(55.0, 3.5)), "Just inside the cone");
        assertFalse(covers(WardenDragonAttack.BITE, standingAtAngle(65.0, 3.5)), "Just outside it");
    }
}
