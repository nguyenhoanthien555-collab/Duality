package com.ember.duality.wardendragon;

import com.ember.duality.dawnseraph.DawnSeraphMath;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class WardenDragonHazardTest {

    @Test
    void hazardMechanicsGateStrictlyByEncounterPhase() {
        assertFalse(WardenDragonHazardManager.enablesSculkMines(WardenDragonBossPhase.AWAKENED));
        assertFalse(WardenDragonHazardManager.enablesAftershockWave(WardenDragonBossPhase.AWAKENED));
        assertFalse(WardenDragonHazardManager.enablesSonicRift(WardenDragonBossPhase.AWAKENED));
        assertFalse(WardenDragonHazardManager.enablesCrystalVolley(WardenDragonBossPhase.AWAKENED));

        assertTrue(WardenDragonHazardManager.enablesSculkMines(WardenDragonBossPhase.WRATH));
        assertTrue(WardenDragonHazardManager.enablesAftershockWave(WardenDragonBossPhase.WRATH));
        assertFalse(WardenDragonHazardManager.enablesSonicRift(WardenDragonBossPhase.WRATH));
        assertFalse(WardenDragonHazardManager.enablesCrystalVolley(WardenDragonBossPhase.WRATH));

        assertTrue(WardenDragonHazardManager.enablesSonicRift(WardenDragonBossPhase.WARDENS_FURY));
        assertTrue(WardenDragonHazardManager.enablesCrystalVolley(WardenDragonBossPhase.WARDENS_FURY));
        assertTrue(WardenDragonHazardManager.enablesCrystalVolley(WardenDragonBossPhase.ENRAGED));
    }

    @Test
    void tectonicAftershockExpandsSmoothlyAndIsCleanlyJumpable() {
        double r0 = WardenDragonHazardManager.aftershockRadiusAt(0);
        double rMid = WardenDragonHazardManager.aftershockRadiusAt(WardenDragonHazardManager.AFTERSHOCK_DURATION_TICKS / 2);
        double rEnd = WardenDragonHazardManager.aftershockRadiusAt(WardenDragonHazardManager.AFTERSHOCK_DURATION_TICKS);
        assertEquals(WardenDragonHazardManager.AFTERSHOCK_START_RADIUS, r0, 1e-6);
        assertTrue(rMid > r0 && rMid < rEnd);
        assertEquals(WardenDragonHazardManager.AFTERSHOCK_END_RADIUS, rEnd, 1e-6);

        // Grounded target on the ring is hit; jumping target > 0.95b above ring clears cleanly!
        assertTrue(WardenDragonHazardManager.aftershockHits(rMid, 64.0, 64.0, rMid));
        assertFalse(WardenDragonHazardManager.aftershockHits(rMid, 65.15, 64.0, rMid));
        assertFalse(WardenDragonHazardManager.aftershockHits(rMid + 3.0, 64.0, 64.0, rMid));
    }

    @Test
    void apexPhase4ChainFiresOnlyInEnragedPhase() {
        WardenDragonBrain brainWrath = new WardenDragonBrain();
        brainWrath.onAttackBegan(WardenDragonAttack.DASH, 100, WardenDragonBossPhase.WRATH);
        WardenDragonAttack wrathNext = brainWrath.decide(
                WardenDragonBossPhase.WRATH, 25.0, 4.5, 1, 0.0, 105, a -> true);
        assertNull(wrathNext, "DASH -> GROUND_POUND chain must stay locked in WRATH phase");

        WardenDragonBrain brainEnraged = new WardenDragonBrain();
        brainEnraged.onAttackBegan(WardenDragonAttack.DASH, 100, WardenDragonBossPhase.ENRAGED);
        WardenDragonAttack enragedNext = brainEnraged.decide(
                WardenDragonBossPhase.ENRAGED, 25.0, 4.5, 1, 0.0, 105, a -> true);
        assertEquals(WardenDragonAttack.GROUND_POUND, enragedNext,
                "ENRAGED phase should chain DASH into GROUND_POUND while cadence is active");
    }

    @Test
    void antiAirSonicBoomAndAntiBurrowEruptionDetectAerialAndSubterraneanCheese() {
        // Hovering Solariel (+5b above dragon) triggers Anti-Air Sonic Boom
        assertTrue(WardenDragonHazardManager.shouldTriggerAntiAirSonic(69.0, 64.0, false, 9.0));
        // Far kiting player triggers Anti-Air Sonic Boom
        assertTrue(WardenDragonHazardManager.shouldTriggerAntiAirSonic(64.0, 64.0, true, 14.0));
        // Grounded close-melee player does NOT trigger Anti-Air Sonic Boom
        assertFalse(WardenDragonHazardManager.shouldTriggerAntiAirSonic(64.0, 64.0, true, 5.0));

        // 3D ray from dragon mouth straight up to flying target hits reliably
        Vec3 mouth = new Vec3(0.0, 69.25, 5.2);
        Vec3 flyingTargetPos = new Vec3(0.0, 78.0, 16.0);
        AABB flyingBox = new AABB(-0.4, 77.0, 15.6, 0.4, 79.0, 16.4);
        Vec3 beamEnd = mouth.add(flyingTargetPos.subtract(mouth).normalize().scale(22.0));
        assertTrue(WardenDragonHazardManager.antiAirSonicHitsBox(mouth, beamEnd, flyingBox),
                "3D Anti-Air Sonic Boom must hit elevated aerial targets");

        // Underground burrowed player or wall-occluded target triggers Abyssal Burrow Eruption
        assertTrue(WardenDragonHazardManager.shouldTriggerBurrowEruption(61.5, 64.0, true));
        assertTrue(WardenDragonHazardManager.shouldTriggerBurrowEruption(64.0, 64.0, false));
        assertFalse(WardenDragonHazardManager.shouldTriggerBurrowEruption(64.0, 64.0, true));
    }

    @Test
    void dawnSeraphRayAndSurfaceGeometryReliablyHitColossalWardenDragonBox() {
        // Warden Dragon 7.5x7.5 box centered at (0, 64..71.5, 0)
        AABB dragonBox = new AABB(-3.75, 64.0, -3.75, 3.75, 71.5, 3.75);
        double aimY = 64.0 + DawnSeraphMath.targetAimOffsetY(7.5);
        assertTrue(aimY > 67.0 && aimY < 68.5, "Aim offset must target center of mass of 7.5m boss");

        // Solariel hovering 11b away at Y=70 firing lance/feather/prism at aimY
        Vec3 solarielOrigin = new Vec3(0.0, 70.0, 11.0);
        Vec3 dir = new Vec3(0.0, aimY, 0.0).subtract(solarielOrigin).normalize();
        Vec3 beamEnd = solarielOrigin.add(dir.scale(22.0));
        assertTrue(DawnSeraphMath.segmentHitsBox(solarielOrigin, beamEnd, dragonBox, 0.75),
                "Solariel ray attacks must cleanly intersect Warden Dragon's 7.5x7.5 hitbox");

        // Surface distance from 9.5b away is 9.5 - 3.75 = 5.75b (inside 7.5b sweep reach!)
        assertEquals(5.75, DawnSeraphMath.horizontalDistanceToBox(0.0, 9.5, dragonBox), 1e-6);
    }

    @Test
    void wardenDragonIsHeavyUnpushableAndKnockbackImmune() throws Exception {
        String wdSrc = Files.readString(Path.of(
                "src/main/java/com/ember/duality/wardendragon/WardenDragonEntity.java"), StandardCharsets.UTF_8);
        assertTrue(wdSrc.contains("Attributes.MOVEMENT_SPEED, 0.23D"), "Warden Dragon must move heavily and deliberately");
        assertTrue(wdSrc.contains("public boolean isPushable()"), "Warden Dragon must override isPushable()");
        assertTrue(wdSrc.contains("public void knockback(double strength, double x, double z)"), "Warden Dragon must override knockback()");
        assertTrue(wdSrc.contains("public void push(double x, double y, double z)"), "Warden Dragon must override push(x,y,z)");
        assertTrue(wdSrc.contains("DawnSeraphEntity.class"), "Warden Dragon must be able to duel Dawn Seraph");
    }

    @Test
    void sovereignSkillsHave3PassAaaVfxBespokeOggSfxAndBossParity() throws Exception {
        String vfx = Files.readString(Path.of(
                "src/main/java/com/ember/duality/wardendragon/client/WardenDragonSkillsVfxRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(vfx.contains("SOLID_STREAK"), "Must render opaque sculpted 3D monoliths/spears in SOLID_STREAK");
        assertTrue(vfx.contains("DARK_STREAK"), "Must render obsidian contrast sheaths/domes in DARK_STREAK");
        assertTrue(vfx.contains("ADD_STREAK"), "Must render volumetric plasma cylinders & helices in ADD_STREAK");
        assertTrue(vfx.contains("emitSculptedAbyssalSpear"), "Must render sculpted 3D Abyssal Void Spears");
        assertTrue(vfx.contains("emitVolumetricBeamCylinder"), "Must render 8-sided volumetric 3D sonic beam");
        assertTrue(vfx.contains("KIND_WD_ECHO_NOVA"), "Must render Sovereign Echo Nova VFX");

        String modSounds = Files.readString(Path.of("src/main/java/com/ember/duality/registry/ModSounds.java"), StandardCharsets.UTF_8);
        String soundsJson = Files.readString(Path.of("src/main/resources/assets/duality/sounds.json"), StandardCharsets.UTF_8);
        Path sfxDir = Path.of("src/main/resources/assets/duality/sounds/warden_dragon");
        String[][] expectedSfx = {
                {"WD_ABYSSAL_BEAM_CHARGE", "warden_dragon_abyssal_beam_charge", "wd_abyssal_beam_charge.ogg"},
                {"WD_ABYSSAL_BEAM_FIRE", "warden_dragon_abyssal_beam_fire", "wd_abyssal_beam_fire.ogg"},
                {"WD_MONOLITH_ERUPT", "warden_dragon_monolith_erupt", "wd_monolith_erupt.ogg"},
                {"WD_VOID_SPEAR_SALVO", "warden_dragon_void_spear_salvo", "wd_void_spear_salvo.ogg"},
                {"WD_SINGULARITY_COLLAPSE", "warden_dragon_singularity_collapse", "wd_singularity_collapse.ogg"},
                {"WD_ECHO_NOVA", "warden_dragon_echo_nova", "wd_echo_nova.ogg"}
        };
        for (String[] row : expectedSfx) {
            assertTrue(modSounds.contains(row[0]), "ModSounds must register " + row[0]);
            assertTrue(soundsJson.contains("\"" + row[1] + "\""), "sounds.json must declare " + row[1]);
            assertTrue(Files.exists(sfxDir.resolve(row[2])), "Bespoke Ogg SFX must exist: " + row[2]);
        }

        String seraph = Files.readString(Path.of(
                "src/main/java/com/ember/duality/dawnseraph/DawnSeraphEntity.java"), StandardCharsets.UTF_8);
        assertTrue(seraph.contains("isSovereignRival"), "Dawn Seraph must let Warden Dragon rival shatter Radiant Aegis");
    }
}
