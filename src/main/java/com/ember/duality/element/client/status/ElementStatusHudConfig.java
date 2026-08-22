package com.ember.duality.element.client.status;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Client-side configuration for the element status widget.
 *
 * <p>Separate from {@code ElementOverlayConfig}, which governs the developer debug overlay. That one is gated
 * behind debug mode and prints internals; this one is a player-facing HUD element and has to be independently
 * switchable — a player who wants to see their auras should not have to turn on the trace dump to get them.
 */
public final class ElementStatusHudConfig {

    public static ForgeConfigSpec.BooleanValue enableStatusHud;
    public static ForgeConfigSpec.BooleanValue showTargetStatus;
    public static ForgeConfigSpec.BooleanValue showStacks;
    public static ForgeConfigSpec.DoubleValue backgroundOpacity;
    public static ForgeConfigSpec.IntValue maxRows;

    private ElementStatusHudConfig() {}

    public static void register(ForgeConfigSpec.Builder builder) {
        builder.push("element_status_hud");
        enableStatusHud = builder
                .comment("Show your own active elemental auras on the HUD, beneath vanilla's potion icons.",
                        "This is a widget of Duality's own; no MobEffect is registered or applied, so real",
                        "potion effects are never touched.")
                .define("enable_status_hud", true);
        showTargetStatus = builder
                .comment("Also show the auras of whatever living entity is under the crosshair.")
                .define("show_target_status", true);
        showStacks = builder
                .comment("Append a stack count to rows whose element stacks. Off keeps the readout narrower.")
                .define("show_stacks", true);
        backgroundOpacity = builder
                .comment("Opacity of the panel behind the rows. 0.0 draws the text with no panel at all.")
                .defineInRange("background_opacity", 0.5, 0.0, 1.0);
        maxRows = builder
                .comment("Most rows drawn per readout. The affliction cap is 9, so 9 shows everything a",
                        "single entity can carry.")
                .defineInRange("max_rows", 9, 1, 32);
        builder.pop();
    }
}
