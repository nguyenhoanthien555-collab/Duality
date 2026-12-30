package com.ember.duality.client.gui;

import com.ember.duality.Duality;
import com.ember.duality.alignment.Affinity;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.AlignmentStance;
import com.ember.duality.alignment.PlayerAlignmentData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The three ledgers and the current stance, drawn beside the inventory.
 *
 * <p>Answers the two questions a player has when they open their inventory and find an item refusing them:
 * which way is my build leaning, and how far along each ladder am I. Both are already on the client — the
 * server syncs the ledger totals every poll and {@code ClientPacketHandler} derives the stance from them —
 * so this adds no packet and no new state. It only draws what is there.
 *
 * <p>Placed to the left of the inventory panel rather than inside it, and rendered on
 * {@link ScreenEvent.Render.Post} so nothing this mod draws can cover a slot, a recipe-book button or the
 * player model. If the window is too narrow for the panel to fit outside the GUI, the overlay is skipped
 * entirely rather than drawn over the inventory.
 *
 * <p>Filtered to {@link InventoryScreen} specifically, not to {@code AbstractContainerScreen}: a chest, a
 * furnace, and every other container would otherwise get the panel too, which is not what pressing E means.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AlignmentInventoryOverlay {

    /** Panel geometry. Wide enough for "Legendary 24" at the default GUI scale. */
    private static final int PANEL_WIDTH = 92;
    private static final int PADDING = 5;
    private static final int LINE = 10;
    private static final int GAP_FROM_GUI = 4;

    /** Bar geometry. The bar spans the MYTHIC requirement, so a full bar means every rung is cleared. */
    private static final int BAR_WIDTH = PANEL_WIDTH - PADDING * 2;
    private static final int BAR_HEIGHT = 3;
    private static final int BAR_MAX = 32;

    private static final int PANEL_BG = 0xD0100010;
    private static final int PANEL_BORDER = 0x50FFFFFF;
    private static final int BAR_TRACK = 0x40000000;
    private static final int RUNG_TICK = 0x60FFFFFF;
    private static final int LABEL = 0xFFA0A0A0;

    /** Design Bible 13: Gold for Light, Purple for Dark, White/Gold for Balance. */
    private static final int LIGHT_COLOUR = 0xFFFFD700;
    private static final int DARK_COLOUR = 0xFFAA55FF;
    private static final int BALANCE_COLOUR = 0xFFE8E8E8;
    private static final int INERT_COLOUR = 0xFF585858;

    private AlignmentInventoryOverlay() {}

    @SubscribeEvent
    public static void onInventoryRendered(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) return;

        // The user-controlled display toggle, default on so the panel's presence is unchanged.
        // Disabled means this overlay stops rendering — nothing else, and nothing gameplay-side.
        if (!com.ember.duality.registry.DualityConfig.showAlignmentOverlay()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (screen.getRecipeBookComponent().isVisible()) return;

        int x = screen.getGuiLeft() - PANEL_WIDTH - GAP_FROM_GUI;
        if (x < 0) return; // Too narrow to draw outside the GUI; skip rather than cover a slot.

        AlignmentStance stance = AlignmentManager.getStance(mc.player.getUUID());
        PlayerAlignmentData data = AlignmentManager.get(mc.player.getUUID());

        draw(event.getGuiGraphics(), mc, x, screen.getGuiTop(), stance, data);
    }

    /**
     * Renders the panel.
     *
     * <p>Package-private and taking every input explicitly so the layout arithmetic is reachable from a test
     * without a live screen — see {@link #panelHeight()} and {@link #barFill(int)}.
     */
    private static void draw(GuiGraphics g, Minecraft mc, int x, int y,
                             AlignmentStance stance, PlayerAlignmentData data) {
        int height = panelHeight();
        g.fill(x, y, x + PANEL_WIDTH, y + height, PANEL_BG);
        g.renderOutline(x, y, PANEL_WIDTH, height, PANEL_BORDER);

        int textX = x + PADDING;
        int cursor = y + PADDING;

        g.drawString(mc.font, Component.translatable("gui.duality.alignment.title"),
                textX, cursor, 0xFFFFFFFF, false);
        cursor += LINE + 2;

        g.drawString(mc.font, Component.translatable("gui.duality.alignment.stance",
                        Component.translatable(stance.langKey()).withStyle(stanceFormat(stance))),
                textX, cursor, LABEL, false);
        cursor += LINE + 3;

        // One row per ledger, each with its own bar. A pole that is inert under the current stance is
        // drawn grey and nothing else — suppression is a state of the stance, not a stat, and the
        // actionable version already lives where the player can act on it: the per-item tooltip line
        // saying the item is incompatible with their stance. The row used to add a caption reading
        // "inert" under the bar, which read as a fifth ledger value.
        cursor = row(g, mc, textX, cursor, Affinity.LIGHT, data.getLightScore(), LIGHT_COLOUR, stance);
        cursor = row(g, mc, textX, cursor, Affinity.DARK, data.getDarkScore(), DARK_COLOUR, stance);
        cursor = row(g, mc, textX, cursor, Affinity.BALANCED, data.getBalanceScore(), BALANCE_COLOUR, stance);

        // Strain, the figure the HUD gauge also reads. Kept last because it is informational, not a gate.
        g.drawString(mc.font, Component.translatable("gui.duality.alignment.strain", data.getEffectiveDiff()),
                textX, cursor, LABEL, false);
    }

    /**
     * One ledger row: name, total, and a bar with tick marks at the rarity rungs.
     *
     * @return the y cursor for the next row
     */
    private static int row(GuiGraphics g, Minecraft mc, int x, int y, Affinity affinity, int score,
                           int colour, AlignmentStance stance) {
        boolean inert = affinity.isSuppressedBy(stance);
        int shown = inert ? INERT_COLOUR : colour;

        Component name = Component.translatable("alignment.duality.affinity." + affinity.token());
        g.drawString(mc.font, name, x, y, shown, false);

        String total = String.valueOf(score);
        int totalX = x + BAR_WIDTH - mc.font.width(total);
        g.drawString(mc.font, total, totalX, y, shown, false);

        int barY = y + LINE;
        g.fill(x, barY, x + BAR_WIDTH, barY + BAR_HEIGHT, BAR_TRACK);
        int fill = barFill(score);
        if (fill > 0) {
            g.fill(x, barY, x + fill, barY + BAR_HEIGHT, shown);
        }

        // Rungs at 8 / 16 / 24, so the bar reads as progress toward a specific rarity rather than as a
        // meaningless fraction. The 32 rung is the bar's own end and needs no tick.
        for (int rung : new int[]{8, 16, 24}) {
            int tickX = x + barFill(rung);
            g.fill(tickX, barY, tickX + 1, barY + BAR_HEIGHT, RUNG_TICK);
        }

        // Every row is the same height now: the inert "caption" is gone, so an inert pole costs
        // its colour and nothing else. Row height stays uniform so the fixed panel height never
        // over- or under-shoots the rows it contains.
        return y + LINE + BAR_HEIGHT + 4;
    }

    /**
     * How many pixels of bar a score fills, clamped to the bar.
     *
     * <p>Scaled to the MYTHIC requirement rather than to the largest score seen, so the bar does not rescale
     * itself as the player progresses — a rung stays at the same pixel from the first artifact to the last.
     */
    static int barFill(int score) {
        if (score <= 0) return 0;
        return Math.min(BAR_WIDTH, score * BAR_WIDTH / BAR_MAX);
    }

    /**
     * The panel's height.
     *
     * <p>Deliberately not recomputed from the rows: the panel is drawn to a fixed height so its background
     * does not jump when a stance change dims a pole. With the inert caption gone, every row is
     * {@code LINE + BAR_HEIGHT + 4} tall and this is exact rather than worst-case.
     */
    static int panelHeight() {
        int rows = 3 * (LINE + BAR_HEIGHT + 4);
        return PADDING * 2 + LINE + 2 + LINE + 3 + rows + LINE;
    }

    private static ChatFormatting stanceFormat(AlignmentStance stance) {
        return switch (stance) {
            case LIGHT -> ChatFormatting.GOLD;
            case DARK -> ChatFormatting.LIGHT_PURPLE;
            case BALANCE -> ChatFormatting.WHITE;
            case CONTESTED -> ChatFormatting.RED;
        };
    }
}
