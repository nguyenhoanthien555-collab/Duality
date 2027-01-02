package com.ember.duality.dawnseraph;

import com.ember.duality.entity.mob.ElementalWispEntity;
import com.ember.duality.worldgen.spire.CelestialSpireLayout;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DawnSeraphAndSpireTest {

    @Test
    @DisplayName("Radiant Aegis rewards Eclipse Lunar, Absolute, Darkness, and heavy hits")
    void radiantAegisCounterplayMath() {
        assertEquals(2.6F, DawnSeraphMath.radiantPoiseMultiplier(true, false, false, 10.0F), 1e-6f);
        assertEquals(2.4F, DawnSeraphMath.radiantPoiseMultiplier(false, true, false, 10.0F), 1e-6f);
        assertEquals(2.2F, DawnSeraphMath.radiantPoiseMultiplier(false, false, true, 10.0F), 1e-6f);
        assertEquals(1.8F, DawnSeraphMath.radiantPoiseMultiplier(false, false, false, 24.0F), 1e-6f);
        assertEquals(1.0F, DawnSeraphMath.radiantPoiseMultiplier(false, false, false, 10.0F), 1e-6f);

        assertEquals(1, DawnSeraphMath.phaseForHealthFraction(0.95F));
        assertEquals(2, DawnSeraphMath.phaseForHealthFraction(0.60F));
        assertEquals(3, DawnSeraphMath.phaseForHealthFraction(0.25F));
    }

    @Test
    @DisplayName("Celestial Cathedral chambers progress South->North with ordered gates and 28b Sanctuary arena")
    void spireGeometryContract() {
        assertTrue(CelestialSpireLayout.BASE_ISLAND_Y >= 140);
        assertTrue(CelestialSpireLayout.FLOOR_Y > CelestialSpireLayout.BASE_ISLAND_Y);
        assertTrue(CelestialSpireLayout.NARTHEX_Z_MIN > CelestialSpireLayout.NAVE_Z_MIN);
        assertTrue(CelestialSpireLayout.NAVE_Z_MIN > CelestialSpireLayout.CLOISTER_Z_MIN);
        assertTrue(CelestialSpireLayout.CLOISTER_Z_MIN > CelestialSpireLayout.CHOIR_Z_MIN);
        assertTrue(CelestialSpireLayout.CHOIR_Z_MIN > CelestialSpireLayout.SANCTUM_Z_MIN);
        assertTrue(CelestialSpireLayout.GATE1_Z > CelestialSpireLayout.GATE2_Z);
        assertTrue(CelestialSpireLayout.GATE2_Z > CelestialSpireLayout.GATE3_Z);
        assertTrue(CelestialSpireLayout.SANCTUM_CENTER_Z > CelestialSpireLayout.SANCTUM_Z_MIN
                && CelestialSpireLayout.SANCTUM_CENTER_Z < CelestialSpireLayout.SANCTUM_Z_MAX);
        assertEquals(28, CelestialSpireLayout.SANCTUM_HALF_W);
    }

    @Test
    @DisplayName("Custom mob biome mapping covers all 7 Elemental Wisp variants")
    void wispVariantMapping() {
        assertEquals(com.ember.duality.entity.mob.ElementalWispVariants.LIGHTNING, com.ember.duality.entity.mob.ElementalWispVariants.variantForBiome("minecraft:plains", true, 70));
        assertEquals(com.ember.duality.entity.mob.ElementalWispVariants.FIRE, com.ember.duality.entity.mob.ElementalWispVariants.variantForBiome("minecraft:desert", false, 70));
        assertEquals(com.ember.duality.entity.mob.ElementalWispVariants.ICE, com.ember.duality.entity.mob.ElementalWispVariants.variantForBiome("minecraft:snowy_plains", false, 70));
        assertEquals(com.ember.duality.entity.mob.ElementalWispVariants.WATER, com.ember.duality.entity.mob.ElementalWispVariants.variantForBiome("minecraft:ocean", false, 62));
        assertEquals(com.ember.duality.entity.mob.ElementalWispVariants.EARTH, com.ember.duality.entity.mob.ElementalWispVariants.variantForBiome("minecraft:dripstone_caves", false, -20));
        assertEquals(com.ember.duality.entity.mob.ElementalWispVariants.WIND, com.ember.duality.entity.mob.ElementalWispVariants.variantForBiome("minecraft:windswept_hills", false, 120));
        assertEquals(com.ember.duality.entity.mob.ElementalWispVariants.NATURE, com.ember.duality.entity.mob.ElementalWispVariants.variantForBiome("minecraft:forest", false, 70));
    }

    @Test
    @DisplayName("Solariel and Spire classes stay dist-safe and Equinox Compass supports dual locate")
    void distSafeAndDualLocator() throws IOException {
        String boss = Files.readString(Path.of("src/main/java/com/ember/duality/dawnseraph/DawnSeraphEntity.java"), StandardCharsets.UTF_8);
        assertFalse(boss.contains("Minecraft.getInstance"));
        assertTrue(boss.contains("public boolean isBusy()"), "Boss must enforce single-skill lock via isBusy()");
        assertTrue(boss.contains("!isBusy() && --attackCooldown <= 0"), "Boss must pause attackCooldown while busy");
        assertTrue(boss.contains("MobEffects.GLOWING"), "Halo Barrage must apply Radiant Mark (Glowing)");
        assertTrue(boss.contains("MobEffects.MOVEMENT_SPEED"), "Dawn Judgment safe zone must reward Purified Resolve");
        String seraphLoot = Files.readString(Path.of("src/main/resources/data/duality/loot_tables/entities/dawn_seraph.json"), StandardCharsets.UTF_8);
        assertTrue(seraphLoot.contains("duality:solariel_feather"), "Solariel feather must be in entity loot table for JEI");
        assertTrue(seraphLoot.contains("duality:gilded_armillary_core"), "Armillary core must be in entity loot table for JEI");
        String locator = Files.readString(Path.of("src/main/java/com/ember/duality/worldgen/WardenDepthsLocatorEvents.java"), StandardCharsets.UTF_8);
        assertTrue(locator.contains("CELESTIAL_SPIRE_KEY"));
        assertTrue(locator.contains("WARDEN_DEPTHS_KEY"));
        assertTrue(locator.contains("isShiftKeyDown"));
    }

    @Test
    @DisplayName("Elemental Wisp stays nerfed: low hover, dodgeable single bolt, no levitation/blindness/armor bypass")
    void elementalWispNerfContract() throws IOException {
        String wisp = Files.readString(Path.of("src/main/java/com/ember/duality/entity/mob/ElementalWispEntity.java"), StandardCharsets.UTF_8);
        assertTrue(wisp.contains(".add(Attributes.MAX_HEALTH, 28.0)"), "Wisp HP must be buffed to 28.0");
        assertTrue(wisp.contains(".add(Attributes.ATTACK_DAMAGE, 5.0)"), "Wisp damage must be buffed to 5.0");
        assertTrue(wisp.contains("target.getY() + 0.85"), "Wisp must hover at chest height (melee reachable)");
        assertTrue(wisp.contains("enforceLowAltitudeCeiling"), "Wisp must clamp altitude above ground");
        assertFalse(wisp.contains("secondBoltDelay"), "Wisp double-bolt volley must stay removed");
        assertFalse(wisp.contains("MobEffects.LEVITATION"), "Wisp must not inflict Levitation");
        assertFalse(wisp.contains("MobEffects.BLINDNESS"), "Wisp must not inflict Blindness");
        assertFalse(wisp.contains("DualityDamageTypes.through"), "Wisp must respect armor and i-frames");
        assertTrue(wisp.contains("public boolean hurt(DamageSource source, float amount)"), "Wisp telegraphs must be interruptible on hit");
    }

    @Test
    @DisplayName("Wave 16 Dawn Seraph AI, heavenly SFX registrations/assets, and volumetric 3D VFX contracts")
    void wave16SolarielAiSfxAndVfxContract() throws IOException {
        String boss = Files.readString(Path.of("src/main/java/com/ember/duality/dawnseraph/DawnSeraphEntity.java"), StandardCharsets.UTF_8);
        assertTrue(boss.contains("MAX_RADIANT_POISE = 220.0F"), "Poise must match rebalanced 220.0F");
        assertTrue(boss.contains("SHATTER_STAGGER_TICKS = 70"), "Stagger duration must be 70 ticks");
        assertTrue(boss.contains("HEAL_FLOAT_DURATION_TICKS = 36"), "Heal float must be 36 ticks");
        assertTrue(boss.contains("!(source.getEntity() instanceof Player)"), "Non-player poise damage must be capped");
        assertTrue(boss.contains("DualityDamageTypes.strike"), "Solariel skills must deal Divine True Smite damage");
        assertTrue(boss.contains("ModSounds.SOLARIEL_SWEEP"), "Solaris Sweep must use SOLARIEL_SWEEP SFX");
        assertTrue(boss.contains("ModSounds.SOLARIEL_ZENITH_IMPACT"), "Zenith Lance Rain must use SOLARIEL_ZENITH_IMPACT SFX");
        assertTrue(boss.contains("ModSounds.SOLARIEL_CROSS_LANCE"), "Twin Cross-Lance must use SOLARIEL_CROSS_LANCE SFX");

        String modSounds = Files.readString(Path.of("src/main/java/com/ember/duality/registry/ModSounds.java"), StandardCharsets.UTF_8);
        assertTrue(modSounds.contains("SOLARIEL_SWEEP"), "ModSounds must register SOLARIEL_SWEEP");
        assertTrue(modSounds.contains("SOLARIEL_ZENITH_IMPACT"), "ModSounds must register SOLARIEL_ZENITH_IMPACT");
        assertTrue(modSounds.contains("SOLARIEL_CROSS_LANCE"), "ModSounds must register SOLARIEL_CROSS_LANCE");

        String soundsJson = Files.readString(Path.of("src/main/resources/assets/duality/sounds.json"), StandardCharsets.UTF_8);
        assertTrue(soundsJson.contains("\"solariel_sweep\""), "sounds.json must declare solariel_sweep");
        assertTrue(soundsJson.contains("\"solariel_zenith_impact\""), "sounds.json must declare solariel_zenith_impact");
        assertTrue(soundsJson.contains("\"solariel_cross_lance\""), "sounds.json must declare solariel_cross_lance");

        Path soundDir = Path.of("src/main/resources/assets/duality/sounds/v4");
        assertTrue(Files.exists(soundDir.resolve("solariel_sweep.ogg")), "solariel_sweep.ogg must exist");
        assertTrue(Files.exists(soundDir.resolve("solariel_zenith_impact.ogg")), "solariel_zenith_impact.ogg must exist");
        assertTrue(Files.exists(soundDir.resolve("solariel_cross_lance.ogg")), "solariel_cross_lance.ogg must exist");

        String vfx = Files.readString(Path.of("src/main/java/com/ember/duality/dawnseraph/client/DawnSeraphVfxRenderer.java"), StandardCharsets.UTF_8);
        assertTrue(vfx.contains("SOLID_STREAK"), "DawnSeraphVfxRenderer must use SOLID_STREAK for 3D lances");
        assertTrue(vfx.contains("emitVolumetricBeamCylinder"), "DawnSeraphVfxRenderer must define/use emitVolumetricBeamCylinder");
        assertTrue(vfx.contains("emitSculptedSeraphLance"), "DawnSeraphVfxRenderer must define/use emitSculptedSeraphLance");
    }
}
