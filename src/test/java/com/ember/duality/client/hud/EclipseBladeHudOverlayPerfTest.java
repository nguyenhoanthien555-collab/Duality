package com.ember.duality.client.hud;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the v3.1.0 minimalist Eclipse Blade crosshair HUD makes ZERO world entity sweeps
 * and exits immediately when not holding the blade or when idle.
 */
@DisplayName("Eclipse blade HUD overlay stays off the entity-section sweep path")
class EclipseBladeHudOverlayPerfTest {
    private static final Path OVERLAY = Path.of("src", "main", "java", "com",
            "ember", "duality", "client", "hud", "EclipseBladeHudOverlay.java");

    @Test
    @DisplayName("v3.1.0 crosshair HUD performs zero entity queries per frame")
    void zeroEntityQueriesPerFrame() throws IOException {
        String source = Files.readString(OVERLAY);
        int queries = source.split("mc\\.level\\.getEntities\\(", -1).length - 1;
        assertEquals(0, queries, "v3.1.0 HUD only renders 3 Kiếm Ý pips + charge/cooldown bar");
        assertFalse(source.contains("findLookTarget"), "Legacy target raycast was removed with marks");
        assertTrue(source.contains("if (!(held.getItem() instanceof EclipseBladeItem)) return;"));
        assertTrue(source.contains("if (qi <= 0 && !charging && cdRem <= 0 && !dragonSlayer) return;"));
    }
}
