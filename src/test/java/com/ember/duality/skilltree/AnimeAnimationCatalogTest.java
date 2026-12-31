package com.ember.duality.skilltree;

import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.BonePose;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.BranchChoreography;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.Easing;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.FirstPersonKeyframe;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.HandPose;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pure JUnit verification for the 12-branch anime player animation system:
 * keyframe integrity, easing mathematics, non-static full-body &amp; dual-hand motion,
 * Black Flash blue-to-crimson-black phase progression, and dedicated-server packet safety.
 */
class AnimeAnimationCatalogTest {

    private static final List<String> EXPECTED_BRANCHES = List.of(
            "black_flash",
            "heavenly_flash",
            "hollow_collapse",
            "getsuga_eclipse",
            "senbonzakura_bloom",
            "rasenshuriken_spiral",
            "chidori_raikiri",
            "solar_judgment",
            "conqueror_wrath",
            "azure_lotus_domain",
            "equinox_fury_lotus",
            "sovereign_astral_avatar");

    @Test
    @DisplayName("All 12 exact anime branch IDs are registered in AnimeAnimationCatalog")
    void allTwelveBranchesExist() {
        assertEquals(12, AnimeAnimationCatalog.size());
        assertEquals(EXPECTED_BRANCHES, AnimeAnimationCatalog.ALL_BRANCH_IDS);
        for (String id : EXPECTED_BRANCHES) {
            assertTrue(AnimeAnimationCatalog.contains(id), "Missing branch: " + id);
            BranchChoreography choreography = AnimeAnimationCatalog.get(id);
            assertNotNull(choreography, "Null choreography for: " + id);
            assertEquals(id, choreography.branchId());
        }
    }

    @Test
    @DisplayName("Every choreography has >= 6 sorted keyframes in 3P & 1P spanning [0.0, 1.0] with valid climaxTick")
    void everyChoreographyHasValidTimelineAndBounds() {
        for (String id : EXPECTED_BRANCHES) {
            BranchChoreography c = AnimeAnimationCatalog.get(id);
            assertNotNull(c);
            assertTrue(c.durationTicks() >= 20, id + " duration too short");
            assertTrue(c.climaxTick() > 0 && c.climaxTick() < c.durationTicks(),
                    id + " climaxTick must be strictly inside (0, durationTicks)");

            List<ThirdPersonKeyframe> tp = c.thirdPerson();
            assertTrue(tp.size() >= 6, id + " 3P must have >= 6 keyframes, got " + tp.size());
            assertEquals(0.0f, tp.get(0).t(), 1.0e-5f, id + " 3P must start at t=0.0");
            assertEquals(1.0f, tp.get(tp.size() - 1).t(), 1.0e-5f, id + " 3P must end at t=1.0");
            for (int i = 1; i < tp.size(); i++) {
                assertTrue(tp.get(i).t() > tp.get(i - 1).t(),
                        id + " 3P keyframes must be strictly increasing at index " + i);
            }

            List<FirstPersonKeyframe> fp = c.firstPerson();
            assertTrue(fp.size() >= 6, id + " 1P must have >= 6 keyframes, got " + fp.size());
            assertEquals(0.0f, fp.get(0).t(), 1.0e-5f, id + " 1P must start at t=0.0");
            assertEquals(1.0f, fp.get(fp.size() - 1).t(), 1.0e-5f, id + " 1P must end at t=1.0");
            for (int i = 1; i < fp.size(); i++) {
                assertTrue(fp.get(i).t() > fp.get(i - 1).t(),
                        id + " 1P keyframes must be strictly increasing at index " + i);
            }
        }
    }

