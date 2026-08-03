package com.ember.duality.keybind;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.network.EquinoxSlashPacket;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.StateSwitchPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class KeybindHandler {

    private static int tabHoldTicks = 0;
    private static boolean tabFired = false;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Don't process keybinds while a GUI is open
        if (mc.screen != null) return;

        boolean tabDown = ModKeybinds.SWITCH_STATE.isDown();

        if (tabDown) {
            if (!tabFired) {
                tabHoldTicks++;
                if (tabHoldTicks >= 20) {
                    tabFired = true;
                    mc.player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                        if (data.hasRelicEquipped()) {
                            ModNetwork.CHANNEL.sendToServer(new StateSwitchPacket());
                        }
                    });
                }
            }
        } else {
            tabHoldTicks = 0;
            tabFired = false;
        }

        // Equinox Slash - press once
        while (ModKeybinds.EQUINOX_SLASH.consumeClick()) {
            mc.player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                if (data.hasRelicEquipped()) {
                    ModNetwork.CHANNEL.sendToServer(new EquinoxSlashPacket());
                }
            });
        }

        // Open Living Codex GUI
        while (ModKeybinds.OPEN_CODEX.consumeClick()) {
            mc.setScreen(new com.ember.duality.client.gui.CodexScreen());
        }
    }
}
