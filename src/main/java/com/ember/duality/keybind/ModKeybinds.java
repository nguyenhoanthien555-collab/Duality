package com.ember.duality.keybind;

import com.ember.duality.Duality;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModKeybinds {

    public static final String CATEGORY = "key.categories.duality";

    public static final KeyMapping SWITCH_STATE = new KeyMapping(
            "key.duality.switch_state",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_TAB,
            CATEGORY
    );

    public static final KeyMapping EQUINOX_SLASH = new KeyMapping(
            "key.duality.equinox_slash",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            CATEGORY
    );

    public static final KeyMapping OPEN_CODEX = new KeyMapping(
            "key.duality.open_codex",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            CATEGORY
    );

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(SWITCH_STATE);
        event.register(EQUINOX_SLASH);
        event.register(OPEN_CODEX);
    }
}
