package com.ember.duality.element.client.status;

import net.minecraft.resources.ResourceLocation;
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
 * Section D — the element status readout.
 *
 * <p>Two things are worth asserting without a game running: the layout arithmetic that keeps the widget off
 * vanilla's potion icons, and the promise that no {@code MobEffect} is ever involved. The second is checked
 * structurally, over the package's own sources, because it is a claim about what the code does <em>not</em> do
 * — and that is precisely the kind of claim that quietly stops being true later.
 */
class ElementStatusFormatterTest {

    private static final Path STATUS_PACKAGE =
            Path.of("src", "main", "java", "com", "ember", "duality", "element", "client", "status");

    private static String source(String fileName) throws IOException {
        return Files.readString(STATUS_PACKAGE.resolve(fileName));
    }

    // ═══════════════════════════════════════════
    // LAYOUT
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Vanilla occupies one row per category, however many effects are in it")
    void rowsCountCategoriesNotEffects() {
        assertEquals(0, ElementStatusFormatter.vanillaEffectRows(false, false));
        assertEquals(1, ElementStatusFormatter.vanillaEffectRows(true, false));
        assertEquals(1, ElementStatusFormatter.vanillaEffectRows(false, true));
        assertEquals(2, ElementStatusFormatter.vanillaEffectRows(true, true));
    }

    @Test
    @DisplayName("The widget clears every row of vanilla icons above it")
    void theOffsetClearsVanilla() {
        // The whole point of section D's "must not corrupt real potion effects" in visual terms: with two rows
        // of vanilla icons drawn, the first Duality row must begin below the bottom of the second row.
        int twoRowsBottom = ElementStatusFormatter.VANILLA_EFFECT_TOP_INSET
                + 2 * ElementStatusFormatter.VANILLA_EFFECT_ROW_HEIGHT;
        assertTrue(ElementStatusFormatter.topOffset(2) >= twoRowsBottom,
                "widget would overlap the second row of vanilla effect icons");

        int oneRowBottom = ElementStatusFormatter.VANILLA_EFFECT_TOP_INSET
                + ElementStatusFormatter.VANILLA_EFFECT_ROW_HEIGHT;
        assertTrue(ElementStatusFormatter.topOffset(1) >= oneRowBottom);
    }

    @Test
    @DisplayName("More vanilla rows push the widget strictly further down")
    void theOffsetIsMonotonic() {
        int none = ElementStatusFormatter.topOffset(0);
        int one = ElementStatusFormatter.topOffset(1);
        int two = ElementStatusFormatter.topOffset(2);
        assertTrue(none < one, "one row of icons must push the widget down");
        assertTrue(one < two, "a second row of icons must push it down again");
    }

    @Test
    @DisplayName("A nonsensical row count degrades to the no-effects position")
    void negativeRowsAreClamped() {
        assertEquals(ElementStatusFormatter.topOffset(0), ElementStatusFormatter.topOffset(-3));
        assertTrue(ElementStatusFormatter.topOffset(0) > 0, "the widget must not start off the top of the screen");
    }

    // ═══════════════════════════════════════════
    // NUMERALS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Numerals cover the whole intensity ladder, not just vanilla's first four")
    void numeralsGoAllTheWayUp() {
        assertEquals("I", ElementStatusFormatter.romanNumeral(1));
        assertEquals("IV", ElementStatusFormatter.romanNumeral(4));
        assertEquals("V", ElementStatusFormatter.romanNumeral(5));
        assertEquals("IX", ElementStatusFormatter.romanNumeral(9));
        assertEquals("X", ElementStatusFormatter.romanNumeral(10));
    }

    @Test
    @DisplayName("Every level up to the numeral ceiling renders as something distinct")
    void everyLevelIsDistinguishable() {
        // A readout that shows two different intensities identically is worse than showing a bare number: the
        // player reads a difference that is not there, or misses one that is.
        for (int a = 1; a <= 20; a++) {
            for (int b = a + 1; b <= 20; b++) {
                assertFalse(ElementStatusFormatter.romanNumeral(a).equals(ElementStatusFormatter.romanNumeral(b)),
                        "intensity " + a + " and " + b + " render identically");
            }
        }
    }

