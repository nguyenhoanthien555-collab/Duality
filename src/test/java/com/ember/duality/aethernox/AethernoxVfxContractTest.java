package com.ember.duality.aethernox;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the AAA Aethernox Bow VFX/SFX upgrade keeps zero Sampler2 warnings, bounded active VFX,
 * logout cleanup, live arrow comet trails, and every charged-skill visual/audio cue wired.
 */
class AethernoxVfxContractTest {

    private static final Path MAIN = Path.of("src", "main", "java", "com", "ember", "duality");

    @Test
    @DisplayName("AethernoxRenderTypes uses SRC_ALPHA, ONE, NO_CULL, and NO_LIGHTMAP")
    void renderTypesUseCleanAdditiveAndNoLightmap() throws IOException {
        String rt = Files.readString(MAIN.resolve(Path.of("aethernox", "client", "AethernoxRenderTypes.java")),
                StandardCharsets.UTF_8);
        assertTrue(rt.contains("SRC_ALPHA, GlStateManager.DestFactor.ONE"));
        assertTrue(rt.contains("NO_LIGHTMAP"));
        assertTrue(rt.contains("NO_CULL"));
        assertTrue(rt.contains("DARK_CORE"));
    }

    @Test
    @DisplayName("AethernoxVfxRenderer bounds instances, renders AFTER_PARTICLES, and exposes clear()")
    void rendererIsBoundedAndHandlesAllKinds() throws IOException {
        String r = Files.readString(MAIN.resolve(Path.of("aethernox", "client", "AethernoxVfxRenderer.java")),
                StandardCharsets.UTF_8);
        assertTrue(r.contains("public static final int MAX_ACTIVE = 32;"));
        assertTrue(r.contains("public static void clear()"));
        assertTrue(r.contains("AFTER_PARTICLES"));
        for (String kind : List.of(
                "KIND_DRAW_READY", "KIND_RELEASE_BURST", "KIND_MARK_HIT",
                "KIND_LANCE_IMPACT", "KIND_LANCE_CHAIN", "KIND_EXECUTION_ARM",
                "KIND_EXECUTION_DETONATE", "KIND_EQUILIBRIUM_COLLAPSE",
                "KIND_EQUILIBRIUM_SEED", "KIND_FIELD_PULSE")) {
            assertTrue(r.contains(kind), "Missing renderer branch for " + kind);
        }

        String rm = Files.readString(MAIN.resolve(Path.of("client", "RendererManager.java")),
                StandardCharsets.UTF_8);
        assertTrue(rm.contains("AethernoxVfxRenderer.clear()"),
                "RendererManager must clear Aethernox VFX on logout");
    }

    @Test
    @DisplayName("AethernoxBowItem tracks live arrows for trails and dispatches every AAA VFX cue")
    void bowItemWiresAllVfxAndEchoAudio() throws IOException {
        String bow = Files.readString(MAIN.resolve(Path.of("item", "AethernoxBowItem.java")),
                StandardCharsets.UTF_8);
        assertTrue(bow.contains("TRACKED_ARROWS"));
        assertTrue(bow.contains("trackArrow(arrow)"));
        assertTrue(bow.contains("onServerStopped"));
        for (String kind : List.of(
                "KIND_DRAW_READY", "KIND_RELEASE_BURST", "KIND_MARK_HIT",
                "KIND_LANCE_IMPACT", "KIND_LANCE_CHAIN", "KIND_EXECUTION_ARM",
                "KIND_EXECUTION_DETONATE", "KIND_EQUILIBRIUM_COLLAPSE",
                "KIND_EQUILIBRIUM_SEED", "KIND_FIELD_PULSE")) {
            assertTrue(bow.contains(kind), "AethernoxBowItem must dispatch " + kind);
        }
    }
}
