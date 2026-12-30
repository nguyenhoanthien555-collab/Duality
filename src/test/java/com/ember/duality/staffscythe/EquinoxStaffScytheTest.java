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
    @DisplayName("Staff mana discount and Scythe swing siphon math stay bounded")
    void manaAndSiphonMath() {
        assertEquals(1.0F, EquinoxStaffScytheMath.manaCostMultiplierFor(false, false), 1e-6f);
        assertEquals(0.78F, EquinoxStaffScytheMath.manaCostMultiplierFor(true, false), 1e-6f);
        assertEquals(0.72F, EquinoxStaffScytheMath.manaCostMultiplierFor(true, true), 1e-6f);

        assertEquals(16, EquinoxStaffScytheMath.clampSwingSiphon(0));
        assertEquals(22, EquinoxStaffScytheMath.clampSwingSiphon(1));
        assertEquals(28, EquinoxStaffScytheMath.clampSwingSiphon(2));
        assertEquals(32, EquinoxStaffScytheMath.clampSwingSiphon(3));
        assertEquals(32, EquinoxStaffScytheMath.clampSwingSiphon(10));
    }

    @Test
    @DisplayName("Staff-Scythe item stays dedicated-server safe and uses DualityDamageTypes.through")
    void serverSafetyAndTargeting() throws IOException {
        String item = Files.readString(Path.of("src/main/java/com/ember/duality/staffscythe/EquinoxStaffScytheItem.java"), StandardCharsets.UTF_8);
        assertFalse(item.contains("Minecraft.getInstance"), "Must never reference Minecraft.getInstance on server");
        assertTrue(item.contains("DualityDamageTypes.through"), "Must route bonus damage through DualityDamageTypes.through");
        assertTrue(item.contains("EclipseBladeItem.isDetonatableTarget"), "Must guard against farming armor stands/allies");
        assertTrue(item.contains("DataTickets.ITEMSTACK"), "Animation controller must read DataTickets.ITEMSTACK");

        String vfx = Files.readString(Path.of("src/main/java/com/ember/duality/staffscythe/client/StaffScytheVfxRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(vfx.contains("CopyOnWriteArrayList"));
        assertTrue(vfx.contains("public static void clear()"));
    }
}
