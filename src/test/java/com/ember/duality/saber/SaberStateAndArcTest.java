package com.ember.duality.saber;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure JVM tests for {@link SaberTier} stats/math/color contracts and {@link SaberHitVfxPacket}
 * zero-damage-authority contract (no Minecraft bootstrap required).
 */
@DisplayName("Zero Saber tier stats, armor-bypass math, and VFX packet contract")
class SaberStateAndArcTest {

    @Test
    @DisplayName("tier ids and ordinals round-trip tolerantly")
    void tierParsingIsTolerant() {
        assertSame(SaberTier.GREEN, SaberTier.fromId("green"));
        assertSame(SaberTier.BLACK, SaberTier.fromId("black"));
        assertSame(SaberTier.GREEN, SaberTier.fromId("darkness"));
        assertSame(SaberTier.GREEN, SaberTier.fromId("unknown"));
        assertSame(SaberTier.GREEN, SaberTier.fromId(null));
        assertSame(SaberTier.GREEN, SaberTier.fromOrdinal(0));
        assertSame(SaberTier.BLACK, SaberTier.fromOrdinal(1));
        assertSame(SaberTier.GREEN, SaberTier.fromOrdinal(-1));
        assertSame(SaberTier.GREEN, SaberTier.fromOrdinal(99));
        assertEquals("duality:saber_tier", SaberTier.TAG);
    }

    @Test
    @DisplayName("ZX stats strictly surpass Z: 13.0 vs 9.0 dmg, 2.6 vs 2.4 spd, +20% crit")
    void tierStatsContract() {
        assertEquals(9.0, SaberTier.GREEN.totalAttackDamage(), 1e-9);
        assertEquals(8.0, SaberTier.GREEN.attackDamageModifier(), 1e-9);
        assertEquals(2.4, SaberTier.GREEN.totalAttackSpeed(), 1e-9);
        assertEquals(-1.6, SaberTier.GREEN.attackSpeedModifier(), 1e-9);
        assertEquals(0.15f, SaberTier.GREEN.armorBypassFraction(), 1e-6f);
        assertEquals(1.00f, SaberTier.GREEN.critDamageMultiplier(), 1e-6f);

        assertEquals(13.0, SaberTier.BLACK.totalAttackDamage(), 1e-9);
        assertEquals(12.0, SaberTier.BLACK.attackDamageModifier(), 1e-9);
        assertEquals(2.6, SaberTier.BLACK.totalAttackSpeed(), 1e-9);
        assertEquals(-1.4, SaberTier.BLACK.attackSpeedModifier(), 1e-9);
        assertEquals(0.15f, SaberTier.BLACK.armorBypassFraction(), 1e-6f);
        assertEquals(1.20f, SaberTier.BLACK.critDamageMultiplier(), 1e-6f);

        assertTrue(SaberTier.BLACK.totalAttackDamage() > SaberTier.GREEN.totalAttackDamage());
        assertTrue(SaberTier.BLACK.totalAttackSpeed() > SaberTier.GREEN.totalAttackSpeed());
        assertTrue(SaberTier.BLACK.damageMultiplier() > 1.4f && SaberTier.BLACK.damageMultiplier() < 1.5f);
    }

    @Test
    @DisplayName("dead beamColor() method is removed from SaberTier")
    void deadBeamColorRemoved() {
        for (Method m : SaberTier.class.getDeclaredMethods()) {
            assertFalse("beamColor".equals(m.getName()), "beamColor() should be removed");
        }
    }

    @Test
    @DisplayName("armor bypass helper returns 0 on unarmored targets, scales cleanly on armored targets, and caps safely")
    void armorBypassMath() {
        assertEquals(0.0f, SaberTier.computeArmorBypassBonusPreArmor(10.0f, 10.0f, 0.0f, 0.15f), 1e-6f);
        assertEquals(0.0f, SaberTier.computeArmorBypassBonusPreArmor(0.0f, 0.0f, 20.0f, 0.15f), 1e-6f);

        // Diamond-like armor: 10 incoming -> 3.4 after armor -> 6.6 lost -> 15% = 0.99 post-armor -> ~2.91 pre-armor.
        float bonus = SaberTier.computeArmorBypassBonusPreArmor(10.0f, 3.4f, 20.0f, 0.15f);
        assertTrue(bonus > 2.5f && bonus < 3.5f, "expected ~2.91 pre-armor bonus, got " + bonus);

        // Extreme armor clamped safely at 60% of incoming.
        float clamped = SaberTier.computeArmorBypassBonusPreArmor(10.0f, 1.0f, 100.0f, 0.95f);
        assertEquals(6.0f, clamped, 1e-5f);
    }

    @Test
    @DisplayName("tier VFX colors preserve emerald Z identity and black/violet ZX identity")
    void tierVfxColors() {
        int z = SaberTier.GREEN.energyColor();
        int zr = (z >> 16) & 0xFF, zg = (z >> 8) & 0xFF, zb = z & 0xFF;
        assertTrue(zg > 200 && zg > zr && zg - zb > 100, "Z energy color is saturated emerald");

        int zx = SaberTier.BLACK.energyColor();
        int xr = (zx >> 16) & 0xFF, xg = (zx >> 8) & 0xFF, xb = zx & 0xFF;
        assertTrue(xr < 24 && xg < 24 && xb < 24, "ZX core energy color is near-black");

        int zxEdge = SaberTier.BLACK.edgeColor();
        int er = (zxEdge >> 16) & 0xFF, eg = (zxEdge >> 8) & 0xFF, eb = zxEdge & 0xFF;
        assertTrue(eb > 200 && er > eg, "ZX edge color is vivid violet");
    }

    @Test
    @DisplayName("SaberHitVfxPacket is purely cosmetic and carries NO damage fields")
    void vfxPacketCarriesNoDamageAuthority() {
        Field[] fields = SaberHitVfxPacket.class.getDeclaredFields();
        assertEquals(7, fields.length, "exactly x, y, z, yaw, pitch, tierOrdinal, isCrit");
        for (Field f : fields) {
            String name = f.getName().toLowerCase(Locale.ROOT);
            assertFalse(name.contains("damage") || name.contains("amount") || name.contains("health")
                            || name.contains("hp") || name.contains("status") || name.contains("effect"),
                    "VFX packet must not carry gameplay authority field: " + f.getName());
        }
    }
}
