package com.ember.duality.saber;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Secret Saber's variant contract — {@link SaberTier} is deliberately free of Minecraft
 * classes so this suite can pin the parts the item's name, rarity and glowing-blade colour all
 * read. The saber is otherwise a plain vanilla Netherite sword now; its old attack-state and
 * blade-arc arithmetic were removed with the custom combat engine, and the state/arc half of this
 * suite went with them.
 */
@DisplayName("Saber tier variant contract")
class SaberStateAndArcTest {

    // ---- SaberTier: the variant contract (pure parts only; stack behaviour is vanilla NBT) ----

    @Test
    @DisplayName("tier ids round-trip and unknown or null ids read as the base form")
    void tierIdParsingIsTolerant() {
        assertSame(SaberTier.GREEN, SaberTier.fromId("green"));
        assertSame(SaberTier.BLACK, SaberTier.fromId("black"));
        assertSame(SaberTier.GREEN, SaberTier.fromId("darkness"), "BLACK is never 'darkness' — no faction word parses");
        assertSame(SaberTier.GREEN, SaberTier.fromId("garbage"));
        assertSame(SaberTier.GREEN, SaberTier.fromId(null));
        assertEquals("green", SaberTier.GREEN.id());
        assertEquals("black", SaberTier.BLACK.id());
        assertEquals("duality:saber_tier", SaberTier.TAG);
    }

    @Test
    @DisplayName("the upgrade is power only: BLACK multiplies, GREEN is the baseline")
    void tierDamageMultipliers() {
        assertEquals(1.0f, SaberTier.GREEN.damageMultiplier(), 1e-6f);
        assertEquals(1.5f, SaberTier.BLACK.damageMultiplier(), 1e-6f);
    }

    @Test
    @DisplayName("GREEN energy colour is saturated green — not cyan, not turquoise")
    void greenEnergyIsGreenNotCyan() {
        int color = SaberTier.GREEN.energyColor();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        assertTrue(g >= 200, "green channel must dominate: got " + g);
        assertTrue(r < g && b < g, "green must dominate both other channels");
        assertTrue(b < g - 100, "blue must be far below green — no cyan drift (g=" + g + ", b=" + b + ")");
        assertTrue(r > 0 && b > 0, "the colour keeps a trace of life, not a pure channel");
    }

    @Test
    @DisplayName("BLACK energy colour is near-black and neutral — not purple, not blue")
    void blackEnergyIsNeutralNearBlack() {
        int color = SaberTier.BLACK.energyColor();
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;

        assertTrue(r < 24 && g < 24 && b < 24, "near-black body (r=" + r + ", g=" + g + ", b=" + b + ")");
        assertTrue(Math.abs(b - r) <= 8, "no purple/blue lean: blue-red gap must stay tiny");
        assertTrue(Math.abs(g - r) <= 8, "neutral tint, not green-black");
    }
}
