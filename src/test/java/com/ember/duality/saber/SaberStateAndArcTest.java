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
    @DisplayName("Z (8.5/2.1) & ZX (10.0/2.2, +20% crit) respect Eclipse Blade Stage III 24.84 DPS ceiling")
    void tierStatsContract() {
        assertEquals(8.5, SaberTier.GREEN.totalAttackDamage(), 1e-9);
        assertEquals(7.5, SaberTier.GREEN.attackDamageModifier(), 1e-9);
        assertEquals(2.1, SaberTier.GREEN.totalAttackSpeed(), 1e-9);
        assertEquals(-1.9, SaberTier.GREEN.attackSpeedModifier(), 1e-9);
        assertEquals(0.15f, SaberTier.GREEN.armorBypassFraction(), 1e-6f);
        assertEquals(1.00f, SaberTier.GREEN.critDamageMultiplier(), 1e-6f);
        assertEquals(17.85, SaberTier.GREEN.rawDps(), 1e-6);

        assertEquals(10.0, SaberTier.BLACK.totalAttackDamage(), 1e-9);
        assertEquals(9.0, SaberTier.BLACK.attackDamageModifier(), 1e-9);
        assertEquals(2.2, SaberTier.BLACK.totalAttackSpeed(), 1e-9);
        assertEquals(-1.8, SaberTier.BLACK.attackSpeedModifier(), 1e-9);
        assertEquals(0.15f, SaberTier.BLACK.armorBypassFraction(), 1e-6f);
        assertEquals(1.20f, SaberTier.BLACK.critDamageMultiplier(), 1e-6f);
        assertEquals(22.00, SaberTier.BLACK.rawDps(), 1e-6);

        assertTrue(SaberTier.BLACK.totalAttackDamage() > SaberTier.GREEN.totalAttackDamage());
        assertTrue(SaberTier.BLACK.totalAttackSpeed() > SaberTier.GREEN.totalAttackSpeed());
        assertEquals(10.0 / 8.5, SaberTier.BLACK.damageMultiplier(), 1e-4);

        // Passive math & steady-state DPS ceiling vs Eclipse Blade Stage III (24.84 DPS).
        assertEquals(24.84, SaberTier.ECLIPSE_STAGE_III_DPS_CEILING, 1e-9);
        assertEquals(5.70f, SaberTier.computeRuptureDamage(20.0f), 1e-5f);
        assertEquals(12.00f, SaberTier.computeRuptureDamage(200.0f), 1e-5f);
        assertEquals(16.00f, SaberTier.computeRuptureDamage(500.0f), 1e-5f);
        assertEquals(16.00f, SaberTier.computeRuptureDamage(1000.0f), 1e-5f);
        assertEquals(5.00f, SaberTier.computeRuptureDamage(0.0f), 1e-5f);

        double zSustained = SaberTier.computeSustainedStDpsZ();
        assertEquals(20.30, zSustained, 1e-6);
        assertTrue(zSustained <= SaberTier.ECLIPSE_STAGE_III_DPS_CEILING,
                "Z Saber sustained ST DPS must stay <= 24.84, got " + zSustained);

        double zxDragonBaseRupture = SaberTier.computeSustainedStDpsZxBasePlusRupture(200.0f);
        double zxWardenBaseRupture = SaberTier.computeSustainedStDpsZxBasePlusRupture(500.0f);
        double zxWardenIframeCapped = SaberTier.computeIframeCappedStDpsZx(500.0f);
        assertTrue(zxDragonBaseRupture <= SaberTier.ECLIPSE_STAGE_III_DPS_CEILING,
                "ZX base+rupture vs 200 HP dragon must stay <= 24.84, got " + zxDragonBaseRupture);
        assertTrue(zxWardenBaseRupture <= SaberTier.ECLIPSE_STAGE_III_DPS_CEILING,
                "ZX base+rupture vs 500 HP warden must stay <= 24.84, got " + zxWardenBaseRupture);
        assertTrue(zxWardenIframeCapped <= SaberTier.ECLIPSE_STAGE_III_DPS_CEILING,
                "ZX i-frame-capped sustained ST DPS vs 500 HP warden must stay <= 24.84, got " + zxWardenIframeCapped);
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
        assertEquals((byte) 0, SaberHitVfxPacket.FX_HIT);
        assertEquals((byte) 1, SaberHitVfxPacket.FX_CLEAVE_Z);
        assertEquals((byte) 2, SaberHitVfxPacket.FX_RUPTURE_ZX);

        int instanceFields = 0;
        for (Field f : SaberHitVfxPacket.class.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                instanceFields++;
            }
            String name = f.getName().toLowerCase(Locale.ROOT);
            assertFalse(name.contains("damage") || name.contains("amount") || name.contains("health")
                            || name.contains("hp") || name.contains("status") || name.contains("effect"),
                    "VFX packet must not carry gameplay authority field: " + f.getName());
        }
        assertEquals(8, instanceFields, "exactly x, y, z, yaw, pitch, tierOrdinal, isCrit, fxType");
    }
}
