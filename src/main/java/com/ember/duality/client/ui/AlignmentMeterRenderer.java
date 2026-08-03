package com.ember.duality.client.ui;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.PlayerAlignmentData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Compact alignment + dominance indicator above the hotbar.
 * Hides during GUI screens.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class AlignmentMeterRenderer {

    private static boolean visible = true;

    private AlignmentMeterRenderer() {}
    public static void setVisible(boolean v) { visible = v; }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        // Disabled: BalanceGaugeHudOverlay handles single top-center Balance Gauge rendering.
    }
}