    @Test
    @DisplayName("Every choreography exhibits real animated motion across torso, arms, and first-person hands")
    void everyChoreographyHasRealAnimatedMotion() {
        for (String id : EXPECTED_BRANCHES) {
            BranchChoreography c = AnimeAnimationCatalog.get(id);
            assertNotNull(c);

            float minTorsoPitch = Float.POSITIVE_INFINITY, maxTorsoPitch = Float.NEGATIVE_INFINITY;
            float minTorsoYaw = Float.POSITIVE_INFINITY, maxTorsoYaw = Float.NEGATIVE_INFINITY;
            float minRightArmX = Float.POSITIVE_INFINITY, maxRightArmX = Float.NEGATIVE_INFINITY;
            float minHandTx = Float.POSITIVE_INFINITY, maxHandTx = Float.NEGATIVE_INFINITY;
            float minHandTy = Float.POSITIVE_INFINITY, maxHandTy = Float.NEGATIVE_INFINITY;
            float minHandTz = Float.POSITIVE_INFINITY, maxHandTz = Float.NEGATIVE_INFINITY;

            for (int step = 0; step <= 40; step++) {
                float t = step / 40.0f;
                Sampled3P p3 = c.sample3P(t);
                Sampled1P p1 = c.sample1P(t);

                minTorsoPitch = Math.min(minTorsoPitch, p3.torsoPitch());
                maxTorsoPitch = Math.max(maxTorsoPitch, p3.torsoPitch());
                minTorsoYaw = Math.min(minTorsoYaw, p3.torsoYaw());
                maxTorsoYaw = Math.max(maxTorsoYaw, p3.torsoYaw());
                minRightArmX = Math.min(minRightArmX, p3.rightArm().rx());
                maxRightArmX = Math.max(maxRightArmX, p3.rightArm().rx());

                minHandTx = Math.min(minHandTx, p1.mainHand().tx());
                maxHandTx = Math.max(maxHandTx, p1.mainHand().tx());
                minHandTy = Math.min(minHandTy, p1.mainHand().ty());
                maxHandTy = Math.max(maxHandTy, p1.mainHand().ty());
                minHandTz = Math.min(minHandTz, p1.mainHand().tz());
                maxHandTz = Math.max(maxHandTz, p1.mainHand().tz());
            }

            float torsoDrama = (maxTorsoPitch - minTorsoPitch) + (maxTorsoYaw - minTorsoYaw);
            float armDeltaRad = maxRightArmX - minRightArmX;
            float handTravel = (maxHandTx - minHandTx) + (maxHandTy - minHandTy) + (maxHandTz - minHandTz);

            assertTrue(torsoDrama >= 25.0f,
                    id + " lacks full-body torso motion (pitch+yaw span=" + torsoDrama + " deg)");
            assertTrue(armDeltaRad >= 0.85f,
                    id + " lacks expressive 3P arm motion (rightArm rx span=" + armDeltaRad + " rad)");
            assertTrue(handTravel >= 0.65f,
                    id + " lacks expressive 1P hand travel (span=" + handTravel + ")");
        }
    }

    @Test
    @DisplayName("Black Flash transitions vfxPhase from blue charge (<0.42) to crimson-black climax (>=0.52) with hip-whip punch")
    void blackFlashPhaseAndPunchChoreography() {
        BranchChoreography bf = AnimeAnimationCatalog.get(AnimeAnimationCatalog.BLACK_FLASH);
        assertNotNull(bf);
        assertEquals(34, bf.durationTicks());
        assertEquals(19, bf.climaxTick());
        assertTrue(bf.showBareHandsDefault());

        // Early blue cursed flame stance
        Sampled3P blueCharge3P = bf.sample3P(0.22f);
        Sampled1P blueCharge1P = bf.sample1P(0.22f);
        assertTrue(blueCharge3P.vfxPhase() > 0.0f && blueCharge3P.vfxPhase() < 0.42f,
                "Early Black Flash must be in blue cursed flame phase (<0.42), got " + blueCharge3P.vfxPhase());
        assertTrue(blueCharge1P.vfxPhase() < 0.42f);
        assertTrue(blueCharge3P.torsoYaw() <= -30.0f, "Yuji must coil right shoulder back during blue charge");

        // Climax straight punch (tick ~19 / 34 = 0.5588)
        float climaxT = bf.climaxTick() / (float) bf.durationTicks();
        Sampled3P climax3P = bf.sample3P(climaxT);
        Sampled1P climax1P = bf.sample1P(climaxT);
        assertTrue(climax3P.vfxPhase() >= 0.52f,
                "Black Flash climax must ignite into crimson-black phase (>=0.52), got " + climax3P.vfxPhase());
        assertTrue(climax1P.vfxPhase() >= 0.52f);
        assertTrue(climax3P.torsoYaw() >= 30.0f, "Yuji must whip hips forward (+torsoYaw) on punch climax");
        assertTrue(climax1P.mainHand().tz() < blueCharge1P.mainHand().tz() - 0.35f,
                "1P bare fist must slam far forward (-Z) on Black Flash punch");
        assertTrue(climax1P.fovDelta() > 5.0f, "Climax punch must kick FOV outward");
    }

    @Test
    @DisplayName("Solar Judgment executes full 720-degree multi-spin torso rotation")
    void solarJudgmentMultiSpin() {
        BranchChoreography solar = AnimeAnimationCatalog.get(AnimeAnimationCatalog.SOLAR_JUDGMENT);
        assertNotNull(solar);
        assertTrue(solar.sample3P(0.45f).torsoYaw() >= 480.0f);
        assertEquals(720.0f, solar.sample3P(1.0f).torsoYaw(), 1.0e-3f);
    }

    @Test
    @DisplayName("All easing curves preserve exact endpoints [0, 1] and behave sensibly mid-interval")
    void easingCurvesValid() {
        for (Easing easing : Easing.values()) {
            assertEquals(0.0f, easing.apply(0.0f), 1.0e-6f, easing + " at 0");
            assertEquals(0.0f, easing.apply(-0.5f), 1.0e-6f, easing + " clamped < 0");
            assertEquals(1.0f, easing.apply(1.0f), 1.0e-6f, easing + " at 1");
            assertEquals(1.0f, easing.apply(1.5f), 1.0e-6f, easing + " clamped > 1");
            float mid = easing.apply(0.5f);
            assertFalse(Float.isNaN(mid) || Float.isInfinite(mid), easing + " finite at 0.5");
        }
        assertTrue(Easing.HIT_STOP.apply(0.5f) < 0.10f, "HIT_STOP must hold freeze-frame past midpoint");
        assertTrue(Easing.SNAP_STRIKE.apply(0.6f) > 0.70f, "SNAP_STRIKE must snap rapidly into extension");
        assertTrue(Easing.EASE_OUT_BACK.apply(0.75f) > 1.0f, "EASE_OUT_BACK should include crisp overshoot");
    }

