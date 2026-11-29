package com.ember.duality.item;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Overriding {@code isFoil} to show a state must add to the enchantment glint, not replace it.
 *
 * <p>{@code Item#isFoil} answers {@code stack.isEnchanted()} by default, and six legendaries override it to make
 * a stored state legible in the hotbar. An override that returns only its own condition silently takes the
 * vanilla answer away with it: enchant a Stormchain and it looks unenchanted, which is a real thing a player
 * reads off a hotbar and now reads wrongly. It matters more in a modpack than on its own, because an affixing
 * mod puts enchantments and affixes on these weapons without the player choosing to.
 *
 * <p>So the convention is {@code <state> || super.isFoil(stack)}, and it costs the state nothing: both weapons
 * whose state is a live one -- Stormchain's overload and Thunderheart's armed heart -- already have a model of
 * their own that announces it, so neither needed the glint to itself.
 *
 * <p>Godslayer's Pride is the deliberate exception and is asserted as one. Its glint is not a state readout, it
 * is the completion signal for the collection, and its own comment says so. A future pass reading only the other
 * five would "fix" it into meaning nothing, so the exception is pinned here together with the reason.
 */
@DisplayName("Legendary glint - state without hiding enchantment")
class LegendaryGlintConventionTest {

    /** Every legendary whose {@code isFoil} shows a state and must still show an enchantment. */
    private static final String[] SHARED = {
            "com/ember/duality/item/StormchainItem.java",
            "com/ember/duality/item/ThunderheartItem.java",
            "com/ember/duality/item/SoulreaperItem.java",
            "com/ember/duality/item/EclipseBladeItem.java",
            "com/ember/duality/item/AethernoxBowItem.java",
    };

    private static final String PRIDE = "com/ember/duality/item/GodslayersPrideItem.java";

    @Test
    @DisplayName("a state glint never replaces the enchantment glint")
    void stateGlintIsAdditive() throws Exception {
        for (String path : SHARED) {
            String body = isFoilBody(path);
            assertTrue(body.contains("super.isFoil(stack)"),
                    path + " returns its state from isFoil without falling back to super. Item#isFoil answers "
                            + "stack.isEnchanted() by default, so an override that drops it makes an enchanted "
                            + "copy of this weapon look unenchanted -- and an affixing mod enchants these "
                            + "without asking");
            assertTrue(body.contains("||"),
                    path + " no longer ORs the two conditions, so one of the two glints has been lost");
        }
    }

    @Test
    @DisplayName("Godslayer's Pride keeps its glint to itself, on purpose")
    void prideReservesItsGlint() throws Exception {
        String body = isFoilBody(PRIDE);

        assertTrue(!body.contains("super.isFoil(stack)"),
                "Godslayer's Pride now glints when enchanted as well. That is the convention everywhere else "
                        + "and the one place it is wrong: this glint is not a state readout, it is the signal "
                        + "that the collection is finished, and it only means that while nothing else can "
                        + "produce it");
        assertTrue(body.contains("MAX_TROPHIES"),
                "The Pride glint no longer keys off a finished collection");
        assertTrue(body.contains("only once it is finished"),
                "The comment explaining why this override is the exception to the convention is gone. Without "
                        + "it the next audit reads five weapons ORing with super and one that does not, and "
                        + "makes them agree");
    }

    /** The {@code isFoil} override in {@code relativePath}, from its comment through its closing brace. */
    private static String isFoilBody(String relativePath) throws Exception {
        Path file = Path.of("src", "main", "java").resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "Missing source file: " + file);
        String source = Files.readString(file, StandardCharsets.UTF_8);

        int override = source.indexOf("public boolean isFoil(ItemStack stack)");
        assertTrue(override > 0, "The isFoil override is gone from " + relativePath);
        int end = source.indexOf("\n    }", override);
        assertTrue(end > override, "Could not find the end of isFoil in " + relativePath);

        // Back up over the annotation and the javadoc, so the reason a weapon glints is inside the window.
        int start = source.lastIndexOf("/**", override);
        int previousMethodEnd = source.lastIndexOf("\n    }", override);
        if (start < previousMethodEnd) {
            start = previousMethodEnd;
        }
        return source.substring(Math.max(start, 0), end);
    }
}
