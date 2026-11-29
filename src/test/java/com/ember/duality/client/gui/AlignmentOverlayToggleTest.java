package com.ember.duality.client.gui;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The inventory switch for the alignment panel: it reuses the one existing setting, flips it both
 * ways, and touches nothing else.
 *
 * <p>The bug was not that the overlay could not be configured — {@code alignment_overlay_enabled}
 * existed and the renderer respected it — but that no user-facing control ever changed it. The fix is
 * a button, and the things worth pinning are the ones the brief called out: no duplicate setting,
 * immediate effect, persistence across relaunch, ON/OFF legible at a glance, and nothing gameplay-side
 * moved. The click itself needs a live screen and a loaded config spec, neither of which exists in a
 * unit test, so the assertions target the exact code paths that produce those behaviours.
 */
class AlignmentOverlayToggleTest {

    private static final String TOGGLE =
            "src/main/java/com/ember/duality/client/gui/AlignmentOverlayToggle.java";
    private static final String OVERLAY =
            "src/main/java/com/ember/duality/client/gui/AlignmentInventoryOverlay.java";
    private static final String CONFIG =
            "src/main/java/com/ember/duality/registry/DualityConfig.java";
    private static final String LANG = "src/main/resources/assets/duality/lang/en_us.json";

    // ===== ONE SETTING, REUSED =====

    @Test
    @DisplayName("The button flips alignment_overlay_enabled — the existing value, not a duplicate")
    void reusesTheExistingSetting() throws IOException {
        String source = code(TOGGLE);
        // It must write the one existing BooleanValue...
        assertTrue(source.contains("DualityConfig.showAlignmentOverlay"),
                "the toggle must flip the existing config value, not a new one");
        // ...and must not define a second setting anywhere.
        assertFalse(source.contains("define("),
                "the toggle must not declare its own config option");
        assertFalse(source.contains("BooleanValue "),
                "the toggle must not hold a second config value");
        // And the config class still has exactly one define of the key.
        assertEquals(1, count(code(CONFIG), "alignment_overlay_enabled"),
                "alignment_overlay_enabled must stay the single source of the toggle's truth");
    }

    // ===== BOTH DIRECTIONS, PERSISTED, IMMEDIATE =====

    @Test
    @DisplayName("Toggling flips whatever the current value is, so it works from both states")
    void flipsInBothDirections() throws IOException {
        // set(!get()) is the whole requirement: from the default true the first click turns the panel
        // off and the second turns it back on. A one-way assignment (set(false)) would strand an
        // off-state player with no way back.
        String body = between(code(TOGGLE), "private static void toggle()", "}");
        assertTrue(body.contains("value.set(!value.get())"),
                "the toggle must invert the current value, not assign a fixed one");
    }

    @Test
    @DisplayName("The flip is saved to the config file the next launch reads")
    void theFlipIsPersisted() throws IOException {
        String body = between(code(TOGGLE), "private static void toggle()", "}");
        assertTrue(body.contains("COMMON_SPEC.save()"),
                "without a spec save the choice would last only until the game closed");
    }

    @Test
    @DisplayName("The effect is immediate: the overlay reads the value on every render")
    void immediateEffect() throws IOException {
        String overlay = code(OVERLAY);
        assertTrue(overlay.contains("showAlignmentOverlay()"),
                "the overlay must consult the toggle on every render, so a click takes effect while "
                        + "the inventory is still open");
        // And the button relabels itself on click rather than waiting for a reopen.
        String source = code(TOGGLE);
        assertTrue(source.contains("pressed.setMessage(buttonMessage())"),
                "the button label must refresh in the same click that flips the value");
    }

    @Test
    @DisplayName("An unloaded config spec is refused rather than crashing the click")
    void refusesToTouchAnUnloadedSpec() throws IOException {
        // ConfigValue.set throws on an unloaded spec, and the null-safe getter deliberately answers
        // true there. The click must no-op in that state, not throw the player out of their screen.
        String body = between(code(TOGGLE), "private static void toggle()", "}");
        assertTrue(body.contains("isLoaded()"),
                "the toggle must check the spec is loaded before writing it");
        assertTrue(body.contains("return;"),
                "and must bail out rather than throw when it is not");
    }

    // ===== PLACEMENT AND LEGIBILITY =====

