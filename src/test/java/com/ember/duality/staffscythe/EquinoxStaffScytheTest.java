package com.ember.duality.staffscythe;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EquinoxStaffScytheTest {

    @Test
    @DisplayName("v4.5.0 Vạn Kiếm Quy Tông mana economics, refund, and unlimited-mana scaling")
    void vanKiemAndUnlimitedChargeMath() {
        assertEquals(10.0, EquinoxStaffScytheMechanics.manaPerSword(false), 1e-6);
        assertEquals(8.5, EquinoxStaffScytheMechanics.manaPerSword(true), 1e-6);
        assertEquals(0, EquinoxStaffScytheMechanics.computeAffordableSwords(9.5, false, 120));
        assertEquals(10, EquinoxStaffScytheMechanics.computeAffordableSwords(100.0, false, 120));
        assertEquals(50, EquinoxStaffScytheMechanics.computeAffordableSwords(500.0, false, 120));
        assertEquals(120, EquinoxStaffScytheMechanics.computeAffordableSwords(5000.0, false, 120));
        assertEquals(40.0, EquinoxStaffScytheMechanics.computeRecallRefund(10), 1e-6);

        // Dynamic charge drain scales with maxMana (50/s floor at 100, ~4.0s full dump at high pools)
        assertEquals(2.5, EquinoxStaffScytheMechanics.computeChargeDrainPerTick(100.0), 1e-6);
        assertEquals(6.25, EquinoxStaffScytheMechanics.computeChargeDrainPerTick(500.0), 1e-6);
        assertTrue(EquinoxStaffScytheMechanics.computeChargeDrainPerTick(1000.0)
                > EquinoxStaffScytheMechanics.computeChargeDrainPerTick(500.0));

        // Unlimited-mana beam scales monotonically with zero cap
        float beam100 = EquinoxStaffScytheMechanics.computeStaffBeamDamage(100.0, false);
        float beam400 = EquinoxStaffScytheMechanics.computeStaffBeamDamage(400.0, false);
        float beam1000 = EquinoxStaffScytheMechanics.computeStaffBeamDamage(1000.0, false);
        assertTrue(beam400 > beam100 && beam1000 > beam400, "Beam must scale unboundedly with mana spent");

        // Unlimited-mana Scythe 360° slash scales damage, radius, and visual intensity
        float c50 = EquinoxStaffScytheMechanics.computeScytheCircleDamage(50.0, false);
        float c300 = EquinoxStaffScytheMechanics.computeScytheCircleDamage(300.0, false);
        assertTrue(c300 > c50);
        assertTrue(EquinoxStaffScytheMechanics.computeScytheCircleRadius(200.0)
                > EquinoxStaffScytheMechanics.computeScytheCircleRadius(20.0));
        assertTrue(EquinoxStaffScytheMechanics.computeScytheCircleIntensity(220.0)
                > EquinoxStaffScytheMechanics.computeScytheCircleIntensity(20.0));

        // Ring DR capped safely at 55%
        assertEquals(0.0F, EquinoxStaffScytheMechanics.computeRingDamageReduction(0), 1e-6f);
        assertEquals(0.55F, EquinoxStaffScytheMechanics.computeRingDamageReduction(100), 1e-6f);
        assertEquals(6, EquinoxStaffScytheMechanics.computeRecallRingCount(0));
        assertEquals(0.0, EquinoxStaffScytheMechanics.distancePointToSegment(5, 0, 0, 0, 0, 0, 10, 0, 0), 1e-6);
    }

    @Test
    @DisplayName("Staff mana discount and cast speed math remain backwards compatible")
    void manaAndCastSpeedMath() {
        assertEquals(1.0F, EquinoxStaffScytheMath.manaCostMultiplierFor(false, false), 1e-6f);
        assertEquals(0.75F, EquinoxStaffScytheMath.manaCostMultiplierFor(true, false), 1e-6f);
        assertEquals(0.68F, EquinoxStaffScytheMath.manaCostMultiplierFor(true, true), 1e-6f);
        assertEquals(0.80F, EquinoxStaffScytheMath.castTimeMultiplierFor(true, false, false), 1e-6f);
    }

    @Test
    @DisplayName("Staff-Scythe item stays dedicated-server safe, entity-aimed, and SkillWheel-backed")
    void serverSafetyAndTargeting() throws IOException {
        String item = Files.readString(Path.of("src/main/java/com/ember/duality/staffscythe/EquinoxStaffScytheItem.java"), StandardCharsets.UTF_8);
        assertFalse(item.contains("Minecraft.getInstance"), "Must never reference Minecraft.getInstance on server");
        assertFalse(item.contains("client.gui.screens.Screen"), "Must never import Screen directly in common Item");
        assertTrue(item.contains("implements GeoItem, SkillWheelProvider"), "Must expose Skill Wheel");
        assertTrue(item.contains("resolveAimTarget"), "Must use entity-first aim targeting");
        assertTrue(item.contains("channelStabilityProvider"), "Must expose anti-interrupt hook");
        assertTrue(item.contains("DualityDamageTypes.through"), "Must route bonus damage through DualityDamageTypes.through");
        assertTrue(item.contains("EclipseBladeItem.isDetonatableTarget"), "Must guard against farming armor stands/allies");

        String vfx = Files.readString(Path.of("src/main/java/com/ember/duality/staffscythe/client/StaffScytheVfxRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(vfx.contains("CopyOnWriteArrayList"));
        assertTrue(vfx.contains("public static void clear()"));
        assertTrue(vfx.contains("DualityVfxRenderTypes.ADD_STREAK"));
        assertTrue(vfx.contains("AFTER_ENTITIES"));
        assertTrue(vfx.contains("KIND_SCYTHE_CIRCLE"));
    }
}
