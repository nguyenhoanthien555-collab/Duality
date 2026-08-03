package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Applies directional camera impulses on impactful hits.
 *
 * Supports cardinal directions (forward, backward, left, right, up, down),
 * roll, and random impact spread. Uses smooth interpolation for onset and
 * decay — never snaps instantly.
 *
 * Integrates with ViewportEvent.ComputeCameraAngles.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class CameraImpulseRenderer {

    private static final Map<String, ImpulseState> impulses = new LinkedHashMap<>();
    private static final RandomSource RNG = RandomSource.create();

    private CameraImpulseRenderer() {}

    /** Begin a camera impulse. */
    public static void impulse(CombatFeelProfile profile, CombatFeelContext context) {
        Vec3 dir = context.getAttackDirection();
        float strength = profile.getStrength();
        int duration = profile.getDurationTicks();

        double yawImpulse = 0;
        double pitchImpulse = 0;
        double rollImpulse = 0;

        if (dir != null) {
            String preset = profile.getPreset();
            if (preset != null) {
                switch (preset) {
                    case "forward" -> pitchImpulse = -strength * 2.0;
                    case "backward" -> pitchImpulse = strength * 1.5;
                    case "left" -> yawImpulse = -strength * 2.0;
                    case "right" -> yawImpulse = strength * 2.0;
                    case "up" -> pitchImpulse = -strength * 3.0;
                    case "down" -> pitchImpulse = strength * 2.0;
                    case "roll" -> rollImpulse = strength * 4.0;
                    case "random" -> {
                        yawImpulse = (RNG.nextFloat() - 0.5f) * strength * 4.0;
                        pitchImpulse = (RNG.nextFloat() - 0.5f) * strength * 3.0;
                    }
                }
            }
        }

        // Scale by damage/heaviness
        float dmgScale = Math.min(1f, context.getDamage() / 30f);
        yawImpulse *= (0.5f + dmgScale * 0.5f);
        pitchImpulse *= (0.5f + dmgScale * 0.5f);

        impulses.put(profile.getId().toString(),
                new ImpulseState(yawImpulse, pitchImpulse, rollImpulse, duration));
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (impulses.isEmpty()) return;

        double totalYaw = 0, totalPitch = 0, totalRoll = 0;

        for (ImpulseState is : impulses.values()) {
            is.elapsed++;
            float progress = (float) is.elapsed / is.durationTicks;
            float decay = 1f - easeOut(progress);

            totalYaw += is.yaw * decay;
            totalPitch += is.pitch * decay;
            totalRoll += is.roll * decay;
        }

        event.setYaw((float)(event.getYaw() + totalYaw));
        event.setPitch((float)(event.getPitch() + totalPitch));
        event.setRoll((float)(event.getRoll() + totalRoll));

        // Remove finished impulses
        impulses.values().removeIf(is -> is.elapsed >= is.durationTicks);
    }

    private static float easeOut(float t) { return 1f - (1f - t) * (1f - t); }

    private static class ImpulseState {
        final double yaw, pitch, roll;
        final int durationTicks;
        int elapsed;
        ImpulseState(double y, double p, double r, int d) { yaw = y; pitch = p; roll = r; durationTicks = d; }
    }
}