    @Test
    @DisplayName("Past the numeral ceiling it falls back to digits rather than nonsense")
    void beyondTwentyIsDigits() {
        assertEquals("21", ElementStatusFormatter.romanNumeral(21));
        assertEquals("100", ElementStatusFormatter.romanNumeral(100));
    }

    @Test
    @DisplayName("Level zero and below render nothing at all")
    void nonPositiveIntensityIsBlank() {
        assertEquals("", ElementStatusFormatter.romanNumeral(0));
        assertEquals("", ElementStatusFormatter.romanNumeral(-1));
    }

    // ═══════════════════════════════════════════
    // DURATION
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Duration reads as M:SS")
    void durationIsMinutesAndSeconds() {
        assertEquals("0:05", ElementStatusFormatter.formatDuration(100));
        assertEquals("1:00", ElementStatusFormatter.formatDuration(1200));
        assertEquals("2:30", ElementStatusFormatter.formatDuration(3000));
        assertEquals("10:00", ElementStatusFormatter.formatDuration(12000));
    }

    @Test
    @DisplayName("An aura with any time left never reads 0:00")
    void remainingTimeAlwaysRoundsUp() {
        assertEquals("0:01", ElementStatusFormatter.formatDuration(1));
        assertEquals("0:01", ElementStatusFormatter.formatDuration(19));
        assertEquals("0:01", ElementStatusFormatter.formatDuration(20));
        assertEquals("0:02", ElementStatusFormatter.formatDuration(21));
    }

    @Test
    @DisplayName("An expired aura reads zero rather than a negative clock")
    void expiredReadsZero() {
        assertEquals("0:00", ElementStatusFormatter.formatDuration(0));
        assertEquals("0:00", ElementStatusFormatter.formatDuration(-40));
    }

    // ═══════════════════════════════════════════
    // LABELS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Level I is implied, higher levels are spelled out")
    void labelOmitsTheFirstLevel() {
        assertEquals("Fire", ElementStatusFormatter.label("Fire", 1));
        assertEquals("Fire", ElementStatusFormatter.label("Fire", 0));
        assertEquals("Fire II", ElementStatusFormatter.label("Fire", 2));
        assertEquals("Fire V", ElementStatusFormatter.label("Fire", 5));
    }

    // ═══════════════════════════════════════════
    // COLOUR
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("A definition that omitted its alpha channel still draws visibly")
    void colorsAreForcedOpaque() {
        assertEquals(0xFFFF4500, ElementStatusFormatter.opaque(0x00FF4500));
        assertEquals(0xFF1E90FF, ElementStatusFormatter.opaque(0xFF1E90FF));
        assertEquals(0xFF000000, ElementStatusFormatter.opaque(0x00000000));
    }

    // ═══════════════════════════════════════════
    // ORDER
    // ═══════════════════════════════════════════

    private static ElementStatusFormatter.Row row(String name, int priority, int remaining) {
        return new ElementStatusFormatter.Row(new ResourceLocation("duality", name),
                "element.duality." + name, 0xFFFFFFFF, 1, 1, remaining, priority);
    }

    @Test
    @DisplayName("Rows follow the registry's own priority, highest first")
    void orderFollowsPriority() {
        List<ElementStatusFormatter.Row> ordered = ElementStatusFormatter.order(List.of(
                row("nature", 3, 100),
                row("light", 15, 100),
                row("fire", 10, 100)));

        assertEquals(List.of("light", "fire", "nature"),
                ordered.stream().map(r -> r.element().getPath()).toList());
    }

    @Test
    @DisplayName("Equal priority breaks to the longer remaining duration")
    void tiesBreakOnDuration() {
        List<ElementStatusFormatter.Row> ordered = ElementStatusFormatter.order(List.of(
                row("darkness", 15, 40),
                row("light", 15, 400)));

        assertEquals("light", ordered.get(0).element().getPath());
    }

