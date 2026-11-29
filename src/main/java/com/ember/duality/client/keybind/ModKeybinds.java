package com.ember.duality.client.keybind;

import com.ember.duality.Duality;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.network.C2SCastSkillPacket;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.network.ModNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Client keymapping system registering the Element Charm cast keys G and H and sending
 * client-to-server cast packets.
 *
 * <p>Element Charms are the only active elemental casting system. The legacy Vision slot keys
 * (Z, X, C, V, R) were retired in Sprint 3.0 and are no longer registered or dispatched.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModKeybinds {

    public static final String CATEGORY = "key.categories.duality_skills";

    // Element Charm slots. G casts Charm slot 0, H casts Charm slot 1.
    public static final KeyMapping KEY_CHARM_1 = new KeyMapping("key.duality.charm_slot_1", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    public static final KeyMapping KEY_CHARM_2 = new KeyMapping("key.duality.charm_slot_2", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    private ModKeybinds() {}

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KEY_CHARM_1);
        event.register(KEY_CHARM_2);
        Duality.LOGGER.info("Registered Duality Element Charm Keybindings (G, H).");
    }

    @Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class ClientKeyHandler {

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;

            try (var scope = ElementProfiler.profile(ElementProfiler.Operation.INPUT)) {
                if (KEY_CHARM_1.consumeClick()) {
                    ModNetwork.CHANNEL.sendToServer(
                            new C2SCastSkillPacket(PlayerSkillController.CHARM_SLOT_BASE, false, 0));
                } else if (KEY_CHARM_2.consumeClick()) {
                    ModNetwork.CHANNEL.sendToServer(
                            new C2SCastSkillPacket(PlayerSkillController.CHARM_SLOT_BASE + 1, false, 0));
                }
            }
        }
    }
}
