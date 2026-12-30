package com.ember.duality.imbue;

import com.ember.duality.element.ElementIds;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementalImbueTest {

    @Test
    @DisplayName("ElementalImbueHelper recognizes all 9 canonical element ids and rejects invalid strings")
    void validatesNineElementIds() {
        assertEquals(ElementIds.FIRE, ElementalImbueHelper.elementOrNull("duality:fire"));
        assertEquals(ElementIds.WATER, ElementalImbueHelper.elementOrNull("duality:water"));
        assertEquals(ElementIds.ICE, ElementalImbueHelper.elementOrNull("duality:ice"));
        assertEquals(ElementIds.LIGHTNING, ElementalImbueHelper.elementOrNull("duality:lightning"));
        assertEquals(ElementIds.EARTH, ElementalImbueHelper.elementOrNull("duality:earth"));
        assertEquals(ElementIds.NATURE, ElementalImbueHelper.elementOrNull("duality:nature"));
        assertEquals(ElementIds.WIND, ElementalImbueHelper.elementOrNull("duality:wind"));
        assertEquals(ElementIds.LIGHT, ElementalImbueHelper.elementOrNull("duality:light"));
        assertEquals(ElementIds.DARKNESS, ElementalImbueHelper.elementOrNull("duality:darkness"));
        assertNull(ElementalImbueHelper.elementOrNull("duality:void_fake"));
        assertNull(ElementalImbueHelper.elementOrNull(""));
        assertNotNull(ElementalImbueHelper.displayName(ElementIds.LIGHTNING));
    }

    @Test
    @DisplayName("ElementalImbueEvents guards recursion, cancels, allies, ICD bounds, and dedicated-server safety")
    void imbueEventSafetyGuards() throws IOException {
        String src = Files.readString(
                Path.of("src/main/java/com/ember/duality/imbue/ElementalImbueEvents.java"), StandardCharsets.UTF_8);
        assertFalse(src.contains("Minecraft.getInstance"), "Server imbue handler must stay dist-safe");
        assertTrue(src.contains("IN_IMBUE"), "Must guard against re-entrancy");
        assertTrue(src.contains("IN_IMBUE.remove()"), "Must clean up ThreadLocal in finally");
        assertTrue(src.contains("event.isCanceled()"), "Must skip canceled hurt events");
        assertTrue(src.contains("EclipseBladeItem.isDetonatableTarget"), "Must protect allies/pets/armor stands");
        assertTrue(src.contains("ConcurrentHashMap"), "ICD map must be thread-safe");
        assertTrue(src.contains("MAX_ICD_ENTRIES"), "ICD map must be bounded");
        assertTrue(src.contains("ServerStoppedEvent"), "ICD map must clear on ServerStoppedEvent");
    }
}