    @Test
    @DisplayName("BonePose and HandPose mirroring preserves chirality cleanly")
    void chiralityMirroring() {
        BonePose b = BonePose.deg(-90.0f, 30.0f, -15.0f, 1.5f, 2.0f, -3.0f);
        BonePose bm = b.mirrorX();
        assertEquals(b.rx(), bm.rx(), 1.0e-6f);
        assertEquals(-b.ry(), bm.ry(), 1.0e-6f);
        assertEquals(-b.rz(), bm.rz(), 1.0e-6f);
        assertEquals(-b.tx(), bm.tx(), 1.0e-6f);

        HandPose h = new HandPose(0.5f, -0.3f, -0.8f, 12.0f, -24.0f, 18.0f);
        HandPose hm = h.mirrorX();
        assertEquals(-h.tx(), hm.tx(), 1.0e-6f);
        assertEquals(-h.ry(), hm.ry(), 1.0e-6f);
        assertEquals(-h.rz(), hm.rz(), 1.0e-6f);
        assertEquals(0.5f, AnimeAnimKeyframes.lerpF(0.0f, 1.0f, 0.5f), 1.0e-6f);
    }

    @Test
    @DisplayName("S2CAnimeAnimPacket is dedicated-server safe with zero client imports")
    void packetHasZeroClientImports() throws Exception {
        Path packetPath = Path.of("src/main/java/com/ember/duality/skilltree/S2CAnimeAnimPacket.java");
        String source = Files.readString(packetPath, StandardCharsets.UTF_8);

        assertFalse(source.contains("import net.minecraft.client."),
                "S2CAnimeAnimPacket must never import net.minecraft.client.*");
        assertFalse(source.contains("import com.mojang.blaze3d."),
                "S2CAnimeAnimPacket must never import com.mojang.blaze3d.*");
        assertFalse(source.contains("import com.ember.duality.skilltree.client."),
                "S2CAnimeAnimPacket must never import skilltree.client.*");
        assertTrue(source.contains("DistExecutor.unsafeRunWhenOn(Dist.CLIENT"),
                "S2CAnimeAnimPacket must guard client dispatch with DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)");
    }

    @Test
    @DisplayName("3P hand-locked VFX anchors rotate +90 deg around X so -Z projects out past knuckles")
    void thirdPersonHandVfxUsesPositiveNinetyXRotation() throws Exception {
        Path rendererPath = Path.of(
                "src/main/java/com/ember/duality/skilltree/client/anim/AnimeThirdPersonPlayerRenderer.java");
        String source = Files.readString(rendererPath, StandardCharsets.UTF_8);

        int idx = source.indexOf("private static void renderAttachedBoneVfx(");
        assertTrue(idx > 0, "renderAttachedBoneVfx method must exist");
        String methodBody = source.substring(idx);

        int firstPos90 = methodBody.indexOf("Axis.XP.rotationDegrees(90.0f)");
        int secondPos90 = firstPos90 >= 0
                ? methodBody.indexOf("Axis.XP.rotationDegrees(90.0f)", firstPos90 + 1)
                : -1;
        assertTrue(firstPos90 >= 0 && secondPos90 > firstPos90,
                "Both right-arm and left-arm VFX anchors must use Axis.XP.rotationDegrees(90.0f)");
        assertFalse(methodBody.contains("Axis.XP.rotationDegrees(-90.0f)"),
                "renderAttachedBoneVfx must not use inverted -90.0f X-rotation");
    }

    @Test
    @DisplayName("Getsuga Tenshou renderer uses pure crescent wave with zero helix tubes")
    void getsugaRendererHasNoHelixBeams() throws Exception {
        Path worldRenderer = Path.of(
                "src/main/java/com/ember/duality/skilltree/skill/client/AnimeCapstoneVfxRenderer.java");
        String worldSrc = Files.readString(worldRenderer, StandardCharsets.UTF_8);
        int start = worldSrc.indexOf("case \"getsuga_eclipse\" -> {");
        assertTrue(start > 0);
        // Additive pass getsuga block is the last occurrence
        int addStart = worldSrc.lastIndexOf("case \"getsuga_eclipse\" -> {");
        int addEnd = worldSrc.indexOf("case \"senbonzakura_bloom\"", addStart);
        String getsugaAdd = worldSrc.substring(addStart, addEnd);
        assertFalse(getsugaAdd.contains("emitHelixRibbon"),
                "Getsuga Tenshou must not render corkscrew helix beams");
        assertTrue(getsugaAdd.contains("emitGetsugaCrescentWave"),
                "Getsuga Tenshou must render sweeping 3D forward-bowed crescent sword waves");
    }
}
