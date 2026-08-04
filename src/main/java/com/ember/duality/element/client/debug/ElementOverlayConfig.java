package com.ember.duality.element.client.debug;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Client-side configuration spec for the Element Framework debug HUD overlay.
 */
public final class ElementOverlayConfig {

    public static ForgeConfigSpec.BooleanValue enableDebugOverlay;
    public static ForgeConfigSpec.DoubleValue overlayScale;
    public static ForgeConfigSpec.DoubleValue overlayOpacity;
    public static ForgeConfigSpec.BooleanValue showProfiler;
    public static ForgeConfigSpec.BooleanValue showTracing;
    public static ForgeConfigSpec.BooleanValue showNetwork;
    public static ForgeConfigSpec.BooleanValue showAI;

    private ElementOverlayConfig() {}

    public static void register(ForgeConfigSpec.Builder builder) {
        builder.push("client_debug_overlay");
        enableDebugOverlay = builder.define("enable_debug_overlay", true);
        overlayScale = builder.defineInRange("overlay_scale", 1.0, 0.5, 2.0);
        overlayOpacity = builder.defineInRange("overlay_opacity", 0.8, 0.1, 1.0);
        showProfiler = builder.define("show_profiler", true);
        showTracing = builder.define("show_tracing", true);
        showNetwork = builder.define("show_network", true);
        showAI = builder.define("show_ai", true);
        builder.pop();
    }
}
