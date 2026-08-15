package com.ember.duality.element;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ElementLifecycleTest {

    private static final ResourceLocation FIRE = new ResourceLocation("duality", "fire");

    @Test
    void elementRefreshedCarriesSourceAndSnapshots() {
        AfflictionSource source = AfflictionSource.ability(UUID.randomUUID(), new ResourceLocation("duality", "flame_strike"));
        AfflictionSnapshot oldSnap = new AfflictionSnapshot(FIRE, 100, 100, 1, 1, source, 0L, new CompoundTag());
        AfflictionSnapshot newSnap = new AfflictionSnapshot(FIRE, 120, 120, 1, 2, source, 10L, new CompoundTag());

        ElementEvents.ElementRefreshed event = new ElementEvents.ElementRefreshed(
                null, oldSnap, newSnap, ElementEvents.RefreshType.STACK, source
        );

        assertEquals(oldSnap, event.getOldSnapshot());
        assertEquals(newSnap, event.getNewSnapshot());
        assertEquals(ElementEvents.RefreshType.STACK, event.getRefreshType());
        assertEquals(source, event.getSource());
    }

    @Test
    void elementDefinitionPropertiesAndStacking() {
        ResourceLocation tagOffensive = new ResourceLocation("duality", "offensive");
        ElementDefinition def = ElementDefinition.builder(FIRE)
                .displayNameKey("element.duality.fire")
                .color(0xFF4500)
                .defaultDuration(100)
                .maxStacks(5)
                .maxIntensity(3)
                .stackingBehavior(StackingBehavior.REFRESH)
                .addTag(tagOffensive)
                .build();

        assertEquals(FIRE, def.getId());
        assertEquals("element.duality.fire", def.getDisplayNameKey());
        assertEquals(100, def.getDefaultDuration());
        assertEquals(5, def.getMaxStacks());
        assertEquals(3, def.getMaxIntensity());
        assertEquals(StackingBehavior.REFRESH, def.getStackingBehavior());
        assertTrue(def.hasTag(tagOffensive));
    }
}
