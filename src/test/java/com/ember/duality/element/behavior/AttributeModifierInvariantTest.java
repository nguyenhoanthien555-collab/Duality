package com.ember.duality.element.behavior;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AttributeModifierInvariantTest {

    @Test
    @DisplayName("Verify all ElementBehavior modifier UUIDs are distinct and non-null")
    void testAllBehaviorModifierUuidsAreUnique() {
        Set<UUID> uuids = new HashSet<>();

        UUID[] behaviorUuids = new UUID[] {
                EarthBehavior.EARTH_KNOCKBACK_MODIFIER_UUID,
                EarthBehavior.EARTH_ATTACK_SPEED_MODIFIER_UUID,
                NatureBehavior.NATURE_SLOW_MODIFIER_UUID,
                IceBehavior.ICE_SLOW_MODIFIER_UUID,
                WindBehavior.WIND_SPEED_MODIFIER_UUID,
                DarknessBehavior.DARKNESS_ARMOR_MODIFIER_UUID,
                com.ember.duality.element.reaction.effect.ReactionEffectExecutor.REACTION_SLOW_UUID
        };

        for (UUID id : behaviorUuids) {
            assertNotNull(id, "Modifier UUID cannot be null");
            assertTrue(uuids.add(id), "Duplicate modifier UUID detected: " + id);
        }

        assertEquals(7, uuids.size(), "Expected exactly 7 unique modifier UUIDs");
    }

    @Test
    @DisplayName("Verify newly added Phase 3 behavior modifier UUIDs remain unique across all modifiers")
    void testExtendedBehaviorModifierUuidsAreUnique() {
        Set<UUID> uuids = new HashSet<>();
        UUID[] allUuids = new UUID[] {
                EarthBehavior.EARTH_KNOCKBACK_MODIFIER_UUID,
                EarthBehavior.EARTH_ATTACK_SPEED_MODIFIER_UUID,
                EarthBehavior.EARTH_POISE_ARMOR_MODIFIER_UUID,
                EarthBehavior.EARTH_POISE_DAMAGE_MODIFIER_UUID,
                NatureBehavior.NATURE_SLOW_MODIFIER_UUID,
                IceBehavior.ICE_SLOW_MODIFIER_UUID,
                WindBehavior.WIND_SPEED_MODIFIER_UUID,
                WaterBehavior.WATER_SWIM_SPEED_MODIFIER_UUID,
                DarknessBehavior.DARKNESS_ARMOR_MODIFIER_UUID,
                DarknessBehavior.DARKNESS_FLAT_ARMOR_MODIFIER_UUID,
                com.ember.duality.element.reaction.effect.ReactionEffectExecutor.REACTION_SLOW_UUID
        };
        for (UUID id : allUuids) {
            assertNotNull(id, "Modifier UUID cannot be null");
            assertTrue(uuids.add(id), "Duplicate modifier UUID detected: " + id);
        }
        assertEquals(allUuids.length, uuids.size());
    }
}
