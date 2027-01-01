package com.ember.duality.staffscythe;

import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.BranchChoreography;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.FirstPersonKeyframe;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.Sampled1P;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.Sampled3P;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.ThirdPersonKeyframe;
import com.ember.duality.skilltree.client.anim.AnimeAnimationCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contract tests for the 5 Equinox Staff-Scythe bespoke 1P/3P choreographies:
 * ONLY Scythe performs a 360-degree circular spin; Staff strictly aims straight forward
 * and recoils cleanly with zero 360-degree rotation.
 */
class StaffScytheAnimationContractTest {

    private static final List<String> REQUIRED_IDS = List.of(
            "scythe_circle_slash",
            "scythe_reap_lmb",
            "scythe_reap_lmb_2",
            "scythe_reap_lmb_3",
            "staff_beam_charge",
            "staff_beam_fire",
            "staff_scythe_shift");

    @Test
    @DisplayName("All 5 Staff-Scythe choreographies exist in AnimeAnimationCatalog without altering the 12 skill branches")
    void allFiveChoreographiesRegisteredAndCatalogBackwardsCompatible() {
        assertEquals(12, AnimeAnimationCatalog.size(),
                "Skill-tree AnimeAnimationCatalog.size() must remain 12 for existing contract compatibility");
        assertEquals(REQUIRED_IDS, AnimeAnimationCatalog.WEAPON_CHOREOGRAPHY_IDS);

        for (String id : REQUIRED_IDS) {
            assertTrue(AnimeAnimationCatalog.contains(id), "Missing weapon choreography: " + id);
            BranchChoreography c = AnimeAnimationCatalog.get(id);
            assertNotNull(c, "Null weapon choreography: " + id);
            assertEquals(id, c.branchId());
            assertFalse(c.showBareHandsDefault(), id + " must show held Staff-Scythe (showBareHandsDefault=false)");
        }

        // Common item constants must exactly match catalog IDs
        assertEquals(EquinoxStaffScytheItem.ANIM_SCYTHE_CIRCLE_SLASH, AnimeAnimationCatalog.SCYTHE_CIRCLE_SLASH);
        assertEquals(EquinoxStaffScytheItem.ANIM_SCYTHE_REAP_LMB, AnimeAnimationCatalog.SCYTHE_REAP_LMB);
        assertEquals(EquinoxStaffScytheItem.ANIM_STAFF_BEAM_CHARGE, AnimeAnimationCatalog.STAFF_BEAM_CHARGE);
        assertEquals(EquinoxStaffScytheItem.ANIM_STAFF_BEAM_FIRE, AnimeAnimationCatalog.STAFF_BEAM_FIRE);
        assertEquals(EquinoxStaffScytheItem.ANIM_STAFF_SCYTHE_SHIFT, AnimeAnimationCatalog.STAFF_SCYTHE_SHIFT);
    }

