package com.ember.duality.threat;

import com.ember.duality.mob.rarity.MobRarity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The seventh tier, added by the 2026-09-12 revision of 04_THREAT_FRAMEWORK.md.
 *
 * <p>What this test pins is the compat surface rather than the flavour. TRANSCENDENT was appended
 * above GODLIKE precisely so nothing existing moves: the six spawn tiers keep their names, their
 * order and their MobRarity mapping; {@code ThreatTier.roll} can still never produce it (zero
 * weight — Transcendent is summoned, never spawned); and the name-based serialization paths
 * (ContentLoader JSON, CodexManager NBT) round-trip it like any other tier. The audit behind those
 * guarantees is recorded in the enum's javadoc.
 */
class TranscendentTierTest {

    // ===== THE SIX EXISTING TIERS ARE UNTOUCHED =====

    @Test
    @DisplayName("The six spawn tiers are pinned in name and order")
    void sixSpawnTiersPinned() {
        ThreatTier[] tiers = ThreatTier.values();
        assertEquals("COMMON", tiers[0].name());
        assertEquals("UNCOMMON", tiers[1].name());
        assertEquals("RARE", tiers[2].name());
        assertEquals("EPIC", tiers[3].name());
        assertEquals("LEGENDARY", tiers[4].name());
        assertEquals("GODLIKE", tiers[5].name());
    }

    @Test
    @DisplayName("There are exactly seven tiers")
    void exactlySevenTiers() {
        assertEquals(7, ThreatTier.values().length);
    }

    @Test
    @DisplayName("The MobRarity mapping still round-trips all six spawn tiers")
    void mobRarityMappingIntact() {
        assertEquals(ThreatTier.COMMON, ThreatTier.fromMobRarity(MobRarity.COMMON));
        assertEquals(ThreatTier.UNCOMMON, ThreatTier.fromMobRarity(MobRarity.UNCOMMON));
        assertEquals(ThreatTier.RARE, ThreatTier.fromMobRarity(MobRarity.RARE));
        assertEquals(ThreatTier.EPIC, ThreatTier.fromMobRarity(MobRarity.EPIC));
        assertEquals(ThreatTier.LEGENDARY, ThreatTier.fromMobRarity(MobRarity.LEGENDARY));
        assertEquals(ThreatTier.GODLIKE, ThreatTier.fromMobRarity(MobRarity.GODLIKE));
    }

    @Test
    @DisplayName("Every spawn tier still backs onto a distinct rarity")
    void spawnTiersKeepTheirRarities() {
        for (ThreatTier tier : new ThreatTier[]{ThreatTier.COMMON, ThreatTier.UNCOMMON,
                ThreatTier.RARE, ThreatTier.EPIC, ThreatTier.LEGENDARY, ThreatTier.GODLIKE}) {
            assertNotNull(tier.getBackingRarity(), tier + " must keep its MobRarity mapping");
        }
    }

    // ===== TRANSCENDENT ITSELF =====

    @Test
    @DisplayName("Transcendent sits above Godlike")
    void transcendentSitsAboveGodlike() {
        assertTrue(ThreatTier.TRANSCENDENT.ordinal() > ThreatTier.GODLIKE.ordinal());
        assertTrue(ThreatTier.TRANSCENDENT.isAtLeast(ThreatTier.GODLIKE));
        assertFalse(ThreatTier.GODLIKE.isAtLeast(ThreatTier.TRANSCENDENT));
    }

    @Test
    @DisplayName("Transcendent has no backing rarity — it is never spawned")
    void noBackingRarity() {
        assertNull(ThreatTier.TRANSCENDENT.getBackingRarity());
    }

    @Test
    @DisplayName("Transcendent never rolls, at any roll value")
    void neverRolls() {
        assertEquals(0.0, ThreatTier.TRANSCENDENT.getWeight(),
                "zero weight is what keeps Transcendent out of the spawn system");
        for (double roll = 0.0; roll < 1.0; roll += 0.001) {
            assertNotEquals(ThreatTier.TRANSCENDENT, ThreatTier.roll(roll),
                    "roll(" + roll + ") must never produce Transcendent");
        }
        // Past the whole weight table the fallback is COMMON, never the appended tier.
        assertEquals(ThreatTier.COMMON, ThreatTier.roll(1.0));
        assertEquals(ThreatTier.COMMON, ThreatTier.roll(1000.0));
    }

    @Test
    @DisplayName("Transcendent's stat delegates answer neutrally, not with an NPE")
    void statDelegatesAreNeutral() {
        assertEquals(1.0, ThreatTier.TRANSCENDENT.getHpMultiplier());
        assertEquals(1.0, ThreatTier.TRANSCENDENT.getDamageMultiplier());
        assertEquals(1.0, ThreatTier.TRANSCENDENT.getSpeedMultiplier());
        assertEquals(1.0, ThreatTier.TRANSCENDENT.getScale());
        assertEquals(0, ThreatTier.TRANSCENDENT.getSoulValue(),
                "the Arbiter is not a soul farm");
    }

    // ===== THE SERIALIZATION PATHS =====

    @Test
    @DisplayName("Name-based serialization round-trips all seven tiers")
    void nameSerializationRoundTrips() {
        // ContentLoader (JSON) and CodexManager (NBT) both go through valueOf(name). Ordinals are
        // never written — that is the audit finding that made appending safe.
        for (ThreatTier tier : ThreatTier.values()) {
            assertEquals(tier, ThreatTier.valueOf(tier.name()), tier + " must round-trip by name");
        }
    }

    @Test
    @DisplayName("Display data is present for all seven tiers")
    void displayDataPresent() {
        for (ThreatTier tier : ThreatTier.values()) {
            assertNotNull(tier.getDisplayName(), tier + " needs a display name");
            assertFalse(tier.getDisplayName().isBlank(), tier + " needs a non-blank display name");
            assertNotNull(tier.getColor(), tier + " needs a formatting colour");
            assertNotEquals(0, tier.getColorHex(), tier + " needs a colour hex");
        }
    }
}
