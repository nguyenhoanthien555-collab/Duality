package com.ember.duality.element.monster;

import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.threat.ThreatTier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * §8: only Epic and Legendary monsters may cast, and no new rarity tier was introduced to say so.
 */
class ElementalMonsterRarityGateTest {

    /** The permitted tiers, per the specification's table. */
    private static final Set<ThreatTier> ALLOWED = EnumSet.of(ThreatTier.EPIC, ThreatTier.LEGENDARY);

    @Test
    @DisplayName("Common, Uncommon and Rare may not cast")
    void lowTiersRefused() {
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity(ThreatTier.COMMON));
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity(ThreatTier.UNCOMMON));
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity(ThreatTier.RARE));
    }

    @Test
    @DisplayName("Epic and Legendary may cast")
    void epicAndLegendaryAllowed() {
        assertTrue(ElementalMonsterApi.hasSpellcastingRarity(ThreatTier.EPIC));
        assertTrue(ElementalMonsterApi.hasSpellcastingRarity(ThreatTier.LEGENDARY));
    }

    @Test
    @DisplayName("Godlike is excluded, so the gate is an exact set and not an at-least floor")
    void godlikeExcluded() {
        // ThreatTier.GODLIKE sits above LEGENDARY, so any isAtLeast(EPIC) test would have swept it in as a
        // side effect. It is deliberately outside the permitted set.
        assertTrue(ThreatTier.GODLIKE.isAtLeast(ThreatTier.EPIC),
                "Godlike is above Epic, which is why an at-least floor would have been wrong");
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity(ThreatTier.GODLIKE));
    }

    @Test
    @DisplayName("The full tier truth table matches the specification exactly")
    void fullTruthTable() {
        int allowedCount = 0;
        for (ThreatTier tier : ThreatTier.values()) {
            boolean allowed = ElementalMonsterApi.hasSpellcastingRarity(tier);
            assertEquals(ALLOWED.contains(tier), allowed, tier + " spellcasting permission is wrong");
            if (allowed) allowedCount++;
        }
        assertEquals(2, allowedCount, "Exactly two tiers may cast");
    }

    @Test
    @DisplayName("A null tier is refused rather than throwing")
    void nullTierRefused() {
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity((ThreatTier) null));
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity((net.minecraft.world.entity.LivingEntity) null));
    }

    @Test
    @DisplayName("No Elite tier was created in either rarity representation")
    void noEliteTierIntroduced() {
        for (ThreatTier tier : ThreatTier.values()) {
            assertNotEquals("ELITE", tier.name());
        }
        for (MobRarity rarity : MobRarity.values()) {
            assertNotEquals("ELITE", rarity.name());
        }
        // Seven threat tiers since the 2026-09-12 revision: the six spawn tiers plus the
        // summoned-only TRANSCENDENT. MobRarity is the spawn system and stays at six — that
        // asymmetry is the contract, and this is where it is pinned.
        assertEquals(7, ThreatTier.values().length);
        assertEquals(6, MobRarity.values().length);
    }

    @Test
    @DisplayName("The six spawn tiers stay 1:1 with rarity; Transcendent is outside the spawn system")
    void rarityAndThreatAgree() {
        // The gate means the same thing on both sides for every tier a monster can actually be.
        // ThreatTier.TRANSCENDENT (the Arbiter) is deliberately unrarity'd: summoned, never
        // spawned, so no monster gate can ever read it through a MobRarity.
        assertEquals(6, MobRarity.values().length);
        for (int i = 0; i < MobRarity.values().length; i++) {
            ThreatTier tier = ThreatTier.values()[i];
            MobRarity backing = tier.getBackingRarity();
            assertNotNull(backing, tier + " must keep its MobRarity mapping");
            assertEquals(tier.ordinal(), backing.ordinal(), tier + " must map 1:1 to " + backing);
            assertEquals(tier.name(), backing.name());
        }
        assertNull(ThreatTier.TRANSCENDENT.getBackingRarity(),
                "Transcendent is beyond the spawn system and must map to no rarity");
        assertSame(MobRarity.EPIC, ThreatTier.EPIC.getBackingRarity());
        assertSame(MobRarity.LEGENDARY, ThreatTier.LEGENDARY.getBackingRarity());
    }

    @Test
    @DisplayName("The spawn intensity ramp stays inside the range applyElement will accept")
    void intensityStaysInRange() {
        for (MobRarity rarity : MobRarity.values()) {
            int intensity = ElementalMonsterEvents.intensityFor(rarity);
            assertTrue(intensity >= 1 && intensity <= 3,
                    rarity + " produced out-of-range intensity " + intensity);
        }
        // Rises every two tiers rather than every tier, so the ramp fits in three levels.
        assertEquals(1, ElementalMonsterEvents.intensityFor(MobRarity.COMMON));
        assertEquals(1, ElementalMonsterEvents.intensityFor(MobRarity.UNCOMMON));
        assertEquals(2, ElementalMonsterEvents.intensityFor(MobRarity.RARE));
        assertEquals(2, ElementalMonsterEvents.intensityFor(MobRarity.EPIC));
        assertEquals(3, ElementalMonsterEvents.intensityFor(MobRarity.LEGENDARY));
        assertEquals(3, ElementalMonsterEvents.intensityFor(MobRarity.GODLIKE));
    }

    @Test
    @DisplayName("Intensity is monotonic in rarity")
    void intensityIsMonotonic() {
        int previous = 0;
        for (MobRarity rarity : MobRarity.values()) {
            int intensity = ElementalMonsterEvents.intensityFor(rarity);
            assertTrue(intensity >= previous, rarity + " lowered the intensity");
            previous = intensity;
        }
    }

    @Test
    @DisplayName("Without a registered config the spawn gate falls back to the shipped defaults")
    void configFallbacks() {
        // ForgeConfigSpec fields are null in a unit-test JVM; the accessors must still answer.
        assertSame(MobRarity.UNCOMMON, ElementalMonsterEvents.minimumRarity());
        assertEquals(0.25, ElementalMonsterEvents.spawnChance(), 1.0e-9);
        assertEquals(180, ElementalMonsterEvents.castIntervalTicks());
    }

    @Test
    @DisplayName("The default minimum rarity excludes Common but admits everything above it")
    void minimumRarityGate() {
        MobRarity minimum = ElementalMonsterEvents.minimumRarity();
        assertFalse(MobRarity.COMMON.isAtLeast(minimum), "Common must be below the default floor");
        assertTrue(MobRarity.UNCOMMON.isAtLeast(minimum));
        assertTrue(MobRarity.RARE.isAtLeast(minimum));
        assertTrue(MobRarity.EPIC.isAtLeast(minimum));
        assertTrue(MobRarity.LEGENDARY.isAtLeast(minimum));
        assertTrue(MobRarity.GODLIKE.isAtLeast(minimum));
    }

    @Test
    @DisplayName("Being elemental and being a spellcaster are separate gates")
    void elementalDoesNotImplyCasting() {
        // An Uncommon monster clears the spawn floor and gets an element; it still must not be able to cast.
        MobRarity spawnFloor = ElementalMonsterEvents.minimumRarity();
        assertTrue(MobRarity.UNCOMMON.isAtLeast(spawnFloor));
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity(ThreatTier.UNCOMMON));
        assertTrue(MobRarity.RARE.isAtLeast(spawnFloor));
        assertFalse(ElementalMonsterApi.hasSpellcastingRarity(ThreatTier.RARE));
    }

    @Test
    @DisplayName("Every accessor on the public API is inert for a null entity")
    void publicApiNullSafe() {
        assertFalse(ElementalMonsterApi.isElementalMonster(null));
        assertNull(ElementalMonsterApi.getElement(null));
        assertEquals(0, ElementalMonsterApi.getIntensity(null));
        assertEquals(0, ElementalMonsterApi.getRemainingDuration(null));
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterApi.getState(null));
        assertSame(ElementalMonsterState.NORMAL, ElementalMonsterApi.getMonsterState(null));
        assertFalse(ElementalMonsterApi.isSpellcaster(null));
        assertEquals(1.0f, ElementalMonsterApi.getCooldownMultiplier(null));
        assertTrue(ElementalMonsterApi.get(null).isEmpty());
        assertFalse(ElementalMonsterApi.setState(null, ElementalMonsterState.ENRAGED, 20));
        assertFalse(ElementalMonsterApi.applyMonsterElement(null, null, 100, 1));
        assertFalse(ElementalMonsterApi.declareElement(null, null, 1, true));
        assertFalse(ElementalMonsterEvents.isEligible(null));
    }

    @Test
    @DisplayName("getState and getMonsterState are the same answer under two names")
    void stateAliasAgrees() {
        assertSame(ElementalMonsterApi.getState(null), ElementalMonsterApi.getMonsterState(null));
    }
}
