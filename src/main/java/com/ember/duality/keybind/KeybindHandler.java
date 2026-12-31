package com.ember.duality.keybind;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.StateSwitchPacket;
import com.ember.duality.network.ThresholdRitualPacket;
import com.ember.duality.weapon.skill.C2SWeaponSkillPacket;
import com.ember.duality.weapon.skill.SkillWheelProvider;
import com.ember.duality.weapon.skill.WeaponSkillEntry;
import com.ember.duality.weapon.skill.WeaponSkillSelection;
import com.ember.duality.weapon.skill.client.WeaponSkillWheelScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class KeybindHandler {

    private static int tabHoldTicks = 0;
    private static boolean tabFired = false;

    private static int ritualHoldTicks = 0;
    private static boolean ritualFired = false;

    private static boolean castSkillWasDown = false;
    private static int castSkillHeldTicks = 0;
    private static int activeCastIndex = 0;
    private static String activeCastFormKey = "";

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        resetTransient();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            resetTransient();
            return;
        }

        // Don't process keybinds while a GUI is open (wheel screen handles R release itself)
        if (mc.screen != null) {
            tabHoldTicks = 0;
            tabFired = false;
            ritualHoldTicks = 0;
            ritualFired = false;
            flushCastRelease();
            return;
        }

        // Switch Holy/Unholy state (hold TAB for 1 second)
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

        // Radial Weapon Skill Wheel (hold R -> hover -> release R to select)
        ItemStack main = mc.player.getMainHandItem();
        if (main.getItem() instanceof SkillWheelProvider provider) {
            List<WeaponSkillEntry> skills = provider.getWheelSkills(main);
            String formKey = provider.getWheelFormKey(main);
            if (skills.isEmpty()) {
                flushCastRelease();
            } else {
                if (castSkillWasDown && !formKey.equals(activeCastFormKey)) {
                    flushCastRelease();
                }
                if (ModKeybinds.SKILL_WHEEL.isDown()) {
                    flushCastRelease();
                    int current = WeaponSkillSelection.getClient(formKey, skills.size());
                    mc.setScreen(new WeaponSkillWheelScreen(skills, formKey, current));
                    return;
                }

                // Cast selected weapon skill (V press / hold / release)
                boolean vDown = ModKeybinds.CAST_WEAPON_SKILL.isDown();
                int idx = WeaponSkillSelection.getClient(formKey, skills.size());
                if (vDown && !castSkillWasDown) {
                    castSkillWasDown = true;
                    castSkillHeldTicks = 0;
                    activeCastIndex = idx;
                    activeCastFormKey = formKey;
                    ModNetwork.CHANNEL.sendToServer(new C2SWeaponSkillPacket(
                            C2SWeaponSkillPacket.ACTION_PRESS, activeCastIndex, 0));
                } else if (vDown) {
                    castSkillHeldTicks++;
                } else if (castSkillWasDown) {
                    flushCastRelease();
                }
            }
        } else {
            flushCastRelease();
        }

        // The Threshold ritual - hold B for one second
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

    private static void flushCastRelease() {
        if (!castSkillWasDown) return;
        ModNetwork.CHANNEL.sendToServer(new C2SWeaponSkillPacket(
                C2SWeaponSkillPacket.ACTION_RELEASE, activeCastIndex, castSkillHeldTicks));
        castSkillWasDown = false;
        castSkillHeldTicks = 0;
        activeCastFormKey = "";
    }

    private static void resetTransient() {
        tabHoldTicks = 0;
        tabFired = false;
        ritualHoldTicks = 0;
        ritualFired = false;
        castSkillWasDown = false;
        castSkillHeldTicks = 0;
        activeCastFormKey = "";
    }
}
