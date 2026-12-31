package com.ember.duality.keybind;

import com.ember.duality.Duality;
import com.ember.duality.capability.DualityCapability;
import com.ember.duality.combat.dash.C2SPhantomDashPacket;
import com.ember.duality.combat.dash.PhantomDashMechanics;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.StateSwitchPacket;
import com.ember.duality.network.ThresholdRitualPacket;
import com.ember.duality.skilltree.AnimeBranchId;
import com.ember.duality.skilltree.AnimeCapstoneWheelBridge;
import com.ember.duality.skilltree.C2SSkillTreeActionPacket;
import com.ember.duality.skilltree.client.ClientSkillTreeState;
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
    private static boolean capstoneCastWasDown = false;

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        resetTransient();
        ClientSkillTreeState.clear();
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
            capstoneCastWasDown = false;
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

        // Unified Radial Skill Wheel (R) & Cast Skill (V):
        // Case A: Holding a SkillWheelProvider (e.g. Staff-Scythe) -> weapon skills + unlocked Anime Capstone.
        // Case B: NOT holding a SkillWheelProvider -> weapon skills strictly hidden; only unlocked Capstone.
        ItemStack main = mc.player.getMainHandItem();
        String capstoneBranchId = ClientSkillTreeState.getUnlockedCapstoneBranchId();
        boolean hasCapstone = !capstoneBranchId.isEmpty();

        if (main.getItem() instanceof SkillWheelProvider provider) {
            List<WeaponSkillEntry> weaponSkills = provider.getWheelSkills(main);
            String formKey = provider.getWheelFormKey(main);
            List<WeaponSkillEntry> wheelSkills =
                    AnimeCapstoneWheelBridge.resolveWheelSkills(weaponSkills, capstoneBranchId);
            if (wheelSkills.isEmpty()) {
                flushCastRelease();
                capstoneCastWasDown = false;
            } else {
                if (castSkillWasDown && !formKey.equals(activeCastFormKey)) {
                    flushCastRelease();
                }
                int selection = WeaponSkillSelection.getClientWithCapstone(formKey, weaponSkills.size(), hasCapstone);
                if (ModKeybinds.SKILL_WHEEL.isDown()) {
                    flushCastRelease();
                    capstoneCastWasDown = false;
                    int initialSlot = AnimeCapstoneWheelBridge.slotIndexForSelection(
                            selection, weaponSkills.size(), hasCapstone);
                    mc.setScreen(new WeaponSkillWheelScreen(
                            wheelSkills, formKey, initialSlot, weaponSkills.size(), false));
                    return;
                }

                // Cast selected skill (V): Anime Capstone if selected, otherwise existing weapon press/hold/release
                boolean vDown = ModKeybinds.CAST_WEAPON_SKILL.isDown();
                if (AnimeCapstoneWheelBridge.isCapstoneSelection(selection)) {
                    flushCastRelease();
                    handleCapstoneKeyInput(capstoneBranchId, vDown);
                } else {
                    capstoneCastWasDown = false;
                    int idx = WeaponSkillSelection.clampIndex(selection, weaponSkills.size());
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
            }
        } else {
            flushCastRelease();
            if (hasCapstone) {
                List<WeaponSkillEntry> standalone =
                        AnimeCapstoneWheelBridge.resolveWheelSkills(List.of(), capstoneBranchId);
                if (ModKeybinds.SKILL_WHEEL.isDown() && !standalone.isEmpty()) {
                    capstoneCastWasDown = false;
                    mc.setScreen(new WeaponSkillWheelScreen(
                            standalone, AnimeCapstoneWheelBridge.STANDALONE_CAPSTONE_FORM_KEY, 0, 0, true));
                    return;
                }
                boolean vDown = ModKeybinds.CAST_WEAPON_SKILL.isDown();
                handleCapstoneKeyInput(capstoneBranchId, vDown);
            } else {
                capstoneCastWasDown = false;
            }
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

        // Toji-style Phantom Flash Dash (Left Alt) — live 8-directional WASD from mc.options with look fallback
        while (ModKeybinds.DODGE_DASH.consumeClick()) {
            float forwardImpulse = (mc.options.keyUp.isDown() ? 1.0f : 0.0f)
                    - (mc.options.keyDown.isDown() ? 1.0f : 0.0f);
            float leftImpulse = (mc.options.keyLeft.isDown() ? 1.0f : 0.0f)
                    - (mc.options.keyRight.isDown() ? 1.0f : 0.0f);
            double[] dir = PhantomDashMechanics.computeWorldDirection(
                    forwardImpulse, leftImpulse, mc.player.getYRot());
            ModNetwork.CHANNEL.sendToServer(new C2SPhantomDashPacket(dir[0], dir[1]));
        }

        // Open Living Codex GUI
        while (ModKeybinds.OPEN_CODEX.consumeClick()) {
            mc.setScreen(new com.ember.duality.client.gui.CodexScreen());
        }
    }

    private static void handleCapstoneKeyInput(String capstoneBranchId, boolean vDown) {
        AnimeBranchId branch = AnimeBranchId.byId(capstoneBranchId);
        if (branch == null) {
            capstoneCastWasDown = false;
            return;
        }
        if (branch.castMode() == AnimeBranchId.CastMode.TOGGLE_DRAIN) {
            if (vDown && !capstoneCastWasDown) {
                capstoneCastWasDown = true;
                if (ClientSkillTreeState.isToggleActive() || ClientSkillTreeState.getUltimateCooldownTicks() <= 0) {
                    ModNetwork.CHANNEL.sendToServer(new C2SSkillTreeActionPacket(
                            C2SSkillTreeActionPacket.ACTION_CAPSTONE_TOGGLE, capstoneBranchId, 0));
                }
            } else if (!vDown) {
                capstoneCastWasDown = false;
            }
        } else {
            // INSTANT mode: single press V fires the full-strength Capstone skill immediately
            if (vDown && !capstoneCastWasDown) {
                capstoneCastWasDown = true;
                if (ClientSkillTreeState.getUltimateCooldownTicks() <= 0) {
                    ModNetwork.CHANNEL.sendToServer(C2SSkillTreeActionPacket.castCapstone());
                }
            } else if (!vDown) {
                capstoneCastWasDown = false;
            }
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
        capstoneCastWasDown = false;
    }
}
