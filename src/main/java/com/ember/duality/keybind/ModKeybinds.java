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

    /**
     * Hold for one second to flip Holy/Unholy — see {@code KeybindHandler}.
     *
     * <p>Defaulted to TAB, which is vanilla's {@code key.playerlist}. Both are hold gestures and
     * {@code KeybindHandler} reads {@code isDown()} rather than consuming the click, so the two fired
     * together: holding TAB to read the scoreboard in multiplayer switched the player's alignment state
     * after 20 ticks, with no way to see the scoreboard without switching. V is unbound in vanilla and is
     * one of the keys this mod itself freed when the Sprint 3.0 skill binds (Z, X, C, V, R) were retired.
     * Anyone who had already rebound this keeps their choice: options.txt stores binds by mapping name.
     */
    public static final KeyMapping SWITCH_STATE = new KeyMapping(
            "key.duality.switch_state",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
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
