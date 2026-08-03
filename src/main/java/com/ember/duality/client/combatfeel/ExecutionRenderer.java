package com.ember.duality.client.combatfeel;

import com.ember.duality.Duality;
import com.ember.duality.combatfeel.CombatFeelContext;
import com.ember.duality.combatfeel.CombatFeelProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/**
 * Renders the full execution cinematic sequence.
 *
 * Highest priority — suppresses all other combat feel effects.
 * Sequence: camera lock → slow-motion → hit-stop → spark burst
 * → weapon trail flare → screen vignette → camera release.
 *
 * Entire sequence is timed through the profile's duration.
 * No hardcoded timing — everything driven by profile config.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ExecutionRenderer {

    private static ExecutionState activeExecution;
    private static final Random RNG = new Random();

    private ExecutionRenderer() {}

    /** Begin the execution cinematic. */
    public static void begin(CombatFeelProfile profile, CombatFeelContext context) {
        activeExecution = new ExecutionState(profile, context, System.currentTimeMillis());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (activeExecution == null) return;

        Level level = Minecraft.getInstance().level;
        if (level == null) return;

        long elapsed = System.currentTimeMillis() - activeExecution.startedAt;
        int totalMs = activeExecution.profile.getDurationTicks() * 50;
        float progress = Math.min(1f, (float) elapsed / totalMs);

        Vec3 pos = getPosition(activeExecution.context);

        // Stage 1 (0-15%): Camera lock + slow-motion (handled by HitStop + Camera)
        // Stage 2 (15-40%): Initial spark burst
        if (progress >= 0.15f && progress < 0.4f) {
            for (int i = 0; i < 25; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = RNG.nextDouble() * 3;
                level.addParticle(ParticleTypes.FIREWORK,
                        pos.x + Math.cos(angle) * dist,
                        pos.y + 1.0 + RNG.nextDouble() * 2,
                        pos.z + Math.sin(angle) * dist,
                        Math.cos(angle) * 0.15, 0.1, Math.sin(angle) * 0.15);
            }
        }

        // Stage 3 (40-65%): Weapon trail flare + expanding ring
        if (progress >= 0.4f && progress < 0.65f) {
            double ringR = 4.0 * ((progress - 0.4f) / 0.25f);
            int ringCount = 40;
            for (int i = 0; i < ringCount; i++) {
                double angle = (Math.PI * 2 * i) / ringCount;
                level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        pos.x + Math.cos(angle) * ringR,
                        pos.y + 1.5,
                        pos.z + Math.sin(angle) * ringR,
                        0, 0.03, 0);
            }
        }

        // Stage 4 (65-85%): Climax burst
        if (progress >= 0.65f && progress < 0.85f) {
            for (int i = 0; i < 50; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = RNG.nextDouble() * 5;
                level.addParticle(ParticleTypes.END_ROD,
                        pos.x + Math.cos(angle) * dist,
                        pos.y + 1.0 + RNG.nextDouble() * 3,
                        pos.z + Math.sin(angle) * dist,
                        Math.cos(angle) * 0.3, 0.2, Math.sin(angle) * 0.3);
            }
            for (int i = 0; i < 30; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = RNG.nextDouble() * 4;
                level.addParticle(ParticleTypes.DRAGON_BREATH,
                        pos.x + Math.cos(angle) * dist,
                        pos.y + 0.5,
                        pos.z + Math.sin(angle) * dist,
                        0, 0.02, 0);
            }
        }

        // Stage 5 (85-100%): Screen vignette fade + camera release
        if (progress >= 0.85f) {
            for (int i = 0; i < 10; i++) {
                double angle = RNG.nextDouble() * Math.PI * 2;
                double dist = 1.0 + RNG.nextDouble() * 2;
                float fadeOut = 1f - ((progress - 0.85f) / 0.15f);
                level.addParticle(ParticleTypes.FIREWORK,
                        pos.x + Math.cos(angle) * dist,
                        pos.y + 1.0 + RNG.nextDouble(),
                        pos.z + Math.sin(angle) * dist,
                        0, 0.01, 0);
            }
        }

        if (progress >= 1f) {
            Duality.LOGGER.debug("Execution sequence complete");
            activeExecution = null;
        }
    }

    private static Vec3 getPosition(CombatFeelContext ctx) {
        if (ctx.getTargetEntity() != null) return ctx.getTargetEntity().position();
        if (ctx.getImpactPosition() != null) return Vec3.atCenterOf(ctx.getImpactPosition());
        if (ctx.getPlayer() != null) return ctx.getPlayer().position();
        return Vec3.ZERO;
    }

    private static class ExecutionState {
        final CombatFeelProfile profile;
        final CombatFeelContext context;
        final long startedAt;
        ExecutionState(CombatFeelProfile p, CombatFeelContext c, long st) { profile = p; context = c; startedAt = st; }
    }
}
