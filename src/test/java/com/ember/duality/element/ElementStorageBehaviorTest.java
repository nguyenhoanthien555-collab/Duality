package com.ember.duality.element;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ElementStorageBehaviorTest {

    private static final ResourceLocation FIRE = new ResourceLocation("duality", "fire");
    private static final ResourceLocation WIND = new ResourceLocation("duality", "wind");
    private static final ResourceLocation ICE = new ResourceLocation("duality", "ice");

    private ElementStorage storage;

    @BeforeEach
    void setUp() {
        storage = new ElementStorage();
    }

    @Test
    void appliesAndRetrievesAfflictions() {
        ElementAffliction fire = new ElementAffliction(FIRE, 100, 2, 1, AfflictionSource.unknown(), 1L, null);
        storage.setAfflictionDirect(fire);

        assertTrue(storage.hasAffliction(FIRE));
        assertFalse(storage.hasAffliction(WIND));
        assertEquals(1, storage.size());

        ElementAffliction retrieved = storage.getAffliction(FIRE);
        assertNotNull(retrieved);
        assertEquals(100, retrieved.getRemainingDuration());
        assertEquals(2, retrieved.getIntensity());
    }

    @Test
    void removesAndClearsDeterministically() {
        ElementAffliction fire = new ElementAffliction(FIRE, 100, 1, 1, AfflictionSource.unknown(), 1L, null);
        ElementAffliction wind = new ElementAffliction(WIND, 80, 1, 1, AfflictionSource.unknown(), 1L, null);
        storage.setAfflictionDirect(fire);
        storage.setAfflictionDirect(wind);

        assertEquals(2, storage.size());

        storage.removeAffliction(FIRE);
        assertFalse(storage.hasAffliction(FIRE));
        assertTrue(storage.hasAffliction(WIND));
        assertEquals(1, storage.size());

        storage.clear();
        assertTrue(storage.isEmpty());
        assertEquals(0, storage.size());
    }

    @Test
    void supportsSnapshotIterationWithoutModificationErrors() {
        ElementAffliction fire = new ElementAffliction(FIRE, 100, 1, 1, AfflictionSource.unknown(), 1L, null);
        ElementAffliction wind = new ElementAffliction(WIND, 80, 1, 1, AfflictionSource.unknown(), 1L, null);
        ElementAffliction ice = new ElementAffliction(ICE, 60, 1, 1, AfflictionSource.unknown(), 1L, null);

        storage.setAfflictionDirect(fire);
        storage.setAfflictionDirect(wind);
        storage.setAfflictionDirect(ice);

        List<ElementAffliction> all = List.copyOf(storage.getAllAfflictions());
        assertEquals(3, all.size());

        // Simulating mutation during iteration over a snapshot copy (as ReactionManager now does)
        for (ElementAffliction a : all) {
            if (a.getElementId().equals(FIRE)) {
                storage.removeAffliction(FIRE);
            }
        }

        assertEquals(2, storage.size());
        assertFalse(storage.hasAffliction(FIRE));
    }
}