    @Test
    @DisplayName("Every Staff-Scythe choreography has exact timing, sorted [0.0, 1.0] keyframes, and renders the held weapon")
    void timingKeyframesAndWeaponVisibility() {
        assertTiming(AnimeAnimationCatalog.SCYTHE_CIRCLE_SLASH, 18, 9);
        assertTiming(AnimeAnimationCatalog.SCYTHE_REAP_LMB, 10, 5);
        assertTiming(AnimeAnimationCatalog.SCYTHE_REAP_LMB_2, 10, 5);
        assertTiming(AnimeAnimationCatalog.SCYTHE_REAP_LMB_3, 12, 6);
        assertTiming(AnimeAnimationCatalog.STAFF_BEAM_CHARGE, 24, 16);
        assertTiming(AnimeAnimationCatalog.STAFF_BEAM_FIRE, 14, 3);
        assertTiming(AnimeAnimationCatalog.STAFF_SCYTHE_SHIFT, 12, 6);

        for (String id : REQUIRED_IDS) {
            BranchChoreography c = AnimeAnimationCatalog.get(id);
            assertNotNull(c);

            List<ThirdPersonKeyframe> tp = c.thirdPerson();
            assertTrue(tp.size() >= 6, id + " 3P must have >= 6 keyframes");
            assertEquals(0.0f, tp.get(0).t(), 1.0e-5f, id + " 3P must start at t=0.0");
            assertEquals(1.0f, tp.get(tp.size() - 1).t(), 1.0e-5f, id + " 3P must end at t=1.0");
            for (int i = 1; i < tp.size(); i++) {
                assertTrue(tp.get(i).t() > tp.get(i - 1).t(),
                        id + " 3P keyframes must be strictly increasing at index " + i);
            }

            List<FirstPersonKeyframe> fp = c.firstPerson();
            assertTrue(fp.size() >= 6, id + " 1P must have >= 6 keyframes");
            assertEquals(0.0f, fp.get(0).t(), 1.0e-5f, id + " 1P must start at t=0.0");
            assertEquals(1.0f, fp.get(fp.size() - 1).t(), 1.0e-5f, id + " 1P must end at t=1.0");
            for (int i = 0; i < fp.size(); i++) {
                assertFalse(fp.get(i).showBareHands(), id + " 1P keyframe " + i + " must keep weapon visible");
                if (i > 0) {
                    assertTrue(fp.get(i).t() > fp.get(i - 1).t(),
                            id + " 1P keyframes must be strictly increasing at index " + i);
                }
            }
        }
    }

    @Test
    @DisplayName("Scythe circle slash rotates torso yaw by ~360 degrees in 3P with full-viewport 1P sweep and roll")
    void scytheCircleSlashSpinsFull360() {
        BranchChoreography c = AnimeAnimationCatalog.get(AnimeAnimationCatalog.SCYTHE_CIRCLE_SLASH);
        assertNotNull(c);

        float minYaw = Float.POSITIVE_INFINITY;
        float maxYaw = Float.NEGATIVE_INFINITY;
        float minRoll = Float.POSITIVE_INFINITY;
        float maxRoll = Float.NEGATIVE_INFINITY;
        float minHandTx = Float.POSITIVE_INFINITY;
        float maxHandTx = Float.NEGATIVE_INFINITY;

        for (int i = 0; i <= 100; i++) {
            float t = i / 100.0f;
            Sampled3P p3 = c.sample3P(t);
            Sampled1P p1 = c.sample1P(t);
            minYaw = Math.min(minYaw, p3.torsoYaw());
            maxYaw = Math.max(maxYaw, p3.torsoYaw());
            minRoll = Math.min(minRoll, p1.cameraRoll());
            maxRoll = Math.max(maxRoll, p1.cameraRoll());
            minHandTx = Math.min(minHandTx, p1.mainHand().tx());
            maxHandTx = Math.max(maxHandTx, p1.mainHand().tx());
        }

        float endYaw = Math.abs(c.sample3P(1.0f).torsoYaw());
        assertEquals(360.0f, endYaw, 1.0f, "Scythe 360 slash must complete a full 360-degree revolution");
        assertTrue((maxYaw - minYaw) >= 350.0f, "Scythe 360 slash yaw span must be >= 350 deg, got " + (maxYaw - minYaw));
        assertTrue(Math.max(Math.abs(minRoll), Math.abs(maxRoll)) >= 3.0f, "1P scythe slash should include gentle camera roll");
        assertTrue(Math.max(Math.abs(minRoll), Math.abs(maxRoll)) <= 4.5f, "1P camera roll must stay within safe bounds");
        assertTrue((maxHandTx - minHandTx) >= 1.2f, "1P scythe slash must sweep straight across viewport");
    }

