package com.ember.duality.client.keybind;

import com.ember.duality.Duality;
import com.ember.duality.element.debug.ElementProfiler;
import com.ember.duality.element.skill.network.C2SCastSkillPacket;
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
 * Client keymapping system registering skill slot keys Z, X, C, V, R and sending client-to-server cast packets.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModKeybinds {

    public static final String CATEGORY = "key.categories.duality_skills";

    public static final KeyMapping KEY_SKILL_1 = new KeyMapping("key.duality.skill_1", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    public static final KeyMapping KEY_SKILL_2 = new KeyMapping("key.duality.skill_2", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    public static final KeyMapping KEY_SKILL_3 = new KeyMapping("key.duality.skill_3", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY);
    public static final KeyMapping KEY_SKILL_4 = new KeyMapping("key.duality.skill_4", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping KEY_ULTIMATE = new KeyMapping("key.duality.ultimate", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);

    private ModKeybinds() {}

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KEY_SKILL_1);
        event.register(KEY_SKILL_2);
        event.register(KEY_SKILL_3);
        event.register(KEY_SKILL_4);
        event.register(KEY_ULTIMATE);
        Duality.LOGGER.info("Registered Duality Elemental Skill Keybindings (Z, X, C, V, R).");
    }

    @Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class ClientKeyHandler {

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;

            try (var scope = ElementProfiler.profile(ElementProfiler.Operation.INPUT)) {
                if (KEY_SKILL_1.consumeClick()) {
                    ModNetwork.CHANNEL.sendToServer(new C2SCastSkillPacket(0, false, 0));
                } else if (KEY_SKILL_2.consumeClick()) {
                    ModNetwork.CHANNEL.sendToServer(new C2SCastSkillPacket(1, false, 0));
                } else if (KEY_SKILL_3.consumeClick()) {
                    ModNetwork.CHANNEL.sendToServer(new C2SCastSkillPacket(2, false, 0));
                } else if (KEY_SKILL_4.consumeClick()) {
                    ModNetwork.CHANNEL.sendToServer(new C2SCastSkillPacket(3, false, 0));
                } else if (KEY_ULTIMATE.consumeClick()) {
                    ModNetwork.CHANNEL.sendToServer(new C2SCastSkillPacket(4, false, 0));
                }
            }
        }
    }
}
