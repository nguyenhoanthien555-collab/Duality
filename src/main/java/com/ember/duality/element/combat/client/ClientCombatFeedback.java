package com.ember.duality.element.combat.client;

import com.ember.duality.element.combat.S2CCombatPopupPacket;
import com.ember.duality.element.debug.ElementProfiler;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Client handler displaying floating combat popups and triggering subtle camera tilt/shakes.
 */
public final class ClientCombatFeedback {

    private static float cameraShakeIntensity = 0.0f;
    private static int cameraShakeTicks = 0;

    private ClientCombatFeedback() {}

    public static void handlePopup(S2CCombatPopupPacket pkt) {
        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.HUD)) {
            if (Minecraft.getInstance().player != null && pkt.entityId() == Minecraft.getInstance().player.getId()) {
                triggerCameraShake(0.3f, 5);
            }
        }
    }

    public static void triggerCameraShake(float intensity, int ticks) {
        cameraShakeIntensity = intensity;
        cameraShakeTicks = ticks;
    }

    public static void clientTick() {
        if (cameraShakeTicks > 0) {
            cameraShakeTicks--;
            if (cameraShakeTicks == 0) {
                cameraShakeIntensity = 0.0f;
            }
        }
    }

    public static float getCameraShakeIntensity() {
        return cameraShakeIntensity;
    }
}