    @Test
    @DisplayName("Fully tied rows keep a fixed order so the readout cannot flicker")
    void orderIsStableOnEqualInput() {
        List<ElementStatusFormatter.Row> input = List.of(
                row("water", 5, 200),
                row("wind", 5, 200),
                row("earth", 5, 200));

        List<String> first = ElementStatusFormatter.order(input).stream().map(r -> r.element().getPath()).toList();
        List<String> again = ElementStatusFormatter.order(input).stream().map(r -> r.element().getPath()).toList();

        List<ElementStatusFormatter.Row> backwards = new java.util.ArrayList<>(input);
        java.util.Collections.reverse(backwards);
        List<String> reversed = ElementStatusFormatter.order(backwards).stream()
                .map(r -> r.element().getPath()).toList();

        assertEquals(first, again);
        assertEquals(first, reversed, "row order must not depend on the order auras happened to arrive in");
    }

    @Test
    @DisplayName("Ordering does not mutate the list it was handed")
    void orderLeavesTheInputAlone() {
        List<ElementStatusFormatter.Row> input = new java.util.ArrayList<>(List.of(
                row("nature", 3, 100),
                row("light", 15, 100)));
        List<ElementStatusFormatter.Row> copy = List.copyOf(input);

        ElementStatusFormatter.order(input);

        assertEquals(copy, input);
    }

    // ═══════════════════════════════════════════
    // THE PROMISE NOT TO TOUCH POTION EFFECTS
    // ═══════════════════════════════════════════

    @Test
    @DisplayName("Nothing in the status package registers or applies a MobEffect")
    void noPotionEffectIsEverInvolved() throws IOException {
        // Section D: the readout "must not corrupt real potion effects". The way it could is by taking the
        // shortcut of minting a MobEffect per element so vanilla's HUD renders it for free — which would put
        // Duality auras into the same list milk clears and beacons refresh. This asserts the shortcut was not
        // taken, and will fail the moment someone takes it.
        for (String file : List.of("ElementStatusFormatter.java", "ElementStatusOverlay.java",
                "ElementStatusHudConfig.java")) {
            String src = source(file);
            assertFalse(src.contains("new MobEffectInstance"), file + " constructs a MobEffectInstance");
            assertFalse(src.contains("addEffect("), file + " applies an effect to an entity");
            assertFalse(src.contains("removeEffect("), file + " removes an effect from an entity");
            assertFalse(src.contains("DeferredRegister") && src.contains("MobEffect"),
                    file + " registers a MobEffect");
        }
    }

    @Test
    @DisplayName("The renderer draws its swatch from colour, never from a texture")
    void theSwatchIsNotATexture() throws IOException {
        // No element defines an icon, and the approved texture set is not to be added to. Colour it is.
        String src = source("ElementStatusOverlay.java");
        assertFalse(src.contains("graphics.blit"), "overlay blits a texture for the status icon");
        assertFalse(src.contains("blitSprite"), "overlay blits a sprite for the status icon");
        assertTrue(src.contains("graphics.fill"), "overlay should draw the swatch with fill()");
    }

    @Test
    @DisplayName("The widget is registered above vanilla's potion icons, and reads its own config")
    void theOverlayIsWiredUp() throws IOException {
        String src = source("ElementStatusOverlay.java");
        assertTrue(src.contains("RegisterGuiOverlaysEvent"), "overlay is never registered");
        assertTrue(src.contains("VanillaGuiOverlay.POTION_ICONS.id()"),
                "overlay should anchor to vanilla's potion icons so it tracks their position");
        assertTrue(src.contains("Bus.MOD"), "RegisterGuiOverlaysEvent fires on the mod bus only");
        assertTrue(src.contains("ElementStatusFormatter.topOffset"),
                "overlay must take its y from the shared layout arithmetic");
    }

    @Test
    @DisplayName("The HUD config block is actually registered into the spec")
    void theConfigBlockIsRegistered() throws IOException {
        String config = Files.readString(
                Path.of("src", "main", "java", "com", "ember", "duality", "element", "ElementConfig.java"));
        assertTrue(config.contains("ElementStatusHudConfig.register(builder)"),
                "an unregistered config block leaves every value null forever");
    }
}
