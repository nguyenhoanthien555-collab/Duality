package com.ember.duality.client.hud;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The HUD overlay's per-frame entity-query budget: while the eclipse blade is held, the overlay
 * must not sweep entity sections on every GUI frame.
 *
 * <p>THE COST BEING PINNED OUT. The overlay runs on {@code RenderGuiOverlayEvent.Post} for the
 * hotbar - every frame, for any player holding the blade, even one who has never marked anyone.
 * The old {@code findLookTarget} called {@code mc.level.getEntities} once per half-block step of
 * the 12-block ray: 24 AABB constructions, 24 predicate lambdas and 24 entity-section sweeps per
 * frame, all to answer "what am I looking at". The rewrite gathers the ray's candidates with ONE
 * query over the ray's bounding box and walks the half-block steps in memory; and a player with
 * no marks anywhere now skips the raycast entirely.
 */
@DisplayName("Eclipse blade HUD overlay stays off the entity-section sweep path")
class EclipseBladeHudOverlayPerfTest {
    private static final Path OVERLAY = Path.of("src", "main", "java", "com",
            "ember", "duality", "client", "hud", "EclipseBladeHudOverlay.java");

    @AfterEach
    void resetMarkStore() {
        // Static store: leave it as the blank slate the next test (and the next suite) expects.
        BladeMarksClientData.clear();
    }

    @Test
    @DisplayName("the raycast is one query over the ray box, not one per half-block step")
    void oneQueryPerFrameNotOnePerStep() throws IOException {
        String source = Files.readString(OVERLAY);
        int queries = source.split("mc\\.level\\.getEntities\\(", -1).length - 1;
        assertEquals(1, queries,
                "findLookTarget must make exactly one entity query per frame - the old body made "
                        + "24 (one per half-block step of the 12-block ray), found " + queries);
        // That one query spans the whole ray: the AABB from eye to eye+look*12, inflated.
        assertTrue(source.contains("AABB rayBox = new AABB(eye, eye.add(look.scale(12.0))).inflate(0.5);"),
                "the single query covers the ray's bounding box");
        // The half-block steps survive, but as in-memory box checks against the gathered list -
        // same first-entity-along-the-look-line semantics without per-step section sweeps.
        assertTrue(source.contains("if (candidates.isEmpty()) return null;"),
                "the empty-candidate early-out comes before the step walk");
        assertTrue(source.contains("box.intersects(e.getBoundingBox())"),
                "the steps intersect gathered candidates' bounding boxes in memory");
    }

    @Test
    @DisplayName("an unmarked world never reaches the raycast: hasAnyMarks gates the overlay")
    void noMarksMeansNoRaycast() throws IOException {
        String source = Files.readString(OVERLAY);
        // The gate: before findLookTarget is called, the cheap check.
        int gate = source.indexOf("if (!BladeMarksClientData.hasAnyMarks()) return;");
        int raycast = source.indexOf("findLookTarget(mc);");
        assertTrue(gate >= 0, "the overlay checks hasAnyMarks()");
        assertTrue(raycast > gate, "the hasAnyMarks gate comes before findLookTarget - a player "
                + "who is merely holding the blade pays nothing");
        // The gate must come after the held-item check, or the overlay would run for everyone.
        int held = source.indexOf("if (!(held.getItem() instanceof EclipseBladeItem)) return;");
        assertTrue(held >= 0 && gate > held,
                "the gate sits after the held-blade check, so non-holders exit even earlier");
    }

    @Test
    @DisplayName("BladeMarksClientData.hasAnyMarks: empty is false, any mark is true, clear resets")
    void hasAnyMarksBehavior() {
        // Headless-safe: BladeMarksClientData is a plain-Java store with no Minecraft types.
        assertFalse(BladeMarksClientData.hasAnyMarks(),
                "a fresh store reports no marks - the overlay's early-out fires");
        BladeMarksClientData.setMarks(101, List.of(true, false, true));
        assertTrue(BladeMarksClientData.hasAnyMarks(),
                "one marked entity is enough to run the raycast");
        // Clearing that entity's marks returns the store to the no-marks fast path.
        BladeMarksClientData.clearMarks(101);
        assertFalse(BladeMarksClientData.hasAnyMarks(),
                "clearing the only marked entity restores the early-out");
        // The full reset used on world change also reports no marks.
        BladeMarksClientData.setMarks(202, List.of(false));
        BladeMarksClientData.clear();
        assertFalse(BladeMarksClientData.hasAnyMarks(),
                "clear() empties the store entirely");
        // And marks written after a clear are visible again, the sync path untouched.
        BladeMarksClientData.setMarks(303, List.of(true));
        assertEquals(List.of(true), BladeMarksClientData.getMarks(303),
                "setMarks/getMarks round-trip is unchanged by the new query");
    }
}
