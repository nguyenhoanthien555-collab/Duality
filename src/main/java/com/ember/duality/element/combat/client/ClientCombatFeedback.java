package com.ember.duality.element.combat.client;

import com.ember.duality.Duality;
import com.ember.duality.client.render.ReactionTextRenderer;
import com.ember.duality.element.combat.CombatFeedbackManager;
import com.ember.duality.element.combat.S2CCombatPopupPacket;
import com.ember.duality.element.debug.ElementProfiler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client handler displaying floating combat popups and applying a gentle, clamped damped camera
 * impulse on qualifying feedback packets.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ClientCombatFeedback {

    private static final int EXECUTE_COLOR = 0xE53935;
    private static final float MAX_SHAKE_INTENSITY = 0.35f;
    private static final int MAX_SHAKE_TICKS = 8;

    private static float cameraShakeIntensity = 0.0f;
    private static int cameraShakeTicks = 0;
    private static int cameraShakeDuration = 1;

    private ClientCombatFeedback() {}

    /** Clears active camera shake state (called on logout and dimension change). */
    public static void clear() {
        cameraShakeIntensity = 0.0f;
        cameraShakeTicks = 0;
        cameraShakeDuration = 1;
    }

    public static void handlePopup(S2CCombatPopupPacket pkt) {
        try (var scope = ElementProfiler.profile(ElementProfiler.Operation.HUD)) {
            if (Minecraft.getInstance().player != null && pkt.entityId() == Minecraft.getInstance().player.getId()) {
                triggerCameraShake(0.24f, 5);
            }
            if (pkt.typeOrdinal() == CombatFeedbackManager.PopupType.EXECUTE.ordinal()) {
                ReactionTextRenderer.addFloatingText(pkt.entityId(), pkt.x(), pkt.y(), pkt.z(),
                        Component.literal(pkt.text()).withStyle(ChatFormatting.BOLD), EXECUTE_COLOR);
            }
        }
    }

    public static void triggerCameraShake(float intensity, int ticks) {
        if (ticks <= 0 || intensity <= 0.0f) return;
        cameraShakeIntensity = Math.min(MAX_SHAKE_INTENSITY, intensity);
        cameraShakeTicks = Math.min(MAX_SHAKE_TICKS, ticks);
        cameraShakeDuration = Math.max(1, cameraShakeTicks);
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

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        clientTick();
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (cameraShakeTicks <= 0 || cameraShakeIntensity <= 0.001f) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;

        float remaining = Math.max(0.0f, cameraShakeTicks - (float) event.getPartialTick());
        float decay = remaining / cameraShakeDuration;
        float t = mc.level.getGameTime() + (float) event.getPartialTick();
        // Restrained micro-impulse (<= ~0.85 deg peak) — tactile, never nauseating.
        float amp = cameraShakeIntensity * decay * decay * 2.4f;
        event.setPitch(event.getPitch() + Mth.sin(t * 2.9f) * amp * 0.65f);
        event.setYaw(event.getYaw() + Mth.cos(t * 3.3f) * amp * 0.50f);
        event.setRoll(event.getRoll() + Mth.sin(t * 2.5f + 1.1f) * amp * 0.45f);
    }
}
