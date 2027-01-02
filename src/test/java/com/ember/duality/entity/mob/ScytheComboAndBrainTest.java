package com.ember.duality.entity.mob;

import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.BranchChoreography;
import com.ember.duality.skilltree.client.anim.AnimeAnimKeyframes.Sampled1P;
import com.ember.duality.skilltree.client.anim.AnimeAnimationCatalog;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ScytheComboAndBrainTest {

    @Test
    void scytheThreeHitLmbComboExistsIsDistinctAndHasZeroCameraShake() {
        String[] hits = {
                AnimeAnimationCatalog.SCYTHE_REAP_LMB,
                AnimeAnimationCatalog.SCYTHE_REAP_LMB_2,
                AnimeAnimationCatalog.SCYTHE_REAP_LMB_3
        };
        assertEquals(hits[0], AnimeAnimationCatalog.scytheLmbForStep(0));
        assertEquals(hits[1], AnimeAnimationCatalog.scytheLmbForStep(1));
        assertEquals(hits[2], AnimeAnimationCatalog.scytheLmbForStep(2));
        assertEquals(hits[0], AnimeAnimationCatalog.scytheLmbForStep(3));

        float[] peakRy = new float[3];
        for (int idx = 0; idx < hits.length; idx++) {
            String id = hits[idx];
            assertTrue(AnimeAnimationCatalog.isScytheLmb(id));
            BranchChoreography c = AnimeAnimationCatalog.get(id);
            assertNotNull(c, "Missing Scythe combo choreography: " + id);

            for (int step = 0; step <= 20; step++) {
                float p = step / 20.0f;
                Sampled1P fp = c.sample1P(p);
                assertEquals(0.0f, fp.cameraRoll(), 1e-4f, id + " must have zero cameraRoll at p=" + p);
                assertEquals(0.0f, fp.cameraPitchOffset(), 1e-4f, id + " must have zero cameraPitch at p=" + p);
                assertEquals(0.0f, fp.fovDelta(), 1e-4f, id + " must have zero fovDelta at p=" + p);
            }
            peakRy[idx] = c.sample1P(0.50f).mainHand().ry();
        }
        // Hit 1 swings right->left (+ry), Hit 2 reverses left->right (-ry), Hit 3 overhead (+mid ry)
        assertTrue(peakRy[0] > 20.0f && peakRy[1] < -20.0f, "Hit 1 and Hit 2 must swing in opposite arcs");
        assertNotEquals(peakRy[0], peakRy[2], 5.0f, "Hit 3 must be visually distinct from Hit 1");
    }

    @Test
    void scytheLmbFallsBackCleanlyToVanillaSwordSwing() throws IOException {
        String src = Files.readString(Path.of("src/main/java/com/ember/duality/staffscythe/EquinoxStaffScytheItem.java"));
        int swingIdx = src.indexOf("public boolean onEntitySwing");
        assertTrue(swingIdx > 0, "onEntitySwing must exist");
        String swingMethod = src.substring(swingIdx, Math.min(src.length(), swingIdx + 240));
        assertFalse(swingMethod.contains("triggerLocalScytheSwing"), "Scythe LMB must fall back to vanilla swing");
        assertFalse(swingMethod.contains("S2CAnimeAnimPacket"), "Scythe LMB must not broadcast custom LMB anim packet");
        assertTrue(swingMethod.contains("return false;"), "Scythe LMB must return false for vanilla swing");
    }

    @Test
    void combatBrainYawPointsAccuratelyAlongAllCardinals() {
        assertEquals(0.0f, MobCombatBrain.yawToPoint(0, 0, 0, 5), 1e-3f);       // South (+Z)
        assertEquals(-90.0f, MobCombatBrain.yawToPoint(0, 0, 5, 0), 1e-3f);     // East (+X)
        assertEquals(90.0f, MobCombatBrain.yawToPoint(0, 0, -5, 0), 1e-3f);     // West (-X)
        assertEquals(180.0f, Math.abs(MobCombatBrain.yawToPoint(0, 0, 0, -5)), 1e-3f); // North (-Z)
    }

    @Test
    void allV4MobsAndBossesSyncCombatFacingTargetHostilesAndUpdateEveryTick() throws IOException {
        String[] mobFiles = {
                "src/main/java/com/ember/duality/entity/mob/UmbralStalkerEntity.java",
                "src/main/java/com/ember/duality/entity/mob/SolarSentinelEntity.java",
                "src/main/java/com/ember/duality/entity/mob/AstralAcolyteEntity.java",
                "src/main/java/com/ember/duality/entity/mob/ElementalWispEntity.java",
                "src/main/java/com/ember/duality/dawnseraph/DawnSeraphEntity.java"
        };
        for (String file : mobFiles) {
            String src = Files.readString(Path.of(file));
            assertTrue(src.contains("faceTarget("), file + " must continuously align body yaw to target");
            assertTrue(src.contains("syncClientCombatBodyYaw("), file + " must sync client yBodyRot in combat");
            assertTrue(src.contains("IronGolem.class"), file + " must proactively target hostile defenders (IronGolem)");
        }
        String modEntities = Files.readString(Path.of("src/main/java/com/ember/duality/registry/ModEntities.java"));
        assertFalse(modEntities.contains(".updateInterval(2)\n                            .build(\"umbral_stalker\")"));
        assertFalse(modEntities.contains(".updateInterval(2)\n                            .build(\"solar_sentinel\")"));
        String pylon = Files.readString(Path.of("src/main/java/com/ember/duality/dawnseraph/SolarPylonEntity.java"));
        assertTrue(pylon.contains("Enemy"), "SolarPylonEntity must implement hostile Enemy interface");
    }
}
