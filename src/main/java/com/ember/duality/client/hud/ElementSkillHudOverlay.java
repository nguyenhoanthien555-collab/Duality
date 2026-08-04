package com.ember.duality.client.hud;

import com.ember.duality.Duality;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.client.ClientSkillData;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Modern Vanilla CSS-inspired HUD overlay rendering Skill Icons, Cooldown Overlays, Mana Bar, and Ultimate Energy Gauge.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ElementSkillHudOverlay {

    private ElementSkillHudOverlay() {}

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.HUD)) {
            GuiGraphics g = event.getGuiGraphics();
            int screenWidth = mc.getWindow().getGuiScaledWidth();
            int screenHeight = mc.getWindow().getGuiScaledHeight();

            int baseX = screenWidth / 2 - 91;
            int baseY = screenHeight - 22 - 20;

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            // Render Mana Bar
            double currentMana = ClientSkillData.getCurrentMana();
            double maxMana = ClientSkillData.getMaxMana();
            int manaWidth = (int) ((currentMana / maxMana) * 182);

            g.fill(baseX, baseY, baseX + 182, baseY + 4, 0xAA000000); // Background
            g.fill(baseX, baseY, baseX + manaWidth, baseY + 4, 0xFF00AAFF); // Cyan Mana

            // Render Ultimate Energy Gauge
            double energy = ClientSkillData.getUltimateEnergy();
            int energyWidth = (int) ((energy / 100.0) * 182);
            g.fill(baseX, baseY + 5, baseX + 182, baseY + 8, 0xAA000000);
            g.fill(baseX, baseY + 5, baseX + energyWidth, baseY + 8, 0xFFFFAA00); // Gold Energy

            // Skill Slot Indicators (Z, X, C, V, R)
            String[] keyLabels = {"Z", "X", "C", "V", "R"};
            for (int i = 0; i < 5; i++) {
                int slotX = baseX + (i * 36) + 4;
                int slotY = baseY - 18;

                int color = (i == 4 && energy < 100.0) ? 0x88FF0000 : 0xFFFFFFFF;
                g.fill(slotX, slotY, slotX + 16, slotY + 16, 0x66000000);
                g.drawString(mc.font, keyLabels[i], slotX + 4, slotY + 4, color, false);
            }

            RenderSystem.disableBlend();
        }
    }
}