    @Test
    @DisplayName("The button sits outside the inventory GUI or is skipped, never over a slot")
    void drawsOutsideTheInventoryOrNotAtAll() throws IOException {
        String source = code(TOGGLE);
        assertTrue(source.contains("screen.getGuiLeft() - BUTTON_WIDTH - GAP_FROM_GUI"),
                "the button must be positioned outside the inventory panel");
        assertTrue(source.contains("if (x < 0) return;"),
                "a window too narrow for the button must skip it, not overlap the GUI");
        assertFalse(source.contains("getGuiLeft() +"),
                "the right-hand side hosts the potion-effect icons");
    }

    @Test
    @DisplayName("It is added to the inventory screen only")
    void inventoryScreenOnly() throws IOException {
        String source = code(TOGGLE);
        assertTrue(source.contains("instanceof InventoryScreen"),
                "a chest or a furnace must not grow an alignment toggle");
        assertFalse(source.contains("AbstractContainerScreen"),
                "filtering on the base class would catch every container screen");
    }

    @Test
    @DisplayName("The button stays visible when the panel is off, so it can turn the panel back on")
    void staysUsableWhileThePanelIsHidden() throws IOException {
        // The placement reads the panel's height but not the panel's visibility: the toggle's own
        // position must not depend on the value it flips.
        String source = code(TOGGLE);
        assertFalse(source.contains("showAlignmentOverlay() ?"),
                "the button's position or existence must not depend on the panel being shown");
        assertTrue(source.contains("AlignmentInventoryOverlay.panelHeight()"),
                "the button sits under the panel column, where the eye already is");
    }

    @Test
    @DisplayName("The state reads as ON or OFF, localized, with no player-facing English")
    void stateIsLocalizedAndLegible() throws IOException {
        String source = code(TOGGLE);
        assertTrue(source.contains("gui.duality.alignment.on"),
                "the on label must come from the language file");
        assertTrue(source.contains("gui.duality.alignment.off"),
                "the off label must come from the language file");
        for (String literal : new String[]{"\"ON\"", "\"OFF\"", "\"Show\"", "\"Hide\""}) {
            assertFalse(source.contains(literal),
                    "found an untranslated literal: " + literal);
        }
    }

    @Test
    @DisplayName("Every key the button emits is defined in en_us.json")
    void everyKeyItEmitsIsDefined() throws IOException {
        String lang = read(LANG);
        for (String key : new String[]{
                "gui.duality.alignment.on",
                "gui.duality.alignment.off",
                "gui.duality.alignment.toggle.tooltip"}) {
            assertTrue(lang.contains('"' + key + '"'), key + " must be defined in en_us.json");
        }
    }

    // ===== NOTHING GAMEPLAY-SIDE MOVED =====

    @Test
    @DisplayName("The toggle touches no alignment state, gates or networking")
    void touchesNoGameplay() throws IOException {
        // The forbidden blast radius, verbatim from the brief. The toggle class may reference exactly
        // one alignment-adjacent thing: the render gate.
        String source = code(TOGGLE);
        for (String forbidden : new String[]{
                "AlignmentManager", "AlignmentWeight", "AlignmentStance", "ledger",
                "currentPath", "isEquippable", "validateEquipment", "ModNetwork",
                "SimpleChannel", "sendToServer", "send"}) {
            assertFalse(source.contains(forbidden),
                    "the toggle must not reference " + forbidden);
        }
    }

    @Test
    @DisplayName("The overlay's render gate is unchanged — the only edit it needed was none")
    void overlayGateUnchanged() throws IOException {
        // The renderer already respected the setting; the fix was purely the missing control. Pin that
        // the overlay still fails open and still gates at render time.
        String overlay = code(OVERLAY);
        assertTrue(overlay.contains("showAlignmentOverlay()"),
                "the overlay must still gate on the config value");
        assertTrue(code(CONFIG).contains("showAlignmentOverlay == null ||"),
                "the getter must still fail open to showing the panel");
    }

    // ===== HELPERS =====

    private static int count(String haystack, String needle) {
        int count = 0;
        for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + 1)) {
            count++;
        }
        return count;
    }

    private static String code(String path) throws IOException {
        return read(path)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "");
    }

    /** The text from the first occurrence of {@code from} up to and including the next {@code to}. */
    private static String between(String source, String from, String to) {
        int start = source.indexOf(from);
        assertTrue(start >= 0, "could not find " + from);
        int end = source.indexOf(to, start);
        assertTrue(end >= 0, "could not find " + to + " after " + from);
        return source.substring(start, end + to.length());
    }

    private static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
    }
}