    @Test
    @DisplayName("Staff beam charge and fire keep 3P torso yaw strictly within |yaw| <= 25 deg (ZERO 360-degree spin)")
    void staffAnimationsNeverSpin360() {
        for (String id : List.of(
                AnimeAnimationCatalog.STAFF_BEAM_CHARGE,
                AnimeAnimationCatalog.STAFF_BEAM_FIRE)) {
            BranchChoreography c = AnimeAnimationCatalog.get(id);
            assertNotNull(c);

            for (int i = 0; i <= 100; i++) {
                float t = i / 100.0f;
                Sampled3P p3 = c.sample3P(t);
                assertTrue(Math.abs(p3.torsoYaw()) <= 25.0f,
                        id + " must NEVER spin 360 deg! At t=" + t + " torsoYaw=" + p3.torsoYaw());
            }
        }

        // Staff charge holds cleanly right-of-center in 1P (never blocking crosshair)
        BranchChoreography charge = AnimeAnimationCatalog.get(AnimeAnimationCatalog.STAFF_BEAM_CHARGE);
        assertNotNull(charge);
        for (int i = 20; i <= 80; i++) {
            Sampled1P p1 = charge.sample1P(i / 100.0f);
            assertTrue(p1.mainHand().tx() >= 0.30f,
                    "Staff beam charge must keep staff right-of-center, got tx=" + p1.mainHand().tx());
        }

        // Staff fire kicks FOV positively (+4.2 deg) and recoils torso pitch backward
        BranchChoreography fire = AnimeAnimationCatalog.get(AnimeAnimationCatalog.STAFF_BEAM_FIRE);
        assertNotNull(fire);
        Sampled1P climax1P = fire.sample1P(fire.climaxTick() / (float) fire.durationTicks());
        Sampled3P climax3P = fire.sample3P(fire.climaxTick() / (float) fire.durationTicks());
        assertTrue(climax1P.fovDelta() >= 4.0f, "Staff beam fire climax must give FOV kick, got " + climax1P.fovDelta());
        assertTrue(climax3P.torsoPitch() < 0.0f, "Staff beam fire climax must recoil torso backward, got " + climax3P.torsoPitch());
    }

    @Test
    @DisplayName("EquinoxStaffScytheItem wires all 5 S2CAnimeAnimPacket triggers safely with zero client imports")
    void itemPacketWiringAndServerSafety() throws Exception {
        String itemSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/staffscythe/EquinoxStaffScytheItem.java"),
                StandardCharsets.UTF_8);

        assertFalse(itemSrc.contains("import com.ember.duality.skilltree.client."),
                "EquinoxStaffScytheItem must never import client animation classes");
        assertTrue(itemSrc.contains("S2CAnimeAnimPacket.sendToTrackingAndSelf"),
                "EquinoxStaffScytheItem must broadcast S2CAnimeAnimPacket");
        assertTrue(itemSrc.contains("ANIM_STAFF_BEAM_CHARGE"), "Must wire staff_beam_charge");
        assertTrue(itemSrc.contains("ANIM_STAFF_BEAM_FIRE"), "Must wire staff_beam_fire");
        assertTrue(itemSrc.contains("ANIM_SCYTHE_CIRCLE_SLASH"), "Must wire scythe_circle_slash");
        assertTrue(itemSrc.contains("ANIM_SCYTHE_REAP_LMB"), "Must wire scythe_reap_lmb");
        assertTrue(itemSrc.contains("ANIM_STAFF_SCYTHE_SHIFT"), "Must wire staff_scythe_shift");
        assertTrue(itemSrc.contains("MODE_CHARGE_HOLD"), "Must use MODE_CHARGE_HOLD for staff charge");
        assertTrue(itemSrc.contains("onEntitySwing"), "Must hook LMB swing for scythe_reap_lmb");

        String handRendererSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/skilltree/client/anim/AnimeFirstPersonHandRenderer.java"),
                StandardCharsets.UTF_8);
        assertTrue(handRendererSrc.contains("startsWith(\"staff_\")"),
                "AnimeFirstPersonHandRenderer must skip anime overlays for staff_* animations");
        assertTrue(handRendererSrc.contains("startsWith(\"scythe_\")"),
                "AnimeFirstPersonHandRenderer must skip anime overlays for scythe_* animations");
    }

    private static void assertTiming(String id, int expectedDuration, int expectedClimax) {
        BranchChoreography c = AnimeAnimationCatalog.get(id);
        assertNotNull(c, "Missing " + id);
        assertEquals(expectedDuration, c.durationTicks(), id + " durationTicks");
        assertEquals(expectedClimax, c.climaxTick(), id + " climaxTick");
    }
}
