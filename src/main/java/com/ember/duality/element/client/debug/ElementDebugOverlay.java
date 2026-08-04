package com.ember.duality.element.client.debug;

import com.ember.duality.Duality;
import com.ember.duality.element.debug.ElementDebugManager;
import com.ember.duality.element.debug.ElementDebugOverlayData;
import com.ember.duality.element.debug.ElementExecutionTrace;
import com.ember.duality.element.debug.ElementTraceContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.List;

/**
 * Client-side Forge IGuiOverlay renderer drawing realtime element system debug snapshots for targeted entities.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ElementDebugOverlay implements IGuiOverlay {

    public static final ElementDebugOverlay INSTANCE = new ElementDebugOverlay();

    private ElementDebugOverlay() {}

    @SubscribeEvent
    public static void onRegisterOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "element_debug_overlay", INSTANCE);
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();

        // Condition 1: Must be enabled in client config
        if (ElementOverlayConfig.enableDebugOverlay == null || !ElementOverlayConfig.enableDebugOverlay.get()) {
            return;
        }

        // Condition 2: Debug mode must be enabled globally or locally
        if (!ElementDebugManager.isDebugModeEnabled()) {
            return;
        }

        // Condition 3: Must NOT render in screens, menus, or while chat is open
        if (mc.screen != null) {
            return;
        }

        // Condition 4: Must have a valid targeted LivingEntity under crosshair
        Entity crosshairTarget = mc.crosshairPickEntity;
        if (!(crosshairTarget instanceof LivingEntity target) || !target.isAlive()) {
            return;
        }

        // Fetch live snapshot & traces
        ElementDebugOverlayData data = ElementDebugManager.createOverlayData(target);

        ElementTraceContext traceCtx = ElementDebugManager.getTraceContext(target.getUUID());
        List<ElementExecutionTrace> traces = traceCtx != null ? traceCtx.getEntries() : Collections.emptyList();

        // Render developer overlay
        ElementOverlayRenderer.render(guiGraphics, target, data, traces);
    }
}
