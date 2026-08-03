package com.ember.duality.client;

import com.ember.duality.Duality;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-side bootstrap for all Duality client systems.
 *
 * Registered on the Forge EVENT_BUS for Dist.CLIENT only.
 * Initializes:
 * - ClientEventRouter (auto via @Mod.EventBusSubscriber)
 * - ClientScheduler (auto via @Mod.EventBusSubscriber)
 * - RendererManager (init on first tick)
 * - DefaultProfiles (auto via @Mod.EventBusSubscriber, MOD bus)
 * - ClientRenderContext capture (per-frame)
 * - HUD overlay registration hooks
 * - Performance monitoring (FPS-based VFX toggling)
 * - Resource reload handling
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ClientBootstrap {

    private static boolean initialized;
    private static ClientRenderContext lastContext;

    private ClientBootstrap() {}

    // ===== INITIALIZATION =====

    private static void ensureInitialized() {
        if (initialized) return;
        initialized = true;

        // Apply config-driven debug tools
        if (com.ember.duality.registry.DualityConfig.debugProfilingEnabled.get()) {
            com.ember.duality.util.DebugProfiler.setEnabled(true);
        }
        if (com.ember.duality.registry.DualityConfig.syncValidationEnabled.get()) {
            com.ember.duality.util.SyncValidator.setEnabled(true);
        }

        RendererManager.initRenderers();

        // Run system diagnostics in debug mode
        if (com.ember.duality.registry.DualityConfig.debugProfilingEnabled.get()) {
            com.ember.duality.util.SystemDiagnostics.run();
        }

        Duality.LOGGER.info("Duality Client Bootstrap initialized");
        Duality.LOGGER.info("  Sound:    {}", ClientRenderAPI.isSoundEnabled() ? "ON" : "OFF");
        Duality.LOGGER.info("  VFX:      {}", ClientRenderAPI.isVFXEnabled() ? "ON" : "OFF");
        Duality.LOGGER.info("  UI:       {}", ClientRenderAPI.isUIEnabled() ? "ON" : "OFF");
        Duality.LOGGER.info("  Renderers: {}", RendererManager.areRenderersActive() ? "ACTIVE" : "STOPPED");
    }

    // ===== PER-FRAME CONTEXT =====

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        lastContext = ClientRenderContext.capture();
    }

    public static ClientRenderContext getLastContext() {
        return lastContext;
    }

    // ===== CLIENT TICK =====

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        ensureInitialized();

        // Performance budgeting: disable VFX at very low FPS, re-enable when recovered
        Minecraft mc = Minecraft.getInstance();
        int fps = mc.getFps();
        if (fps < ClientRenderAPI.getMinFps()) {
            if (ClientRenderAPI.isVFXEnabled()) {
                ClientRenderAPI.setVFXEnabled(false);
                Duality.LOGGER.debug("ClientBootstrap: VFX disabled (FPS={})", fps);
            }
        } else if (!ClientRenderAPI.isVFXEnabled() && fps > ClientRenderAPI.getMinFps() + 5) {
            ClientRenderAPI.setVFXEnabled(true);
            Duality.LOGGER.debug("ClientBootstrap: VFX re-enabled (FPS={})", fps);
        }
    }

    // ===== HUD OVERLAY REGISTRATION =====

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        // Future: register Duality HUD overlays
        Duality.LOGGER.debug("ClientBootstrap: HUD overlay registration");
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) {
            // Future: render custom HUD elements after vanilla hotbar
        }
    }
}
