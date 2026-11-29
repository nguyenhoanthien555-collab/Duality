package com.ember.duality.wardendragon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class WardenDragonImpactTest {
    private static final double BB_WIDTH = 6.0;
    private static final Vec3 ORIGIN = new Vec3(0.0, 64.0, 0.0);
    private static final Vec3 FORWARD = new Vec3(0.0, 0.0, 1.0);

    @Test
    void victimsFiltersShapeSelfEligibilityNullsAndDuplicateIdentity() {
        Candidate self = candidate("self", 0.0, 1.0);
        Candidate eligible = candidate("eligible", 0.0, 4.0);
        Candidate ineligible = candidate("ineligible", 0.0, 3.0);
        Candidate behind = candidate("behind", 0.0, -3.0);

        List<Candidate> victims = WardenDragonImpact.victims(
                WardenDragonAttack.BITE, ORIGIN, FORWARD, BB_WIDTH, self,
                List.of(self, eligible, eligible, ineligible, behind),
                candidate -> candidate != ineligible,
                Candidate::box);

        assertEquals(1, victims.size());
        assertSame(eligible, victims.get(0));
    }

    @Test
    void deduplicationUsesIdentityRatherThanEquality() {
        Candidate first = candidate("same", 0.0, 4.0);
        Candidate equalButDistinct = candidate("same", 0.0, 4.0);

        List<Candidate> victims = WardenDragonImpact.victims(
                WardenDragonAttack.BITE, ORIGIN, FORWARD, BB_WIDTH, null,
                List.of(first, equalButDistinct), candidate -> true,
                Candidate::box);

        assertEquals(List.of(first, equalButDistinct), victims);
    }

    @Test
    void radialAndDirectedVolumesUseTheSameFilteringSeam() {
        Candidate behind = candidate("behind", 0.0, -4.0);

        assertTrue(WardenDragonImpact.victims(
                WardenDragonAttack.BITE, ORIGIN, FORWARD, BB_WIDTH, null,
                List.of(behind), candidate -> true, Candidate::box).isEmpty());
        assertEquals(List.of(behind), WardenDragonImpact.victims(
                WardenDragonAttack.GROUND_POUND, ORIGIN, null, BB_WIDTH,
                null, List.of(behind), candidate -> true, Candidate::box));
    }

    @Test
    void theScaledSecondMarkerSparesTheMiddleAndCatchesTheRim() {
        // The pound's second marker: reach scaled to one and a half, with a hole the size of the first.
        WardenDragonAttack attack = WardenDragonAttack.ELEMENTAL_POUND;
        double reach = attack.horizontalReach(BB_WIDTH);
        double scale = attack.secondaryReachScale();

        Candidate stoodStill = candidate("stoodStill", 0.0, reach * 0.8);
        Candidate inTheRing = candidate("inTheRing", 0.0, reach * 1.2);
        Candidate beyond = candidate("beyond", 0.0, reach * 1.7);

        List<Candidate> second = WardenDragonImpact.victims(
                attack, ORIGIN, null, BB_WIDTH, null,
                List.of(stoodStill, inTheRing, beyond), candidate -> true,
                Candidate::box, scale, reach);

        assertEquals(List.of(inTheRing), second,
                "The ring's victims are exactly those between the first radius and the scaled one");
    }

    @Test
    void runtimeWiringGuardsMarkersAndRestoresInvulnerability() throws IOException {
        String source = Files.readString(Path.of("src", "main", "java", "com",
                "ember", "duality", "wardendragon", "WardenDragonImpact.java"));

        assertTrue(source.contains("marker != WardenDragonMarker.IMPACT"
                + " && marker != WardenDragonMarker.SECONDARY_IMPACT"));
        assertTrue(source.contains("Collections.newSetFromMap(new IdentityHashMap<>())"));
        assertTrue(source.contains("int saved = victim.invulnerableTime;"));
        assertTrue(source.contains("victim.invulnerableTime = 0;"));
        assertTrue(source.contains("victim.invulnerableTime = saved;"));
    }

    @Test
    void sustainedPulsesAndEffectsAreSpentThroughTheSameSeam() throws IOException {
        String source = Files.readString(Path.of("src", "main", "java", "com",
                "ember", "duality", "wardendragon", "WardenDragonImpact.java"));

        // The stream's damage is the attack's own number, not a second constant here.
        assertTrue(source.contains("attack.sustainDamage()"));
        // And the pulse is spent through the invulnerability window like every second instance,
        // or the opening blast's immunity eats the stream the artist drew.
        assertTrue(source.contains("if (level.isClientSide || attack.sustainIntervalTicks() <= 0)"));
        // Effects read the marker that selected them, so a grab pulls and then hurls.
        assertTrue(source.contains("marker == WardenDragonMarker.SECONDARY_IMPACT"));
        assertTrue(source.contains("? attack.secondaryEffect() : attack.impactEffect()"));
    }

    private static Candidate candidate(String name, double x, double z) {
        return new Candidate(name,
                new AABB(x - 0.3, 63.0, z - 0.3,
                        x + 0.3, 65.0, z + 0.3));
    }

    private static record Candidate(String name, AABB box) {
    }
}
