package com.ember.duality.element.combat.client;

import com.ember.duality.client.render.ReactionTextRenderer;
import com.ember.duality.element.combat.CombatFeedbackManager;
import com.ember.duality.element.combat.S2CCombatPopupPacket;
import com.ember.duality.element.debug.ElementProfiler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Client handler displaying floating combat popups and triggering subtle camera tilt/shakes.
 */
public final class ClientCombatFeedback {

    /** Crimson, for the one popup type that means the target is already gone. */
    private static final int EXECUTE_COLOR = 0xE53935;

    private static float cameraShakeIntensity = 0.0f;
    private static int cameraShakeTicks = 0;

    private ClientCombatFeedback() {}

    public static void handlePopup(S2CCombatPopupPacket pkt) {
        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.HUD)) {
            if (Minecraft.getInstance().player != null && pkt.entityId() == Minecraft.getInstance().player.getId()) {
                triggerCameraShake(0.3f, 5);
            }
            // Only EXECUTE is drawn. The popup channel has three older senders whose text has never been
            // rendered, and making all of them visible at once would change what unrelated systems put on the
            // player's screen -- a separate decision from adding Soulreaper's notice, and not this change's to
            // make. The renderer itself is shared; only the opt-in is narrow.
            if (pkt.typeOrdinal() == CombatFeedbackManager.PopupType.EXECUTE.ordinal()) {
                ReactionTextRenderer.addFloatingText(pkt.entityId(), pkt.x(), pkt.y(), pkt.z(),
                        Component.literal(pkt.text()).withStyle(ChatFormatting.BOLD), EXECUTE_COLOR);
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
