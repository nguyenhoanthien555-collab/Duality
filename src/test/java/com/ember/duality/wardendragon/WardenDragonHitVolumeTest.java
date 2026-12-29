package com.ember.duality.wardendragon;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shape of every attack in the kit, settled here rather than in a game that cannot draw this creature.
 *
 * <p>{@link WardenDragonImpact#apply} needs a {@code Level} to gather candidates and nothing in this source
 * set can build one, so the query stays CODE-PROVEN. What decides whether an attack is fair is not the
 * query, though - it is {@link WardenDragonHitVolume#covers} applied to each candidate box, and every
 * number it applies is a field of {@link WardenDragonAttack}. So the reach, the arc, the height and the
 * vertical extent of all twenty-one attacks are decided by this file.
 *
 * <p>ONE OF THESE TESTS FOUND A REAL BUG. {@code BITE} was first authored at 0.85 of the dragon's height -
 * head height, which reads well - with a vertical extent of two blocks. The dragon is eight blocks tall, so
 * that band was 4.8 to 8.8 above the ground and a 1.8-block player standing directly in front of its snout
 * was three blocks below the bottom of it. The bite could not have bitten anybody.
 * {@link #everyAttackReachesAPlayerAlongItsOwnArc} is that bug, kept, and extended to the whole kit.
 */
class WardenDragonHitVolumeTest {

    /** {@code ModEntities} registers {@code EntityType.Builder.sized(7.5f, 7.5f)}. */
    private static final double BB_WIDTH = 7.5;
    private static final double BB_HEIGHT = 7.5;

    /** The dragon's feet, at a y far from zero so a sign error in the vertical test cannot pass by luck. */
    private static final Vec3 FEET = new Vec3(0.0, 64.0, 0.0);

    /** Yaw 0 looks along +Z. Facing that way, the dragon's left is +X. */
    private static final float FACING_SOUTH = 0.0F;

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

    /**
     * A player standing on the ground along the attack's own axis, well inside its reach. Rear-arc
     * attacks meet their player behind the dragon, which is where their player is.
     */
    private static AABB standingAlongOwnArc(WardenDragonAttack attack) {
        return standingAtAngle(-attack.axisOffsetDegrees(),
                Math.max(1.0, attack.horizontalReach(BB_WIDTH) * 0.6));
    }

    private static boolean covers(WardenDragonAttack attack, AABB candidate) {
        Vec3 origin = WardenDragonHitVolume.origin(attack, FEET, BB_HEIGHT);
        Vec3 axis = attack.isRadial() ? null : WardenDragonHitVolume.axis(attack, FACING_SOUTH);
        return WardenDragonHitVolume.covers(attack, origin, axis, BB_WIDTH, candidate);
    }

    /** Every attack that can hurt somebody, which excludes only the dive's marker-less wind-up. */
    private static Iterable<WardenDragonAttack> damagingAttacks() {
        return java.util.Arrays.stream(WardenDragonAttack.values())
                .filter(attack -> attack.clip().hasImpact())::iterator;
    }

    @Test
    @DisplayName("Every attack reaches a player standing on the ground along its own arc")
    void everyAttackReachesAPlayerAlongItsOwnArc() {
        // The calibration the origin fractions exist for, and the one property a size change in Phase 7
        // must not be allowed to break quietly.
        for (WardenDragonAttack attack : damagingAttacks()) {
            assertTrue(covers(attack, standingAlongOwnArc(attack)),
                    attack + " must reach a player standing inside its own swing");
        }
    }

    @Test
    @DisplayName("Something standing inside the dragon is inside every attack it has")
    void thereIsNoBlindSpotUnderneath() {
        // Exercises the branch where there is no direction from the origin to the target at all, which is
        // the one place an arc test has nothing to evaluate.
        AABB onTopOfIt = standingAt(0.0, 0.0);
        for (WardenDragonAttack attack : damagingAttacks()) {
            assertTrue(covers(attack, onTopOfIt),
                    attack + " must not have a hole where the arc has no direction to test");
        }
    }

    @Test
    @DisplayName("The gathering box gathers the corner and the volume rejects it")
    void theCornerOfTheGatheringBoxIsNotInTheCircle() {
        WardenDragonAttack attack = WardenDragonAttack.GROUND_POUND;
        double reach = attack.horizontalReach(BB_WIDTH);
        assertEquals(7.75, reach, 1.0e-9, "3.75 blocks of body half-width plus 4.0 of authored reach");

        AABB atCorner = standingAt(reach - 0.2, reach - 0.2);
        Vec3 origin = WardenDragonHitVolume.origin(attack, FEET, BB_HEIGHT);
        assertTrue(WardenDragonHitVolume.gatheringBox(attack, origin, BB_WIDTH).intersects(atCorner),
                "The broad phase really does gather this candidate, so the filter is what must reject it");
        assertFalse(covers(attack, atCorner),
                "A cube corner reaches sqrt(2) of the reach - twelve blocks out of a nine-block slam");
        assertTrue(covers(attack, standingAt(reach - 0.5, 0.0)),
                "The same distance straight along an axis is inside, which is what makes it a circle");
    }

    @Test
    @DisplayName("Radial attacks have no front, rear attacks have no front, frontal attacks have no rear")
    void everyAttackMissesTheSideItsArcTurnsAwayFrom() {
        for (WardenDragonAttack attack : damagingAttacks()) {
            double distance = Math.max(1.0, attack.horizontalReach(BB_WIDTH) * 0.6);
            AABB ahead = standingAtAngle(0.0, distance);
            AABB behind = standingAtAngle(180.0, distance);

            if (attack.isRadial()) {
                assertTrue(covers(attack, behind), attack + " is radial and cannot be flanked");
                assertTrue(covers(attack, ahead), attack + " is radial and must reach ahead too");
            } else if (attack.isRearArc()) {
                assertTrue(covers(attack, behind),
                        attack + " answers flankers and must reach behind the dragon");
                assertFalse(covers(attack, ahead),
                        attack + " is a rear arc and must not hit what is in front of it");
            } else {
                assertFalse(covers(attack, behind),
                        attack + " faces forward and must miss what is behind it");
                assertTrue(covers(attack, ahead), attack + " must hit what is in front of it");
            }
        }
    }

    @Test
    @DisplayName("The claw sweeps are mirrored to match the rendered G1 mesh, and the bite is symmetric")
    void theClawFavoursTheSideItSwingsFrom() {
        // With det=-1 G1 mesh and applyRotations(+180), DEF_Arm1_L (-X) renders on the -X side (-90 deg)
        // when facing +Z, and DEF_Arm1_R (+X) renders on the +X side (+90 deg).
        AABB clawLSide = standingAtAngle(-90.0, 4.0);
        AABB clawRSide = standingAtAngle(90.0, 4.0);

        assertTrue(covers(WardenDragonAttack.CLAW_L, clawLSide), "CLAW_L covers the rendered DEF_Arm1_L side");
        assertFalse(covers(WardenDragonAttack.CLAW_L, clawRSide), "and not the opposite side");
        assertTrue(covers(WardenDragonAttack.CLAW_R, clawRSide), "CLAW_R covers the rendered DEF_Arm1_R side");
        assertFalse(covers(WardenDragonAttack.CLAW_R, clawLSide), "and not the opposite side");

        // The bite is symmetric, so it is the axis offset that makes the claws one-sided and not the reach.
        assertEquals(covers(WardenDragonAttack.BITE, clawLSide), covers(WardenDragonAttack.BITE, clawRSide),
                "A centred cone has no favoured side");
        assertTrue(covers(WardenDragonAttack.BITE, standingAtAngle(45.0, 3.5)));
        assertTrue(covers(WardenDragonAttack.BITE, standingAtAngle(-45.0, 3.5)));
    }

    @Test
    @DisplayName("Each arc is the width its threshold claims, including the rear arcs")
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

        // The rear answers really are turned round: the tail's half-plane and the hind claw's cone both
        // face behind the dragon, isRearArc is what the selection brain reads, and this is what it means.
        assertTrue(WardenDragonAttack.TAIL_SWEEP_L.isRearArc());
        assertTrue(WardenDragonAttack.HIND_CLAW_L.isRearArc());
        assertTrue(covers(WardenDragonAttack.TAIL_SWEEP_L, standingAtAngle(180.0, 5.0)),
                "The tail sweeps behind the dragon");
        assertFalse(covers(WardenDragonAttack.TAIL_SWEEP_L, standingAtAngle(0.0, 5.0)),
                "and not ahead of it");
        assertTrue(covers(WardenDragonAttack.HIND_CLAW_L, standingAtAngle(180.0, 4.0)),
                "The hind claw answers behind the dragon");
        assertFalse(covers(WardenDragonAttack.HIND_CLAW_L, standingAtAngle(0.0, 4.0)),
                "and not ahead of it");
    }

    @Test
    @DisplayName("The expanding ring has a hole where the first impact landed")
    void theSecondMarkerIsARingAndNotABiggerDisc() {
        WardenDragonAttack attack = WardenDragonAttack.ELEMENTAL_POUND;
        double reach = attack.horizontalReach(BB_WIDTH);
        assertEquals(1.5, attack.secondaryReachScale(), "The pound's ring grows to one and a half");
        Vec3 origin = WardenDragonHitVolume.origin(attack, FEET, BB_HEIGHT);

        AABB survivedByStandingStill = standingAt(0.0, reach * 0.8);
        AABB caughtByTheRing = standingAt(0.0, reach * 1.2);
        AABB beyondTheRing = standingAt(0.0, reach * 1.7);

        // The first marker is a full disc: it catches whoever stood inside its radius, and nobody beyond.
        assertTrue(covers(attack, survivedByStandingStill));
        assertFalse(covers(attack, caughtByTheRing),
                "The ring's victim is by definition outside the first radius");
        assertFalse(covers(attack, beyondTheRing), "Outside the first radius is outside the first marker");

        // The second marker is a ring: the same reach scaled up, minus a hole the size of the first.
        double scaled = attack.secondaryReachScale();
        assertTrue(WardenDragonHitVolume.gatheringBox(attack, origin, BB_WIDTH, scaled)
                .intersects(caughtByTheRing), "The scaled broad phase gathers the ring's victim");
        assertFalse(WardenDragonHitVolume.covers(attack, origin, null, BB_WIDTH,
                        survivedByStandingStill, scaled, reach),
                "Whatever survived the first marker by standing inside it is not re-hit for standing still");
        assertTrue(WardenDragonHitVolume.covers(attack, origin, null, BB_WIDTH,
                        caughtByTheRing, scaled, reach),
                "What moved into the ring is caught by it");
        assertFalse(WardenDragonHitVolume.covers(attack, origin, null, BB_WIDTH,
                        beyondTheRing, scaled, reach),
                "Beyond the scaled reach the ring still ends");
    }
}
