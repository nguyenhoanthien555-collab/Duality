package com.ember.duality.element;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementAfflictionTest {

    private static final ResourceLocation FIRE = new ResourceLocation("duality", "fire");

    @Test
    void keepsIntensityDurationAndSourceInTheStateSnapshot() {
        AfflictionSource source = AfflictionSource.ability(UUID.randomUUID(), new ResourceLocation("duality", "fireball"));
        ElementAffliction affliction = new ElementAffliction(FIRE, 80, 3, 1, source, 12L, null);

        AfflictionSnapshot snapshot = affliction.createSnapshot();

        assertEquals(FIRE, snapshot.elementId());
        assertEquals(3, snapshot.intensity());
        assertEquals(80, snapshot.remainingDuration());
        assertEquals(source, snapshot.source());
    }

    @Test
    void expiresAndRefreshesDeterministically() {
        ElementAffliction affliction = new ElementAffliction(FIRE, 2, 1, 1, AfflictionSource.unknown(), 0L, null);

        assertFalse(affliction.tick());
        assertTrue(affliction.tick());
        assertTrue(affliction.isExpired());

        affliction.refresh(60);
        assertFalse(affliction.isExpired());
        assertEquals(60, affliction.getRemainingDuration());
        assertEquals(60, affliction.getMaxDuration());
    }

    @Test
    void clampsStackingAndIntensityToDefinitionLimits() {
        ElementAffliction affliction = new ElementAffliction(FIRE, 40, 1, 1, AfflictionSource.unknown(), 0L, null);

        affliction.addStacks(8, 5);
        affliction.setIntensity(20, 10);

        assertEquals(5, affliction.getStackCount());
        assertEquals(10, affliction.getIntensity());
    }
}
