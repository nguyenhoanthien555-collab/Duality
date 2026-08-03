package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/**
 * Produces the dramatic kill impact sequence:
 * - 8–12 tick hit-stop
 * - Camera pull-back
 * - Large spark burst
 * - Weapon trail extension
 * - Screen flash
 *
 * The most visually significant non-execution combat feel effect.
 * Triggers on killing blows against significant enemies.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class KillImpactRenderer {

    private static KillState activeKill;
    private static final Random RNG = new Random();

    private KillImpactRenderer() {}

    /** Trigger the kill impact sequence. */
    public static void trigger(CombatFeelProfile profile, CombatFeelContext context) {
        activeKill = new KillState(profile, context, System.currentTimeMillis());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (activeKill == null) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        long elapsed = System.currentTimeMillis() - activeKill.startedAt;
        int totalMs = activeKill.profile.getDurationTicks() * 50;
        float progress = Math.min(1f, (float) elapsed / totalMs);

        Vec3 pos = getPosition(activeKill.context);

        // Phase 1 (0-20%): Hit-stop freeze (handled by HitStopRenderer)
        // Phase 2 (20-50%): Spark burst
        if (progress >= 0.2f && progress < 0.5f) {
            int count = 60;
            for (int i = 0; i < count; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = RNG.nextDouble() * 4.0;
                level.addParticle(ParticleTypes.FIREWORK,
                        pos.x + Math.cos(angle) * dist,
                        pos.y + 1.0 + RNG.nextDouble() * 3,
                        pos.z + Math.sin(angle) * dist,
                        Math.cos(angle) * 0.3, 0.2, Math.sin(angle) * 0.3);
            }
        }

        // Phase 3 (50-80%): Soul fire burst (boss kills)
        if (progress >= 0.5f && progress < 0.8f) {
            for (int i = 0; i < 30; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = 1.0 + RNG.nextDouble() * 3.0;
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        pos.x + Math.cos(angle) * dist,
                        pos.y + 1.0 + RNG.nextDouble() * 2,
                        pos.z + Math.sin(angle) * dist,
                        0, 0.08, 0);
            }
        }

        // Phase 4 (80-100%): Fade out spark trail
        if (progress >= 0.8f) {
            for (int i = 0; i < 10; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = 2.0 + RNG.nextDouble() * 2.0;
                float alpha = 1f - progress;
                level.addParticle(ParticleTypes.END_ROD,
                        pos.x + Math.cos(angle) * dist,
                        pos.y + 0.5,
                        pos.z + Math.sin(angle) * dist,
                        0, 0.02, 0);
            }
        }

        if (progress >= 1f) activeKill = null;
    }

    private static Vec3 getPosition(CombatFeelContext ctx) {
        if (ctx.getTargetEntity() != null) return ctx.getTargetEntity().position();
        if (ctx.getImpactPosition() != null) return Vec3.atCenterOf(ctx.getImpactPosition());
        if (ctx.getPlayer() != null) return ctx.getPlayer().position();
        return Vec3.ZERO;
    }

    private static class KillState {
        final CombatFeelProfile profile;
        final CombatFeelContext context;
        final long startedAt;
        KillState(CombatFeelProfile p, CombatFeelContext c, long st) { profile = p; context = c; startedAt = st; }
    }
}
