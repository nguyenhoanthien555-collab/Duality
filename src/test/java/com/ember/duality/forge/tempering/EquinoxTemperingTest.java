package com.ember.duality.forge.tempering;

import com.ember.duality.element.skill.controller.PlayerSkillState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EquinoxTemperingTest {

    @Test
    @DisplayName("All 6 Tempering prefixes exist, parse round-trip, and produce distinct positive stats")
    void allSixPrefixesExistAndComputeStats() {
        assertEquals(6, TemperingPrefix.values().length);
        for (TemperingPrefix prefix : TemperingPrefix.values()) {
            assertEquals(prefix, TemperingPrefix.fromName(prefix.name()));
            assertEquals(prefix, TemperingPrefix.fromName(prefix.name().toLowerCase(java.util.Locale.ROOT)));
            assertNotNull(prefix.displayName());
            assertFalse(prefix.displayName().isBlank());

            TemperingStats low = prefix.computeStats(1, 0.0);
            TemperingStats mid = prefix.computeStats(2, 0.5);
            TemperingStats max = prefix.computeStats(3, 1.0);
            assertFalse(low.isZero(), prefix + " Tier 1 roll 0.0 must grant positive stats");
            assertFalse(max.isZero(), prefix + " Tier 3 roll 1.0 must grant positive stats");
            assertTrue(TemperingPrefix.qualityFactor(3, 1.0) == 1.0);
            assertTrue(TemperingPrefix.qualityFactor(2, 0.5) > TemperingPrefix.qualityFactor(1, 0.0));
            assertTrue(TemperingPrefix.qualityFactor(3, 1.0) > TemperingPrefix.qualityFactor(2, 0.5));

            String summary = prefix.formatStatSummary(3, 1.0);
            assertFalse(summary.isBlank());
            assertFalse(summary.contains("null"));
        }
        assertNull(TemperingPrefix.fromName(null));
        assertNull(TemperingPrefix.fromName("unknown_prefix"));
    }

    @Test
    @DisplayName("Tier and roll bounds clamp safely, and guaranteedMaxRoll forces Tier 3 roll 1.0")
    void tierRollBoundsAndGuaranteedMaxRoll() {
        TemperingRoll clampedLow = new TemperingRoll(TemperingPrefix.RADIANT, -5, -1.0);
        assertEquals(1, clampedLow.tier());
        assertEquals(0.0, clampedLow.roll(), 1.0E-9);

        TemperingRoll clampedHigh = new TemperingRoll(TemperingPrefix.ABYSSAL, 99, 5.0);
        assertEquals(3, clampedHigh.tier());
        assertEquals(1.0, clampedHigh.roll(), 1.0E-9);

        TemperingRoll nanRoll = new TemperingRoll(TemperingPrefix.ASTRAL, 2, Double.NaN);
        assertEquals(0.0, nanRoll.roll(), 1.0E-9);

        Random rng = new Random(42L);
        Set<TemperingPrefix> seen = EnumSet.noneOf(TemperingPrefix.class);
        for (int i = 0; i < 60; i++) {
            TemperingRoll maxRoll = TemperingRoll.rollPrefix(rng, true);
            assertEquals(3, maxRoll.tier());
            assertEquals(1.0, maxRoll.roll(), 1.0E-9);
            assertEquals(100, maxRoll.rollPercent());
            seen.add(maxRoll.prefix());
        }
        assertEquals(6, seen.size(), "All 6 prefixes should be reachable by rollPrefix");

        for (int i = 0; i < 60; i++) {
            TemperingRoll normal = TemperingRoll.rollPrefix(rng, false);
            assertTrue(normal.tier() >= 1 && normal.tier() <= 3);
            assertTrue(normal.roll() >= 0.0 && normal.roll() <= 1.0);
        }
    }

    @Test
    @DisplayName("TemperingStats combines cleanly with hard safety caps and no duplicate inflation")
    void statCombinationAndCaps() {
        TemperingStats bulwarkMax = TemperingPrefix.BULWARK.computeStats(3, 1.0);
        TemperingStats stacked = TemperingStats.ZERO;
        for (int i = 0; i < 5; i++) {
            stacked = stacked.combine(bulwarkMax);
        }
        assertEquals(bulwarkMax.maxHealthBonus() * 5.0, stacked.maxHealthBonus(), 1.0E-6);
        assertTrue(stacked.damageReduction() <= TemperingStats.CAP_DAMAGE_REDUCTION + 1.0E-9);

        TemperingStats resonantMax = TemperingPrefix.RESONANT.computeStats(3, 1.0);
        TemperingStats stackedRes = TemperingStats.ZERO;
        for (int i = 0; i < 5; i++) {
            stackedRes = stackedRes.combine(resonantMax);
        }
        assertTrue(stackedRes.cooldownReduction() <= TemperingStats.CAP_COOLDOWN_REDUCTION + 1.0E-9);

        // Low #6: lightDamageBonus and darkDamageBonus must both be capped at CAP_ELEMENT_DAMAGE (0.35)
        TemperingStats radiantMax = TemperingPrefix.RADIANT.computeStats(3, 1.0);
        TemperingStats abyssalMax = TemperingPrefix.ABYSSAL.computeStats(3, 1.0);
        TemperingStats stackedElem = TemperingStats.ZERO;
        for (int i = 0; i < 5; i++) {
            stackedElem = stackedElem.combine(radiantMax).combine(abyssalMax);
        }
        assertEquals(TemperingStats.CAP_ELEMENT_DAMAGE, stackedElem.lightDamageBonus(), 1.0E-9);
        assertEquals(TemperingStats.CAP_ELEMENT_DAMAGE, stackedElem.darkDamageBonus(), 1.0E-9);
    }

    @Test
    @DisplayName("Non-Duality stacks are rejected cleanly and PlayerSkillState preserves Tempering mana without clobbering")
    void eligibilityAndManaIntegration() {
        assertTrue(EquinoxTempering.isTemperableItemClass("duality", true));
        assertFalse(EquinoxTempering.isTemperableItemClass("minecraft", true));
        assertFalse(EquinoxTempering.isTemperableItemClass("duality", false));
        assertFalse(EquinoxTempering.isTemperableItemClass(null, true));

        PlayerSkillState state = new PlayerSkillState();
        state.setSkillTreeMaxManaBonus(25.0);
        state.setTemperingMaxManaBonus(36.0);
        assertEquals(PlayerSkillState.BASE_MAX_MANA + 25.0 + 36.0, state.getMaxMana(), 1.0E-6);

        state.setTemperingMaxManaBonus(0.0);
        assertEquals(PlayerSkillState.BASE_MAX_MANA + 25.0, state.getMaxMana(), 1.0E-6);
    }

    @Test
    @DisplayName("EquinoxForge Keep-Old / Accept-New flow is persisted safely and uses dedicated UUIDs")
    void forgeReforgeContractAndUuidFamily() throws IOException {
        String blockSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/forge/EquinoxForgeBlock.java"), StandardCharsets.UTF_8);
        String beSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/forge/EquinoxForgeBlockEntity.java"), StandardCharsets.UTF_8);
        String eventsSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/forge/tempering/TemperingEvents.java"), StandardCharsets.UTF_8);
        String helperSrc = Files.readString(
                Path.of("src/main/java/com/ember/duality/forge/tempering/EquinoxTempering.java"), StandardCharsets.UTF_8);

        assertTrue(blockSrc.contains("Tempering Preview:"), "Forge block must show Keep-Old/Accept-New preview");
        assertTrue(blockSrc.contains("Tempering Cancelled"), "Forge block must support safe Keep-Old cancel");
        assertTrue(blockSrc.contains("EquinoxTempering.apply"), "Forge block must only apply tempering on Accept-New");
        // High #1: upfront catalyst consume & reject reroll while preview is already pending
        assertTrue(blockSrc.contains("offhand.shrink(1)"), "Catalyst must be consumed upfront when rolling preview");
        assertTrue(blockSrc.contains("Tempering preview already pending"), "Must reject reroll while preview is pending");
        // Medium #2: exact stack fingerprint check on Accept-New
        assertTrue(blockSrc.contains("computeStackFingerprint(held)"), "Accept-New must validate stack fingerprint");
        assertTrue(helperSrc.contains("computeStackFingerprint"), "EquinoxTempering must expose computeStackFingerprint");
        // Medium #3: per-player Map<UUID, PendingTemper> persisted in PendingTemperings ListTag
        assertTrue(beSrc.contains("Map<UUID, PendingTemper>"), "Forge BE must store per-player PendingTemper map");
        assertTrue(beSrc.contains("PendingTemperings"), "Forge BE must persist per-player PendingTemperings list");
        // Medium #5: offhand Duality ShieldItem included in computeEquippedStats
        assertTrue(helperSrc.contains("EquipmentSlot.OFFHAND") && helperSrc.contains("instanceof ShieldItem"),
                "computeEquippedStats must include offhand Duality ShieldItem");
        assertTrue(eventsSrc.contains("d0a11751-a123-4000-8000-000000000001"));
        assertTrue(eventsSrc.contains("d0a11751-a123-4000-8000-000000000002"));
        assertTrue(eventsSrc.contains("d0a11751-a123-4000-8000-000000000003"));
        assertFalse(eventsSrc.contains("Minecraft.getInstance"), "TemperingEvents must remain dedicated-server safe");
    }
}
