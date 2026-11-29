package com.ember.duality.keybind;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.network.EquinoxSlashPacket;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.StateSwitchPacket;
import com.ember.duality.network.ThresholdRitualPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class KeybindHandler {

    private static int tabHoldTicks = 0;
    private static boolean tabFired = false;

    private static int ritualHoldTicks = 0;
    private static boolean ritualFired = false;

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

        // The Threshold ritual - hold for one second, the same deliberate gesture as the state
        // switch: manifesting the Arbiter's arena is a world-shaping act, not a misclick. The
        // packet re-checks the Relic server-side; this gate only saves the round trip.
        boolean ritualDown = ModKeybinds.THRESHOLD_RITUAL.isDown();
        if (ritualDown) {
            if (!ritualFired) {
                ritualHoldTicks++;
                if (ritualHoldTicks >= 20) {
                    ritualFired = true;
                    mc.player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
                        if (data.hasRelicEquipped()) {
                            ModNetwork.CHANNEL.sendToServer(new ThresholdRitualPacket());
                        }
                    });
                }
            }
        } else {
            ritualHoldTicks = 0;
            ritualFired = false;
        }

        // Open Living Codex GUI
        while (ModKeybinds.OPEN_CODEX.consumeClick()) {
            mc.setScreen(new com.ember.duality.client.gui.CodexScreen());
        }
    }
}
