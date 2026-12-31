package com.ember.duality.keybind;

import com.ember.duality.Duality;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModKeybinds {

    public static final String CATEGORY = "key.categories.duality";

    /**
     * Hold for one second to flip Holy/Unholy for The Call of God — explicitly bound to TAB per v4.5.0 spec
     * so {@code V} is freed for casting the weapon skill selected on the {@code R} radial Skill Wheel.
     */
    public static final KeyMapping SWITCH_STATE = new KeyMapping(
            "key.duality.switch_state",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_TAB,
            CATEGORY
    );

    /** Hold to open the radial Weapon Skill Wheel, hover to highlight, release to equip. */
    public static final KeyMapping SKILL_WHEEL = new KeyMapping(
            "key.duality.skill_wheel",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            CATEGORY
    );

    /** Tap or hold to cast the weapon skill currently selected on the Skill Wheel. */
    public static final KeyMapping CAST_WEAPON_SKILL = new KeyMapping(
            "key.duality.cast_weapon_skill",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            CATEGORY
    );

    /** Tap Left Alt to perform a Toji-style Phantom Flash Dash along the 8-directional WASD impulse. */
    public static final KeyMapping DODGE_DASH = new KeyMapping(
            "key.duality.dodge_dash",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            CATEGORY
    );

    public static final KeyMapping OPEN_CODEX = new KeyMapping(
            "key.duality.open_codex",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            CATEGORY
    );

    /**
     * Hold for one second to open the Threshold — see {@code KeybindHandler}.
     *
     * <p>The production manifest verb (doc 09 §5.1): a wielder of The Call of God channels the
     * Relic where they stand, and the Threshold materializes around them. Like the state switch
     * this is a hold gesture read with {@code isDown()}, so it cannot collide with a click; B is
     * unbound in vanilla and unclaimed by this mod. The Relic gate is server-side —
     * {@code ThresholdRitualPacket} re-checks the capability, so the bind only expresses intent.
     */
    public static final KeyMapping THRESHOLD_RITUAL = new KeyMapping(
            "key.duality.threshold_ritual",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            CATEGORY
    );

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(SWITCH_STATE);
        event.register(SKILL_WHEEL);
        event.register(CAST_WEAPON_SKILL);
        event.register(DODGE_DASH);
        event.register(OPEN_CODEX);
        event.register(THRESHOLD_RITUAL);
    }
}
