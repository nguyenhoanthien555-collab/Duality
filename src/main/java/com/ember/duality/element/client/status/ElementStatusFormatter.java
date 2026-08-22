package com.ember.duality.element.client.status;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Everything the element status widget decides, with no Minecraft rendering involved.
 *
 * <p>Section D of the combat pass asks for a potion-style readout — icon, name, level, remaining duration —
 * that does not corrupt real potion effects. The "does not corrupt" part is settled by construction: nothing
 * in this package registers a {@code MobEffect} or applies a {@code MobEffectInstance}. Duality's auras are
 * not potion effects and are not smuggled in as potion effects; they are drawn beside vanilla's, from the
 * element store, in a widget of their own.
 *
 * <p>What is left is where to draw it and what the text says, and both are here rather than in the renderer
 * so they can be asserted without a screen. The layout half matters more than it looks: the widget shares the
 * top-right corner with vanilla's effect icons, so getting the offset wrong means drawing on top of the
 * player's potion HUD — which is the one outcome section D names.
 */
public final class ElementStatusFormatter {

    private ElementStatusFormatter() {}

    /**
     * Vertical pitch of one row of vanilla effect icons, and the top inset of the first row.
     *
     * <p>Both mirror {@code Gui.renderEffects}, which insets by 1 and advances 26 for the second row. They
     * are named here so that the reason for the numbers survives, and so a vanilla layout change has one
     * place to be corrected rather than being buried in a rendering expression.
     */
    public static final int VANILLA_EFFECT_ROW_HEIGHT = 26;
    public static final int VANILLA_EFFECT_TOP_INSET = 1;

    /** Height of one Duality status row, and the gap left between the widget and vanilla's icons. */
    public static final int ROW_HEIGHT = 11;
    public static final int GAP_BELOW_VANILLA_EFFECTS = 4;

    /**
     * How many rows of icons vanilla is occupying at the top right.
     *
     * <p>Vanilla splits its effect icons into two rows — beneficial on the first, everything else on the
     * second — and only draws a row it has something to put in. Asking the question this way, rather than
     * counting effects, is what makes the answer stable: eight beneficial effects still occupy one row.
     */
    public static int vanillaEffectRows(boolean anyBeneficial, boolean anyNonBeneficial) {
        int rows = 0;
        if (anyBeneficial) rows++;
        if (anyNonBeneficial) rows++;
        return rows;
    }

    /**
     * The y the widget starts at, given how many rows of vanilla icons are above it.
     *
     * <p>Below vanilla rather than beside it. Beside would collide the moment a player has several effects,
     * and vanilla grows leftward along the same row it already owns.
     */
    public static int topOffset(int vanillaEffectRows) {
        int rows = Math.max(0, vanillaEffectRows);
        if (rows == 0) {
            return VANILLA_EFFECT_TOP_INSET + GAP_BELOW_VANILLA_EFFECTS;
        }
        return VANILLA_EFFECT_TOP_INSET + rows * VANILLA_EFFECT_ROW_HEIGHT + GAP_BELOW_VANILLA_EFFECTS;
    }

    /**
     * An intensity as the numeral a player expects to read after an effect's name.
     *
     * <p>Vanilla stops at IV because no vanilla effect goes higher. Duality's ceiling is 10 and a Masterwork
     * charm can reach it, so the ladder is carried all the way rather than truncated — an aura at 7 that
     * displays as "IV" is a readout that lies about the thing section G asks players to feel.
     */
    @Nonnull
    public static String romanNumeral(int intensity) {
        if (intensity <= 0) {
            return "";
        }
        if (intensity > 20) {
            return Integer.toString(intensity);
        }
        String[] tens = {"", "X", "XX"};
        String[] ones = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};
        return tens[intensity / 10] + ones[intensity % 10];
    }

    /**
     * Remaining duration as {@code M:SS}, the shape vanilla's effect HUD uses.
     *
     * <p>Rounded up, so an aura with any time left never reads {@code 0:00}. Reading zero while the aura is
     * still reacting is the kind of small dishonesty that makes a player distrust the whole widget.
     */
    @Nonnull
    public static String formatDuration(int remainingTicks) {
        if (remainingTicks <= 0) {
            return "0:00";
        }
        int seconds = (remainingTicks + 19) / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    /** The full label for one row: the element's name followed by its level, when it has one above I. */
    @Nonnull
    public static String label(@Nonnull String elementName, int intensity) {
        String numeral = romanNumeral(intensity);
        return numeral.isEmpty() || intensity <= 1 ? elementName : elementName + " " + numeral;
    }

    /** An element's colour, forced opaque so a definition that omitted an alpha channel is still visible. */
    public static int opaque(int argb) {
        return 0xFF000000 | (argb & 0x00FFFFFF);
    }

    /**
     * One aura as the widget shows it.
     *
     * @param element        which element, for identity and for the swatch
     * @param displayNameKey translation key from the element's definition
     * @param color          the definition's colour, used for the swatch and the label
     * @param intensity      the level, rendered as a numeral
     * @param stacks         stack count, shown only when an element actually stacks
     * @param remainingTicks what the countdown reads
     * @param priority       the definition's priority, which decides row order
     */
    public record Row(
            @Nonnull ResourceLocation element,
            @Nonnull String displayNameKey,
            int color,
            int intensity,
            int stacks,
            int remainingTicks,
            int priority
    ) {}

    /**
     * Rows in the order they are drawn: the element the mod considers most important first.
     *
     * <p>Ordered by the definition's own priority rather than by duration or by when it landed, because
     * priority is already the mod's answer to "which of these matters most" — it is what displacement uses
     * when an entity is at its affliction cap. A widget that ordered them differently would be teaching the
     * player a second, contradictory hierarchy.
     *
     * <p>Ties fall to the longer remaining duration and then to the element id, so the list never reshuffles
     * between frames on equal input.
     */
    @Nonnull
    public static List<Row> order(@Nonnull List<Row> rows) {
        List<Row> ordered = new ArrayList<>(rows);
        ordered.sort(Comparator
                .comparingInt(Row::priority).reversed()
                .thenComparing(Comparator.comparingInt(Row::remainingTicks).reversed())
                .thenComparing(row -> row.element().toString()));
        return ordered;
    }
}
