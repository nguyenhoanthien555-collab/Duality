package com.ember.duality.item;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ElementCharmTierTest {

    @Test
    void tierProgressionRaisesAuraStrengthWithoutDamageMultipliers() {
        assertEquals(ElementCharmTier.PLUS, ElementCharmTier.BASE.next());
        assertEquals(0, ElementCharmTier.BASE.getIntensityBonus());
        assertEquals(2, ElementCharmTier.MASTERWORK.getIntensityBonus());
        assertEquals(1.60, ElementCharmTier.MASTERWORK.getDurationMultiplier());
        assertNull(ElementCharmTier.MASTERWORK.next());
    }
}
