package com.ember.duality.client.gui;

import com.ember.duality.Duality;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The user-facing switch for {@link AlignmentInventoryOverlay}.
 *
 * <p>{@code alignment_overlay_enabled} always existed in the config and the renderer always respected
 * it, but nothing in the game ever flipped it — the only way to reach it was editing the TOML by hand.
 * This adds the missing control: a small ON/OFF button in the inventory, beside the panel it governs.
 *
 * <p>It flips the one existing config value and saves the spec — no second setting, no new state of any
 * kind. The effect is immediate because the overlay reads the value on every render, and permanent
 * because {@code ForgeConfigSpec.save()} writes the TOML the next launch reads.
 *
 * <p>The button is placed under the panel's column, to the left of the inventory GUI, so it cannot cover
 * a vanilla slot, a Curios slot or the player model, and it is skipped when the window is too narrow —
 * the same bail-out the panel itself uses. It stays put whether the panel is on or off: a toggle that
 * disappears with the thing it toggles could never turn it back on.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AlignmentOverlayToggle {

    /** Button geometry: wide enough for the localized "OFF" with padding, small enough to stay unobtrusive. */
    private static final int BUTTON_WIDTH = 32;
    private static final int BUTTON_HEIGHT = 14;
    private static final int GAP_FROM_GUI = 4;
    private static final int GAP_FROM_PANEL = 4;

    private AlignmentOverlayToggle() {}

    @SubscribeEvent
    public static void onInventoryInit(ScreenEvent.Init.Post event) {
        // InventoryScreen specifically, for the same reason the overlay filters to it: a chest or a
        // furnace must not grow an alignment toggle.
        if (!(event.getScreen() instanceof InventoryScreen screen)) return;

        // Right-aligned with the panel column, below the panel itself.
        int x = screen.getGuiLeft() - BUTTON_WIDTH - GAP_FROM_GUI;
        if (x < 0) return; // Too narrow to draw outside the GUI; skip rather than cover a slot.
        int y = screen.getGuiTop() + AlignmentInventoryOverlay.panelHeight() + GAP_FROM_PANEL;

        Button button = Button.builder(buttonMessage(), pressed -> {
            toggle();
            pressed.setMessage(buttonMessage());
        }).bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable("gui.duality.alignment.toggle.tooltip")))
                .build();
        event.addListener(button);
    }

    /**
     * The button's label: the state, and nothing else — the tooltip carries what the state means.
     */
    private static Component buttonMessage() {
        boolean on = com.ember.duality.registry.DualityConfig.showAlignmentOverlay();
        return Component.translatable(on ? "gui.duality.alignment.on" : "gui.duality.alignment.off");
    }

    /**
     * Flips {@code alignment_overlay_enabled} and persists it.
     *
     * <p>Refuses to touch the spec before it is loaded: {@code ConfigValue.set} throws on an unloaded
     * spec, and the fail-open getter answers {@code true} in that state, so a no-op here leaves the
     * panel on and the button honest about it. In a live game with an inventory open, the config has
     * long since loaded and this branch is unreachable.
     */
    private static void toggle() {
        var value = com.ember.duality.registry.DualityConfig.showAlignmentOverlay;
        if (value == null || !com.ember.duality.registry.DualityConfig.COMMON_SPEC.isLoaded()) return;
        value.set(!value.get());
        com.ember.duality.registry.DualityConfig.COMMON_SPEC.save();
    }
}
