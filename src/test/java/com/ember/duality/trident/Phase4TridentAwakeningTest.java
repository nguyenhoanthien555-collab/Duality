package com.ember.duality.trident;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 4 v3.0.0 contract tests for all 9 Primordial Tridents: i-frame bypass fixes,
 * Awakened Tier 2 scaling, and 3D impact VFX / SFX wiring.
 */
@DisplayName("Phase 4 — Primordial Tridents i-frames & Awakened Tier 2")
class Phase4TridentAwakeningTest {

    private static final Path TRIDENT_DIR = Path.of("src", "main", "java", "com", "ember", "duality", "trident");

    private static String read(String file) throws IOException {
        return Files.readString(TRIDENT_DIR.resolve(file), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("All 6 secondary proc behaviors wrap damage in DualityDamageTypes.through")
    void allSixProcsBypassIframes() throws IOException {
        String[] files = {
                "WaterTridentAspectBehavior.java",
                "EarthTridentAspectBehavior.java",
                "LightningTridentAspectBehavior.java",
                "IceTridentAspectBehavior.java",
                "LightTridentAspectBehavior.java",
                "DarknessTridentAspectBehavior.java"
        };
        for (String file : files) {
            String src = read(file);
            assertTrue(src.contains("DualityDamageTypes.through("),
                    file + " must wrap secondary proc damage in DualityDamageTypes.through");
            assertTrue(src.contains("TridentImpactVfxPacket.send("),
                    file + " must broadcast TridentImpactVfxPacket");
        }
    }

    @Test
    @DisplayName("PrimordialTridentItem & TridentStrikeEntity expose Tier 1 / Awakened Tier 2 stats and SFX")
    void awakenedTier2Contract() throws IOException {
        String item = read("PrimordialTridentItem.java");
        assertTrue(item.contains("TAG_AWAKENED = \"duality_trident_awakened\""));
        assertTrue(item.contains("public static boolean isAwakened("));
        assertTrue(item.contains("public static void setAwakened("));
        assertTrue(item.contains("BASE_MELEE_DAMAGE = 11.0f"));
        assertTrue(item.contains("BASE_MELEE_SPEED = 1.3f"));
        assertTrue(item.contains("BASE_THROWN_DAMAGE = 12.0f"));
        assertTrue(item.contains("AWAKENED_MELEE_DAMAGE = 13.0f"));
        assertTrue(item.contains("AWAKENED_MELEE_SPEED = 1.4f"));
        assertTrue(item.contains("AWAKENED_THROWN_DAMAGE = 15.0f"));
        assertTrue(item.contains("AWAKENED_DURABILITY = 2031"));
        assertTrue(item.contains("AWAKENED_LOYALTY_SPEED_MULT = 1.40D"));
        assertTrue(item.contains("isAwakened(stack) || super.isFoil(stack)"));
        assertTrue(item.contains("ModSounds.TRIDENT_THROW"));

        String strike = read("TridentStrikeEntity.java");
        assertTrue(strike.contains("AWAKENED_THROWN_DAMAGE"));
        assertTrue(strike.contains("AWAKENED_LOYALTY_SPEED_MULT"));
        assertTrue(strike.contains("ModSounds.TRIDENT_IMPALE"));
        assertTrue(strike.contains("ModSounds.TRIDENT_RETURN"));
        assertTrue(strike.contains("TridentImpactVfxPacket.send("));
        assertTrue(strike.contains("FireTridentAspectBehavior.triggerMoltenImpale"));

        String events = read("PrimordialTridentEvents.java");
        assertTrue(events.contains("AIR_CRIT_MULTIPLIER"));
    }
}
